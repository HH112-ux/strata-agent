package io.strata.example.mcpgateway;

import static org.assertj.core.api.Assertions.assertThat;

import io.strata.mcp.McpErrorCode;
import org.junit.jupiter.api.Test;

class McpGatewayExampleTest {

  @Test
  void demonstratesSuccessDenialRateLimitSandboxAndAuditForT112() {
    var result = new McpGatewayExample().run();

    assertThat(result.invocations())
        .extracting(invocation -> invocation.status())
        .containsExactly("ok", "rate_limited", "denied", "sandbox_denied");
    assertThat(result.invocations().get(0).output()).isEqualTo("catalog-result");
    assertThat(result.invocations().get(1).errorCode())
        .isEqualTo(McpErrorCode.RATE_LIMITED.getCode());
    assertThat(result.invocations().get(1).retryAfterSeconds()).isBetween(1L, 60L);
    assertThat(result.invocations().get(2).errorCode())
        .isEqualTo(McpErrorCode.PERMISSION_DENIED.getCode());
    assertThat(result.invocations().get(3).errorCode())
        .isEqualTo(McpErrorCode.SANDBOX_VIOLATION.getCode());
    assertThat(result.auditRecords()).hasSize(4);
    assertThat(result.auditRecords())
        .allSatisfy(
            record -> {
              assertThat(record.callerId()).isNotBlank();
              assertThat(record.toolName()).isNotBlank();
              assertThat(record.durationMillis()).isNotNegative();
            });
  }
}
