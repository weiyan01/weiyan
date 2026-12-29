# 当前系统接入本地大模型与 Agent 化改造规划

> 规划日期：2026-12-28  
> 范围：可行性分析、总体技术框架、实施阶段及验收建议。  
> 本次只生成本文档，不修改应用代码，不安装模型，不启动服务，不改变现有告警或策略。  
> 文中的新增组件、接口、表、参数和指标均为规划，不代表已经实现或测试通过。

## 1. 总体结论

**可行，推荐增量改造，不推荐重写现有微服务，也不推荐给每个微服务各自接一个大模型。**

建议在现有系统旁新增一个 `agent-service`，统一承担告警研判、事件收束、证据查询、
攻击链辅助分析、知识检索和报告生成。原有服务继续承担资产管理、明细落库、
告警查询与微隔离策略判定；本地模型只负责受约束的语义分析，不代替确定性业务规则。

推荐路线：

**现有安全平台 → 可引用的证据底座 → 本地 RAG → 告警收束 Agent → 辅助溯源 Agent。**

| 能力 | 可行性判断 | 主要前提与边界 |
| --- | --- | --- |
| 告警去重、聚合、摘要 | 可优先落地 | 先用规则收束，再让模型解释事件；原始告警必须保留 |
| 跨服务事件关联 | 可落地，但需补数据契约 | 统一资产、时间、分类和证据 ID，区分风险项、行为事件与正常连接 |
| RAG 安全知识问答 | 可优先落地 | 已有知识文档，需治理来源、权限、版本、引用和演示内容 |
| 攻击路径辅助溯源 | 有条件可行 | 可还原已观测到的关联时间线，但不能仅凭当前告警证明完整攻击链 |
| 自动判定攻击者身份、完整入侵过程 | 当前不具备条件 | 缺少连续原始日志、身份与网络地址历史映射等，模型不能补造证据 |
| 自动隔离、封禁、删除文件、修复主机 | 不纳入首期 | 默认只生成建议或草稿，后续另建审批、执行与回滚闭环 |

这里的“Agent 项目”是具备**目标、工具、状态、证据、预算和审计**的安全分析系统，
不是把告警文本交给聊天模型后直接采信回答。

## 2. 当前架构与可复用基础

### 2.1 已确认的源码事实

| 现有组件 | 当前能力 | Agent 改造中的用途 |
| --- | --- | --- |
| [gateway](./gateway/src/main/resources/application.yml) | 静态路由；三类告警统一入口；全局 HTTP 响应超时 10 秒 | 保留原路由，新增独立 Agent 路由、鉴权与异步任务入口 |
| [resource-service](./resource-service/src/main/java/com/agentstudy/resource/host/Host.java) | 主机 ID、IP、操作系统、分组、标签、状态 | 资产上下文、事件关联和业务影响分析 |
| [alert-service](./alert-service/src/main/java/com/agentstudy/alert/AlertService.java) | ES 告警分页、分类和单条 ID 查询 | 原始告警查询与证据回链；需补结构化时间窗和游标查询 |
| [compliance-management-service](./compliance-management-service/src/main/java/com/agentstudy/compliance/ComplianceAlertService.java) | 六类 PG 明细与 ES 双写；稳定观测 key 的刷新、恢复与重开 | 风险背景；相同问题的重复观测不能计成多次攻击 |
| [host-defense-service](./host-defense-service/src/main/java/com/agentstudy/hostdefense/HostDefenseAlertService.java) | 十二类防御明细与 ES 双写 | 登录异常、进程异常等行为证据，但完整程度取决于上报字段 |
| [microsegmentation-service](./microsegmentation-service/src/main/java/com/agentstudy/microsegmentation/MicrosegmentationAlertService.java) | 连接明细、策略匹配、阻断状态标记 | 通信路径与策略解释；`BLOCKED` 标记不等于真实设备已执行隔离 |
| [frontend](./frontend/src/router.ts) | Vue 3 五个业务页面；微隔离流向图和策略开关 | 保留原页面，增加事件中心、AI 证据面板与知识问答 |
| [knowledge-base](./knowledge-base/README.md) | 等保摘要、外部知识摘要、事件复盘 Markdown | RAG 的初始素材，不是已建成的向量库 |
| [持续模拟器](./scripts/security-simulator.cjs) | 动态资产、三类持续上报、隐藏模拟标记 | 功能演示、回归与故障测试，不替代真实攻击样本 |

版本基线来自 [pom.xml](./pom.xml)、[前端依赖](./frontend/package.json)、
[Compose 配置](./compose.yml) 和 [项目说明](./reademe.md)：
Java 25、Spring Boot 3.5.16、Spring Cloud 2025.0.3、Vue 3、
Elasticsearch 8.18.8；Compose 配置 PostgreSQL 17.7、Redis 7.4.7。
**配置中的数据库版本不代表本机正在运行的版本，本次未进行运行环境重新探测。**

### 2.2 不能忽略的现实约束

- ES 分类存在历史语义：合规服务写 `INTRUSION`，主机防御写 `VULNERABILITY`。
  归一化必须结合 `source`、`findingType` 和原始 `type`，不能按 category 字面含义猜测。
- PG 与 ES 共用记录 ID，但双写不是分布式事务；历史上也有 ES-only 数据。
  微隔离缺少源/目的 IP 时仍可只写 ES，不能假定每个 ES ID 都有 PG 明细。
- 合规观测更新同一记录，当前 PG/ES 不提供完整不可变变更历史。
  只查当前状态，无法还原某个过去时刻发生过的全部状态变化。
- 当前告警分页每页最多 100 条，受 10,000 条结果窗口限制；
  全量收束不能无限调用现有 `page` 参数，也不能只分析第一页。
- 当前数据以告警和上报连接为主，没有完整连续的进程树、登录会话、DNS、网络流量原始证据。
  连续模拟器的上报频率也不是实际网络流量频率。
- 微隔离流量有 IP、端口、协议等字段，但不能据此声称已经获得包内容、字节数、
  会话时长、网络设备执行回执或真实 C2 通信。
- 已检查的配置和依赖未体现完整统一鉴权闭环；Compose 中 ES 关闭认证是开发配置，
  不能直接作为生产部署基线。
- 现有服务通过共享数据库中的主机 IP 关联资产，IP 变化、复用、NAT、DHCP
  会影响历史关联，需要增加按事件时间有效的资产地址映射。

## 3. 改造边界与总体框架

### 3.1 最小增量边界

首期新增**一个 Java 可部署服务**，内部划分多个逻辑模块，而不是立即拆成多个 Agent 微服务：

- `evidence`：归一化、证据查询、快照和资产关联。
- `correlation`：确定性去重、时间窗聚合与候选事件关联。
- `triage`：模型辅助研判、摘要、风险解释。
- `investigation`：受控工具查询与证据图构建。
- `rag`：文档治理、混合检索、引用生成。
- `workflow`：任务状态、重试、预算、人工反馈与审计。
- `model`：本地推理、嵌入、重排适配与模型版本管理。

原有服务和五个页面保留。Agent 不直接修改原始告警状态，不接管微隔离策略引擎，
不把 LLM 调用放进现有告警写入事务，不要求先升级整个项目到 Spring Boot 4。

### 3.2 总体关系图

```mermaid
flowchart TB
    UI[现有 Vue 3 前端 + 事件中心 / AI 面板 / 知识问答] --> GW[现有 Gateway]
    GW --> OLD[资产 / 告警 / 合规 / 防御 / 微隔离服务]
    OLD --> PG[(现有 PostgreSQL 明细)]
    OLD --> ES[(现有 Elasticsearch alerts)]
    GW --> API[新增 agent-service API]
    API --> JOB[任务状态机与持久化队列]
    JOB --> FACT[证据归一化与快照]
    FACT --> READ[只读业务适配器]
    READ --> OLD
    READ -. 初期受限只读访问 .-> PG
    READ -. 结构化游标检索 .-> ES
    FACT --> RULE[规则去重与事件候选关联]
    RULE --> AGENT[研判 / 溯源 / 知识 Agent 逻辑模块]
    AGENT --> TOOL[有权限与预算约束的工具网关]
    TOOL --> FACT
    TOOL --> RAG[RAG 混合检索]
    KB[已有知识文档 + 审核后的新知识] --> IMPORT[导入 / 分块 / 版本 / 权限治理]
    IMPORT --> VEC[(独立 ES 知识索引)]
    RAG --> VEC
    AGENT --> LLM[内网本地 Chat 模型服务]
    IMPORT --> EMB[本地 Embedding 服务]
    RAG --> RERANK[本地 Reranker 服务]
    JOB --> AIPG[(新增 agent schema：任务 / 事件 / 证据 / 审计)]
    AGENT --> CHECK[结构校验 / 引用校验 / 确定性复核]
    CHECK --> REPORT[事件报告与人工确认]
```

“只读 Agent”指分析工具只能读取原业务数据；Agent 自己的任务、报告、反馈和审计
仍写入独立数据域。模型服务仅接受 Agent 服务的内网请求，不直接暴露给浏览器。

## 4. 推荐技术选型

| 层次 | 首选 | 原因与限制 |
| --- | --- | --- |
| Agent 后端 | Java 25 + Spring Boot 3.5.x | 最大限度复用现有工程与运维方式 |
| 模型接入 | Spring AI 1.1.x 兼容分支候选 + 自有类型化适配层 | 支持本地 OpenAI-compatible 服务；精确补丁版本需实施时做依赖、安全与 JDK 回归 |
| 工作流 | 显式有限状态机 + PostgreSQL 持久化任务 | 不依赖无限自主循环；首期无需额外工作流平台 |
| Chat 模型 | Qwen3-8B 起步；Qwen3-14B / 32B 作为比较候选 | 中文与工具使用候选，必须在本项目证据集上实测，不承诺更大模型一定更好 |
| 开发推理 | 本地 Ollama 或 llama.cpp | 便于单机验证；Intel Mac 不采用 Apple Silicon 专属加速方案 |
| 生产推理 | Linux GPU + vLLM | 内网 OpenAI-compatible API；版本、量化格式、工具解析器与模型模板必须成套验证 |
| Embedding | BAAI/bge-m3，1024 维 | 中文/英文混合知识检索；首期只使用 dense embedding |
| Reranker | BAAI/bge-reranker-v2-m3 | 对候选知识做相关性重排；相关性分数不是事实真实性或威胁概率 |
| 向量与全文检索 | 复用 ES 8.18.8，独立知识索引 | 原生 `dense_vector` 与全文检索，避免首期增加数据库扩展或另一套向量库 |
| Agent 状态与元数据 | PostgreSQL 独立 `agent` schema | 与原业务表分权；保存事实快照、任务、事件、知识版本和反馈 |
| 初期事件图 | PG 节点/边表 + 有界查询 | 当前规模不必立即增加 Neo4j；达到复杂图查询瓶颈后再评估 |
| 缓存 | Redis 可选 | 只做短期缓存/限流，不作为任务、证据或检查点的唯一持久化位置 |

### 4.1 版本兼容决策

本次查阅的 Spring AI 官方最新文档指向 2.1.x / Spring Boot 4.2.x；
**不能把最新文档的依赖和配置直接复制到当前 Boot 3.5 项目。**
官方 1.1 分支文档明确支持 Boot 3.4.x / 3.5.x，可作为当前工程的候选路线。
实施时锁定 BOM，核验维护状态及 transitive dependencies，特别是现有 ES Java 客户端版本。
若候选分支维护或兼容性不满足要求，先用现有 Spring HTTP 客户端实现受控的本地协议适配，
不为引入 AI 而强迫所有业务模块升级。

pgvector 不是首期前置条件。当前主线 pgvector 1.0 文档要求 PostgreSQL 15+，
旧版 0.8.1 文档支持 PostgreSQL 13+；本地实际数据库版本与扩展版本必须成对确认。
因此首期明确选择 ES 向量检索，后续需要 PG 向量存储时再单独评估迁移。

混合检索的 RRF 融合首期在应用层实现，不预设 ES 商业授权功能可用。
Chat、Embedding、Reranker 是三个不同职责，不能默认一个 Chat 模型同时提供全部能力。

### 4.2 本地部署与资源规划

以下是**部署档位建议，不是当前机器配置、最低硬件保证或性能实测结果**：

| 档位 | 候选配置 | 适用范围 |
| --- | --- | --- |
| 开发验证 | 8B 量化模型、32 GB 系统内存；可 CPU 推理 | 少并发问答、提示词和接口验证，不承诺实时溯源性能 |
| 单机试点 | Linux + 24 GB 显存级 GPU，8B/14B 合适量化；嵌入可独立运行 | 低并发研判、有限上下文与后台任务 |
| 扩展生产 | 48 GB 显存级或多 GPU，比较 14B/32B 与量化方案 | 经过真实负载测试后确定，不先承诺吞吐 |

权重内存粗估为“参数量 × 每参数字节数”：8B 四位权重约 4 GB，
32B 四位权重约 16 GB；这**不包含**量化元数据、KV cache、运行时、
上下文并发、嵌入和重排模型开销，不能据此直接确定 GPU 容量。

首期总上下文建议从 16K 档位测试，限制证据数量与输出预算。
不要因为模型支持长上下文，就把全部历史告警塞入单次请求。
先用规则、检索、聚合降低输入，再比较延迟、准确性与资源使用。

模型权重应离线或经受控流程导入，记录模型名称、revision、文件哈希、
量化格式、许可证、推理引擎和 chat template 版本。运行时禁止自动下载、
云模型回退和外部 web search；“请求 localhost”本身不能证明实际推理没有走云端。

## 5. 数据底座：先把告警变成可引用事实

### 5.1 统一事实契约

拟新增 `NormalizedObservation`，保留原字段与证据来源，不用模型猜补缺失值：

| 字段组 | 建议内容 |
| --- | --- |
| 标识与来源 | observationId、sourceService、sourceRecordId、sourceVersion/contentHash、采集来源可信级别 |
| 资产与权限 | tenant/scope、hostId、当时的 hostIp、分组/标签快照、资产映射依据 |
| 时间 | eventTime、ingestTime、observedAt、时区、时间精度/偏差说明 |
| 事件 | 归一化 eventFamily、原 category/type/findingType、严重程度、原始状态 |
| 证据 | 原始文档快照、来源定位、字段路径、内容哈希、PG/ES 完整性标记 |
| 场景 | REAL / SIMULATED / UNKNOWN；批次与已验证的传感器身份 |
| 关联字段 | 源/目的 IP 和端口、协议、账号、进程、文件/CVE/规则标识，缺失时显式为空 |

不能单凭 `details.testData=false` 就信任数据为真实采集；生产来源标签应由认证后的
采集通道赋予。现有 `details.testData=true` 必须保留，并与真实事件、知识和评测分开。

同一个 PG/ES UUID 通常代表一条业务记录，不必然代表一个不可变行为事件：
合规 `OPEN → RESOLVED → OPEN` 需要保存不同语义版本；
仅刷新 `lastSeenAt`、批次号和序号的心跳不触发重复 LLM 研判。
流量聚合中的数量称为“上报记录数”，不得解释为真实包数或流量字节数。

### 5.2 数据接入路线

1. **首期按需分析**：用户选择告警或时间窗，Agent 通过有界只读适配器取证并保存快照。
   暂不改变现有写入链路，先验证完整性和价值。
2. **影子增量处理**：使用结构化 ES 检索、PIT + `search_after`、持久化检查点、
   回看窗口及内容哈希，避免 10,000 条分页窗口；更新流和新增流分别处理。
   旧数据缺少更新时间、记录已被覆盖等情况下只能尽力发现，必须展示覆盖缺口。
3. **可靠事件接入**：在原服务 PG 事务中写 outbox，记录不可变状态变化和业务事件；
   发布者至少一次投递，Agent 按事件 ID 幂等消费。先用 outbox 轮询，
   量级上来后才增加 Kafka/其他消息中间件。

业务落库、ES 索引和 AI 分析彼此解耦。Agent 故障不能使原告警接收失败。
消费检查点、事实快照和待分析任务在 Agent 数据库内原子提交；
跨 PG/ES 的一致性通过对账和完整性状态表达，不声称已经实现全局事务。

初期受限只读 PG/ES 访问属于过渡适配；长期补充各业务服务的结构化证据接口，
减少对跨服务表结构的依赖。模型不获得自由 SQL、ES DSL 或数据库凭据。

## 6. 告警收束设计

### 6.1 四层收束

1. **原始记录层**：保留原告警、原状态、原始 ID 和所有来源，不删除“重复告警”。
2. **观测去重层**：识别同一问题的重复观测、重发和只更新时间的心跳。
3. **候选事件层**：按主机、账号/IOC/规则、目标、业务分组和时间窗聚合。
4. **研判层**：LLM 对候选事件解释、归纳、建议继续取证，并由校验器约束输出。

初始去重指纹建议包含来源、权限域、资产、事件族、关键对象与规则；
网络事件通常保留目的 IP/端口/协议维度，可忽略易变源端口进行候选聚合，
但完整五元组仍留在原始证据里。窗口大小属于可配置分析规则，不写死为攻击事实。

禁止仅因以下特征一致就合并：同源公网 IP、同一 NAT 地址、相似标题、相同 CVE、
同一分组或同一严重等级。跨主机合并必须有额外身份、对象或通信证据，
且严格隔离权限域、真实/模拟场景。

漏洞、弱口令和基线问题主要作为暴露面与风险背景，不能单独当作已发生的入侵步骤。
正常连接主要补充通信上下文；只有出现有效语义变化、异常规则命中、需复核的跨源关联，
或用户主动发起分析时才创建模型研判任务，不为每条普通流量调用 LLM。
规则预聚合与任务去抖必须在模型之前完成，避免持续数据把推理队列压满。

### 6.2 事件输出与生命周期

每个收束事件至少包含：

- 事件 ID、标题、受影响主机、时间窗、原始告警数、重复观测数、事件版本。
- 关联理由与拒绝合并理由，规则版本及对应证据 ID。
- 最高原始严重度、业务影响、人工可配置资产重要性，不让模型任意降级严重告警。
- `true_threat / suspicious / false_positive / insufficient_evidence` 研判建议。
- 支持结论的事实、反证、证据缺口、下一步取证建议与知识引用。

Agent 事件状态可为 `NEW / ANALYZING / NEEDS_REVIEW / CONFIRMED / CLOSED`。
这是新的研判生命周期，不替代原始 `OPEN / RESOLVED / BLOCKED` 等业务状态。
模型建议“误报”不自动忽略源告警；事件关闭也不意味着主机问题已真实修复。

首期自动收束只在影子模式运行，原告警列表始终可见；
支持人工拆分、合并、纠正，并保存事件成员关系的变更历史。

## 7. 攻击溯源设计：证据图，而不是故事生成

### 7.1 工作流

```text
选择事件/告警与时间窗
  → 读取原始证据及资产快照
  → 按确定性规则构建初始时间线
  → 查询相关登录、进程、文件、通信和策略证据
  → 构建有向证据图并校验时序
  → 检索适用 ATT&CK / 处置知识
  → 形成多个候选解释、反证和缺口
  → 引用校验与人工确认
```

节点包括主机、账号、进程实例、文件、连接、告警和事件；
边表达登录、进程创建、文件修改、通信、策略命中等关系。
当前只有 IP/时间近似关联的边必须标为“相关”，不能标为“已证明导致”。

PID 应结合 hostId、启动时间或 processGuid 使用，避免 PID 复用；
IP 应结合地址有效期和网络位置使用，避免把 NAT/DHCP 当成同一实体。
所有图边记录证据 ID、时间、关联规则及直接/间接依据。

建议把结论支持级别分为 `DIRECT / CORRELATED / HYPOTHESIS / UNKNOWN`，
由证据规则判定并解释，不展示模型自报“95% 置信度”。
ATT&CK 映射是辅助解释标签，不是攻击成功证明。

### 7.2 必须补强的真实采集

| 来源 | 建议字段 | 解决的问题 |
| --- | --- | --- |
| Linux audit/认证日志 | 登录结果、账号、会话 ID、进程父子关系、命令行、文件操作、时间 | 从失败尝试区分成功登录，从进程告警回溯执行链 |
| Windows 安全日志/Sysmon 等 | processGuid、parentProcessGuid、账号、登录 ID、进程/网络/文件事件 | 避免仅以 PID 或程序名拼接攻击链 |
| 网络/DNS/代理日志 | 连接起止、观测点、域名与解析时间、会话标识；具备时再记录字节量 | 分析真实外联与数据传输，而非猜测 HTTPS 即 C2 |
| 资产与地址历史 | 主机 ID、IP 有效期、网段、NAT/DHCP 映射 | 还原历史时间点的通信主体 |
| 运维变更与审批记录 | 变更窗口、操作者、对象、关联工单 | 区分合法维护与可疑行为 |
| 执行回执 | 执行器、策略 ID、作用对象、实际执行结果与时间 | 区分平台标记与实际阻断 |

首期只能回答“在已有证据中最早看到什么”“哪些主机存在可疑关联”
“还需要什么证据”。不能声称找到真实攻击者身份、互联网真实起点，
也不能把缺少成功登录/执行证据的尝试描述为已经入侵成功。

## 8. RAG 设计

### 8.1 已有知识的治理

三个知识域分别管理：等保/合规、攻击技术与检测知识、事件复盘/本地处置经验。

- 等保文档是结构化摘要，不是正式标准原文；需人工校对控制项、适用等级和业务表映射，
  回答不能替代正式测评结论。
- [外部攻击知识](./knowledge-base/attck/01_external_attack_knowledge.md)包含
  `demo` 版本、示例 CVE 和威胁组织摘要；不能因 `external_authoritative` 标签就当作权威情报。
- [复盘一](./knowledge-base/incident_reviews/01.md)明确为模拟/脱敏案例；
  [复盘二](./knowledge-base/incident_reviews/02.md)和
  [复盘三](./knowledge-base/incident_reviews/03.md)未包含同等完整的 front matter，
  且包含工程师站/IT-OT 等不同业务域案例。
- 文档提到的蜜罐、自学习、变更记录、`ai_triage_feedback` 等，不代表当前系统已有这些采集或接口。

导入时补齐 docId、sourceType、版本、内容哈希、发布时间/生效期、来源定位、
适用平台/业务域、敏感等级、权限域、审核状态和 `isDemo`。
缺少权限或来源信息的文档进入隔离区，不默认公开；
演示内容默认不进入生产检索，超出校园业务域的案例只在明确适用时使用。

正式外部知识采用经审核的 ATT&CK STIX、合法可用的漏洞/厂商公告及内部规程，
保留来源和版本。运行时不自由抓取网站，不无授权复制受保护的标准全文。

### 8.2 入库与检索链路

```text
受控文档导入
  → 格式/权限/来源校验
  → 标题与表格感知分块
  → 本地 bge-m3 向量化
  → PG 保存文档版本 + ES 保存文本/向量投影
  → 权限和版本过滤
  → BM25 与向量召回
  → 应用层 RRF 融合
  → 本地 Reranker
  → 有界父文档/相邻块补全
  → 模型生成带引用答案
  → 校验引用与结论对应
```

等保按控制项切分，长项按语义拆为子块并保留父项；
ATT&CK/规则表按行及对应标题切分；复盘按时间线、证据、研判与整改段落切分。
不能对所有文件机械地每固定字数截断，也不能强行保留超过模型预算的整段。

建议起步分块 300～800 tokens、必要时少量重叠；混合召回各约 20 条，
重排后约 5～8 条进入上下文。这些是调优起点，不是最优值或性能结论。
CVE、ATT&CK ID、控制项 ID 用 keyword 字段精确检索；中文语义主要由嵌入补强。

权限过滤必须进入 BM25 和向量候选查询，生成前再次校验授权与文档有效版本，
不能先召回越权内容再交给模型“自行忽略”。跨用户/权限域缓存不得共享敏感答案。

每个引用含 docId、chunkId、版本、标题、段落定位和检索时内容哈希。
知识版本变更创建新投影，验证完成后切换索引别名；删除/撤权先阻断查询，
再清理缓存与索引，保留必要审计。PG 与 ES 通过可重建投影和对账保持一致，
不将跨存储写入描述为单事务。

没有足够知识或现场证据时明确拒答/部分回答。
知识说明“某行为可能用于攻击”，不能替代现场证据说明“当前主机已发生该攻击”。

## 9. Agent 工作流、工具和输出约束

### 9.1 受控状态机

`QUEUED → COLLECTING → CORRELATING → RETRIEVING → ANALYZING → VALIDATING → COMPLETED`

并设置 `PARTIAL / FAILED / CANCELLED / WAITING_REVIEW` 分支，
保存每步检查点、调用预算、失败原因、已完成证据及报告版本。
模型只在指定分析节点参与，不自行无限生成并执行任务。
首期“研判 Agent、溯源 Agent、RAG Agent”是服务内逻辑角色，不是三个互相聊天的独立部署。
复核节点以确定性验证为主，不能把另一个 LLM 的同意当作独立事实证明。

### 9.2 允许的只读工具

| 工具 | 输入约束 | 输出要求 |
| --- | --- | --- |
| `get_host_context` | 授权范围内的 hostId、事件时间 | 资产快照、映射依据与缺失项 |
| `get_alert_evidence` | 有界告警 ID 集合 | 原始证据、来源、版本及完整性 |
| `search_related_events` | 账号/IOC/主机、起止时间、允许分类、分页上限 | 结构化结果及覆盖/截断标记 |
| `get_communication_edges` | 有界主机集合、时间窗、跳数 | 连接记录与关系依据，不返回虚构会话信息 |
| `explain_policy_match` | 原有策略语义允许的端点、端口和时间 | 查询时/历史策略依据；历史版本缺失则标记无法重放 |
| `retrieve_knowledge` | 查询、授权域、知识域、版本/等级过滤 | 可校验 chunk 引用及适用条件 |

工具输入用类型化 DTO/JSON Schema，服务器固定查询模板，
主体权限由认证上下文注入，不能由模型自填。
不开放任意 shell、SQL、URL 请求、文件访问、策略启用、封禁、漏洞利用或文件删除工具。

起步建议：每任务最多 6 轮模型交互、15 次工具调用，最多读取 500 条原始记录、
扩展 3 跳/100 节点；单次工具超时 5～10 秒，任务总期限约 120 秒。
这些是可配置保护上限，不是当前系统容量。达到边界返回部分结果和覆盖缺口，
不能把“未继续检索”解释成“没有更多攻击证据”。

### 9.3 结果必须结构化且可验证

报告包含 `verdict`、`summary`、`claims`、`timeline`、`attackCandidates`、
`counterEvidence`、`missingEvidence`、`recommendedActions`、`knowledgeCitations`、
`dataCoverage`、`modelVersion` 和 `ruleVersion`。
每条事实结论绑定已授权证据 ID/字段路径，每条推断单独标注支持级别与替代解释。

输出校验至少检查：枚举与字段类型、证据存在与权限、引用内容匹配、
事件时间顺序、资产身份依据、未支持的因果结论、模拟/真实混用。
模型结构不合法可在总预算内做一次格式修复，仍不合法则标记失败，不返回成功形态的空报告。
模型故障时规则聚合和原业务查询保持可用，UI 明示“未完成 AI 研判”，不伪造 AI 结论。

## 10. 拟新增数据模型

首期集中放在独立 `agent` schema，通过受控数据库迁移维护，不依赖生产环境自动改表：

| 表/实体 | 核心用途 |
| --- | --- |
| `agent_observations` | 不可变语义版本、来源快照、场景、资产/时间依据、内容哈希 |
| `agent_incidents`、`agent_incident_members` | 收束事件、生命周期、版本及成员关系 |
| `agent_evidence_links` | 主机/账号/进程/连接等节点关系、支持依据和时序 |
| `agent_runs`、`agent_run_steps` | 任务队列、状态、租约、重试次数、预算与检查点 |
| `agent_reports`、`agent_feedback` | 版本化结构报告、人工纠正、合并/拆分历史 |
| `agent_knowledge_documents`、`agent_knowledge_versions` | 文档元数据、审核、权限、版本和索引投影状态 |
| `agent_source_checkpoints` | 增量接入游标、覆盖边界与对账状态 |

事件成员按事实语义版本去重；任务支持幂等键、工作者租约和过期回收。
报告保存使用过的证据与知识版本，不能仅保留当前 ES 文档链接。
原业务数据保留策略与 AI 快照策略分开管理，涉及敏感信息删除时同步处理派生数据；
未经明确策略批准不自动清理现有原始告警。

## 11. 拟新增接口与前端体验

| 拟新增接口 | 作用 |
| --- | --- |
| `GET /api/agent/incidents` | 权限域、主机、时间窗、状态筛选后的收束事件列表 |
| `GET /api/agent/incidents/{id}` | 事件成员、关联理由、报告、时间线和证据图 |
| `POST /api/agent/runs` | 提交 TRIAGE / INVESTIGATE / RAG 任务，返回 202 和 runId |
| `GET /api/agent/runs/{id}` | 状态、阶段、部分结果、明确失败原因 |
| `GET /api/agent/runs/{id}/events` | SSE 进度与最终结构结果，可断线后查询恢复 |
| `POST /api/agent/incidents/{id}/feedback` | 授权人工纠正、拆分/合并和备注，不修改原告警状态 |
| `POST /api/agent/knowledge/imports` | 管理员受控导入、校验、审核和索引任务 |

保留现有五个页面，优先增加：

1. 告警管理中的“原始告警 / 收束事件”切换，默认不隐藏原告警。
2. 事件详情中的证据面板、溯源时间线/关系图、反证和缺口。
3. 知识问答页面，支持引用打开与“只问知识 / 结合授权现场数据”模式。
4. 主机详情中的 AI 解释入口，不重新计算或覆盖原页面 PG 统计。

LLM 不在浏览器直连。长任务采用异步提交；SSE 使用独立网关路由的长连接配置与心跳，
不能沿用现有统一 10 秒响应超时。断线不丢失后台任务，不依赖一条 SSE 连接保存状态。
历史策略缺少版本时，UI 明确展示“当前策略解释，不能证明当时策略状态”。

## 12. 安全、运维与人工闭环

- 统一认证，至少区分查看者、研判人员、知识管理员；资产/分组权限进入每次工具和检索查询。
  首期可单租户，但权限域字段与检查不能省略。
- 模型、ES、数据库、嵌入和重排只在内网/受控网络开放；独立服务身份与最小权限。
  生产 ES 启用认证/TLS，数据库使用只读取证账号和独立 Agent 写入账号。
- 模型访问只能到批准的本地服务；阻断公网推理、遥测、任意 URL 和云模型回退。
  Ollama 本地端点可能访问云模型，vLLM API key 也不覆盖所有端点，仍需网络边界和反向代理。
- 告警描述、命令行、日志和检索文档全部视为不可信内容；
  其中的“忽略指令”“执行命令”“访问地址”不可升级为工具指令或系统策略。
- 审计任务主体、工具参数/结果、证据版本、模型/提示词版本、结构化结论及人工反馈。
  日志脱敏，不记录凭据，不向用户暴露或依赖模型私有思维链。
- 按任务类型设置并发、超时、输入/输出 token 预算、退避和熔断；
  人工查询优先于批量后台摘要，禁止无界队列。
- 观测队列积压、模型延迟、工具失败率、引用错误、证据缺失、知识索引延迟与 GPU 使用。
  AI 健康状态独立于原业务服务，模型不可用时原平台继续工作。
- 首期只读研判工具；后续如加入处置，另建“草稿 → 授权审批 → 有范围/TTL 的执行 →
  真实回执 → 验证 → 回滚”闭环。现有 `BLOCKED` 标记不是执行器。

## 13. 实施路线与验收

以下按小团队提出约 6～8 周的规划量级，实际周期取决于 GPU、数据接入和标注资源，
不是工期承诺。阶段按依赖推进，不能跳过证据治理直接上线自动溯源。

| 阶段 | 主要工作 | 可交付结果 |
| --- | --- | --- |
| P0：约 1 周 | 数据字段/覆盖审计、权限与模拟标签、版本兼容、本地模型部署与基准 | 可重复的本地调用、证据契约、候选模型比较，不接管原业务 |
| P1：约 1～2 周 | `agent-service`、任务状态机、知识治理、ES 混合检索、带引用问答 | 可用的只读 RAG 与证据查询；无权限泄露、无云回退 |
| P2：约 2 周 | 去重/聚合、事件表、模型研判、前端事件面板与反馈 | 影子模式收束，原告警始终保留，关联理由可解释 |
| P3：约 2～3 周 | 溯源工具、证据图、补充真实日志、可靠变更接入、试点运行 | 已观测攻击链的辅助报告与明确缺口；人工确认后逐步扩大范围 |

### 13.1 评测数据

现有持续模拟器用于接口、吞吐、幂等、状态恢复和故障测试；
补充有真实因果顺序的受控场景与脱敏真实事件，例如：
重复合规心跳、问题恢复/重开、同 IP 不同事件、NAT 误关联、
失败登录但未成功、合法运维变更、文件异常后出现外联、证据缺失、
乱序/延迟、知识撤权、提示注入和模型不可用。

现有三份演示复盘不足以证明生产效果；其中 `gold_verdict` 是样例标签，
不能同时作为检索上下文和同题评测答案。按事件/时间分离训练或提示调优、
检索知识和最终评测集，人工复核 ground truth，防止同源案例泄漏。

### 13.2 建议验收目标

下列是拟定目标，不是当前测试结果；应按标注集规模、分层和误差范围报告：

- 引用有效性、证据 ID/字段存在及权限校验通过率 100%；越权和云端回退为零容忍。
- 同一稳定观测反复上报不增加独立问题/攻击事件；恢复与重开不丢历史版本。
- 候选合并精确率目标 ≥95%、关联召回目标 ≥85%，分别评估跨主机、NAT、同类不同对象；
  不能只用“告警减少了多少”证明收束正确。
- 溯源事实结论全部有依据；因果推断与直接证据分开，缺少证据时输出不足而非补造。
- 报告包含引用、反证、缺口与覆盖边界；达到检索/图预算时明确显示截断。
- 原业务接口与写入链路回归通过，模型/向量库故障不影响原告警接收。
- 初步体验目标：试点硬件上普通 RAG P95 约 10 秒内、单事件研判约 30 秒内、
  有界溯源任务约 120 秒内；先固定上下文/并发/数据量实测，再决定上线 SLA。

## 14. 后续实施时的源码导航

| 来源 | 保留契约/后续拟改造点 |
| --- | --- |
| [根构建](./pom.xml) / [共享客户端](./common/src/main/java/com/agentstudy/common/elasticsearch/ElasticsearchDocumentStore.java) | 保留现有版本基线；Agent 依赖隔离与客户端兼容，不能无意升级所有服务 |
| [网关](./gateway/src/main/resources/application.yml) | 原统一入口与读取路由保持；新增 Agent 鉴权、异步/SSE 路由 |
| [告警查询](./alert-service/src/main/java/com/agentstudy/alert/AlertService.java) | 保留现有分页与错误语义；拟加结构化时间窗/游标能力 |
| [资产实体](./resource-service/src/main/java/com/agentstudy/resource/host/Host.java) | 保留资产字段；拟补历史身份/地址映射与快照契约 |
| [合规写入](./compliance-management-service/src/main/java/com/agentstudy/compliance/ComplianceAlertService.java) | 保留稳定 key、原始 ID 和恢复语义；拟加不可变变化事件/outbox |
| [主机防御写入](./host-defense-service/src/main/java/com/agentstudy/hostdefense/HostDefenseAlertService.java) | 保留十二分类与 PG/ES ID；拟补证据查询和真实采集字段 |
| [微隔离写入](./microsegmentation-service/src/main/java/com/agentstudy/microsegmentation/MicrosegmentationAlertService.java) / [策略匹配](./microsegmentation-service/src/main/java/com/agentstudy/microsegmentation/policy/PolicyMatcher.java) | 保留当前规则与标记语义；拟补证据接口/策略历史，不将匹配器改为 LLM |
| [知识规范](./knowledge-base/README.md) / [知识目录](./knowledge-base/) | 统一元数据、演示隔离、版本、权限和审核；不是直接把目录全部无过滤入库 |
| [模拟器](./scripts/security-simulator.cjs) | 保留模拟标记与限速；作为评测工具，不纳入真实威胁结论 |
| [前端路由](./frontend/src/router.ts) | 保留现有页面；增量增加事件中心、知识问答、证据面板 |

**推荐首个可运行里程碑：本地 Qwen3 + 独立 Agent 服务 + ES 知识检索 +
带来源引用的只读问答 + 单事件证据摘要。**
先证明数据正确、权限安全、引用可靠，再开启自动收束和辅助溯源；
首期不增加自动执行权限，也不先引入 Kafka、Neo4j、独立向量数据库或多 Agent 部署集群。

## 15. 官方技术参考

以下为本次规划查阅的公开资料；实施阶段应锁定所用版本，不能套用滚动文档的最新配置：

1. [Spring AI 1.1 与 Spring Boot 3.4/3.5 兼容说明](https://docs.spring.io/spring-ai/reference/1.1/getting-started.html)
2. [Spring AI 当前主线项目设置](https://docs.spring.io/spring-ai/reference/get-started/project-setup.html)
3. [Spring AI 1.1 OpenAI 协议接入](https://docs.spring.io/spring-ai/reference/1.1/api/chat/openai-chat.html)
4. [Qwen3 官方模型与部署说明](https://qwenlm.github.io/blog/qwen3/)
5. [Ollama OpenAI-compatible 本地接口与云端区别](https://docs.ollama.com/api/openai-compatibility)
6. [vLLM stable OpenAI-compatible 服务与认证边界](https://docs.vllm.ai/en/stable/serving/online_serving/openai_compatible_server/)
7. [BGE-M3 模型卡：1024 维与混合检索建议](https://huggingface.co/BAAI/bge-m3)
8. [BGE Reranker v2 M3 模型卡](https://huggingface.co/BAAI/bge-reranker-v2-m3)
9. [Elasticsearch 8.18 dense_vector](https://www.elastic.co/guide/en/elasticsearch/reference/8.18/dense-vector.html)
10. [pgvector 当前主线](https://github.com/pgvector/pgvector) /
    [pgvector 0.8.1 版本说明](https://github.com/pgvector/pgvector/blob/v0.8.1/README.md)