# 知识库（Knowledge Base）

本目录存放供后续 RAG（检索增强生成）使用的结构化领域知识，当前包含等保 2.0 基线。
知识库是纯文档资产，不参与编译，不随服务启动加载。

## 目录结构

```
knowledge-base/
├── README.md                  # 本文件：文档规范、分块与检索约定
└── mlps/                      # 等保 2.0（GB/T 22239-2019）基线
    ├── 01-physical-environment.md          # 安全物理环境   PE
    ├── 02-communication-network.md         # 安全通信网络   CN
    ├── 03-area-boundary.md                 # 安全区域边界   AB
    ├── 04-computing-environment.md         # 安全计算环境   CE
    ├── 05-management-center.md             # 安全管理中心   MC
    ├── 06-management-system.md             # 安全管理制度   MS
    ├── 07-management-organization.md       # 安全管理机构   MO
    ├── 08-management-personnel.md          # 安全管理人员   MP
    ├── 09-construction-management.md       # 安全建设管理   CM
    └── 10-operation-maintenance.md         # 安全运维管理   OM
```

一层一个文件，共 10 个安全层面、71 条控制项。每层内的控制项顺序与标准一致，
控制项 ID 在整库唯一。

## 文档规范

### 文件头（YAML front matter）

每个文件以 YAML 头开始，字段固定，供检索时做元数据过滤：

```yaml
---
doc_id: mlps-2019-04-computing-environment
title: 等保 2.0 安全计算环境基线
standard: GB/T 22239-2019
layer: 安全计算环境
layer_code: CE
levels: [2, 3, 4]
version: 2026.12
updated: 2026-12-28
tags: [等保2.0, 基线, 安全计算环境, 主机安全]
chunk: heading
---
```

| 字段 | 含义 |
| --- | --- |
| `doc_id` | 全局唯一的文档标识，`mlps-2019-{层序号}-{层英文名}` |
| `standard` | 依据的标准号 |
| `layer` / `layer_code` | 安全层面中文名与两字母缩写 |
| `levels` | 本文件涉及的保护等级，取值 `2`、`3`、`4` |
| `version` | 知识库内容版本，非项目版本 |
| `updated` | 最近一次人工校对日期 |
| `tags` | 检索用关键词，包含层面、对象、技术域 |
| `chunk` | 分块方式，`heading` 表示按 `###` 标题切分 |

### 控制项格式

每条控制项是一个 `###` 小节，固定四段：**要求 / 检查要点 / 整改建议 / 关联数据**，
首行标注适用级别。

```markdown
### CE-01 身份鉴别

**适用级别**：二级 / 三级 / 四级（三级起要求双因素）

**要求**
- ...

**检查要点**
- ...

**整改建议**
- ...

**关联数据**：`weak_passwords`、`brute_force_attacks`
```

控制项 ID 规则：`{层缩写}-{两位序号}`，如 `CE-01`。ID 一经发布不再变更，
后续补充控制项追加序号，避免已入库的向量与旧 ID 错位。

## 分块与检索约定

- **分块边界**：按 `###` 切分，一条控制项即一个 chunk，不再二次切分。单个 chunk
  约 200 至 500 字，符合常见嵌入模型的最佳长度。
- **上下文补全**：入库时应把文件的 `title`、`layer` 与控制项 ID 拼到 chunk 文本前面，
  避免“应定期进行等级测评”这类指代不明的句子失去主语。
- **元数据过滤**：把 front matter 的 `layer_code`、`levels`、`tags` 与控制项 ID
  一并写入向量库的 metadata，支持“只看第三级计算环境”这类先过滤再检索。
- **父文档回填**：命中 chunk 后按 `doc_id` 取回整篇原文，用于生成答案时的上下文扩展。
- **关联数据字段**：指向本项目 PostgreSQL 明细表或告警类型，可把检索结果与主机实际
  不合规数据拼接，形成“基线要求 + 该主机命中情况”的答案。

## 与业务数据的映射

知识库中的控制项可被下列数据佐证或触发。表名均为 PostgreSQL 中由 Hibernate
自动创建的明细表，均以 `host_ip` 关联主机。

| 控制项 | 数据来源 |
| --- | --- |
| `CE-01` 身份鉴别 | `weak_passwords`、`brute_force_attacks`、`illegal_account_logins`、`illegal_ip_logins` |
| `CE-02` 访问控制 | `compliance_baselines`、告警类型 `PRIVILEGE_ESCALATION` |
| `CE-04` 入侵防范 | `high_risk_ports`、`vulnerabilities`、`reverse_shell_detections`、`rootkit_detections` |
| `CE-05` 恶意代码防范 | `malware_findings`、`application_whitelist_violations` |
| `CE-06` 可信验证 / `CE-07` 数据完整性 | `file_integrity_findings` |
| `AB-01` 边界防护 | `illegal_ip_logins`、`external_device_controls`、`microsegmentation_flows` |
| `AB-02` 访问控制 | `microsegmentation_flows`（`policy_name`、`action`） |
| `AB-03` 入侵防范 | `ddos_attack_defenses`、`ping_attack_defenses`、`buffer_overflow_defenses` |
| `AB-05` 安全审计 | Elasticsearch `alerts` 索引 |
| `MC-04` 集中管控 | `alerts` 索引与资源服务 `hosts` 表 |
| `OM-02` 资产管理 | `hosts` 表（`host_group`、`tags`） |
| `OM-05` 漏洞和风险管理 | `vulnerabilities`、`high_risk_ports` |

## 使用注意

- 本目录内容是依据 GB/T 22239-2019 整理的结构化摘要，**不是标准原文**，条款措辞经过
  压缩与改写，便于检索而非逐字比对。正式测评、整改依据与条款号请以标准正式文本为准。
- 二级与四级的差异在控制项内以“三级起”“四级另要求”标注，不单独成文，避免三份内容
  互相矛盾。若后续需要按级别生成独立清单，应从同一份控制项派生，不要复制改写。
- 修改任何文件后同步更新 front matter 的 `version` 与 `updated`，否则检索侧无法判断
  知识是否过期。