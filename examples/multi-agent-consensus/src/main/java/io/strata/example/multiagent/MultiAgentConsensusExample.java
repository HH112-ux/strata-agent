package io.strata.example.multiagent;

import io.strata.agent.loop.AgentResult;
import io.strata.agent.loop.AgentStatus;
import io.strata.agent.loop.AgentTask;
import io.strata.agent.loop.ConversationContext;
import io.strata.agent.loop.TaskLoop;
import io.strata.agent.tool.ToolExecutor;
import io.strata.agent.tool.ToolInput;
import io.strata.agent.tool.ToolResult;
import io.strata.collab.AgentMessage;
import io.strata.collab.AgentOpinion;
import io.strata.collab.AgentOutput;
import io.strata.collab.AgentRole;
import io.strata.collab.ConsensusOutput;
import io.strata.collab.DeterministicArbitrator;
import io.strata.collab.Evidence;
import io.strata.collab.EvidenceCatalog;
import io.strata.collab.MessageAuthenticator;
import io.strata.collab.MessageRouter;
import io.strata.collab.OpinionHandler;
import io.strata.collab.RolePolicyEvaluator;
import io.strata.collab.RoleRegistry;
import io.strata.collab.RoutingRecord;
import io.strata.collab.SignedMessage;
import io.strata.collab.WorkEffect;
import io.strata.framework.model.ChatRequest;
import io.strata.framework.model.ChatResponse;
import io.strata.framework.model.ModelProvider;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Demonstrates authenticated multi-agent routing, safe failure fallback, and consensus.
 *
 * @author Caspian
 */
public final class MultiAgentConsensusExample {

  private static final String TRACE_ID = "trace-e05";
  private static final Instant CREATED_AT = Instant.parse("2026-11-30T12:00:00Z");
  private static final String EVIDENCE_RESOURCE = "/adr-0004-evidence.txt";

  /** Creates the deterministic consensus example. */
  public MultiAgentConsensusExample() {}

  /**
   * Runs the deterministic consensus example without remote calls.
   *
   * @return consensus output and authenticated routing records
   */
  public ExampleRun run() {
    var evidenceEntries = loadEvidence();
    var evidenceById = evidenceById(evidenceEntries);
    var registry = new RoleRegistry();
    registry.register(
        new AgentRole(
            "coordinator",
            "Coordinates the review",
            Set.of("analyst", "reviewer", "reviewer-fallback"),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        message -> completed("unused"),
        demoKey("coordinator"));
    registry.registerOpinionHandler(
        new AgentRole(
            "analyst",
            "Analyzes authoritative storage",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        taskLoopAgent(
            new ScriptedResponse(
                "PostgreSQL is the authoritative store.",
                0.91,
                List.of("postgresql-decision", "postgresql-authority")),
            evidenceById),
        demoKey("analyst"));
    registry.register(
        new AgentRole(
            "reviewer",
            "Reviews the storage decision",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            "reviewer-fallback"),
        message -> {
          throw new IllegalStateException("reviewer unavailable");
        },
        demoKey("reviewer"));
    registry.registerOpinionHandler(
        new AgentRole(
            "reviewer-fallback",
            "Provides the alternate review",
            Set.of(),
            Duration.ofSeconds(1),
            WorkEffect.READ_ONLY,
            null),
        taskLoopAgent(
            new ScriptedResponse(
                "Redis is not authoritative and may only hold rebuildable state.",
                0.87,
                List.of("redis-non-authoritative")),
            evidenceById),
        demoKey("reviewer-fallback"));
    var authenticator = new MessageAuthenticator(registry);

    try (var router =
        new MessageRouter(registry, authenticator, Clock.fixed(CREATED_AT, ZoneOffset.UTC))) {
      router.route(
          signed(
              authenticator,
              "message-analyst",
              "coordinator",
              "analyst",
              "Assess the authoritative store."));
      router.route(
          signed(
              authenticator,
              "message-reviewer",
              "coordinator",
              "reviewer",
              "Challenge the storage decision."));

      var catalog = new EvidenceCatalog();
      for (var entry : evidenceEntries) {
        catalog.register(entry.evidence().id(), entry.evidence().locator(), entry.sourceText());
      }
      var routings = router.history();
      var analyst = AgentOpinion.fromAuthenticatedOutput(routings.get(0));
      var reviewer = AgentOpinion.fromAuthenticatedOutput(routings.get(1));
      var consensus =
          new DeterministicArbitrator(catalog, new RolePolicyEvaluator(registry))
              .arbitrate(TRACE_ID, List.of(analyst, reviewer));
      return new ExampleRun(consensus, routings);
    }
  }

  /**
   * Runs the example entry point.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    var run = new MultiAgentConsensusExample().run();
    System.out.println(
        "status=" + run.consensus().status() + " traceId=" + run.consensus().traceId());
    System.out.println("winner=" + run.consensus().winner().conclusion());
    System.out.println("reason=" + run.consensus().reason());
    for (RoutingRecord record : run.routings()) {
      System.out.println(
          "route "
              + record.message().senderId()
              + "->"
              + record.message().recipientId()
              + " executedBy="
              + record.result().executedBy()
              + " attempts="
              + record.result().attempts()
              + " output="
              + record.result().output());
    }
    run.consensus()
        .rankedOpinions()
        .forEach(
            ranked ->
                System.out.println(
                    "rank role="
                        + ranked.opinion().roleId()
                        + " evidence="
                        + ranked.verifiableEvidenceCount()
                        + " confidence="
                        + ranked.confidence()));
  }

  private static OpinionHandler taskLoopAgent(
      ScriptedResponse response, Map<String, Evidence> evidenceById) {
    var loop =
        new TaskLoop(
            new ScriptedModel(response.conclusion()),
            new RejectingToolExecutor(),
            new ConversationContext(8, 2000),
            "Provide a concise evidence-based conclusion.");
    return message -> {
      var result =
          loop.run(
              new AgentTask(message.content(), "stub", 2, 100, 1.0, 0.000001, Set.of()),
              message.traceId());
      var evidence = response.evidenceIds().stream().map(evidenceById::get).toList();
      return new AgentOutput(result, response.confidence(), evidence);
    };
  }

  private static SignedMessage signed(
      MessageAuthenticator authenticator,
      String messageId,
      String senderId,
      String recipientId,
      String content) {
    return authenticator.sign(
        new AgentMessage(messageId, senderId, recipientId, content, TRACE_ID, CREATED_AT));
  }

  private static AgentResult completed(String output) {
    return new AgentResult(AgentStatus.COMPLETED, output, TRACE_ID, 1, "final_answer", 1, 0.0);
  }

  private static byte[] demoKey(String role) {
    return (role + "-e05-demo-key-0123456789abcdef").getBytes(StandardCharsets.UTF_8);
  }

  private static List<EvidenceEntry> loadEvidence() {
    try (var input = MultiAgentConsensusExample.class.getResourceAsStream(EVIDENCE_RESOURCE)) {
      if (input == null) {
        throw new IllegalStateException("Missing E05 evidence resource: " + EVIDENCE_RESOURCE);
      }
      try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
        return reader
            .lines()
            .filter(line -> !line.isBlank())
            .map(MultiAgentConsensusExample::parseEvidence)
            .toList();
      }
    } catch (IOException e) {
      throw new IllegalStateException("Unable to read E05 evidence resource", e);
    }
  }

  private static EvidenceEntry parseEvidence(String line) {
    var fields = line.split("\\|", -1);
    if (fields.length != 4) {
      throw new IllegalStateException("Invalid E05 evidence resource entry");
    }
    return new EvidenceEntry(new Evidence(fields[0], fields[1], fields[2]), fields[3]);
  }

  private static Map<String, Evidence> evidenceById(List<EvidenceEntry> entries) {
    var evidence = new HashMap<String, Evidence>();
    for (var entry : entries) {
      evidence.put(entry.evidence().id(), entry.evidence());
    }
    return Map.copyOf(evidence);
  }

  /**
   * Result of one E05 run.
   *
   * @param consensus deterministic arbitration output
   * @param routings authenticated routing history
   * @author Caspian
   */
  public record ExampleRun(ConsensusOutput consensus, List<RoutingRecord> routings) {

    /** Creates an immutable example result. */
    public ExampleRun {
      routings = List.copyOf(routings);
    }
  }

  private record ScriptedResponse(String conclusion, Double confidence, List<String> evidenceIds) {}

  private record EvidenceEntry(Evidence evidence, String sourceText) {}

  private static final class ScriptedModel implements ModelProvider {

    private final String answer;

    private ScriptedModel(String answer) {
      this.answer = answer;
    }

    @Override
    public ChatResponse chat(ChatRequest request) {
      return new ChatResponse(answer, request.model(), 1, 1, "scripted");
    }
  }

  private static final class RejectingToolExecutor implements ToolExecutor {

    @Override
    public ToolResult execute(ToolInput input) {
      return ToolResult.failure("E-TOOL-PERMISSION_DENIED");
    }

    @Override
    public void close() {}
  }
}
