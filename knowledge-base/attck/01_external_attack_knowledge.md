---
doc_id: KB-EXT-001
source_type: external_authoritative
knowledge_version: 2026.12-demo
updated_at: 2026-12-28
sensitivity: public
allowed_roles: [security_ops, agent_readonly]
---

# 外部权威知识库（ATT&CK / LOLBAS / Sigma / CVE 摘要）

> 说明：以下为 RAG 入库用摘要，不是官方全文；正式环境应使用 mitreattack-python 加载官方 STIX 数据，并记录 knowledge_version。

## 1. MITRE ATT&CK 条目

| chunk_id | attack_id | name | tactics | description_summary | detection_summary | mitigation_summary | platforms | version |
|---|---|---|---|---|---|---|---|---|
| ATT-001 | T1059.001 | PowerShell | Execution | 攻击者可能使用 PowerShell 执行命令、脚本和下载载荷。合法管理脚本与恶意编码命令需结合父进程、命令行和资产角色判断。 | 监控 powershell.exe 的异常父进程、编码命令行、外联行为。 | 限制 PowerShell 使用、启用脚本块日志、应用白名单。 | Windows | v15.1-demo |
| ATT-002 | T1059.003 | Windows Command Shell | Execution | 通过 cmd.exe 执行命令，常与批处理、计划任务、远程执行结合。 | 监控 cmd.exe 异常子进程、长命令行、网络工具调用。 | 命令解释器白名单、限制交互式登录。 | Windows | v15.1-demo |
| ATT-003 | T1071.001 | Web Protocols | Command and Control | 使用 HTTP/HTTPS 进行 C2 通信，流量可能伪装为正常 Web 访问。 | 结合域名信誉、周期性 beacon、异常 User-Agent 和主机角色判断。 | 出站代理、域名白名单、TLS 检查。 | Windows/Linux/macOS | v15.1-demo |
| ATT-004 | T1021.002 | SMB/Windows Admin Shares | Lateral Movement | 利用 SMB 和管理共享进行横向移动，常伴随 PsExec 类远程执行。 | 监控主机间 445 连接、管理共享访问、异常服务创建。 | 微隔离限制 445、禁用不必要管理共享、最小权限。 | Windows | v15.1-demo |
| ATT-005 | T1055 | Process Injection | Defense Evasion/Privilege Escalation | 将代码注入其他进程以隐藏执行或提权。 | 监控异常内存分配、远程线程、进程访问权限。 | 内核行为监控、EDR、限制调试权限。 | Windows/Linux | v15.1-demo |
| ATT-006 | T1486 | Data Encrypted for Impact | Impact | 加密数据以勒索或破坏业务。 | 监控批量文件改写、异常加密扩展名、备份删除。 | 离线备份、白名单、微隔离、蜜罐诱捕。 | Windows/Linux/ESXi | v15.1-demo |
| ATT-007 | T1110 | Brute Force | Credential Access | 对账号进行口令猜测或喷洒。 | 监控短时间内多账号失败登录、来源主机异常。 | 锁定策略、MFA、限制管理端口。 | Windows/Linux | v15.1-demo |
| ATT-008 | T1078 | Valid Accounts | Initial Access/Persistence/Privilege Escalation | 使用合法账号访问，行为可能看似正常。 | 结合登录地点、时间、主机角色、操作序列判断。 | 最小权限、账号审计、异常登录检测。 | Windows/Linux/云 | v15.1-demo |

## 2. LOLBAS 条目

| chunk_id | binary | legitimate_use | abuse_case | detection_hint | source |
|---|---|---|---|---|---|
| LOL-001 | certutil.exe | 管理证书、下载证书链、校验文件 | 下载恶意载荷、解码 Base64、绕过应用控制 | 监控 certutil -urlcache/-decode 与异常外联 | LOLBAS-demo |
| LOL-002 | curl.exe | HTTP 请求、下载文件、调试接口 | 下载载荷、外联 C2、探测内网 | Web 服务器 nginx 子进程调用 curl 外联需结合资产角色 | LOLBAS-demo |
| LOL-003 | powershell.exe | 管理脚本、自动化任务 | 编码命令、下载执行、横向移动 | 监控 -enc、-w hidden、异常父进程 | LOLBAS-demo |
| LOL-004 | wmic.exe | WMI 查询、系统管理 | 远程执行、进程创建、持久化 | 监控 wmic process call create、远程节点参数 | LOLBAS-demo |
| LOL-005 | rundll32.exe | 加载 DLL、执行系统功能 | 加载恶意 DLL、绕过白名单 | 监控异常 DLL 路径、网络外联 | LOLBAS-demo |

## 3. Sigma 规则摘要

| chunk_id | rule_id | title | logsource | detection_summary | false_positives |
|---|---|---|---|---|---|
| SIG-001 | sigma-demo-001 | Suspicious PowerShell Encoded Command | Windows PowerShell | powershell.exe 命令行含 -enc/-encodedcommand 且父进程异常 | 管理脚本、安装程序 |
| SIG-002 | sigma-demo-002 | Certutil Download | Windows Process Creation | certutil.exe 使用 -urlcache 或 -decode | 证书管理、软件部署 |
| SIG-003 | sigma-demo-003 | SMB Admin Share Access | Windows Security/Network | 445 连接伴随管理共享访问和远程服务创建 | 运维批量管理、备份 |
| SIG-004 | sigma-demo-004 | Reverse Shell Process Tree | Linux/Windows Process | shell 进程父进程为 Web 服务且存在外联 | 运维远程排障 |

## 4. CVE/NVD 摘要（模拟）

| chunk_id | cve_id | product | cvss | summary | affected_asset_tag | remediation |
|---|---|---|---|---|---|---|
| CVE-DEMO-001 | CVE-示例-0001 | ERP 中间件 | 9.8 | 远程代码执行，需优先验证暴露面 | erp-server | 补丁/虚拟补丁/WAF/端口收敛 |
| CVE-DEMO-002 | CVE-示例-0002 | 工控组态软件 | 8.1 | 未授权配置读取 | dcs-engineering | 厂商补丁、微隔离、限制管理网访问 |

## 5. 威胁情报摘要（MISP Galaxy 风格）

| chunk_id | entity | type | summary | 使用方式 |
|---|---|---|---|---|
| TI-001 | 示例勒索组织A | threat-actor | 常利用合法远程工具和 SMB 横向，优先攻击备份主机 | 仅作语义参照，不替代本地证据 |
| TI-002 | 示例工具B | tool | 常用于 LotL 下载和执行 | 与 LOLBAS/Sigma 交叉验证 |