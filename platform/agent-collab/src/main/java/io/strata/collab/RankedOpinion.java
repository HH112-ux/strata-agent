package io.strata.collab;

/**
 * Compliant opinion with the two deterministic sorting values.
 *
 * @param opinion original agent opinion
 * @param verifiableEvidenceCount number of distinct verified evidence identifiers
 * @param confidence validated confidence
 * @author Caspian
 */
public record RankedOpinion(AgentOpinion opinion, int verifiableEvidenceCount, double confidence) {}
