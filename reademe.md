# Agent Study 项目框架

基于 Java 25 (LTS)、Maven、Spring Boot 3.5.16 和 Spring Cloud 2025.0.3。
包含基础设施、模块骨架、主机资源管理服务、只读告警查询服务，以及合规管理、主机防御和微隔离告警写入服务。

## 模块

| 模块 | 作用 | 默认端口 |
| --- | --- | --- |
| [gateway](./gateway) | Spring Cloud Gateway WebFlux；静态路由，不依赖注册中心 | 8080 |
| [resource-service](./resource-service) | 主机资源管理 REST API；PostgreSQL（Hibernate 自动建表） | 8082 |
| [alert-service](./alert-service) | 只读告警查询 REST API；Elasticsearch | 8083 |
| [compliance-management-service](./compliance-management-service) | 合规管理告警写入 REST API；写入 Elasticsearch，不合规明细持久化到 PostgreSQL | 8084 |
| [host-defense-service](./host-defense-service) | 主机防御告警写入 REST API；写入 Elasticsearch，入侵防御与主动防御明细持久化到 PostgreSQL | 8085 |
| [microsegmentation-service](./microsegmentation-service) | 微隔离告警写入 REST API；只写入 Elasticsearch，不执行其他操作 | 8086 |
| [service](./service) | Spring MVC 业务服务；JPA/PostgreSQL、Elasticsearch、Redis | 8081 |
| [common](./common) | 共享契约及 Elasticsearch Java 客户端读写工具 | 无 |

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
Elasticsearch、Redis；合规管理服务与主机防御服务的 readiness 检查 PostgreSQL 和 Elasticsearch；
告警服务的 readiness 检查 Elasticsearch；liveness 仅反映应用自身存活，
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

不传 `q` 时按分页返回全部告警；传入 `q` 时使用 Elasticsearch `simple_query_string`
在索引字段中搜索。每页最多 100 条，分页范围受 Elasticsearch 默认 10,000 条结果窗口限制。

## 合规管理告警写入 API

合规管理服务只接收外部提交的告警并写入 Elasticsearch，默认写入 `alerts` 索引
（`ALERTS_INDEX`，为兼容既有告警数据，文档 `category` 保持为 `INTRUSION`），告警查询服务可直接查询。当前支持的类型包括
`BRUTE_FORCE`、`PORT_SCAN`、`MALWARE`、`PRIVILEGE_ESCALATION`、`WEB_ATTACK`、
`ABNORMAL_LOGIN`、`DATA_EXFILTRATION`、`OTHER`；级别为 `LOW`、`MEDIUM`、`HIGH`、`CRITICAL`。

```bash
# 保留现有 API 路径，以兼容已接入的调用方。
curl -X POST http://localhost:8080/api/intrusion-alerts \
  -H 'Content-Type: application/json' \
  -d '{"type":"BRUTE_FORCE","severity":"HIGH","title":"SSH brute force","hostname":"worker-01","sourceIp":"198.51.100.8","details":{"attempts":20}}'
```

成功返回 `201` 及 `{id,index}`：`id` 为写入的文档 ID，`index` 为目标索引。调用方无需关心文档落在哪个存储。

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

## 微隔离告警写入 API

微隔离服务只接收调用方提供的告警并写入 Elasticsearch 的 `alerts` 索引
（`category` 为 `MICROSEGMENTATION`）；不执行检测、策略判定、网络隔离或其他操作。
告警类型包括 `POLICY_VIOLATION`、`UNAUTHORIZED_CONNECTION`、`LATERAL_MOVEMENT`、
`TRAFFIC_BLOCKED`、`POLICY_MISMATCH`、`OTHER`；级别为 `LOW`、`MEDIUM`、`HIGH`、`CRITICAL`。

```bash
curl -X POST http://localhost:8080/api/microsegmentation-alerts \
  -H 'Content-Type: application/json' \
  -d '{"type":"POLICY_VIOLATION","severity":"HIGH","title":"Unexpected service connection","hostname":"worker-01","sourceIp":"192.0.2.10","destinationIp":"198.51.100.20","protocol":"TCP","destinationPort":5432,"policyName":"deny-db-access","details":{"externalEventId":"evt-123"}}'
```

成功返回 `201` 及 `{id,index}`；`type`、`severity`、`title` 为必填字段，其余告警元数据可选。

## 主机防御告警写入 API

主机防御服务只接收外部提交的告警并写入 `alerts` 索引
（为兼容既有告警数据，文档 `category` 保持为 `VULNERABILITY`）。类型包括 `OS`、`SOFTWARE`、`WEB_APP`、
`CONFIGURATION`、`WEAK_PASSWORD`、`OTHER`；级别同合规管理告警；可选字段 `cveId`
（如 `CVE-2024-12345`）、`cvssScore`（0–10）、`affectedComponent`、`fixSuggestion`、`discoveredAt`。

```bash
# 保留现有 API 路径，以兼容已接入的调用方。
curl -X POST http://localhost:8080/api/vulnerability-alerts \
  -H 'Content-Type: application/json' \
  -d '{"type":"SOFTWARE","severity":"CRITICAL","title":"OpenSSH RCE","cveId":"CVE-2024-6387","cvssScore":8.1,"hostname":"worker-01","affectedComponent":"openssh 9.2","fixSuggestion":"升级到 9.8"}'
```

成功返回 `201` 及 `{id,index}`。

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

## 主机资源 API

资源服务提供主机信息的创建、查询、更新和删除接口；主机记录包含主机名、IP 地址、
操作系统、状态及创建/更新时间。主机名唯一，表结构由 Hibernate 在启动时自动创建，
并在实体字段变化后自动同步到数据库。

```http
GET    /api/hosts
GET    /api/hosts/{id}
POST   /api/hosts
PUT    /api/hosts/{id}
DELETE /api/hosts/{id}
```

创建主机示例：

```bash
curl -X POST http://localhost:8080/api/hosts \
  -H 'Content-Type: application/json' \
  -d '{"hostname":"worker-01","ipAddress":"192.0.2.10","operatingSystem":"Linux","status":"ACTIVE"}'
```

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
上游连接故障由网关返回错误，不会伪造写入成功。原有 `/api/*-alerts` 接口保持兼容。

模拟器只依赖 Bash 和 curl，不直接访问 ES。先启动网关及上述三个服务，并确保 ES 可用：

```bash
# 预览数据，不发出请求。
bash scripts/simulate-alerts.sh --dry-run --count 3 --interval 0
# 默认每秒一条，轮流发送三类告警，最多 30 条或 60 秒。
bash scripts/simulate-alerts.sh
# 仅向微隔离服务发送，最长运行 120 秒。
bash scripts/simulate-alerts.sh --category microsegmentation --count 50 --interval 2 --duration 120
```

用 `--base-url` 指定测试网关，`--timeout` 设置单次请求超时，`--help` 查看参数。
时长限制决定是否开始下一条请求；已开始的请求最多还会运行到单次超时。
请求失败不重试；输出错误响应与统计，发生失败时退出码为 `1`，Ctrl+C 停止为 `130`。
每批数据携带 `details.testData=true`、`details.testBatchId` 和 `details.sequence`，
可在告警查询中按批次标识搜索。只在测试环境运行，脚本不删除数据或执行隔离操作。

- 在 `com.agentstudy.service` 下添加 controller、业务 service、JPA entity/repository，
  以及需要的 Elasticsearch document/repository；自动扫描范围为该包及子包。
- 主机资源接口与实体位于 `com.agentstudy.resource.host`，后续资源类型可在该服务内扩展。
- 告警查询接口位于 `com.agentstudy.alert`；告警索引数据由写入服务负责维护。
- Redis 可使用 Spring 自动配置的 `StringRedisTemplate`；暂不启用 Redis Repository。
- 公共契约放在 `com.agentstudy.common`；如果以后添加 Spring 组件，应显式导入或配置扫描。
- 后续有服务拆分需求时再引入注册中心、配置中心或服务间调用组件。

## 安全边界

此配置仅供本地开发。容器端口只绑定 `127.0.0.1`，ES 关闭认证，应用尚未加入认证授权，
并只暴露 Actuator 的 health/info，不展示健康检查细节。
生产部署前必须增加认证、TLS、密钥管理和访问限制，并替换本地 Compose 配置。
不要把 `.env` 或真实密码提交到版本控制。