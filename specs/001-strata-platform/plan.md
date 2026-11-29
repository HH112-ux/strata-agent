# Implementation Plan：Strata 通用智能体平台

**Feature ID**: `001-strata-platform`
**Spec**: [`./spec.md`](./spec.md)
**Status**: Draft
**Author**: Caspian | **Reviewers**: Caspian（单人仓库阶段，评审人待扩充）
**Last Updated**: 2026-11-29
**Planning Basis**: ADR-0002～ADR-0006；2026-11-29 设计定稿
**Gate Status**: G1/G2 Pending（需独立评审会话确认）

## 1. 摘要（Summary）

采用六层能力栈分层建设，并按五个可验收里程碑交付：M0 工程基线、M1 受控 Agent MVP、M2 协作与持久执行、M3 质量与知识能力、M4 四场景与收敛。框架层与工具调用先形成可运行底座，单 Agent 完成最小闭环，多 Agent、Graph 与 MCP 分别承载协作、长任务和外部工具接入；可观测与评测从 M1 的冒烟能力起步，在 M3 形成完整基线。四个业务场景在 M4 复用同一套接口交付。

Java 21 LTS、Maven 3.9.x Wrapper、Spring Boot 4.0.x、Spring AI 2.1.x 已由 ADR-0005 确定；9 个示例 E01～E09 已由 ADR-0006 确定。单人顺序执行估算为 50–63 人日；`[P]` 只表示无文件或依赖冲突，不代表缩短日历工期。

## 2. 技术上下文（Technical Context）

| 项 | 选择 | 理由 / 约束 |
| --- | --- | --- |
| 语言/版本 | Java 21 LTS（ADR-0005） | 长期支持基线；编译、测试、运行目标一致 |
| 构建工具 | Maven 3.9.x Wrapper；父 POM + BOM | 与仓库规范一致；本地与 CI 版本一致 |
| 框架/主要依赖 | Spring Boot 4.0.x + Spring AI 2.1.x；LangChain4j 仅作模型接入层对照适配（ADR-0002/0005） | 工具、编排、可观测统一在 Spring 生态；否决双主线 |
| 模型接入 | provider 接口 + OpenAI 兼容端点，默认火山方舟；`base-url`/`model`/`api-key` 全走环境变量（ADR-0003） | 换供应商只改配置；否决厂商 starter 默认值 |
| 存储 | PostgreSQL + pgvector（关系、审计、持久记忆与向量合一）、Redis（工作记忆、缓存与锁）（ADR-0004） | 减少组件与备份复杂度；Redis 不作权威数据源 |
| 测试 | JUnit 5 + 桩 provider；Testcontainers 集成 PostgreSQL/Redis；JaCoCo 门槛见 NFR-10 | 无真实 Key 可跑；分层与门槛可执行 |
| 部署形态 | Docker Compose 一键启动应用、PostgreSQL、Redis（ADR-0004） | 干净环境一条命令起全套，覆盖 NFR-12 |
| 性能目标 | 编排与工具调度额外开销 p95 < 500ms；端到端问答 p95 < 8s（暂定基线） | 由 M3 压测脚本校准，见 NFR-1 |

## 3. 宪法符合性检查（Constitution Check，GATE）

| Article | 结论（Pass / Pending / Exception） | 证据或例外说明 |
| --- | --- | --- |
| I 文档先行与规格即契约 | Pending | spec 已更新为 InReview；任务追溯将在本轮补齐，G1/G2 需独立评审 |
| II 每层必须有可运行证据与测试 | Pending | 各里程碑以“可运行命令 + 测试 + trace”为 Checkpoint，见 §8；尚无实现证据 |
| III 敏感信息零入库与受控执行 | Pass（设计） | 环境变量注入、工具默认拒绝、MCP 只读默认；实现测试见 T012/T019/T021–T023/T063–T066 |
| IV 自主设计与对外口径一致 | Pass（设计） | 文档统一自主设计口径；发布前走查 T104 |
| V 可观测优先 | Pending | traceId 从 M1 落地（T024），完整指标与评测在 M3（T073–T077） |
| VI 简约与复杂度留痕 | Pass（设计） | 单仓多模块、MCP 网关、自建恢复状态机、对照适配器、pgvector 合库均在 §7 登记 |
| VII 代码注释与语言规范 | Pass（设计） | 规则见 §11；CI 检查见 T013/T102 |

**Gate 结论**：Pending。设计层面无未决阻塞项，但 G1/G2 不得由本 Agent 自批；在独立评审确认前，不得启动实现任务。

## 4. 架构与数据流（Architecture & Data Flow）

- 组件与职责：
  - `framework-adapter`：统一 `ChatModel` provider SPI、Spring AI 主线适配、LangChain4j 薄适配、配置校验、超时与重试。
  - `tool-runtime`：工具注册表、参数 schema、白名单、超时、受控执行与 Function Calling 适配。
  - `agent-core`：任务循环、上下文构建、工具选择、终止判定、步数与预算上限。
  - `agent-collab`：角色注册、消息路由、冲突裁决、共识输出与待人工状态。
  - `workflow-graph`：定义解析、节点执行、条件分支、检查点、人工介入、修正回退。
  - `mcp-gateway`：MCP 客户端、调用方身份、scope 校验、限流、审计与沙箱边界。
  - `agent-observability`：trace 上下文、结构化日志、任务指标、心跳、成本归因与查询。
  - `memory-rag`：PostgreSQL 持久记忆、知识切分、pgvector 检索、重排与引用拼装。
  - `eval-harness`：黄金集/对抗集/回归集、确定性评分器、基线与退化报告。
  - `strata-app`：应用 bootstrap，位于 `platform/strata-app/`，装配上述 9 个能力模块并对外提供统一启动入口；平台由 9 个能力模块加 1 个应用 bootstrap 模块组成。
- 仓库结构（Maven 多模块，精确路径在对应任务中固化）：

```text
strata-agent/
├── pom.xml                       # 父 POM、BOM、插件与覆盖率规则
├── .mvn/wrapper/                 # Maven Wrapper
├── docker-compose.yml            # 应用 + PostgreSQL(pgvector) + Redis
├── platform/
│   ├── framework-adapter/
│   ├── tool-runtime/
│   ├── agent-core/
│   ├── agent-collab/
│   ├── workflow-graph/
│   ├── agent-observability/
│   ├── mcp-gateway/
│   ├── memory-rag/
│   ├── eval-harness/
│   └── strata-app/                # 应用 bootstrap：装配 9 个能力模块
├── examples/                     # E01～E09，每个示例独立模块
│   ├── provider-switch/
│   ├── function-calling/
│   ├── mcp-gateway/
│   ├── single-agent-loop/
│   ├── multi-agent-consensus/
│   ├── recoverable-workflow/
│   ├── persistent-memory/
│   ├── advanced-rag/
│   └── observable-eval/
├── scenarios/
│   ├── qa-assistant/
│   ├── contract-review/
│   ├── content-studio/
│   └── data-analyst/
├── evals/                        # golden / adversarial / regression
├── contracts/                    # OpenAPI、workflow schema、eval report schema
├── scripts/                      # 演示、冒烟、回滚演练
└── specs/001-strata-platform/
```

- 请求/数据流：请求进入 → 校验调用方与输入 → 创建任务与 traceId → Agent 调度 → 模型调用 / 工具调用 → 结果回填 → 结论输出 → trace、指标与审计落盘。
- 状态与持久化：任务、工作流实例、检查点、工具审计、持久记忆、知识片段与评测基线以 PostgreSQL 为权威源；Redis 只保存可重建的工作记忆、缓存与锁。
- 失败路径：模型超时按上限退避，`dev/test/demo` 可切桩并标记来源；工具失败回填给 Agent；写操作无幂等键不自动重试；重复调用触发步数上限；工作流中断依赖检查点恢复；成本超限熔断；无法裁决转待人工。

```mermaid
flowchart LR
    A[请求] --> B[身份与输入校验]
    B --> C[任务创建 + traceId]
    C --> D[Agent 调度]
    D --> E[模型调用]
    D --> F[受控工具 / MCP]
    E --> G[结果回填]
    F --> G
    G --> D
    D --> H[结论或待人工]
    H --> I[PostgreSQL 权威状态]
    I --> J[trace / 指标 / 审计查询]
```

## 5. 接口与契约（Interfaces & Contracts）

| 接口 | 提供方 | 消费方 | 契约文件 | 版本 | 破坏性变更 |
| --- | --- | --- | --- | --- | --- |
| `POST /api/v1/tasks`、`GET /api/v1/tasks/{taskId}`、`GET /api/v1/tasks/{taskId}/trace` | agent-core | examples、scenarios | `contracts/openapi.yaml`（T025 生成/校验，T029 实现，T125 闭环验证） | v1 | 新版本路径 + 迁移说明 |
| ChatModel SPI | framework-adapter | agent-core | `platform/framework-adapter/src/main/java`（T020） | — | 编译期检查 |
| ToolRegistry SPI | tool-runtime | agent-core、mcp-gateway | `platform/tool-runtime/src/main/java`（T021） | — | 编译期检查 |
| 工作流定义与恢复 API | workflow-graph | scenarios | `contracts/workflow-schema.json`（T053 生成） | v1 | 新版本 schema |
| MCP 调用 SPI | mcp-gateway | tool-runtime、agent-core | `platform/mcp-gateway/src/main/java`（T062） | — | 编译期检查 |
| 记忆删除 API | memory-rag | scenarios、runbook | `contracts/openapi.yaml`（T087 补充） | v1 | 新增字段优先 |
| 评测运行与报告 API | eval-harness | CI、docs | `contracts/eval-report.schema.json`（T072 生成） | v1 | 新版本 schema |

- 错误码：按域前缀划分——`E-MODEL-*`（模型）、`E-TOOL-*`（工具）、`E-WORKFLOW-*`（工作流）、`E-PERM-*`（权限）、`E-EVAL-*`（评测）；明细表在 T100 补齐。
- 兼容策略：优先新增字段与可选参数；删除或改语义必须保留弃用期并在 PR 说明消费方迁移。
- 契约测试：Provider、ToolRegistry、MCP 与 Workflow 在对应模块先写契约测试；HTTP API 在 T025 生成并校验请求、响应、错误码与 traceId 定义，在 T029 验证实现与契约一致，并在 T125 验证模型 + 工具闭环。

## 6. 数据模型（Data Model）

- 实体与关系：会话 1–N 任务；任务 1–N 模型调用、工具调用与 trace span；工作流定义 1–N 实例；实例 1–N 检查点；会话 1–N 持久记忆条目；知识库 1–N 片段；评测集 1–N 基线。
- 权威存储：任务、工作流、检查点、工具审计、持久记忆、知识片段与评测基线落 PostgreSQL；Redis 仅存可重建的工作记忆、缓存和分布式锁。
- 迁移方案：采用 Flyway Community + 纯增量 expand-only 脚本；禁止修改既有列，新增表/字段在独立迁移中完成。工具随 Maven 基线在 T018 锁定。
- 回滚方案：代码使用 `git revert`；新增表在确认无依赖后可 `DROP TABLE`，新增列保留并由前滚补偿迁移处理；不可逆变更必须单独评审并提供补偿脚本。
- 数据保留/脱敏：日志对密钥、完整提示词与个人敏感字段脱敏；评测数据只使用样例与脱敏内容；持久记忆支持按会话删除；Redis 丢失不得影响权威任务状态。

## 7. 复杂度与例外登记（Complexity Tracking）

| 引入的复杂度 | 为什么必须 | 否决的更简方案及原因 | 批准人 | 复核日期 |
| --- | --- | --- | --- | --- |
| 单仓多模块：六层 + 创新模块 + 示例 + 场景 | 每层需独立可运行、独立测试，且层间依赖必须单向可查 | 单模块大包：无法逐层验证，也无法按层认领任务 | Caspian | 2026-12-15 |
| 独立 MCP 网关模块 | 权限、审计、限流、沙箱是外部工具接入的前置约束，混在工具执行器内无法独立演进 | 复用工具执行器：审计与限流职责耦合，测试边界不清 | Caspian | 2026-12-15 |
| 自建可恢复工作流状态机 | 需要"检查点 + 人工介入 + 修正回退"的组合能力，通用编排组件难以同时满足 | 直接嵌入通用状态机库：组合语义仍需自建，反而多一层适配 | Caspian | 2026-12-15 |
| LangChain4j 对照适配器 | 展示多框架抽象，验证 provider 接口的可替换性 | 双主线：工具、编排、记忆需双份实现，测试矩阵翻倍 | Caspian | 2026-12-15 |
| 关系数据与向量检索合库（pgvector） | 单人维护，减少备份、一致性与排障成本 | 独立向量库：多一套运维与数据同步 | Caspian | 2026-12-15 |
| Flyway Community 管理增量迁移 | 需要可复现、可审计的 expand-only 迁移与 CI 校验 | 手工 SQL：环境间 schema 易漂移，回滚证据不可追溯 | Caspian | 2026-12-15 |
| T010 基础脚手架（父 POM + Maven Wrapper + 模块 POM） | 所有模块共用依赖、插件与覆盖率规则，一次建立可避免逐模块配置漂移 | 每个模块独立建 POM：版本与检查规则很快分叉，且无法作为统一基线验收 | Caspian | 2026-12-15 |
| 示例/场景任务文件数例外 | 一个示例/场景需同时交付模块 POM、入口、测试、说明与资源，强行拆分会失去独立可运行证据 | 强制 ≤2 文件：模块无法独立构建或缺少运行说明，违背“一示例一交付” | Caspian | 2026-12-15 |

### 原型期例外与显式缺口

| 项 | 当前处理 | 为什么可暂缓 | Owner | 结案条件 |
| --- | --- | --- | --- | --- |
| D1 身份体系 | 使用配置化调用方与 scope；未知调用方拒绝 | 原型期无外部用户与账号体系 | Caspian | 对外开放前补齐认证、授权与身份审计 |
| D8 配置热更新 | 原型期允许重启生效，但必须实测耗时并记录 | 当前无运行系统，热更新机制属于额外子系统 | Caspian | 对外开放或满足 60s 止血目标前实现热更新 |
| 非实现者评审 | G1/G2 与交付审查待独立会话/评审人 | 当前单人仓库，Agent 不得自批 | Caspian | 指定第二位评审人或独立评审会话 |
| Provider 数据条款 | 真实模型仅用于受控验证，样例数据不进真实调用 | 当前无外部用户与生产数据 | Caspian | 首次真实数据调用前核对训练、驻留与子处理者条款 |

## 8. 交付与验证策略（Delivery & Verification）

### 8.1 里程碑与估算

| 里程碑 | Phase | 交付范围 | 估算 | 退出条件 |
| --- | --- | --- | ---: | --- |
| M0 工程基线 | S0–S1 | 规格/ADR、Maven 多模块、配置校验、基础设施 Compose、CI、测试脚手架 | 7–9 人日 | 构建与 `./mvnw -B verify` 通过；PostgreSQL/Redis/Flyway 基础设施 Compose 健康；配置校验覆盖必填项缺失即失败；G1/G2 已由独立评审确认 |
| M1 受控 Agent MVP | S2–S3 | Provider、工具执行器、单 Agent、最小 trace/错误、最小预算熔断（T135）；应用 Compose 健康（T123）与一键冒烟（T124）；E01/E02/E04 | 9–11 人日 | T123 应用 Compose 健康；模型→工具→回填→结论闭环与 T124 一键冒烟通过；T135 最小任务预算熔断、越权/超时/循环可判定 |
| M2 协作与持久执行 | S4–S6 | 多 Agent、Graph、MCP 网关；E03/E05/E06 | 16–20 人日 | 唯一裁决；恢复不重复副作用；MCP 四项约束通过 |
| M3 质量与知识能力 | S7–S8 | 完整观测、评测基线、持久记忆、高级 RAG；E07/E08/E09 | 9–11 人日 | trace 可查；黄金/对抗集可跑；引用与无命中行为通过 |
| M4 场景与收敛 | S9–S10 | 四场景、quickstart、回滚演练、发布登记、文档一致性 | 9–12 人日 | 四场景可重复演示；D1–D11 缺口为零或正式豁免 |
| **合计** | S0–S10 | 单人顺序执行 | **50–63 人日** | 每里程碑单独验收后再进入下一里程碑 |

### 8.2 依赖与执行顺序

- 硬依赖：T017 → T010 → T011；T020 → T026；T030/T021/T022 → T032；T032 → T135；T044/T063/T075 → T136；T032 + T034 → T029；T029 + T034 → T125；T018 + T028 → T123；T018 → T119；T013 → T102/T120；T074 → T121；T024 → T139 → T132；T022 → T137 → T130；T022/T024 → T138 → T131；T042 → T140 → T133；T062 → T141 → T134。其余依赖：T007 → T035/T110–T118；T032 → T042/T053/T077/T082；T042/T053/T062/T073/T082 → T090–T093。
- M0/M1 执行语义：T018 仅交付 PostgreSQL、Redis、Flyway 与基础设施健康检查，不包含应用服务或冒烟脚本；T028 的 bootstrap/Dockerfile 依赖 T010/T019；T123 在 T018/T028 之上增加应用 Compose 服务与健康检查；模型 + 工具冒烟移至 M1 的 T124，依赖 T029/T034/T125。
- 可交错但不缩短总工期：T042/T053 可交错，T062 可在 T021/T022 后交错，T073/T082 可在 T032 后交错；单人开发按里程碑顺序推进。
- 同一文件的任务不得标 `[P]`；`[P]` 仅表示无共享文件与硬依赖冲突。
- 每个任务先写失败测试，再写最小实现，最后运行对应测试与静态检查；不得先提交实现后补测试。

### 8.3 验证与证据

- 自动化：单元测试覆盖核心分支；契约测试覆盖 SPI/API/schema；Testcontainers 覆盖 PostgreSQL/Redis；端到端脚本覆盖四场景。
- 人工：`docs/quickstart.md` 按里程碑给出编号步骤；M0 在干净环境验证构建、测试与基础设施 Compose 健康，M1 验证应用健康与模型 + 工具一键冒烟，M2 验证暂停/恢复，M4 验证回滚与降级。
- 观测：M1 记录 traceId、任务状态、模型/工具耗时与错误码；M3 补齐 token、成本、心跳、工具错误率和评测通过率。
- 评测：M1 使用最小冒烟集证明任务闭环；M3 建立 ≥30 条黄金集、≥10 条对抗集与首个基线，未达门槛前不声明评测通过。
- 开关：真实模型与桩模型通过配置切换，默认桩模型；工具白名单默认拒绝；功能级 T136 与工具/Agent 级 T097 在 M4 演练中验证。

### 8.4 文档变更与 PR 拆分

本轮规划基线刷新必须按以下三个 PR 顺序交付，而不是三个提交合在一个 PR 中。每个 PR 都建立在前一个 PR 已合并的基础上，分别通过文档完整性检查与独立评审后再进入下一个；G1/G2 始终保持 Pending，直到独立评审确认。

1. **PR 1 — 行为契约与架构决策基线**（基于当前 `main`）：`specs/001-strata-platform/spec.md`、`docs/adr/0001-six-layer-stack-and-docs-first.md`、`docs/adr/0002-main-framework-spring-ai.md`、`docs/adr/0004-storage-and-middleware.md`、`docs/adr/0005-java-version-and-build-tool.md`、`docs/adr/0006-nine-example-modules-and-capability-mapping.md`。
   - 理由：先锁定可评审的行为契约与架构决策，作为后续计划、任务和运行期制品的共同基准。
2. **PR 2 — 实施计划与运行期制品**（基于 PR 1 合并后的提交）：`specs/001-strata-platform/plan.md`，以及 `docs/agent/` 的全部变更制品：`capability-contract.yaml`、`data-boundary.md`、`degradation-and-rollback.md`、`eval-plan.md`、`observability.yaml`、`runbook.md`、`threat-model.md`。
   - 理由：计划与能力权限、威胁、数据、观测、评测和降级制品必须同批评审，避免里程碑与运行期约束互相引用却版本错位。
3. **PR 3 — 任务追踪与工作规范同步**（基于 PR 2 合并后的提交）：`specs/001-strata-platform/tasks.md`、`specs/README.md`、`specs/_templates/plan.md`、`specs/_templates/tasks.md`、`.specify/memory/constitution.md`、`AGENTS.md`、`README.md`。
   - 理由：行为和实施方案定稿后再同步任务依赖、测试门禁与仓库工作规范，保持追溯链单向且可独立审查。

三个 PR 顺序合并，分别通过文档完整性检查与独立评审；每个 PR 的实际变更行数（新增 + 删除）MUST ≤ 400，超过时先按 NFR-8 报告增长位置并取得拆分或例外批准。G1/G2 始终保持 Pending，直到独立评审确认；后一个 PR 不得提前塞入前一个 PR，未经用户明确要求不提交、不推送。

## 9. 风险（Risks）

| 风险 | 影响 | 概率 | 缓解措施 | 触发后的应对 |
| --- | --- | --- | --- | --- |
| 明文密钥、写死绝对路径、可执行任意命令的工具 | 高 | 中 | 环境变量占位、工具白名单、路径检查、CI 密钥扫描 | 立即移除并轮换凭据，补回归测试 |
| 主线框架变更导致上层返工 | 高 | 低 | 已由 ADR-0002 定案；provider 接口隔离模型接入，变更需新增 ADR | 冻结上层开发，先完成替代 ADR 与回归 |
| LangChain4j 对照适配器边界失控，演变成第二主线 | 中 | 中 | 只允许暴露模型接入接口；依赖收敛在 `framework-adapter` | 移除越界能力，回到单主线 |
| 模型服务不可用或限流 | 中 | 高 | 桩 provider + 可回放记录；重试退避 | 切桩 provider 演示，真实调用改为异步补测 |
| OpenAI 兼容端点的协议差异导致行为不一致 | 中 | 中 | provider 接口收敛差异，契约测试覆盖请求/响应映射 | 切换兼容端点或回退桩 provider |
| pgvector 与 PostgreSQL 版本不兼容 | 中 | 中 | 固定镜像与扩展版本，升级前先验证索引 | 回滚镜像版本，暂停索引变更 |
| Compose 在低配机器资源不足 | 中 | 中 | 限制容器资源，提供最小启动集 | 只起 PostgreSQL 与 Redis，应用本地运行 |
| 六层抽象空转，只有骨架没有行为 | 高 | 中 | 每层以"可运行命令 + 测试"为唯一完成判据 | 停止新增层，回头补齐证据 |
| 成本与 token 失控 | 中 | 中 | 任务级成本归因 + 熔断阈值 | 熔断并输出已用成本，人工介入 |
| 单人实际不可并行，里程碑估算偏乐观 | 高 | 中 | 按 50–63 人日顺序排期，每里程碑结束重新估算 | 延后非阻塞增强，不削减 AC 与测试 |
| Boot 4.0.x 与插件兼容性未验证 | 中 | 中 | M0 先做最小构建验证并锁定补丁版本 | 暂停升级，回到已验证兼容版本并新增 ADR |
| 评测基线晚于部分演示，导致“能跑但不可回归” | 中 | 中 | M1 冒烟集、M3 完整基线；阈值未定前不声明通过 | 阻断发布门禁，只保留受控演示 |
| 单人仓库缺少独立评审 | 高 | 高 | G1/G2 与交付审查待独立会话/评审人 | 在无评审时停止声明批准或可发布 |

## 10. 未决问题（Open Questions）

- [x] 主线框架 —— 已决：Spring AI 主线，LangChain4j 作模型接入层对照实现（ADR-0002）
- [x] 模型接入方式 —— 已决：provider 接口 + OpenAI 兼容端点（ADR-0003）
- [x] 存储与中间件 —— 已决：PostgreSQL + pgvector、Redis、Docker Compose（ADR-0004）
- [x] 构建工具与 Java 版本 —— 已决：Java 21 LTS + Maven 3.9.x Wrapper，Boot 4.0.x + Spring AI 2.1.x（ADR-0005）
- [x] 9 个示例模块清单与六层映射 —— 已决：E01～E09（ADR-0006）
- [ ] 是否提供独立前端控制台 —— 负责人：Caspian，截止：M4 启动前，阻塞：否（ADR-0007 预留）
- [ ] 演示环境与 Compose 之外的部署形态 —— 负责人：Caspian，截止：M4 启动前，阻塞：否（ADR-0008 预留）
- [ ] G1/G2 独立评审 —— 负责人：Caspian，截止：M0 实现启动前，阻塞：是

## 11. 编码规范（Coding Conventions）

- 注释语言：代码注释与日志文案一律使用英文；中文仅出现在文档（`spec.md`、`plan.md`、ADR、README 及同类说明）中。
- Javadoc：所有公开类、接口、方法必须编写英文 Javadoc，说明职责、参数、返回值与关键副作用；作者统一标注 `@author Caspian`。
- 日志：使用结构化字段，必须携带 traceId 及可独立排查问题的上下文（任务 ID、工具名、状态、耗时）；不得输出密钥、完整提示词与个人敏感信息。
- 异常与错误码：对外抛出的异常必须映射到 §5 的错误码域；禁止静默吞错。
- 测试命名：测试方法名使用英文并表达"场景 + 期望"，与 AC 编号在注释中对应。
- 静态检查：CI 必须校验“公开 API 是否有 Javadoc”“注释与日志是否含中文”，未通过不得合并；工具为 Spotless + google-java-format、Checkstyle/SpotBugs、Maven Enforcer，具体插件版本在父 POM 锁定。
- 构建命令：本地与 CI 统一使用 `./mvnw -B verify`；格式检查使用 `./mvnw -B spotless:check`；禁止绕过 Wrapper 直接调用系统 Maven。
- 测试命令：单模块测试使用 `./mvnw -pl <module> -am test`；集成测试使用 `./mvnw -pl <module> -am verify`；测试类名标注 AC ID，模型调用使用桩 provider。
- 迁移命令：Flyway 迁移随应用启动或 `./mvnw -pl <module> flyway:migrate` 执行；禁止手工修改数据库结构。

## 12. 工程化验收（Engineering Acceptance）

| 维度 | 要求 | 验收方式 | 证据位置 |
| --- | --- | --- | --- |
| 可配置 | 模型 provider（`base-url`、`model`、`api-key`）与 PostgreSQL、Redis 连接串全部环境变量化；代码与配置无硬编码连接串、密钥、绝对路径；必填项缺失时启动失败并给出字段名 | 启动校验测试覆盖缺失与非法配置；CI 扫描 `jdbc:`、`redis://`、绝对路径与密钥模式；`.env.example` 与代码读取项逐项对照 | CI 日志、`.env.example`、`docs/quickstart.md` |
| 可测试 | 单元测试（桩 provider）覆盖核心分支；集成测试使用 Compose 的真实 PostgreSQL/Redis；端到端测试覆盖四个场景；核心模块行覆盖率 ≥ 70%，其余 ≥ 60%，低于门槛 CI 失败 | CI 输出覆盖率报告并执行门槛校验；无真实 Key 时全量测试通过 | CI 覆盖率报告 |
| 可观测 | traceId 贯穿模型、工具与工作流节点；任务级指标含任务数、耗时、token、成本、工具调用次数、心跳缺失次数；日志为结构化格式且含 traceId | 一次运行后按 traceId 查到完整日志链路与对应指标；指标端点可查询 | `docs/quickstart.md`、可观测模块测试 |
| 一键启动 | `docker compose up -d --wait` 启动应用、PostgreSQL(pgvector)、Redis 且全部健康；随后一条命令跑通模型 + 工具链路 | 干净环境按 `docs/quickstart.md` 执行一次；健康检查 UP；冒烟脚本退出码 0 | `docker-compose.yml`、`scripts/smoke.sh`（T123/T124） |
| 规格门禁 | spec 无未决阻塞项；FR/AC/NFR 均映射到任务；无孤立任务；宪法例外均有 Owner 与结案条件 | 独立评审会话确认 G1/G2；Agent 只提供核对报告 | PR 评论 / 评审记录 |
| 示例覆盖 | E01～E09 全部可独立运行，合并覆盖六层能力与六项创新 | 每个示例附运行命令、测试结果与 trace；覆盖矩阵无空格 | `examples/README.md`、各示例测试 |
| 评测基线 | 黄金集 ≥30、对抗集 ≥10；安全维度通过率 1.00；基线报告含退化项 | M3 运行全量评测并保存报告；阈值改动独立 PR | `evals/`、`contracts/eval-report.schema.json` |
| 回滚与降级 | 模型切桩、功能停用、工具关闭、Agent 停用、代码 revert、数据补偿均有可执行步骤 | M2 验证模型切桩与代码回滚；M4 验证功能/工具/Agent 开关与代码回滚，并记录决策到生效耗时 | `docs/agent/degradation-and-rollback.md`、`runbook.md` |
