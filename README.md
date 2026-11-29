# Strata（智层）

通用智能体平台：能调模型、能用工具、能单干也能协作、能编排工作流，出了问题还能自己定位。

> 当前状态：规格与规划基线（2026-11-29），尚无业务代码。已落地 L1 文档/密钥扫描 CI；Java/Maven 基线与 9 个示例映射已定，G1/G2 与实现待独立评审。

## 六层能力栈

| 层 | 能力 | 状态 |
| --- | --- | --- |
| 1 框架层 | Spring AI 主线，LangChain4j 作模型接入层对照适配 | 待建设 |
| 2 工具调用 | Function Calling、MCP 工具接入 | 待建设 |
| 3 单 Agent | 任务分解、工具选择、终止判定 | 待建设 |
| 4 多 Agent | 角色分工、消息路由、冲突裁决与共识 | 待建设 |
| 5 Graph 工作流 | 节点编排、检查点、人工介入、修正回退 | 待建设 |
| 6 运维可观测 | traceId、任务级指标、心跳假死、成本归因 | 待建设 |

## 技术基座

- 工程基线：Java 21 LTS + Maven 3.9.x Wrapper + Spring Boot 4.0.x + Spring AI 2.1.x（ADR-0005）。
- 模型接入：统一 provider 接口，默认对接火山方舟的 OpenAI 兼容端点；`base-url`、`model`、`api-key` 全部走环境变量。
- 存储与中间件：PostgreSQL + pgvector（关系、审计、持久记忆与向量合一）、Redis（工作记忆、缓存与锁）。
- 启动方式：Docker Compose 一键启动应用与依赖，连接串全部环境变量注入。

## 必做范围

- 六层能力全部具备可运行实现。
- 9 个示例模块覆盖六层能力面：Provider 切换、Function Calling、MCP 网关、单 Agent、多 Agent 共识、可恢复工作流、持久记忆、高级 RAG、可观测与评测（ADR-0006）。
- 四个业务场景：智能问答、合同预审、内容创作、数据分析。
- 六项创新能力：MCP 工具网关（权限/审计/限流/沙箱）、可恢复 Graph 工作流、多 Agent 冲突裁决与共识、Agent 运行时可观测性、任务级评测与回归基线、持久记忆与高级 RAG。

## 文档索引

- [项目宪法](.specify/memory/constitution.md)：不可妥协的原则与质量闸门。
- [规格说明](specs/001-strata-platform/spec.md)：做什么、不做什么、验收口径。
- [实施计划](specs/001-strata-platform/plan.md)：分阶段路线、技术上下文、编码规范。
- [任务清单](specs/001-strata-platform/tasks.md)：可认领的任务与依赖关系。
- [docs/agent/](docs/agent/)：能力与权限契约、威胁模型、评测计划、可观测、版本登记、降级与回滚、runbook、数据与隐私边界。
- [ADR-0001](docs/adr/0001-six-layer-stack-and-docs-first.md)：六层能力栈与文档先行决策。
- [ADR-0002](docs/adr/0002-main-framework-spring-ai.md)：主线框架选择 Spring AI。
- [ADR-0003](docs/adr/0003-model-provider-abstraction.md)：模型接入统一为 provider 接口。
- [ADR-0004](docs/adr/0004-storage-and-middleware.md)：存储与中间件选型。
- [ADR-0005](docs/adr/0005-java-version-and-build-tool.md)：Java 21 LTS 与 Maven Wrapper 工程基线。
- [ADR-0006](docs/adr/0006-nine-example-modules-and-capability-mapping.md)：9 个示例模块与六层映射。

## 规划的仓库结构

```text
platform/      六层能力与创新模块
examples/      9 个示例模块
scenarios/     四个业务场景
specs/         规格、计划、任务
docs/          ADR、quickstart、错误码
scripts/       演示与验证脚本
```

结构已按 ADR-0002/0004/0005/0006 调整；M0 落地父 POM 与模块骨架时再做路径一致性核对。

## 开发约定

- 文档先行：每个能力面先完成 spec/plan/tasks，再写实现。
- 每层完成以"可运行命令 + 自动化测试"为唯一判据。
- 密钥零入库：所有外部配置经环境变量注入，仓库只保留 `.env.example`。
- 工具执行受控：白名单、超时、资源上限、审计，默认拒绝未登记工具。
- 代码注释与日志使用英文；公开类、接口、方法写英文 Javadoc 并标注 `@author Caspian`；中文仅出现在文档中。
- 文档统一中文 Markdown，图示使用 Mermaid，不产出 HTML。
