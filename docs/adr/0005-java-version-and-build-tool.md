# ADR-0005：采用 Java 21 LTS 与 Maven Wrapper 作为工程基线

- **Status**: Accepted
- **Date**: 2026-11-29
- **Deciders**: Caspian
- **Related**: `specs/001-strata-platform/spec.md`、`specs/001-strata-platform/plan.md`、ADR-0002

## 背景（Context）

仓库尚无业务代码，但已确定 Spring AI 主线、PostgreSQL + pgvector、Redis 与 Docker Compose。现有 Git 规范、CI 示例和任务路径均以 Maven 为主；Java 版本与构建工具此前未决，导致工程基线任务无法启动。

本决策需同时满足四项约束：与 Spring AI/Spring Boot 受支持版本兼容、适合单人多模块仓库、本地与 CI 使用同一构建版本、在 50–63 人日预算内控制工具链维护成本。兼容性核验日期为 2026-11-29：Spring AI 2.1.x 文档声明支持 Spring Boot 4.0.x/4.1.x，并同时提供 Maven 与 Gradle 接入方式。

## 决策（Decision）

采用以下工程基线：

- **Java**：21 LTS，作为编译、测试与运行目标；不在首期采用非 LTS 或最新 LTS。
- **构建工具**：Maven 3.9.x，通过 `mvnw`、`mvnw.cmd` 与 `.mvn/wrapper/` 固定具体补丁版本。
- **框架基线**：Spring Boot 4.0.x + Spring AI 2.1.x；Spring AI 版本由 BOM 管理，具体补丁版本在 M0 锁定。
- **质量工具**：JUnit 5、JaCoCo、Spotless + google-java-format、Maven Enforcer、Testcontainers。
- **版本治理**：父 POM 统一管理依赖与插件版本；升级需独立 PR、回归测试与 ADR/plan 复核，不在功能任务中顺带升级。

## 备选方案（Alternatives Considered）

| 方案 | 优点 | 缺点 | 为什么未选 |
| --- | --- | --- | --- |
| A（选中）Java 21 LTS + Maven 3.9.x Wrapper + Boot 4.0.x + Spring AI 2.1.x | 与现有规范一致；LTS 支持周期长；多模块依赖与 CI 成熟 | Boot 4.0 插件生态仍需在 M0 验证 | 总体迁移与维护成本最低 |
| B Java 25 LTS + Maven | 支持周期更长，可使用较新语言能力 | 本地 JDK 与部分插件成熟度成本更高；超出当前需求 | 首期没有必须使用 Java 25 的能力 |
| C Java 21 + Gradle Kotlin DSL | 构建脚本简洁，依赖约束直观 | 与仓库现有 Maven 示例、任务路径和规范冲突 | 需要重写工具链文档，增加首期成本 |
| D Java 17 + Maven | 环境兼容面更广 | 支持周期较短，且不能体现长期基线 | 不利于持续维护 |

## 后果（Consequences）

**正面**

- 本地、CI 与容器使用同一 Java/Maven 基线，减少环境漂移。
- 现有 Maven 规范、覆盖率与静态检查任务可直接落地。
- Spring AI 主线与对照适配器共享同一依赖管理入口。

**负面 / 代价**

- M0 必须验证 Boot 4.0.x 与所选插件的兼容性并锁定补丁版本。
- Java 21 不能直接使用 Java 25 的新语言特性；如未来需要，须新增 ADR 评估升级。

**需要跟进的动作**

- [x] T017 记录 Java 与构建工具决策 —— 负责人：Caspian
- [ ] T010 建立父 POM、多模块结构与 Maven Wrapper —— 负责人：Caspian
- [ ] T011 配置 Spotless、Enforcer 与静态检查 —— 负责人：Caspian
- [ ] T013 将 `./mvnw -B verify`、覆盖率与文档检查纳入 CI —— 负责人：Caspian
- [ ] T014 建立 JUnit 5 与 Testcontainers 测试基线 —— 负责人：Caspian

## 合规性（Compliance）

- 与 `constitution.md` 的关系：符合 Article I（实现前决策留痕）、Article II（可运行证据）、Article VI（复杂度登记）与 Article VII（代码规范）。
- 如何验证执行：M0 在干净环境执行 `./mvnw -B verify`；CI 使用 Wrapper；父 POM 锁定 Java、Spring Boot、Spring AI 与插件版本。

## 备注（Notes）

- 失效条件：Spring AI/Boot 停止支持 Java 21，或 Maven 插件链无法满足测试与覆盖率门禁时，重新评估。
- Spring Boot 4.1.x 不作为首期基线；如需升级，在 M0 兼容性验证后通过独立依赖升级 PR 处理。
