# Tasks：Strata 通用智能体平台

**Feature ID**: `001-strata-platform`
**Inputs**: [`./spec.md`](./spec.md), [`./plan.md`](./plan.md), ADR-0002～ADR-0006
**Status**: Implementing
**Gate Status**: G1/G2 Approved（2026-11-29，负责人评审批准）
**Last Updated**: 2026-11-29

## 格式约定

`- [ ] T<NNN> [P?] [US?] <动作> in <精确路径>（AC: <AC-ID>）（FR: <FR-ID>）（NFR: <NFR-ID>）（Depends: <T-ID>）`

- 路径基于 `plan.md` §4 的 Maven 多模块结构；每个任务的目标为 ≤2 个文件、≤200 行，超限必须拆分。已批准的粒度例外：T010 基础脚手架（父 POM、Maven Wrapper 与全部模块 POM）；T035；T090–T093；T110–T118（一个示例/场景一个 PR，最多 6 个文件）。例外批准人与复核日期见 `plan.md` §7。
- `[P]` 仅表示无共享文件与硬依赖冲突；单人开发仍按里程碑顺序执行。
- 测试任务必须先失败；实现任务通过对应测试后才能勾选。每个任务交付时附命令与结果。
- 追溯同时覆盖 AC/FR/NFR；`N/A` 只允许用于纯文档或工程配置任务。

## 里程碑映射

| 里程碑 | Phase | 估算 | 退出条件 |
| --- | --- | ---: | --- |
| M0 工程基线 | Phase 0–1 | 7–9 人日 | 可构建、可测试、基础设施 Compose 健康、配置校验通过、G1/G2 已由独立评审确认 |
| M1 受控 Agent MVP | Phase 2–3 | 9–11 人日 | T123 应用 Compose 健康、T124 一键冒烟、T135 最小任务预算熔断通过；受控工具闭环与 E01/E02/E04 可运行 |
| M2 协作与持久执行 | Phase 4–6 | 16–20 人日 | 多 Agent、Graph、MCP 与 E03/E05/E06 可运行 |
| M3 质量与知识能力 | Phase 7–8 | 9–11 人日 | 观测、评测、记忆/RAG 与 E07/E08/E09 可运行 |
| M4 场景与收敛 | Phase 9–10 | 9–12 人日 | 四场景、回滚演练、发布登记与收敛报告完成 |

## Phase 0 — 规格与决策基线（S0 / M0）

**目的**：先把规格、计划、任务与 ADR 落盘，不写业务代码。

- [x] T001 建立仓库骨架（README、.gitignore、文档目录）in `README.md`（AC: N/A）
- [x] T002 [P] 编写项目宪法 in `.specify/memory/constitution.md`（AC: N/A）
- [x] T003 [P] 编写总规格 in `specs/001-strata-platform/spec.md`（AC: N/A）
- [x] T004 [P] 编写实施计划与编码规范 in `specs/001-strata-platform/plan.md`（AC: N/A）
- [x] T005 [P] 编写任务清单 in `specs/001-strata-platform/tasks.md`（AC: N/A）
- [x] T006 [P] 编写 ADR-0001（六层能力栈 + 文档先行）in `docs/adr/0001-six-layer-stack-and-docs-first.md`（AC: N/A）
- [x] T007 确认 9 个示例模块清单与六层映射，回填 spec §2 与 ADR-0006 in `docs/adr/0006-nine-example-modules-and-capability-mapping.md`（AC: FR-14）（FR: FR-14）
- [x] T008 决策主线框架，补写 ADR-0002 in `docs/adr/0002-main-framework-spring-ai.md`（AC: FR-1）
- [x] T009 决策存储与中间件，补写 ADR-0004 in `docs/adr/0004-storage-and-middleware.md`（AC: NFR-12）
- [x] T016 [P] 决策模型接入抽象，补写 ADR-0003 in `docs/adr/0003-model-provider-abstraction.md`（AC: NFR-9）
- [x] T017 决策 Java 版本与构建工具，补写 ADR-0005 in `docs/adr/0005-java-version-and-build-tool.md`（AC: N/A）

**Checkpoint**：文档基线可评审；T007、T017 已结案；G1/G2 已于 2026-11-29 由负责人评审批准，可启动实现任务。

## Phase 1 — Setup（S1 / M0，共享基础设施）

**目的**：让后续任务可构建、可测试、可扫描；不含业务行为。

- [x] T010 建立父 POM、9 个平台能力模块、1 个应用 bootstrap 模块（`strata-app`）与 Maven Wrapper（引用 `plan.md` §7 已批准的基础脚手架例外）in `pom.xml`、`.mvn/wrapper/`、`platform/*/pom.xml`（AC: N/A）（Depends: T017）
- [x] T011 配置 Spotless、Checkstyle/SpotBugs、Enforcer 与 Javadoc/注释语言检查 in `pom.xml`（AC: N/A）（FR: FR-18）（NFR: NFR-7）（Depends: T010）
- [x] T012 [P] 建立环境变量占位与配置加载约定（模型 provider、PostgreSQL、Redis）in `.env.example`（AC: NFR-9）（FR: FR-15, FR-16）（NFR: NFR-9）
- [x] T013 [P] 配置 CI：编译、单测、密钥扫描、Javadoc 与注释语言检查、覆盖率门槛（核心 ≥ 70%，其余 ≥ 60%）in `.github/workflows/ci.yml`（AC: NFR-3, NFR-7, NFR-10）（FR: FR-15, FR-17, FR-18）（NFR: NFR-6, NFR-10）（Depends: T010, T011）
- [x] T014 [P] 建立桩 provider 与可回放测试夹具 in `platform/framework-adapter/src/test/java`（AC: AC-1.4）（FR: FR-17）（NFR: NFR-2, NFR-6）（Depends: T010）
- [x] T015 [P] 建立统一错误码与异常基类 in `platform/agent-core/src/main/java`（AC: AC-1.2）（NFR: NFR-4）（Depends: T010）
- [x] T018 [P] 建立基础设施 Docker Compose（仅 PostgreSQL + pgvector、Redis）、Flyway 与基础设施健康检查 in `docker-compose.yml`、`db/migration`（AC: NFR-12）（NFR: NFR-12）（Depends: T010）
- [x] T019 [P] 实现启动配置校验：必填环境变量缺失即失败并输出字段名 in `platform/framework-adapter/src/main/java`（AC: NFR-9）（FR: FR-16）（NFR: NFR-9）（Depends: T010）
- [x] T028 创建应用 bootstrap 主类与 Dockerfile，装配 9 个能力模块并暴露健康入口 in `platform/strata-app/src/main/java`、`platform/strata-app/Dockerfile`（AC: NFR-12）（Depends: T010, T019）
- [x] T119 建立 Testcontainers PostgreSQL/Redis 集成测试基线 in `platform/strata-app/src/test/java`（AC: N/A）（NFR: NFR-6, NFR-10）（Depends: T018）
- [x] T120 在 CI 增加硬编码连接信息与绝对路径扫描 in `.github/workflows/ci.yml`（AC: NFR-9, SC-4）（FR: FR-15, FR-16）（NFR: NFR-3, NFR-9）（Depends: T013）

**Checkpoint**：本地可构建、可跑空测试；CI 可执行密钥扫描、注释语言检查与覆盖率门槛；基础设施 Compose（PostgreSQL/Redis/Flyway）健康；G1/G2 已有独立评审记录。应用 Compose 服务与模型 + 工具冒烟在 M1 的 T123/T124 交付。

## Phase 2 — Foundational（S2 / M1，阻塞前置）

**目的**：框架层与工具调用层的最小能力；未完成不得开始任何 US 阶段。

- [x] T020 定义 provider 接口与 Spring AI 主线适配（默认 OpenAI 兼容端点）in `platform/framework-adapter/src/main/java`（AC: FR-1, AC-1.1, NFR-9）（FR: FR-1）（NFR: NFR-9）（Depends: T010, T014, T019）
- [x] T021 实现工具注册表（名称/参数/权限/超时声明）in `platform/tool-runtime/src/main/java`（AC: FR-2）（FR: FR-2, FR-3）（Depends: T010）
- [x] T022 实现受控工具执行器（白名单、超时、拒绝路径）in `platform/tool-runtime/src/main/java`（AC: AC-1.2, AC-1.3）（FR: FR-2, FR-3）（NFR: NFR-3）（Depends: T021）
- [x] T024 [P] 实现 traceId 透传与结构化日志 in `platform/agent-observability/src/main/java`（AC: AC-1.5）（FR: FR-9）（NFR: NFR-4, NFR-11）（Depends: T010）
- [ ] T025 生成并校验任务 API OpenAPI 契约（请求、响应、错误码与 traceId 定义）in `contracts/openapi.yaml`（AC: AC-1.1, AC-5.1）（FR: FR-1, FR-2, FR-9）（NFR: NFR-6）（Depends: T020, T024）
- [ ] T026 实现 LangChain4j 模型接入对照适配，并断言与主线同一请求输出一致 in `platform/framework-adapter/src/main/java`（AC: FR-1）（FR: FR-1）（Depends: T020）
- [ ] T027 编写 provider 配置缺失与切换测试 in `platform/framework-adapter/src/test/java`（AC: NFR-9）（FR: FR-16）（NFR: NFR-9）（Depends: T019, T020）

### 测试（先失败，后实现）

- [x] T023 [P] 编写沙箱、命令白名单与超时容忍误差测试（max(100ms, 配置超时 × 10%)）in `platform/tool-runtime/src/test/java`（AC: AC-1.2, AC-1.3）（FR: FR-3）（NFR: NFR-3）（Depends: T022）
- [x] T137 编写工具资源限制负例测试（输出大小、并发与执行时长超限）in `platform/tool-runtime/src/test/java`（AC: AC-1.2, AC-1.3）（FR: FR-2, FR-3）（NFR: NFR-3）（Depends: T022）
- [x] T138 编写统一工具审计测试（成功、拒绝、超时记录与 traceId 关联）in `platform/tool-runtime/src/test/java`（AC: AC-1.5, AC-4.4）（FR: FR-2, FR-8, FR-9）（NFR: NFR-3, NFR-4, NFR-11）（Depends: T022, T024）

### 风险实现（测试通过后）

- [x] T130 实现工具资源限制（执行时长、输出大小与并发上限）in `platform/tool-runtime/src/main/java`（AC: AC-1.2, AC-1.3）（FR: FR-2, FR-3）（NFR: NFR-3）（Depends: T137）
- [x] T131 实现统一工具审计并关联 traceId in `platform/tool-runtime/src/main/java`（AC: AC-1.5, AC-4.4）（FR: FR-2, FR-8, FR-9）（NFR: NFR-3, NFR-4, NFR-11）（Depends: T138）

**Checkpoint**：一次带工具调用的任务可跑通并输出 traceId；无真实 Key 时测试全绿；OpenAPI 契约可由契约测试校验。

## Phase 3 — US-2 单 Agent 与示例模块底座（Priority: P1，MVP / M1）

**Goal**：单 Agent 自主完成任务，示例模块具备统一骨架与运行入口。
**Independent Test**：提交一个需要工具的任务，轨迹含任务分解、工具调用与终止原因。

### 测试（先失败，后实现）

- [ ] T030 [P] [US2] 编写单 Agent 任务循环测试 in `platform/agent-core/src/test/java`（AC: AC-2.1）（FR: FR-4）（Depends: T025）
- [ ] T031 [US2] 编写工具失败回填、步数上限、预算熔断与有限重试测试（仅只读/幂等且备选 Agent 可用时重试一次，否则待人工）in `platform/agent-core/src/test/java`（AC: AC-1.3, AC-2.4）（FR: FR-4）（NFR: NFR-2）（Depends: T022）
- [ ] T036 [US2] 建立最小冒烟评测集与确定性运行脚本 in `evals/smoke.jsonl`（AC: AC-1.1, AC-2.1）（FR: FR-11, FR-17）（NFR: NFR-6）（Depends: T030, T032）
- [x] T139 编写日志与 trace 脱敏测试（密钥、完整提示词与个人敏感字段不得落原文）in `platform/agent-observability/src/test/java`（AC: AC-1.5, AC-5.1）（FR: FR-9）（NFR: NFR-3, NFR-4, NFR-11）（Depends: T024）

### 实现

- [ ] T032 [US2] 实现任务循环与终止判定 in `platform/agent-core/src/main/java`（AC: AC-2.1）（FR: FR-4）（Depends: T030, T021, T022）
- [ ] T135 实现最小任务预算熔断（按任务配置 token/成本上限，超限即终止并返回终止原因与已用成本）in `platform/agent-core/src/main/java`（AC: AC-2.4）（NFR: NFR-2）（Depends: T032）
- [ ] T029 [US1] 实现任务提交、查询与 trace 查询 HTTP API，并校验与 OpenAPI 契约一致 in `platform/agent-core/src/main/java`（AC: AC-1.1, AC-5.1）（FR: FR-9）（Depends: T025, T032, T034）
- [ ] T033 [US2] 实现短期上下文与超长裁剪 in `platform/agent-core/src/main/java`（AC: AC-2.1）（FR: FR-4）（Depends: T032）
- [ ] T034 [US2] 实现工具选择与失败回填 in `platform/agent-core/src/main/java`（AC: AC-1.3, AC-2.4）（FR: FR-4）（NFR: NFR-2）（Depends: T031, T032）
- [ ] T123 在基础设施 Compose 中增加应用服务与健康检查 in `docker-compose.yml`（AC: NFR-12）（NFR: NFR-12）（Depends: T018, T028）
- [ ] T125 实现模型 + 工具与任务 API 契约的闭环集成测试 in `platform/agent-core/src/test/java`（AC: AC-1.1, AC-5.1）（FR: FR-1, FR-2, FR-9）（NFR: NFR-6, NFR-12）（Depends: T029, T034）
- [ ] T124 编写一键冒烟脚本并验证模型调用 + 工具调用链路 in `scripts/smoke.sh`（AC: AC-1.1, NFR-12）（FR: FR-17）（NFR: NFR-6, NFR-12）（Depends: T029, T034, T125）
- [x] T132 实现日志与 trace 脱敏 in `platform/agent-observability/src/main/java`（AC: AC-1.5, AC-5.1）（FR: FR-9）（NFR: NFR-3, NFR-4, NFR-11）（Depends: T139）
- [ ] T035 建立 9 个示例模块目录骨架与统一运行入口 in `examples/pom.xml`（AC: FR-14）（FR: FR-14）（Depends: T007, T010）

**Checkpoint**：单 Agent 可独立演示，冒烟评测通过，测试全绿；示例模块骨架可运行空实现。

## Phase 4 — US-2 多 Agent 协作（Priority: P1 / M2）

**Goal**：多个 Agent 分工协作，冲突时按确定性规则输出唯一结论；无法唯一裁决时转待人工。
**Independent Test**：在 T032 已交付前提下，运行双 Agent 协作任务，轨迹可区分各自输入输出与裁决记录。

### 测试

- [ ] T040 [P] [US2] 编写消息路由与超时降级测试 in `platform/agent-collab/src/test/java`（AC: AC-2.2, AC-2.4）（FR: FR-5）（NFR: NFR-2）（Depends: T032）
- [ ] T041 [US2] 编写确定性冲突裁决测试：覆盖 confidence 必填且为 0–1、缺失置信度或证据不可定位/回放的结论排除、违规结论排除、可验证证据条数优先、置信度次优排序、唯一胜者输出，以及双项并列或无合规结论时转待人工 in `platform/agent-collab/src/test/java`（AC: AC-2.3）（FR: FR-5）（Depends: T032）
- [ ] T140 编写多 Agent 消息认证负例测试（伪造发送方、篡改消息、重放与跨角色路由）in `platform/agent-collab/src/test/java`（AC: AC-2.2）（FR: FR-5）（NFR: NFR-3）（Depends: T042）

### 实现

- [ ] T042 [US2] 实现角色注册与消息路由 in `platform/agent-collab/src/main/java`（AC: AC-2.2）（FR: FR-5）（NFR: NFR-5）（Depends: T040）
- [ ] T043 [US2] 实现确定性裁决器与共识输出：先过滤违反权限/安全硬约束的结论，再要求 confidence 为 0–1 且 evidence ID 可定位/回放，按可验证证据条数、置信度依次降序排序，唯一第一名才输出，并列第一或无合规结论均标记待人工，并记录排除原因与排序值 in `platform/agent-collab/src/main/java`（AC: AC-2.3）（FR: FR-5）（Depends: T041）
- [ ] T044 [US2] 实现单 Agent 失败降级与待人工标记（仅只读/幂等工作且存在可用备选 Agent 时最多重试一次）in `platform/agent-collab/src/main/java`（AC: AC-2.4）（FR: FR-5）（NFR: NFR-2）（Depends: T042）
- [ ] T133 实现多 Agent 消息认证与防伪造校验 in `platform/agent-collab/src/main/java`（AC: AC-2.2）（FR: FR-5）（NFR: NFR-3）（Depends: T140）

**Checkpoint**：协作任务可独立演示；裁决理由可查；失败任务终态为完成或待人工。

## Phase 5 — US-3 可恢复 Graph 工作流（Priority: P2 / M2）

**Goal**：工作流可分支、可暂停、可恢复、可回退。
**Independent Test**：在 T032 已交付前提下，运行含人工介入与条件分支的工作流，暂停后恢复完成。

### 测试

- [ ] T050 [P] [US3] 编写定义解析与条件分支测试 in `platform/workflow-graph/src/test/java`（AC: AC-3.1）（FR: FR-6）（Depends: T032）
- [ ] T051 [US3] 编写检查点恢复幂等测试 in `platform/workflow-graph/src/test/java`（AC: AC-3.3）（FR: FR-7）（Depends: T032）
- [ ] T052 [US3] 编写人工介入与修正回退测试（含 quality_status/failure_reason 与 fail 回退断言）in `platform/workflow-graph/src/test/java`（AC: AC-3.2, AC-3.4）（FR: FR-6）（Depends: T032）

### 实现

- [ ] T053 [US3] 实现工作流定义解析、节点执行与 schema in `platform/workflow-graph/src/main/java`、`contracts/workflow-schema.json`（AC: AC-3.1）（FR: FR-6）（Depends: T050）
- [ ] T054 [US3] 实现检查点存储与恢复 in `platform/workflow-graph/src/main/java`（AC: AC-3.3）（FR: FR-7）（Depends: T051）
- [ ] T055 [US3] 实现人工介入暂停/继续 in `platform/workflow-graph/src/main/java`（AC: AC-3.2）（FR: FR-6）（Depends: T052）
- [ ] T056 [US3] 实现质量门禁与修正回退（quality_status=pass|fail，fail 必须给出 failure_reason 并触发回退）in `platform/workflow-graph/src/main/java`（AC: AC-3.4）（FR: FR-6）（Depends: T053, T054）

**Checkpoint**：暂停状态可查询，恢复后副作用次数不变；工作流 schema 通过契约测试。

## Phase 6 — US-4 MCP 工具网关（Priority: P2 / M2）

**Goal**：MCP 工具经网关接入，具备权限、审计、限流、沙箱。
**Independent Test**：分别以有权限、无权限、超限流三种方式调用同一工具，行为与审计均符合预期。

### 测试

- [ ] T060 [P] [US4] 编写权限拒绝与限流测试（固定 60 秒窗口、配置限额与 Retry-After 秒数）in `platform/mcp-gateway/src/test/java`（AC: AC-4.2, AC-4.3）（FR: FR-8）（NFR: NFR-3）（Depends: T021, T022）
- [ ] T061 [US4] 编写审计记录测试 in `platform/mcp-gateway/src/test/java`（AC: AC-4.4）（FR: FR-8）（NFR: NFR-4）（Depends: T062）
- [ ] T067 [US4] 编写资源与网络沙箱越界测试 in `platform/mcp-gateway/src/test/java`（AC: AC-4.5）（FR: FR-8）（NFR: NFR-3）（Depends: T062）
- [ ] T141 编写 MCP 信任登记负例测试（未登记 server、版本漂移、scope 扩大与 consent 缺失）in `platform/mcp-gateway/src/test/java`（AC: AC-4.1, AC-4.5）（FR: FR-8）（NFR: NFR-3）（Depends: T062）

### 实现

- [ ] T062 [US4] 实现 MCP 工具注册与调用客户端 in `platform/mcp-gateway/src/main/java`（AC: AC-4.1）（FR: FR-8）（Depends: T021）
- [ ] T063 [US4] 实现配置化调用方身份与 scope 校验 in `platform/mcp-gateway/src/main/java`（AC: AC-4.2）（FR: FR-8）（NFR: NFR-3）（Depends: T060）
- [ ] T064 [US4] 实现固定 60 秒窗口限流器（配置限额与 Retry-After 秒数）in `platform/mcp-gateway/src/main/java`（AC: AC-4.3）（FR: FR-8）（Depends: T060）
- [ ] T065 [US4] 实现审计记录 in `platform/mcp-gateway/src/main/java`（AC: AC-4.4）（FR: FR-8）（NFR: NFR-4）（Depends: T061）
- [ ] T066 [US4] 实现调用沙箱隔离 in `platform/mcp-gateway/src/main/java`（AC: AC-4.1, AC-4.5）（FR: FR-8）（NFR: NFR-3）（Depends: T062, T067）
- [ ] T134 实现 MCP 信任登记与版本/scope 校验 in `platform/mcp-gateway/src/main/java`（AC: AC-4.1, AC-4.5）（FR: FR-8）（NFR: NFR-3）（Depends: T141）

**Checkpoint**：审计字段齐全；无权限调用不泄露工具是否存在；沙箱越界被拒绝且可审计。

## Phase 7 — US-5 运行时可观测与评测基线（Priority: P2 / M3）

**Goal**：按 traceId 还原全链路，指标可按任务与 Agent 拆分，评测可对比基线。
**Independent Test**：运行一次任务后查全链路；对固定评测集跑两次得到对比报告。

### 测试

- [ ] T070 [US5] 编写 trace 串联与查询测试 in `platform/agent-observability/src/test/java`（AC: AC-5.1）（FR: FR-9）（NFR: NFR-11）（Depends: T024, T032）
- [ ] T071 [US5] 编写心跳假死检测测试（默认 30 秒、可配置阈值与持久化处置记录）in `platform/agent-observability/src/test/java`（AC: AC-5.3）（FR: FR-10）（NFR: NFR-11）
- [ ] T072 [P] [US5] 编写评测 schema、基线与退化对比测试 in `platform/eval-harness/src/test/java`、`contracts/eval-report.schema.json`（AC: AC-5.4）（FR: FR-11）（NFR: NFR-6）（Depends: T036）
- [ ] T078 [US5] 按 NFR-1 协议建立性能基线测试与 M3 校准报告（固定环境/资源、桩 provider、固定回放、20 次预热、100 样本、nearest-rank p95；报告由 Caspian 批准，阈值调整另开 PR）in `platform/agent-observability/src/test/java`（AC: NFR-1）（FR: FR-10）（NFR: NFR-1, NFR-11）（Depends: T074, T076）

### 实现

- [ ] T073 [US5] 实现 trace 模型与查询接口 in `platform/agent-observability/src/main/java`（AC: AC-5.1）（FR: FR-9）（NFR: NFR-11）（Depends: T070）
- [ ] T074 [US5] 实现任务级指标（耗时、token、成本、状态）in `platform/agent-observability/src/main/java`（AC: AC-5.2）（FR: FR-10）（NFR: NFR-11）（Depends: T024）
- [ ] T075 [US5] 实现心跳检测与假死处置（默认 30 秒、可配置、处置记录持久化）in `platform/agent-observability/src/main/java`（AC: AC-5.3）（FR: FR-10）（NFR: NFR-11）（Depends: T071）
- [ ] T121 补齐 NFR-11 全量任务指标与唯一统计口径 in `platform/agent-observability/src/main/java`（AC: AC-5.1, AC-5.2, AC-5.3）（FR: FR-9, FR-10, FR-11）（NFR: NFR-3, NFR-4, NFR-11）（Depends: T074）
- [ ] T076 [US5] 实现完整成本归因与预算熔断 in `platform/agent-observability/src/main/java`（AC: AC-5.2）（FR: FR-10）（NFR: NFR-1, NFR-11）
- [ ] T077 [US5] 实现黄金集、对抗集、基线与回归报告 in `platform/eval-harness/src/main/java`（AC: AC-5.4, SC-5）（FR: FR-11）（NFR: NFR-6）（Depends: T072）

**Checkpoint**：一条 traceId 可还原完整链路；性能与预算基线可复跑；报告能列出退化项。

## Phase 8 — US-6 持久记忆与高级 RAG（Priority: P3 / M3）

**Goal**：跨会话记忆可召回，回答带可核查出处。
**Independent Test**：会话 A 写入偏好，会话 B 召回；知识库提问的回答带引用。

### 测试

- [ ] T080 [P] [US6] 编写记忆写入、隔离与召回测试（相关度降序、updated_at 降序、memory_id 升序；显式偏好/任务事实、检索内容禁直接晋升、同 principal 跨会话召回、跨主体/伪造 scope 拒绝与审计）in `platform/memory-rag/src/test/java`（AC: AC-6.1, AC-6.4, AC-6.5）（FR: FR-12, FR-19）（NFR: NFR-3）（Depends: T032）
- [ ] T081 [US6] 编写引用出处与无命中兜底测试 in `platform/memory-rag/src/test/java`（AC: AC-6.2, AC-6.3）（FR: FR-12）（NFR: NFR-3）（Depends: T018）
- [ ] T086 [US6] 编写按会话删除记忆与数据边界验证测试 in `platform/memory-rag/src/test/java`（AC: AC-6.4, AC-6.5）（FR: FR-12, FR-19）（NFR: NFR-3）（Depends: T082）

### 实现

- [ ] T082 [US6] 实现 PostgreSQL 持久记忆存储、principal/session 隔离与记忆治理审计（仅显式偏好/任务事实可写、检索内容不得直接晋升、同 principal 跨会话召回）in `platform/memory-rag/src/main/java`（AC: AC-6.1, AC-6.4, AC-6.5）（FR: FR-12, FR-19）（NFR: NFR-3）（Depends: T080）
- [ ] T083 [US6] 实现知识切分与 pgvector 索引 in `platform/memory-rag/src/main/java`（AC: AC-6.2）（FR: FR-12）（Depends: T018, T081）
- [ ] T084 [US6] 实现检索重排与出处拼装 in `platform/memory-rag/src/main/java`（AC: AC-6.2）（FR: FR-12）（Depends: T081, T083）
- [ ] T085 [US6] 实现无命中兜底 in `platform/memory-rag/src/main/java`（AC: AC-6.3）（FR: FR-12）（Depends: T084）
- [ ] T087 [US6] 实现按会话删除记忆 API 与删除审计 in `platform/memory-rag/src/main/java`、`contracts/openapi.yaml`（AC: AC-6.4, AC-6.5）（FR: FR-12, FR-19）（NFR: NFR-3）（Depends: T086）

**Checkpoint**：无伪造引用；记忆可按会话删除；PostgreSQL 为权威源，Redis 丢失不丢持久记忆。

## Phase 9 — US-7 四个业务场景端到端（Priority: P2 / M4）

**Goal**：四个场景复用同一底座跑通。
**Independent Test**：T042、T053、T062、T073、T082 交付后，逐个运行场景演示脚本。

- [ ] T090 [P] [US7] 智能问答场景端到端（至少两轮黄金测试，第二轮引用第一轮事实，引用含 locator）in `scenarios/qa-assistant`（AC: AC-7.1）（FR: FR-13）（NFR: NFR-5）（Depends: T042, T073, T082）
- [ ] T091 [P] [US7] 合同预审场景端到端（黄金契约定义必需风险条款与证据段落，全部预期风险均检出且有证据）in `scenarios/contract-review`（AC: AC-7.2）（FR: FR-13）（NFR: NFR-3, NFR-5）（Depends: T084, T085）
- [ ] T092 [P] [US7] 内容创作场景端到端（大纲小节齐全、可编辑纯文本、策略违规为 0）in `scenarios/content-studio`（AC: AC-7.3）（FR: FR-13）（NFR: NFR-5）（Depends: T032, T073）
- [ ] T093 [P] [US7] 数据分析场景端到端（数值容差 ±0.01、计算步骤可复现）in `scenarios/data-analyst`（AC: AC-7.4）（FR: FR-13）（NFR: NFR-5）（Depends: T021, T032）
- [ ] T094 [US7] 校验场景无底座旁路（不得直连模型客户端）in `scenarios/README.md`（AC: AC-7.5）（FR: FR-13）（NFR: NFR-5）（Depends: T090, T091, T092, T093）

**Checkpoint**：四个场景各有可重复执行的演示；场景代码中无独立模型客户端。

## Phase 10 — Polish 与收敛（S10 / M4，跨故事收尾）

- [ ] T095 建立模型/prompt/工具版本登记 in `docs/agent/releases.yaml`（AC: NFR-4, NFR-11）（NFR: NFR-4, NFR-11）（Depends: T077）
- [ ] T106 实现 prompt hash 与发布清单校验脚本 in `scripts/release-manifest.sh`（AC: NFR-4, NFR-11）（NFR: NFR-4, NFR-11）（Depends: T095）
- [ ] T096 实现模型切桩与失败分类回归测试 in `platform/framework-adapter/src/test/java`（AC: AC-1.4, NFR-2）（NFR: NFR-2）（Depends: T014, T020）
- [ ] T136 实现功能级独立 kill switch（按功能名启停；关闭时拒绝该功能新任务并转待人工，其他功能继续运行）in `platform/agent-core/src/main/java`（NFR: NFR-2）（Depends: T044, T063, T075）
- [ ] T097 实现工具级与 Agent 级独立开关 in `platform/agent-core/src/main/java`、`platform/tool-runtime/src/main/java`（AC: NFR-2）（NFR: NFR-2）（Depends: T044, T063, T075）
- [ ] T105 完成模型切桩、功能/工具关闭、Agent 停用与代码回滚演练 in `scripts/rollback-drill.sh`（AC: NFR-2, NFR-6）（NFR: NFR-2, NFR-6）（Depends: T096, T097, T136）
- [ ] T098 完成密钥泄露与核心不可用桌面演练 in `docs/agent/runbook.md`（AC: NFR-3, NFR-4）（NFR: NFR-3, NFR-4）（Depends: T013, T096）
- [ ] T099 核对 D1–D11 缺口并写入收敛报告 in `specs/001-strata-platform/converge.md`（AC: NFR-3, NFR-4, NFR-11, SC-1, SC-2, SC-3, SC-4, SC-5, SC-6）（Depends: T095, T096, T097, T098, T105, T106, T119, T120, T121, T130, T131, T132, T133, T134, T135, T136, T137, T138, T139, T140, T141）
- [ ] T100 [P] 补齐错误码表 in `docs/error-codes.md`（AC: NFR-4）
- [ ] T101 [P] 编写分层 quickstart 验证步骤 in `docs/quickstart.md`（AC: SC-1）（Depends: T103）
- [ ] T102 密钥扫描、依赖检查与注释语言检查复核 in `.github/workflows/ci.yml`（AC: NFR-3, NFR-7, SC-4）（FR: FR-15, FR-18）（NFR: NFR-3, NFR-7）（Depends: T013）
- [ ] T103 编写示例与场景演示脚本，固定模型快照/参数并使用 stub 模式，规范化 traceId/时间戳后验证连续两次精确一致 in `scripts/demo.sh`（AC: SC-1, SC-2）（Depends: T090, T091, T092, T093, T110, T111, T112, T113, T114, T115, T116, T117, T118, T124）
- [ ] T104 收尾 README、9 个示例覆盖矩阵与文档一致性走查 in `README.md`（AC: SC-3, SC-6）（FR: FR-14, FR-17）（NFR: NFR-6, NFR-8）（Depends: T099, T101, T102, T103）

**Checkpoint**：四场景与 9 个示例可重复演示；回滚/降级有实测记录；D1–D11 缺口为零或经批准豁免；G3/G4 证据齐全。

## 示例模块任务（E01–E09）

每个示例先写失败测试，再实现最小行为；通过 `./mvnw -pl examples/<module> -am verify` 后，附一条运行命令、测试结果与 traceId。每个示例一个任务、一个 PR。

- [ ] T110 实现并验证 E01 Provider 切换示例 in `examples/provider-switch`（AC: AC-1.1, AC-1.4）（FR: FR-1）（NFR: NFR-9）（Depends: T020, T026, T035）
- [ ] T111 实现并验证 E02 Function Calling 示例 in `examples/function-calling`（AC: AC-1.1, AC-1.2, AC-1.3）（FR: FR-2, FR-3）（Depends: T022, T025, T035）
- [ ] T112 实现并验证 E03 MCP 网关示例 in `examples/mcp-gateway`（AC: AC-4.1, AC-4.2, AC-4.3, AC-4.4, AC-4.5）（FR: FR-8）（Depends: T062, T063, T064, T065, T066, T067, T035, T134, T141）
- [ ] T113 实现并验证 E04 单 Agent 任务闭环示例 in `examples/single-agent-loop`（AC: AC-2.1）（FR: FR-4）（Depends: T032, T034, T035）
- [ ] T114 实现并验证 E05 多 Agent 共识示例 in `examples/multi-agent-consensus`（AC: AC-2.2, AC-2.3, AC-2.4）（FR: FR-5）（Depends: T042, T043, T044, T035, T133, T140）
- [ ] T115 实现并验证 E06 可恢复工作流示例 in `examples/recoverable-workflow`（AC: AC-3.1, AC-3.2, AC-3.3, AC-3.4）（FR: FR-6, FR-7）（Depends: T053, T054, T055, T056, T035）
- [ ] T116 实现并验证 E07 持久记忆示例 in `examples/persistent-memory`（AC: AC-6.1, AC-6.4, AC-6.5）（FR: FR-12, FR-19）（Depends: T082, T087, T035）
- [ ] T117 实现并验证 E08 高级 RAG 示例 in `examples/advanced-rag`（AC: AC-6.2, AC-6.3）（FR: FR-12）（Depends: T083, T084, T085, T035）
- [ ] T118 实现并验证 E09 可观测与评测示例 in `examples/observable-eval`（AC: AC-5.1, AC-5.2, AC-5.3, AC-5.4）（FR: FR-9, FR-10, FR-11）（Depends: T073, T074, T075, T077, T035）

## 依赖与执行顺序

- 里程碑顺序：M0 → M1 → M2 → M3 → M4；单人开发按此顺序执行，不把可交错任务当作日历并行。
- 硬依赖：T017 → T010 → T011；T020 → T026；T030/T021/T022 → T032；T032 → T135；T044/T063/T075 → T136；T032 + T034 → T029；T029 + T034 → T125；T018 + T028 → T123；T018 → T119；T013 → T102/T120；T074 → T121；T024 → T139 → T132；T022 → T137 → T130；T022/T024 → T138 → T131；T042 → T140 → T133；T062 → T141 → T134；T112 依赖 T134/T141；T114 依赖 T133/T140。其余依赖：T007 → T035/T110–T118；T032 → T042/T053/T077/T082；T042/T053/T062/T073/T082 → T090–T093。
- M0/M1 边界：T018 仅为 PostgreSQL/Redis/Flyway 基础设施 Compose；T028 bootstrap/Dockerfile 依赖 T010/T019；T123 增加应用服务与健康检查并依赖 T018/T028；T124 一键冒烟依赖 T029/T034/T125；T135 最小任务预算熔断依赖 T032；三者均属于 M1。
- 故事依赖：US-1 由 Phase 2 交付；US-2 单 Agent 依赖 T032、多 Agent 依赖 T042；US-3 依赖 T053；US-4 依赖 T062–T067；US-5 依赖 T024/T073；US-6 依赖 T082；US-7 依赖 T042、T053、T062、T073、T082。
- T007、T017 已结案；T008、T009、T016 已完成，作为选型依据。G1/G2 未确认前不得启动 Phase 1 实现。
- 同一文件的任务不得标 `[P]`；跨里程碑任务不得提前勾选。

## 实现策略

- **里程碑优先**：完成 M0–M1 即停下验证受控 Agent MVP；M2/M3/M4 分别验收后再继续。
- **增量交付**：每个任务独立测试、独立审查；单 PR 不超过 400 行，单个任务目标不超过 200 行。
- **单次运行边界**：一次实现只跑一个 Phase 或明确的任务区间；完成后报告进度再继续。
- **回退边界**：每个里程碑结束保留可回退提交；代码回滚使用 `git revert`，数据变更使用前滚补偿迁移。

## 完成定义（Definition of Done）

- [ ] 任务对应的 AC/FR/NFR 有自动化测试或 `quickstart.md` 手工步骤
- [ ] 先写失败测试，再实现；相关测试在本地与 CI 通过
- [ ] 公开类、接口、方法均有英文 Javadoc 且标注 `@author Caspian`；注释与日志无中文
- [ ] 外部配置全部来自环境变量，无硬编码连接串、密钥与绝对路径；缺失必填项启动即失败
- [ ] 覆盖率达标（核心模块 ≥ 70%，其余 ≥ 60%）；Compose 一键启动与冒烟脚本通过
- [ ] 任务附可复现命令、结果与 trace/报告证据；文档链接、YAML、Mermaid 检查通过
- [ ] 未引入 spec 之外的行为（diff 与任务一致）；未越界修改其他任务文件
- [ ] 无明文密钥、无写死绝对路径、无任意命令执行工具
- [ ] 遗留缺口已登记为新任务或经批准的例外
