package io.strata.agent.loop;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BudgetGuardTest {

  @Test
  void clampsNegativeTokenCountsWhenAccounting() {
    var guard = new BudgetGuard(100, 10.0, 0.5);

    guard.account(-5, 3);

    assertThat(guard.usedTokens()).isEqualTo(3);
    assertThat(guard.usedCostUsd()).isEqualTo(1.5);
    assertThat(guard.isExceeded()).isFalse();
  }

  @Test
  void reportsExceededOnlyAfterHardLimit() {
    var tokenGuard = new BudgetGuard(5, 10.0, 0.25);
    tokenGuard.account(3, 2);

    assertThat(tokenGuard.isExceeded()).isFalse();
    tokenGuard.account(1, 0);
    assertThat(tokenGuard.isExceeded()).isTrue();

    var costGuard = new BudgetGuard(100, 1.25, 0.25);
    costGuard.account(5, 0);

    assertThat(costGuard.isExceeded()).isFalse();
    costGuard.account(1, 0);
    assertThat(costGuard.isExceeded()).isTrue();
  }
}
