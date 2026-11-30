package io.strata.collab;

/**
 * Opinion excluded from ranking together with its machine-readable reason.
 *
 * @param opinion original agent opinion
 * @param reason exclusion reason
 * @author Caspian
 */
public record ExcludedOpinion(AgentOpinion opinion, String reason) {}
