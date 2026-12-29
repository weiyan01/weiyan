# Agent Study 项目框架

基于 Java 25 (LTS)、Maven、Spring Boot 3.5.16 和 Spring Cloud 2025.0.3。
包含基础设施、模块骨架、主机资源管理服务、只读告警查询服务，以及合规管理、主机防御、微隔离告警写入与策略服务。

## 模块

| 模块 | 作用 | 默认端口 |
| --- | --- | --- |
| [gateway](./gateway) | Spring Cloud Gateway WebFlux；静态路由，不依赖注册中心 | 8080 |
| [resource-service](./resource-service) | 主机资源管理 REST API；PostgreSQL（Hibernate 自动建表） | 8082 |
| [alert-service](./alert-service) | 只读告警查询 REST API；Elasticsearch | 8083 |
| [compliance-management-service](./compliance-management-service) | 合规告警双写 ES/PG 不合规明细；主机视角只读统计 API | 8084 |
| [host-defense-service](./host-defense-service) | 防御告警双写 ES/PG 入侵/主动防御明细；主机视角只读统计 API | 8085 |
| [microsegmentation-service](./microsegmentation-service) | 微隔离告警写入 ES/PostgreSQL；提供流量明细查询、黑白名单策略维护与策略判定，入站流量自动匹配启用策略标记 `BLOCKED`，不执行实际隔离操作 | 8086 |
| [service](./service) | Spring MVC 业务服务；JPA/PostgreSQL、Elasticsearch、Redis | 8081 |
| [common](./common) | 共享契约及 Elasticsearch Java 客户端读写工具 | 无 |
| [frontend](./frontend) | Vue 3 + TypeScript 管理前端，五个信息展示页面与微隔离策略启用开关 | 5173 |

版本由根 [pom.xml](./pom.xml) 统一管理。网关、资源服务、告警服务和业务服务依赖 common；
ES 通用读写工具集中在 common，告警服务只使用读取操作。
Elasticsearch 8.18.8 与 Spring Boot 管理的 Java 客户端版本一致。

## 环境要求

- JDK 25 (LTS)，正确设置 `JAVA_HOME`，`java -version` 应显示 25。
- Docker Desktop 或 Docker Engine + Compose v2，用于本地基础设施。
- Maven 3.6.3 或更高版本；本仓库未包含 Maven Wrapper。首次构建需要网络以下载依赖。
- 本地为 Elasticsearch 和其他容器预留至少 2 GB 内存。

## 本地启动

在项目根目录执行：

```bash
cp .env.example .env
```

修改 `.env` 中两个占位密码，再启动 PostgreSQL 17.7、Elasticsearch 8.18.8、Redis 7.4.7：

```bash
docker compose up -d --wait
docker compose ps
```

构建和测试不需要数据库容器；网关测试使用临时 HTTP 上游，验证静态路由、前缀剥离和健康探针：

```bash
mvn clean verify
```

在七个终端中分别启动资源服务、告警服务、合规管理服务、主机防御服务、微隔离服务、业务服务和网关。**每个终端都需要导出环境变量**：

```bash
set -a
. ./.env
set +a
java -jar resource-service/target/resource-service-0.0.1-SNAPSHOT.jar
```

```bash
set -a
. ./.env
set +a
java -jar alert-service/target/alert-service-0.0.1-SNAPSHOT.jar
```

```bash
set -a
. ./.env
set +a
java -jar compliance-management-service/target/compliance-management-service-0.0.1-SNAPSHOT.jar
```

```bash
set -a
. ./.env
set +a
java -jar host-defense-service/target/host-defense-service-0.0.1-SNAPSHOT.jar
```

```bash
set -a
. ./.env
set +a
java -jar microsegmentation-service/target/microsegmentation-service-0.0.1-SNAPSHOT.jar
```

```bash
set -a
. ./.env
set +a
java -jar service/target/service-0.0.1-SNAPSHOT.jar
```

```bash
set -a
. ./.env
set +a
java -jar gateway/target/gateway-0.0.1-SNAPSHOT.jar
```

`.env` 由 Compose 自动读取，但 Spring Boot 不会自动读取；上述 shell 导出步骤不可省略。
`.env` 是本地 shell 配置，只加载自己维护的文件；含空格或特殊字符的值需使用 shell 引号。
首次启动资源服务时，Hibernate 会依据实体在 PostgreSQL 中自动创建 `hosts` 表。

## 验证

```bash
curl -f http://localhost:8080/actuator/health
curl -f http://localhost:8081/actuator/health
curl -f http://localhost:8082/actuator/health
curl -f http://localhost:8083/actuator/health
curl -f http://localhost:8084/actuator/health
curl -f http://localhost:8085/actuator/health
curl -f http://localhost:8086/actuator/health
curl -f http://localhost:8081/actuator/health/readiness
curl -f http://localhost:8083/actuator/health/readiness
curl -f http://localhost:8080/api/actuator/health
```

健康状态正常时返回 `{"status":"UP"}`。业务服务的 readiness 包含 PostgreSQL、
Elasticsearch、Redis；合规管理服务、主机防御服务与微隔离服务的 readiness 检查 PostgreSQL
和 Elasticsearch；告警服务的 readiness 检查 Elasticsearch；liveness 仅反映应用自身存活，
不代替基础设施检查。

网关将 `/api/hosts/**` 转发到资源服务并移除第一段路径：
`/api/hosts` → `http://localhost:8082/hosts`。
`/api/alerts/**` 转发到告警服务：
`/api/alerts` → `http://localhost:8083/alerts`。
`/api/intrusion-alerts` 转发到合规管理服务：`/api/intrusion-alerts` → `http://localhost:8084/intrusion-alerts`。
`/api/vulnerability-alerts` 转发到主机防御服务：`/api/vulnerability-alerts` → `http://localhost:8085/vulnerability-alerts`。
`/api/microsegmentation-alerts` 转发到微隔离服务：`/api/microsegmentation-alerts` → `http://localhost:8086/microsegmentation-alerts`。
其他 `/api/**` 路径转发到业务服务并移除第一段路径：
`/api/orders` → `http://localhost:8081/orders`。
当前没有订单业务接口，因此访问 `/api/orders` 返回 404 是预期行为。
`/api/actuator/health` 可用于验证网关到业务服务的真实转发链路。

## 告警查询 API

告警服务仅查询 Elasticsearch 中由其他服务写入的告警文档，不提供写入或删除接口。
默认索引为 `alerts`，可通过 `ALERTS_INDEX` 配置。文档以原始 JSON `source` 返回，
不要求告警索引采用固定字段结构。

```http
GET /api/alerts?q=关键词&page=0&size=20
GET /api/alerts/{id}
```

可选 `category` 参数为 `INTRUSION`、`VULNERABILITY` 或 `MICROSEGMENTATION`，
在 Elasticsearch 分页前筛选，供告警分类查询使用；不传则查询全部分类。

不传 `q` 时按分页返回全部告警；传入 `q` 时使用 Elasticsearch `simple_query_string`
在索引字段中搜索。每页最多 100 条，分页范围受 Elasticsearch 默认 10,000 条结果窗口限制。

## 合规管理告警写入 API

合规管理服务接收外部提交的告警，同时写入指定的 PostgreSQL 不合规明细表及 Elasticsearch，
默认写入 `alerts` 索引
（`ALERTS_INDEX`，为兼容既有告警数据，文档 `category` 保持为 `INTRUSION`），告警查询服务可直接查询。当前支持的类型包括
`BRUTE_FORCE`、`PORT_SCAN`、`MALWARE`、`PRIVILEGE_ESCALATION`、`WEB_ATTACK`、
`ABNORMAL_LOGIN`、`DATA_EXFILTRATION`、`OTHER`；级别为 `LOW`、`MEDIUM`、`HIGH`、`CRITICAL`。

```bash
# 路径保留；调用方必须提供新增的 PG 明细字段。
curl -X POST http://localhost:8080/api/intrusion-alerts \
  -H 'Content-Type: application/json' \
  -d '{"type":"OTHER","severity":"HIGH","title":"SSH weak credential","hostname":"lms-web01","hostIp":"10.20.10.11","findingType":"WEAK_PASSWORD","finding":{"serviceName":"SSH","port":22,"accountName":"selftest-account"},"description":"Test finding only","details":{"testData":true}}'
```

成功返回 `201` 及 `{id,index}`：`id` 为 PG 明细和 ES 文档共用的 ID，`index` 为目标索引。

`type`、`severity`、`title`、`findingType`、`hostIp`、`finding` 必填。
`type` 保留既有 ES 告警枚举，`findingType` 明确决定落表，二者不做猜测式映射。
以下列出 `finding` 内的分类必填字段；漏洞标题使用顶层 `title`：

| `findingType` | `finding` 必填字段 |
| --- | --- |
| `VULNERABILITY` | 无额外必填字段，可传 `cveId`、`cvssScore`、`affectedComponent` |
| `WEAK_PASSWORD` | `serviceName`、`accountName`；可选 `port` 对应数据库 `service_port` |
| `HIGH_RISK_PORT` | `port`、`protocol` |
| `MALWARE` | `malwareName`、`malwareType` |
| `FILE_INTEGRITY` | `filePath`、`changeType` |
| `BASELINE` | `baselineName`、`checkItem`、`expectedValue` |

业务描述使用顶层 `description`，写入相应 `description` 或 `risk_description` 列；
其它分类字段使用数据库业务字段的 camelCase 名称（例如 `expectedHash`、`actualValue`）。
端口范围 1–65535，字符串长度及 CVSS 范围在写入前校验。
缺失新字段、未知分类或分类明细不完整返回 `400`，不会仅写 ES 后返回成功。
所有新明细状态为 `OPEN`，可直接被主机视角统计查询。
先保存并 flush PG 明细，再写 ES；ES 报错时返回 `503` 并回滚 PG。
这不是分布式事务，ES 成功后 PG 提交失败等异常仍可能造成跨存储不一致；不自动重试或回填历史 ES 数据。

## 合规检查明细表

合规管理服务同时把每台主机的不合规明细持久化到 PostgreSQL，表结构由 Hibernate
启动时自动创建。六张表均以 `host_ip`（`VARCHAR(45)`）作为关联字段并建立索引，
公共字段包括 `id`、`host_ip`、`severity`、`status`、`detected_at`、`created_at`、`updated_at`。

| 表名 | 实体 | 业务字段 |
| --- | --- | --- |
| `compliance_baselines` | `ComplianceBaseline` | `baseline_name`、`check_item`、`expected_value`、`actual_value`、`description` |
| `vulnerabilities` | `Vulnerability` | `cve_id`、`title`、`cvss_score`、`affected_component`、`description` |
| `malware_findings` | `Malware` | `malware_name`、`malware_type`、`file_path`、`file_hash`、`description` |
| `weak_passwords` | `WeakPassword` | `service_name`、`service_port`、`account_name`、`risk_description` |
| `high_risk_ports` | `HighRiskPort` | `port`、`protocol`、`service_name`、`risk_description` |
| `file_integrity_findings` | `FileIntegrityRecord` | `file_path`、`change_type`、`expected_hash`、`actual_hash`、`description` |

`status` 取值为 `OPEN`、`RESOLVED`、`IGNORED`，默认 `OPEN`；`severity` 复用告警级别枚举。
弱口令表只记录服务、端口与账号信息，不保存口令明文或散列。
每个仓储接口提供 `findByHostIp(String hostIp)` 按主机 IP 查询明细。

### 主机视角合规查询

```http
GET /api/compliance/hosts
GET /api/compliance/hosts?item=WEAK_PASSWORD
```

接口只读取 PostgreSQL，按 `host_ip = hosts.ip_address` 关联主机资产，
不读取 ES 告警、不执行检测、不生成数据。六类统计仅包含 `status = OPEN` 的明细记录，
不包含 `RESOLVED`、`IGNORED`，统计的是记录条数而非受影响主机数。

| item | 顶部统计项 | 数据表 |
| --- | --- | --- |
| `VULNERABILITY` | 漏洞 | `vulnerabilities` |
| `WEAK_PASSWORD` | 弱口令 | `weak_passwords` |
| `HIGH_RISK_PORT` | 高危端口 | `high_risk_ports` |
| `MALWARE` | 恶意代码 | `malware_findings` |
| `FILE_INTEGRITY` | 文件完整性 | `file_integrity_findings` |
| `BASELINE` | 合规基线 | `compliance_baselines` |

响应 `items` 包含六项全局 `total` 及数据表名；`hosts` 每行包含 `hostIp`、
`hostGroup`、`tags` 和 `findingCount`。不传 `item` 时显示全部主机，
`findingCount` 为六类未处理记录之和；指定 `item` 时仅显示该项计数大于 0 的主机，
行内计数只对应选中的明细表，顶部六项总数保持不变。未知 `item` 返回 HTTP 400。
未登记资产的记录仍以 IP 显示，并标注“未登记资产”，分组、标签留空；
关联依据为 IP，资产清单应避免同一 IP 重复登记，以免无法区分对应主机。

合规管理页面顶部支持点击六项统计，下方显示主机 IP、分组、标签和不合规项数；
点击“全部合规项”恢复总览。选择项后显示对应数据库表名与该项主机计数，
不展开逐条明细。六张表为空时，总览主机显示 0，点击任一项显示真实空状态。

## 微隔离告警写入 API


微隔离服务接收调用方提供的告警，同时写入 Elasticsearch 的 `alerts` 索引
（`category` 为 `MICROSEGMENTATION`）和 PostgreSQL 的 `microsegmentation_flows` 明细表；
不执行检测与网络隔离。明细落库前会用下文的策略表做一次匹配：命中启用策略的流量
自动标记 `BLOCKED` 并写入命中的策略名，未命中或策略已停用时保持 `OPEN`，只记录不标记。
告警类型包括 `POLICY_VIOLATION`、`UNAUTHORIZED_CONNECTION`、`LATERAL_MOVEMENT`、
`TRAFFIC_BLOCKED`、`POLICY_MISMATCH`、`OTHER`；级别为 `LOW`、`MEDIUM`、`HIGH`、`CRITICAL`。

```bash
curl -X POST http://localhost:8080/api/microsegmentation-alerts \
  -H 'Content-Type: application/json' \
  -d '{"type":"POLICY_VIOLATION","severity":"HIGH","title":"Unexpected service connection","hostname":"worker-01","hostIp":"192.0.2.10","sourceIp":"192.0.2.10","destinationIp":"198.51.100.20","protocol":"TCP","sourcePort":49152,"destinationPort":5432,"policyName":"deny-db-access","details":{"externalEventId":"evt-123"}}'
```

成功返回 `201` 及 `{id,index}`；`type`、`severity`、`title` 为必填字段，其余告警元数据可选。
明细与告警文档共用同一个 ID；`TRAFFIC_BLOCKED` 类型的明细状态记为 `BLOCKED`，
其余类型由策略匹配结果决定：命中启用策略时为 `BLOCKED`，否则为 `OPEN`。
自动标记的判定规则与[策略判定](#策略判定)一致：黑名单命中即阻断，
白名单命中但时间窗内访问次数已达上限时同样阻断，`destinationPort` 为空则跳过匹配。

## 微隔离流量明细表

`microsegmentation_flows` 表以 `host_ip`（`VARCHAR(45)`）关联主机，并建立
`idx_microsegmentation_flows_host_ip` 与 `idx_microsegmentation_flows_endpoints`
（`source_ip` + `destination_ip`）两个索引。公共字段包括 `id`、`host_ip`、`severity`、
`status`、`detected_at`、`created_at`、`updated_at`，业务字段如下：

| 字段 | 说明 |
| --- | --- |
| `event_type` | 告警类型，与请求 `type` 一致 |
| `source_ip` / `destination_ip` | 来源与目的 IP，均为必填 |
| `source_port` / `destination_port` | 来源与目的端口，可选 |
| `protocol` | 传输层协议，如 `TCP` |
| `direction` | 连接方向，如 `OUTBOUND`，可由仓储直接写入 |
| `policy_name` | 命中的微隔离策略名 |
| `action` | 处置动作，如 `BLOCKED` |
| `description` | 事件描述 |

`status` 取值为 `OPEN`、`BLOCKED`、`ALLOWED`、`RESOLVED`、`IGNORED`，默认 `OPEN`。
`hostIp` 缺省时回退为 `sourceIp`；来源或目的 IP 缺失的告警只写入 Elasticsearch，不落库明细。
仓储提供 `findByHostIp(String hostIp)` 与 `findBySourceIpAndDestinationIp(...)`。

### 流向视图与流量查询

```http
GET /api/microsegmentation/flows
```

接口按检测时间倒序返回 PostgreSQL `microsegmentation_flows` 的全部记录，
保留所有状态（包括 `BLOCKED`、`RESOLVED`、`IGNORED`）及原始字段，
不查询 ES、不执行隔离或网络探测、不生成数据。返回 `sourceIp`、`destinationIp`、
`sourcePort`、`destinationPort`、`protocol`、`direction`、主机 IP、事件类型、级别、
状态、策略、动作、描述、标识与时间戳。端口 `0` 保持为 `0`，缺省值保持 `null`。

派生字段 `trafficType` 只用于图形分类，不修改或覆盖数据库的 `direction`：

- `EAST_WEST`：两端均为内网地址；IPv4 RFC1918 私网、IPv6 ULA、
  回环、链路本地和未指定本地地址视为内网。
- `INTERNET`：至少一端为非内网地址；仅按地址规则划分，不表示已验证实际公网可达性。
- `UNKNOWN`：IP 字面量无法解析；服务记录警告，原始行仍返回并保留在表格中，
  页面明确提示无法分类的记录数量，不将其混入两张流向图。

微隔离页面默认以两张三列桑基图展示“互联网流向”和“东西流向”：
源 IP → 协议 / 目的端口 → 目的 IP。相同路径按记录条数汇总，
连线宽度表示记录数而非字节流量；节点及连线悬停展示完整地址和记录数。
点击“表格视图”展示数据库原始字段，点击“流向视图”切回图形。
两种视图共用一次查询的数据，搜索条件一致；图形统计全部匹配记录，
不受表格每页 20 条的分页影响。表为空时显示真实空状态。

## 微隔离策略服务

策略表 `microsegmentation_policies` 由 Hibernate 自动建表，`name` 唯一。一条策略描述
“源 → 目的”的允许或拒绝规则，只维护定义并参与判定，不执行实际网络隔离。

| 字段 | 说明 |
| --- | --- |
| `name` | 策略名，唯一，必填 |
| `policy_type` | `BLACKLIST`（拒绝）或 `WHITELIST`（允许） |
| `source_type` / `source_value` | 源端点类型与取值：`IP` 填 IP 字面量，`GROUP` 填主机分组名（`hosts.host_group`） |
| `destination_type` / `destination_value` | 目的端点，取值规则同上 |
| `destination_port` | 端口规则，1–65535，与 `service_name` 二选一 |
| `service_name` | 服务名规则，保存为目录枚举名，与 `destination_port` 二选一 |
| `active_from` / `active_to` | 每日生效时间段，为空表示全天；支持跨零点（如 `22:00`–`06:00`） |
| `frequency_limit` / `frequency_window_seconds` | 时间窗内允许的访问次数上限与窗口长度，成对出现 |
| `enabled` | 是否启用，默认 `true` |
| `description` | 备注 |

服务名目录包含 HTTP 80、HTTPS 443、SSH 22、RDP 3389、MySQL 3306、PostgreSQL 5432、
Redis 6379、Elasticsearch 9200、达梦 5236、人大金仓 54321 等，
支持大小写与常见别名（如 `dm8`、`kingbasees`）。

### 策略维护接口

```http
GET    /api/microsegmentation/policies
GET    /api/microsegmentation/policies/{id}
POST   /api/microsegmentation/policies
PUT    /api/microsegmentation/policies/{id}
PATCH  /api/microsegmentation/policies/{id}/enabled
DELETE /api/microsegmentation/policies/{id}
```

```bash
curl -X POST http://localhost:8080/api/microsegmentation/policies \
  -H 'Content-Type: application/json' \
  -d '{"name":"lms-to-jwgl-https","type":"WHITELIST","sourceType":"GROUP","sourceValue":"在线教学平台","destinationType":"GROUP","destinationValue":"教务管理系统","service":"https","activeFrom":"08:00","activeTo":"18:00","frequencyLimit":600,"frequencyWindowSeconds":3600}'

curl -X PATCH http://localhost:8080/api/microsegmentation/policies/<id>/enabled \
  -H 'Content-Type: application/json' \
  -d '{"enabled":false}'
```

`PATCH .../enabled` 只切换启用标记，其余字段保持不变。启用时策略参与流量匹配，
命中的流量明细标记 `BLOCKED`；停用时策略只在页面展示，不再标记任何流量。

列表按类型（黑名单在前）与名称排序。`IP` 端点的取值必须是 IP 字面量（IPv4 或 IPv6），
`GROUP` 端点的取值需与主机清单中的分组名一致；端口与服务名必须二选一，服务名需在目录内；
`activeFrom` 与 `activeTo`、`frequencyLimit` 与 `frequencyWindowSeconds` 必须成对提供，
且时间段起止不能相同。重名返回 `409`，ID 不存在返回 `404`。

### 策略判定

```http
POST /api/microsegmentation/policies/evaluate
```

```bash
curl -X POST http://localhost:8080/api/microsegmentation/policies/evaluate \
  -H 'Content-Type: application/json' \
  -d '{"sourceIp":"10.20.10.11","destinationIp":"10.20.11.11","service":"https"}'
```

请求中 `sourceIp`、`destinationIp` 必填；`destinationPort` 与 `service` 至少提供一个，
同时提供时必须指向同一端口；`at` 可选，缺省为当前时间。判定步骤：

1. 只考虑 `enabled` 策略，依次匹配源、目的、规则端口与生效时间段。分组端点通过
   `hosts.ip_address` 查询 `host_group` 解析，未登记 IP 的分组为空。
2. 命中 `BLACKLIST` 立即返回 `DENY`，原因 `BLACKLIST_MATCH`；黑名单优先于白名单。
3. 命中 `WHITELIST` 后检查频次：统计 `microsegmentation_flows` 中同源、同目的、同端口
   且落在时间窗内的记录数，达到 `frequencyLimit` 返回 `DENY`、原因 `FREQUENCY_EXCEEDED`，
   否则返回 `ALLOW`、原因 `WHITELIST_MATCH`。
4. 未命中任何策略时默认 `DENY`，原因 `NO_MATCH`。

返回 `decision`、`reason`、`effectivePort`（服务名换算后的端口）、`sourceGroup`、
`destinationGroup`、`observedAccesses`（时间窗内已记录次数，未统计时为 `null`）、
`evaluatedAt` 与命中的策略摘要列表。判定只读取策略表和流量明细，
不回写流量、不生成告警、不执行网络处置。网关已有 `/api/microsegmentation/**` 路由，
无需新增转发规则。

### 微隔离策略自测数据

[scripts/seed-microsegmentation-policies.sql](./scripts/seed-microsegmentation-policies.sql) 写入
24 条常见端口策略：22 SSH、23 Telnet、53 DNS、80 HTTP、123 NTP、161 SNMP、443 HTTPS、445 SMB、
1521 Oracle、3306 MySQL、3389 RDP、5236 达梦、5432 PostgreSQL、6379 Redis、6514 Syslog TLS、
8443 反向代理、9200 Elasticsearch、10911 消息队列、54321 人大金仓。其中黑名单 11 条、白名单 13 条，
端点覆盖 IP 与主机分组，部分策略带每日生效时段（如 `22:00`–`06:00`、`08:00`–`18:00`）与
分钟级访问频次上限，另有 3 条默认停用策略用于验证“停用只展示、不标记流量”。

策略中的分组端点按 `hosts.host_group` 自动对齐：脚本优先取对应 `10.20.x` 网段主机的实际分组名，
主机清单尚未写入时回退到规范名称；写入后校验 24 条策略齐全、分组端点均能在主机清单中找到，
不一致整体回滚。重复执行只补齐缺失策略（按 `name` 幂等），不会覆盖已有记录。

```bash
set -a
. ./.env
set +a
PGPASSWORD="$DB_PASSWORD" psql --dbname="${DB_URL#jdbc:}" \
  --username="$DB_USERNAME" --no-password --set=ON_ERROR_STOP=1 \
  --file=scripts/seed-microsegmentation-policies.sql
```

写入后可在微隔离页面“策略管理”标签页查看，也可用判定接口验证，例如
`10.20.17.11 -> 10.20.17.15:445` 命中 `deny-personnel-archive-smb` 返回 `DENY`，
`10.20.10.11 -> 10.20.10.12:5432` 命中 `allow-teaching-web-db` 返回 `ALLOW`。
启用策略命中的流量在写入明细时自动置为 `BLOCKED` 并回填策略名，停用策略只参与展示不标记流量。

## 主机防御告警写入 API

主机防御服务接收外部提交的告警，双写对应 PG 入侵/主动防御明细表及 `alerts` 索引
（为兼容既有告警数据，文档 `category` 保持为 `VULNERABILITY`）。类型包括 `OS`、`SOFTWARE`、`WEB_APP`、
`CONFIGURATION`、`WEAK_PASSWORD`、`OTHER`；级别同合规管理告警；可选字段 `cveId`
（如 `CVE-2024-12345`）、`cvssScore`（0–10）、`affectedComponent`、`fixSuggestion`、`discoveredAt`。

```bash
# 路径保留；调用方必须提供新增的 PG 明细字段。
curl -X POST http://localhost:8080/api/vulnerability-alerts \
  -H 'Content-Type: application/json' \
  -d '{"type":"OTHER","severity":"HIGH","title":"SSH repeated login attempts","hostname":"hpc-login01","hostIp":"10.20.12.11","findingType":"BRUTE_FORCE","finding":{"sourceIp":"198.51.100.23","serviceName":"SSH","servicePort":22,"accountName":"selftest-account","attemptCount":30},"description":"Test finding only","details":{"testData":true}}'
```

成功返回 `201` 及 `{id,index}`。

与合规接口一样，新增 `findingType`、`hostIp`、`finding` 均必填；
缺失或非法数据返回 `400`，PG/ES 共用 ID，ES 报错回滚 PG，明细状态为 `OPEN`。
`finding` 的必填字段如下；可选字段对应各表业务字段的 camelCase 名称：

| `findingType` | `finding` 必填字段 |
| --- | --- |
| `BRUTE_FORCE` | `sourceIp`、`serviceName`、`attemptCount`；`accountName` 对应 `target_account` |
| `ILLEGAL_IP_LOGIN` | `sourceIp` |
| `ILLEGAL_ACCOUNT_LOGIN` | `accountName` |
| `REVERSE_SHELL` | `processName` |
| `ROOTKIT` | `rootkitName`、`rootkitType` |
| `DDOS` | `attackType` |
| `APPLICATION_WHITELIST` | `processName`、`action` |
| `EXTERNAL_DEVICE` | `deviceType`、`action` |
| `PING_ATTACK` | `action` |
| `BUFFER_OVERFLOW` | `processName` |
| `DISK_FORMAT` | `devicePath` |
| `PROCESS_PROTECTION` | `protectedProcess`、`operation` |

`action` 仅为外部告警元数据，不触发防御操作，也不自动改变 `OPEN` 状态。
顶层 `cveId`、`cvssScore`、`affectedComponent`、`fixSuggestion` 等旧字段继续保存到 ES，
不会伪造不存在于防御表中的数据库字段。

## 入侵防御明细表

主机防御服务同时把每台主机的入侵防御明细持久化到 PostgreSQL，表结构由 Hibernate
启动时自动创建。五张表均以 `host_ip`（`VARCHAR(45)`）作为关联字段并建立索引，
公共字段包括 `id`、`host_ip`、`severity`、`status`、`detected_at`、`created_at`、`updated_at`。

| 表名 | 实体 | 业务字段 |
| --- | --- | --- |
| `brute_force_attacks` | `BruteForceAttack` | `source_ip`、`service_name`、`service_port`、`target_account`、`attempt_count`、`description` |
| `illegal_ip_logins` | `IllegalIpLogin` | `source_ip`、`account_name`、`auth_type`、`ip_location`、`description` |
| `illegal_account_logins` | `IllegalAccountLogin` | `account_name`、`source_ip`、`auth_type`、`account_reason`、`description` |
| `reverse_shell_detections` | `ReverseShellDetection` | `process_name`、`process_id`、`parent_process`、`remote_ip`、`remote_port`、`command_line`、`description` |
| `rootkit_detections` | `RootkitDetection` | `rootkit_name`、`rootkit_type`、`file_path`、`kernel_module`、`description` |

`status` 取值为 `OPEN`、`BLOCKED`、`RESOLVED`、`IGNORED`，默认 `OPEN`；`severity` 复用主机防御告警级别枚举。
每个仓储接口提供 `findByHostIp(String hostIp)` 按主机 IP 查询明细。

## 主动防御明细表

同一服务还把主动防御明细持久化到 PostgreSQL，七张表同样以 `host_ip`（`VARCHAR(45)`）
作为关联字段并建立索引，公共字段与入侵防御表一致。

| 表名 | 实体 | 业务字段 |
| --- | --- | --- |
| `ddos_attack_defenses` | `DdosAttackDefense` | `source_ip`、`attack_type`、`protocol`、`target_port`、`packets_per_second`、`bandwidth_mbps`、`description` |
| `application_whitelist_violations` | `ApplicationWhitelistViolation` | `process_name`、`file_path`、`file_hash`、`publisher`、`action`、`description` |
| `external_device_controls` | `ExternalDeviceControl` | `device_type`、`device_name`、`device_id`、`mount_point`、`account_name`、`action`、`description` |
| `ping_attack_defenses` | `PingAttackDefense` | `source_ip`、`icmp_type`、`packet_size`、`packet_count`、`threshold_per_second`、`action`、`description` |
| `buffer_overflow_defenses` | `BufferOverflowDefense` | `process_name`、`process_id`、`target_module`、`overflow_technique`、`description` |
| `disk_format_blocks` | `DiskFormatBlock` | `device_path`、`command_line`、`process_name`、`account_name`、`description` |
| `process_protection_events` | `ProcessProtectionEvent` | `protected_process`、`protected_process_id`、`operation`、`process_name`、`process_id`、`description` |

`action` 描述防御动作（如 `BLOCKED`、`RATE_LIMITED`），`status` 与入侵防御表共用同一枚举。

### 主机视角防御查询

```http
GET /api/host-defense/hosts
GET /api/host-defense/hosts?item=DDOS
```

与合规页面一致，只读取 PostgreSQL 中 `status = OPEN` 的记录，不包含 `BLOCKED`、
`RESOLVED`、`IGNORED`；`action = BLOCKED` 不等同于记录的 `status = BLOCKED`，
统计按 `status` 判断。不执行防御、检测、修复，不生成测试数据。

| item | 顶部统计项 | 数据表 |
| --- | --- | --- |
| `BRUTE_FORCE` | 暴力破解 | `brute_force_attacks` |
| `ILLEGAL_IP_LOGIN` | 非法 IP 登录 | `illegal_ip_logins` |
| `ILLEGAL_ACCOUNT_LOGIN` | 非法账号登录 | `illegal_account_logins` |
| `REVERSE_SHELL` | 反弹 Shell | `reverse_shell_detections` |
| `ROOTKIT` | Rootkit 检测 | `rootkit_detections` |
| `DDOS` | DDoS 攻击 | `ddos_attack_defenses` |
| `APPLICATION_WHITELIST` | 应用白名单 | `application_whitelist_violations` |
| `EXTERNAL_DEVICE` | 外设管控 | `external_device_controls` |
| `PING_ATTACK` | Ping 攻击 | `ping_attack_defenses` |
| `BUFFER_OVERFLOW` | 缓冲区溢出 | `buffer_overflow_defenses` |
| `DISK_FORMAT` | 磁盘格式化 | `disk_format_blocks` |
| `PROCESS_PROTECTION` | 进程保护 | `process_protection_events` |

响应包含十二项全局 `items` 总数和主机行 `hosts`。不传 `item` 时展示全部主机，
`findingCount` 为十二类 OPEN 记录之和；指定 `item` 时只返回有该项记录的主机，
行内计数只对应所选表，顶部各项总数保持不变。未知分类返回 HTTP 400。
主机 IP 关联 `hosts.ip_address`，读取资产的分组和标签；未登记 IP 仍显示并标注
“未登记资产”。页面支持点击统计项、按 IP/分组/标签搜索及“全部防御项”恢复总览。
合规和主机防御复用主机汇总规则与前端组件，原有 ES 告警写入和告警管理页面保持不变。

## 主机资源 API

资源服务提供主机信息的创建、查询、更新和删除接口；主机记录包含主机名、IP 地址、
操作系统、状态、所属分组、标签及创建/更新时间。主机名唯一，表结构由 Hibernate 在启动时自动创建，
并在实体字段变化后自动同步到数据库。

```http
GET    /api/hosts
GET    /api/hosts/{id}
POST   /api/hosts
PUT    /api/hosts/{id}
DELETE /api/hosts/{id}
```

主机表的分组与标签字段：

| 列名 | 类型 | 说明 |
| --- | --- | --- |
| `host_group` | `varchar(100)` | 主机所属分组，可为空；列名避开 SQL 保留字 `group` |
| `tags` | `varchar(2000)` | 标签，多个标签以分号 `;` 拼接存储，可为空 |

一台主机可包含多个标签，写入时会去掉空白与重复项后统一按 `;` 拼接，
读取时由服务还原为标签数组返回。请求与响应中的 `tags` 为 JSON 数组，
同时兼容 `"tags":"web;prod"` 这类分号字符串写法（服务端会拆分）。

创建主机示例：

```bash
curl -X POST http://localhost:8080/api/hosts \
  -H 'Content-Type: application/json' \
  -d '{"hostname":"worker-01","ipAddress":"192.0.2.10","operatingSystem":"Linux","status":"ACTIVE","hostGroup":"web-tier","tags":["production","web"]}'
```

`hostGroup` 与 `tags` 均为可选字段，省略或传 `null` 时对应列保持为空。

前端主机资产表格展示“分组”和“标签”两列，分别读取接口的 `hostGroup`
（数据库列 `host_group`）与 `tags` 数组；多个标签独立展示并自动换行，未分组或无标签时显示 `—`。

### 大学校园主机自测数据

[scripts/seed-university-hosts.sql](./scripts/seed-university-hosts.sql) 在真实 PostgreSQL
中写入 50 台贴近真实校园的物理服务器主机：在线教学平台、教务管理系统、科研计算平台、
一卡通平台、图书馆系统、学工管理系统、财务管理系统、人事管理系统、校园网络、公共服务平台
共 10 个分组，每组 5 台。主机名采用校园常见的业务缩写（如 `lms-web01`、`jwgl-db01`、
`ykt-app01`），标签由 `自测`、`物理机` 以及环境、业务、技术栈、等保级别组成，覆盖数据库、
Web 应用、流媒体、高性能计算、物联网、备份、统一认证等场景。操作系统以银河麒麟、统信、
openEuler、Anolis OS、OpenCloudOS、中标麒麟、中科方德、麒麟信安和 deepin 等国产系统为主
（48/50），仅财务核算和图书馆自助借还保留 2 台 Windows Server 历史/设备配套主机。
IP 使用私网 `10.20.10.11` 至 `10.20.19.15` 的分组网段；数据仅用于自测，不代表实际探测结果。

在项目根目录执行（读取本地 `.env`，不在命令中写入密码）：

```bash
set -a
. ./.env
set +a
PGPASSWORD="$DB_PASSWORD" psql --dbname="${DB_URL#jdbc:}" \
  --username="$DB_USERNAME" --no-password --set=ON_ERROR_STOP=1 \
  --file=scripts/seed-university-hosts.sql
```

脚本在单个事务中补齐缺失的分组/标签列、插入并校验 50 台数据；不会删除或覆盖已有
主机。同名且内容一致的记录不会重复插入；同名内容冲突会报错并回滚。
执行后刷新前端主机资产页面即可读取数据库中的主机清单。

## 知识库

`knowledge-base/` 存放供后续 RAG 使用的领域知识，目前是等保 2.0 基线，一层一个文件：

| 文件 | 层面 | 控制项前缀 | 数量 |
| --- | --- | --- | --- |
| `mlps/01-physical-environment.md` | 安全物理环境 | `PE` | 10 |
| `mlps/02-communication-network.md` | 安全通信网络 | `CN` | 3 |
| `mlps/03-area-boundary.md` | 安全区域边界 | `AB` | 6 |
| `mlps/04-computing-environment.md` | 安全计算环境 | `CE` | 11 |
| `mlps/05-management-center.md` | 安全管理中心 | `MC` | 4（三级起） |
| `mlps/06-management-system.md` | 安全管理制度 | `MS` | 4 |
| `mlps/07-management-organization.md` | 安全管理机构 | `MO` | 5 |
| `mlps/08-management-personnel.md` | 安全管理人员 | `MP` | 4 |
| `mlps/09-construction-management.md` | 安全建设管理 | `CM` | 10 |
| `mlps/10-operation-maintenance.md` | 安全运维管理 | `OM` | 14 |

每个文件以 YAML 头声明 `doc_id`、`layer_code`、`levels`、`tags` 等元数据，正文按
`### {前缀}-{序号}` 拆成控制项，每条固定包含「要求 / 检查要点 / 整改建议 / 关联数据」。
关联数据字段指向本项目 PostgreSQL 明细表或告警类型，例如 `CE-01` 对应
`weak_passwords`、`brute_force_attacks`，便于把基线要求与主机实际数据拼成答案。

知识库是纯文档，不参与编译，也不随服务启动加载。分块方式、元数据过滤与父文档回填
约定见 [knowledge-base/README.md](knowledge-base/README.md)。

## 配置

| 环境变量 | 默认值/说明 |
| --- | --- |
| `GATEWAY_PORT` | `8080` |
| `SERVICE_PORT` | `8081` |
| `SERVICE_URI` | `http://localhost:8081`，网关上游地址 |
| `RESOURCE_SERVICE_PORT` | `8082` |
| `RESOURCE_SERVICE_URI` | `http://localhost:8082`，网关资源服务上游地址 |
| `ALERT_SERVICE_PORT` | `8083` |
| `ALERT_SERVICE_URI` | `http://localhost:8083`，网关告警服务上游地址 |
| `ALERTS_INDEX` | `alerts`，告警查询及合规、主机防御、微隔离告警写入使用的 Elasticsearch 索引 |
| `COMPLIANCE_SERVICE_PORT` | `8084` |
| `COMPLIANCE_SERVICE_URI` | `http://localhost:8084`，网关合规管理服务上游地址 |
| `HOST_DEFENSE_SERVICE_PORT` | `8085` |
| `HOST_DEFENSE_SERVICE_URI` | `http://localhost:8085`，网关主机防御服务上游地址 |
| `MICROSEGMENTATION_SERVICE_PORT` | `8086` |
| `MICROSEGMENTATION_SERVICE_URI` | `http://localhost:8086`，网关微隔离服务上游地址 |
| `DB_URL` | `jdbc:postgresql://localhost:5432/agent-study` |
| `DB_USERNAME` | `agent_study`；同时用于 Compose 初始化数据库 |
| `DB_PASSWORD` | `agent_study_dev`，仅用于本地开发，可按需覆盖 |
| `ES_URIS` | `http://localhost:9200` |
| `REDIS_HOST` | `localhost` |
| `REDIS_PORT` | `6379` |
| `REDIS_PASSWORD` | 必填，无默认密码 |

外部连接可通过环境变量覆盖。PostgreSQL 数据库名为 `agent-study`，需要提前在本地实例中
创建数据库和用户（库名含连字符，建库语句需加双引号）：

```sql
CREATE USER agent_study WITH PASSWORD 'agent_study_dev';
CREATE DATABASE "agent-study" OWNER agent_study;
```

业务服务与资源服务的 JPA 均使用 `ddl-auto=update`：启动时自动创建缺失的表，
实体新增字段时自动向已有表补充列（不会删除列或回滚已有数据）。
PostgreSQL、ES、Redis 使用独立命名卷持久化数据。

```bash
docker compose down
```

以上命令停止并删除容器，但保留数据卷。不要随意执行 `docker compose down -v`，它会删除本项目数据。
已有 PostgreSQL 卷时，修改 `.env` 不会自动修改数据库内的用户名和密码。

## 后续业务开发

### 统一告警接收入口与测试模拟器

外部系统统一向网关发送 `POST /api/ingest/{category}`，请求体直接使用目标服务的告警字段：

| category | 目标服务 | 内部接口 |
| --- | --- | --- |
| `compliance` | 合规管理 | `/intrusion-alerts` |
| `host-defense` | 主机防御 | `/vulnerability-alerts` |
| `microsegmentation` | 微隔离 | `/microsegmentation-alerts` |

网关原样转发请求体，由目标服务校验并同步写入 `ALERTS_INDEX`（默认 `alerts`）。
成功返回 `201` 和 `{id,index}`；服务校验错误原样返回；未知分类或非 POST 请求返回 `400`。
上游连接故障由网关返回错误，不会伪造写入成功。原有 `/api/*-alerts` 路径保留；
合规与主机防御的请求必须补齐新增 PG 明细字段，旧请求体不再被接受。

模拟器只依赖 Bash 和 curl，不直接访问 ES。先启动网关及上述三个服务，并确保 ES 可用：

```bash
# 预览数据，不发出请求。
bash scripts/simulate-alerts.sh --dry-run --count 3 --interval 0
# 默认每秒一条，轮流发送三类告警，最多 30 条或 60 秒。
bash scripts/simulate-alerts.sh
# 仅向微隔离服务发送大学场景自测流量，每秒一条，共 30 条。
bash scripts/simulate-alerts.sh --category microsegmentation --count 30 --interval 1 --duration 90
# 合规六类每类五条，主机防御十二类每类三条，双写 PG/ES。
bash scripts/simulate-alerts.sh --category compliance --count 30 --interval 1 --duration 90
bash scripts/simulate-alerts.sh --category host-defense --count 36 --interval 1 --duration 90
```

用 `--base-url` 指定测试网关，`--timeout` 设置单次请求超时，`--help` 查看参数。
时长限制决定是否开始下一条请求；已开始的请求最多还会运行到单次超时。
请求失败不重试；输出错误响应与统计，发生失败时退出码为 `1`，Ctrl+C 停止为 `130`。
每批数据携带 `details.testData=true`、`details.testBatchId` 和 `details.sequence`，
可在告警查询中按批次标识搜索。只在测试环境运行，脚本不删除数据或执行隔离操作。
合规和主机防御按各自分类独立循环，提供现有大学主机 IP、分类所需业务字段和批次描述；
新明细可在对应主机视角页面中查看。历史 ES 告警不删除、不自动回填；再次运行生成新批次。
微隔离按 24 个大学业务场景循环：八条外网入站、八条主机访问外网、八条东西向连接。
覆盖校园门户、招聘、SSO、图书馆、智慧教室、教学 CDN、科研代码仓库、DNS/NTP、
邮件、能源 MQTT、教学/教务/科研数据库、缓存、监控、审计日志、消息队列和人事档案。
提供 20 种目的端口：22、53、80、123、161、443、445、587、993、3389、
5236、5432、6379、6514、8080、8443、8883、9418、10911、54321，
同时包含 TCP/UDP，源端口随机取 32768–60999。
使用现有大学资产 IP 和主机名；业务标题、描述、策略名及其它展示字段不含
`self-test`、`selftest` 或 `synthetic` 字样。微隔离描述显示实际生成的 IP/端口路径，
而不是伪造流量字节或检测结果。
公网端点使用文档专用地址，仅作为告警字段；脚本不会连接这些地址。
隐藏的 `details.testData=true`、`details.testBatchId` 继续用于识别模拟记录，
微隔离另有 `details.trafficDirection` 标记入站、出站或东西向场景。
通过 ES 批次查出 ID 后，可关联同 ID 的 PG 明细。已有数据库记录不会改写或删除。

### 每分钟发送微隔离数据（手动启动/停止）

macOS 使用 launchd 调度，每分钟最多发送 24 条，加载后立即运行第一批。
每批最多 50 秒内启动请求，单次请求超时 5 秒；同一个任务不会重叠执行，
失败输出到日志并返回非零退出码，下一分钟仍会产生新批次，不重试原请求。

```bash
# 启动：后台每分钟发送，不占用当前终端。
bash scripts/microsegmentation-timer.sh start
# 停止：只卸载当前工作区的定时任务，不删除 PG/ES 数据。
bash scripts/microsegmentation-timer.sh stop
# 查看运行状态、真实启动参数及上次退出码。
bash scripts/microsegmentation-timer.sh status
# 仅预览 24 条 JSON，不写库、不启动定时任务。
bash scripts/microsegmentation-timer.sh once --dry-run
# 可调整每分钟最多发送数量及网关；更改配置前先 stop。
bash scripts/microsegmentation-timer.sh start --count 48 --base-url http://127.0.0.1:8080
```

日志为 `.runtime/microsegmentation-timer.log`，可用
`tail -f .runtime/microsegmentation-timer.log` 查看。
任务按工作区区分，不安装登录自启动；注销或重启后需再次手动 start。
电脑休眠时不会按分钟发送，唤醒后的调度由 launchd 处理。
运行会持续增加 PG/ES 模拟记录，没有自动清理策略。脚本只向指定网关发送告警，
不连接场景中的源/目的主机，也不修改已有策略或执行隔离。

### 持续模拟三类主机安全数据（推荐）

统一模拟器从网关 `GET /api/hosts` 动态读取资产，不使用固定主机清单，
每 60 秒刷新 IP、操作系统、分组、标签和状态。只有 `ACTIVE` 主机产生数据；
停机、维护中的主机不产生新事件，也不会因为暂时离线就被判定为问题恢复。
新增主机在下一次刷新后自动纳入。资产接口异常或数据格式错误时暂停生成，
记录明确错误，后续刷新成功后恢复，不使用伪造资产或过期资产继续发送。

默认调度：

| 数据 | 周期 | 行为 |
| --- | --- | --- |
| 合规管理 | 300 秒 | 扫描每台在线主机的适用检查项；首次检查有 20% 概率存在问题，后续健康项每次有 2% 概率新增问题，已有问题有 10% 概率模拟恢复，其余刷新观测时间 |
| 主机防御 | 60 秒 | 每台在线主机有 10% 概率出现新事件；十二类事件轮转，Windows 不生成 Linux 内核模块场景 |
| 微隔离 | 5 秒 | 每批最多三条，轮转外网入站、外网出站、东西向；单台主机时将无法成立的东西向连接改为外网出站 |

场景依据操作系统和业务标签选择：Windows 使用 RDP、Windows 文件路径；
达梦、人大金仓、PostgreSQL 分别使用 5236、54321、5432；
同分组 Web 主机优先访问数据库，DNS、SNMP、日志、消息队列等主机使用对应服务端口。
入站正常连接优先选择对外服务主机；没有对外服务主机时展示为未授权连接。
三类调度独立运行，每类不会重叠；慢请求可能降低实际生成速率，不补发积压批次。
第一轮在启动后立即执行，概率事件可能为零，这不代表服务没有运行。

合规使用新的 `PUT /api/ingest/compliance/observations/{key}`，请求体为
`{"alert": <原合规请求体>, "status": "OPEN或RESOLVED或IGNORED"}`。
稳定 key 来自主机 ID、IP、分类和业务检查字段，PG 的六张明细表增加可空、
唯一的 `observation_key` UUID 列；原有 POST 新增行为不变，历史记录不会被合并或覆盖。
同一检查持续上报、恢复、再次出现都保留同一 PG/ES ID；
既有记录只刷新状态、严重程度、更新时间及 ES 的 `lastSeenAt`、观测元数据，
首次检测时间与原始业务明细不替换；业务字段改变应使用新的 key。
主机视角只统计 `OPEN`，因此恢复后总数下降，不会因定时扫描重复增加。
ES 更新失败时返回 503 并回滚 PG；PG/ES 仍非分布式事务。
同一 key 不得跨主机使用；未知 key 不能直接上报恢复状态。

首次部署需使用 Java 25 重新构建并重启网关、合规服务，新列由现有
`ddl-auto=update` 补齐；不要在服务运行时覆盖它正在使用的 JAR。
资源管理、主机防御、微隔离、ES 和 PostgreSQL 也须可用。
控制脚本需要 Node.js 16+，仅使用内置模块，不需要 npm 安装依赖。

在项目根目录执行：

```bash
# 如果之前启动了旧的微隔离定时任务，先停止；未启动旧任务时无需执行。
bash scripts/microsegmentation-timer.sh stop
# 启动三类持续模拟，不占用终端。
bash scripts/security-simulator.sh start
# 停止三类模拟，保留数据库记录和本地状态。
bash scripts/security-simulator.sh stop
# 查看调度进程状态、上次退出码。
bash scripts/security-simulator.sh status
# 读取现有资产并预览一轮 JSON，不写 PG/ES、不启动后台任务。
bash scripts/security-simulator.sh once --dry-run
# 仅预览后台配置，不读取资产、不发送数据。
bash scripts/security-simulator.sh start --dry-run
# 自定义节奏；修改已启动任务的参数前需先 stop。
bash scripts/security-simulator.sh start --compliance-interval 300 --defense-interval 60 \
    --flow-interval 10 --flow-count 3 --base-url http://127.0.0.1:8080
# 非 macOS 或需要前台调试时使用 run，Ctrl+C 停止。
bash scripts/security-simulator.sh run
# 查看资产刷新、确认写入和失败信息。
tail -f .runtime/security-simulator.log
```

后台使用 macOS launchd，只注册当前工作区任务，不安装登录自启动；
注销或重启后需手动 start，休眠期间不会持续发送。
本地观测状态为 `.runtime/security-simulator-state-<网关哈希>.json`，权限为 600，
成功确认后原子保存，重启后继续使用。不要随意删除状态文件；
网关不同则使用不同状态，防止把一个环境的观测带到另一个环境。
状态锁阻止后台/前台同时使用同一环境；异常强制退出后，先确认锁中 PID
已不在运行，再移除对应 `.json.lock` 文件。正常停止会自动释放锁。
停止时已发出的请求可能完成，但不会开始下一条请求。
HTTP/格式/超时错误会写日志，不立即重试失败的单条事件；
后续正常周期仍生成数据，合规同 key 重复观测不会重复插入。

数据只发到统一网关，不连接模拟源/目的主机，不执行检测、攻击、隔离或真实修复。
新记录业务展示字段不含测试标识，隐藏的 `details.testData` 和批次标识用于追踪。
按确认的策略，本次**不自动删除数据**：防御事件和流量历史持续累计，
通过周期及每批数量控制速率；默认微隔离理论上限 36 条/分钟、51840 条/天，
长时间运行前应评估 PG/ES 存储容量。旧脚本和一次性模拟器保留兼容，
但不要同时运行旧的微隔离定时任务与统一模拟器。

- 在 `com.agentstudy.service` 下添加 controller、业务 service、JPA entity/repository，
  以及需要的 Elasticsearch document/repository；自动扫描范围为该包及子包。
- 主机资源接口与实体位于 `com.agentstudy.resource.host`，后续资源类型可在该服务内扩展。
- 告警查询接口位于 `com.agentstudy.alert`；告警索引数据由写入服务负责维护。
- Redis 可使用 Spring 自动配置的 `StringRedisTemplate`；暂不启用 Redis Repository。
- 公共契约放在 `com.agentstudy.common`；如果以后添加 Spring 组件，应显式导入或配置扫描。
- 后续有服务拆分需求时再引入注册中心、配置中心或服务间调用组件。

## 前端工作台

### 本地真实数据连接

统一连接配置保存在项目根目录 `.env`，该文件已被 Git 忽略，权限应为 `600`。
数据库连接由 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 指定，ES 由 `ES_URIS` 和
`ALERTS_INDEX` 指定。不要把真实密码写入本说明或提交到版本控制。

已构建项目后，每个服务在独立终端启动，脚本会自动加载 `.env`：

```bash
bash scripts/run-elasticsearch.sh
bash scripts/run-service.sh gateway
bash scripts/run-service.sh resource-service
bash scripts/run-service.sh alert-service
# 如需接收外部告警，还需要启动这三个写入服务：
bash scripts/run-service.sh compliance-management-service
bash scripts/run-service.sh host-defense-service
bash scripts/run-service.sh microsegmentation-service
```

本地 ES 安装位置由 `.env` 的 `ES_HOME` 指定，使用自带 JDK，仅监听 `127.0.0.1`，
关闭认证，仅适合本地开发；此实例没有 ES 登录密码。也可在 VS Code 的“运行任务”中
选择“启动后端服务（读取 .env）”或“启动本地 Elasticsearch”。
新建数据库和索引只会显示空状态，不自动生成模拟数据。主机资产读取 PostgreSQL 的
`hosts` 表，合规管理与主机防御分别读取 PostgreSQL 六类、十二类明细表并关联主机，
微隔离读取 PostgreSQL 流量明细，告警管理读取 Elasticsearch 的 `alerts` 索引。

前端使用 Vue 3、TypeScript、Vite 和 Vue Router，提供主机资产、合规管理、主机防御、
微隔离、告警管理五个页面。支持信息展示、搜索、刷新、告警分页与原始文档详情；
除微隔离策略的启用/停用开关外，不提供创建、修改、删除或处置操作。
合规和主机防御页面为主机视角的数据库统计；
微隔离页面分“流量视图”和“策略管理”两个标签页：流量视图提供流向图与数据库流量表格切换，
策略管理按黑名单在前展示策略来源、目的、规则、生效时段与访问频次，并可逐条启用或停用。
告警管理仍集中展示各服务的 ES 告警。

需要 Node.js 22.22.2+ 的 22 LTS 分支，或 24.15+ 的 24 LTS 分支。先启动网关、资源服务、合规管理、主机防御、微隔离及告警查询服务，
确保 PostgreSQL 与 Elasticsearch 可用，再执行：

```bash
cd frontend
npm ci
npm run dev
```

若当前默认 Node.js 仍为 16，可临时使用 Node.js 22 工具链，不修改系统默认版本：

```bash
cd frontend
npm exec --yes --package=node@22 --package=npm@10 -- npm ci
npm exec --yes --package=node@22 --package=npm@10 -- npm run dev
```

浏览器访问 `http://localhost:5173`。开发服务器将 `/api` 转发至 `http://localhost:8080`，
可用 `GATEWAY_URL=http://localhost:8080 npm run dev` 指定网关。
数据为空时展示空状态；服务不可用时明确提示错误，不使用模拟数据冒充真实数据。

```bash
npm test
npm run build
```

构建产物位于 `frontend/dist`；部署时需由 Web 服务器将 `/api` 反向代理到网关。
页面使用 hash 路由，无需配置前端 history 回退。`npm run preview` 只预览构建文件，
不替代生产 Web 服务器的 API 代理配置。

## 安全边界

此配置仅供本地开发。容器端口只绑定 `127.0.0.1`，ES 关闭认证，应用尚未加入认证授权，
并只暴露 Actuator 的 health/info，不展示健康检查细节。
生产部署前必须增加认证、TLS、密钥管理和访问限制，并替换本地 Compose 配置。
不要把 `.env` 或真实密码提交到版本控制。