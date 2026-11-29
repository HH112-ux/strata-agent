# ADR-0006：确定 9 个示例模块与六层能力映射

- **Status**: Accepted
- **Date**: 2026-11-29
- **Deciders**: Caspian
- **Related**: `specs/001-strata-platform/spec.md`、`specs/001-strata-platform/plan.md`、`specs/001-strata-platform/tasks.md`、ADR-0001

## 背景（Context）

总规格要求 9 个示例模块覆盖六层能力栈与六项创新能力，但模块清单、编号和映射一直未定，导致 T007、T035 与 T110–T118 无法拆成可执行任务。示例必须是可独立运行的能力演示，不能退化为空目录，也不能与四个业务场景重复建设。

## 决策（Decision）

采用能力映射型示例清单，每个示例独立运行、独立测试、独立交付：

| ID | 模块 | 主能力层 | 对应创新/需求 | 里程碑 |
| --- | --- | --- | --- | --- |
| E01 | `provider-switch` | 框架层 | Provider 抽象、FR-1 | M1 |
| E02 | `function-calling` | 工具调用层 | 受控 Function Calling、FR-2/FR-3 | M1 |
| E03 | `mcp-gateway` | 工具调用层 | MCP 工具网关、FR-8 | M2 |
| E04 | `single-agent-loop` | 单 Agent 层 | 任务分解与终止、FR-4 | M1 |
| E05 | `multi-agent-consensus` | 多 Agent 层 | 冲突裁决与共识、FR-5 | M2 |
| E06 | `recoverable-workflow` | Graph 工作流层 | 检查点、人工介入、回退、FR-6/FR-7 | M2 |
| E07 | `persistent-memory` | 记忆/RAG | 跨会话持久记忆、FR-12 | M3 |
| E08 | `advanced-rag` | 记忆/RAG | 引用可追溯、无命中兜底、FR-12 | M3 |
| E09 | `observable-eval` | 运维可观测层 | trace、指标、评测基线、FR-9～FR-11 | M3 |

统一约定：

- 每个示例只调用平台公开 SPI，不得直连模型客户端或绕过 ToolRegistry/MCP 网关。
- 每个示例必须有一条本地运行命令、至少一个自动化测试和一段可核查的运行轨迹。
- 每个示例对应一个任务与一个 PR；同一示例的实现与测试可在同一 PR，但不得与其他示例合并。
- 每个示例一个 PR 最多可包含 6 个文件（模块 POM、main、test、README、resources）；此粒度例外由 Caspian 批准，复核日期 2026-12-15。
- 四个业务场景仍独立位于 `scenarios/`，不计入 9 个示例。

## 备选方案（Alternatives Considered）

| 方案 | 优点 | 缺点 | 为什么未选 |
| --- | --- | --- | --- |
| A（选中）9 个能力映射型示例 | 与六层、六项创新和任务 ID 一一对应；可独立验收 | 少量模块能力相邻，需要明确边界 | 追溯与验收成本最低 |
| B 按基础、协作、场景分成 3 组示例 bundle | 演示组织直观 | 单个 bundle 过大，无法一任务一交付 | 违背任务粒度与独立运行要求 |
| C 4 个场景 + 5 个基础设施示例 | 业务结果更直观 | 与 `scenarios/` 重复，六层覆盖仍有缺口 | 混淆示例与业务场景职责 |

## 后果（Consequences）

**正面**

- T007 与 ADR-0006 可结案，T110–T118 可拆成明确任务。
- 9 个示例覆盖关系可自动核对，SC-6 有客观证据。
- 里程碑可按示例完成数量与能力覆盖双重衡量。

**负面 / 代价**

- E07/E08 都属于记忆/RAG，必须分别验证“持久记忆”和“检索引用”，不能做成同一演示。
- E09 同时覆盖观测与评测，需要明确拆分为 trace/指标测试和评测基线测试。

**需要跟进的动作**

- [x] T007 确认示例清单与六层映射 —— 负责人：Caspian
- [ ] T035 建立 9 个示例的统一骨架与运行入口 —— 负责人：Caspian
- [ ] T110～T118 逐个实现 E01～E09，并回填 AC 与运行证据 —— 负责人：Caspian
- [ ] T104 核对 9 个示例覆盖矩阵与 README 索引 —— 负责人：Caspian

## 合规性（Compliance）

- 与 `constitution.md` 的关系：符合 Article II（每层可运行证据）与 Article I（任务可追溯）。
- 如何验证执行：每个示例的 PR 附运行命令、测试结果与 trace；收敛阶段核对 E01～E09 对六层和六项创新的覆盖矩阵。

## 备注（Notes）

- 失效条件：新增示例或改变示例职责时，须更新本 ADR、spec §2、plan 里程碑和 tasks，不得只在代码中增加目录。
- 示例命名采用短横线小写；Maven artifactId 使用 `strata-example-<name>`。
