package io.strata.agent.loop;

/**
 * Tracks token and cost budgets for one task.
 *
 * @author Caspian
 */
public final class BudgetGuard {

  private final long maxTokens;
  private final double maxCostUsd;
  private final double costPerTokenUsd;
  private long usedTokens;
  private double usedCostUsd;

  /**
   * Creates a budget guard.
   *
   * @param maxTokens token limit
   * @param maxCostUsd cost limit
   * @param costPerTokenUsd estimated cost per token
   */
  public BudgetGuard(long maxTokens, double maxCostUsd, double costPerTokenUsd) {
    this.maxTokens = maxTokens;
    this.maxCostUsd = maxCostUsd;
    this.costPerTokenUsd = costPerTokenUsd;
  }

  /**
   * Accounts for one model call.
   *
   * @param inputTokens prompt tokens
   * @param outputTokens completion tokens
   */
  public void account(int inputTokens, int outputTokens) {
    usedTokens += Math.max(0, inputTokens) + Math.max(0, outputTokens);
    usedCostUsd = usedTokens * costPerTokenUsd;
  }

  /**
   * Checks whether a hard budget was exceeded.
   *
   * @return true when token or cost budget is exceeded
   */
  public boolean isExceeded() {
    return usedTokens > maxTokens || usedCostUsd > maxCostUsd;
  }

  /**
   * Returns consumed tokens.
   *
   * @return token usage
   */
  public long usedTokens() {
    return usedTokens;
  }

  /**
   * Returns estimated cost.
   *
   * @return cost in USD
   */
  public double usedCostUsd() {
    return usedCostUsd;
  }
}
