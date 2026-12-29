-- 微隔离策略自测数据：覆盖 22/23/53/80/123/161/443/445/1521/3306/3389/5236/5432/
-- 6379/6514/8443/9200/10911/54321 等常见端口，黑白名单、IP 与分组端点、时间段、
-- 访问频次、启用与停用状态均有覆盖。重复执行不会覆盖已有策略记录。
BEGIN;

-- 分组端点以主机清单中的实际分组名为准：脚本优先取 hosts 表中该网段的分组名，
-- 主机清单尚未写入或分组为空时回退到规范名称，保证策略与主机数据始终一致。
CREATE TEMP TABLE policy_group_alias (
    subnet varchar(16) PRIMARY KEY,
    canonical_name varchar(100) NOT NULL,
    resolved_name varchar(100) NOT NULL
) ON COMMIT DROP;

INSERT INTO policy_group_alias (subnet, canonical_name, resolved_name) VALUES
    ('10.20.10', '在线教学平台', '在线教学平台'),
    ('10.20.11', '教务管理系统', '教务管理系统'),
    ('10.20.12', '科研计算平台', '科研计算平台'),
    ('10.20.13', '一卡通平台', '一卡通平台'),
    ('10.20.14', '图书馆系统', '图书馆系统'),
    ('10.20.15', '学工管理系统', '学工管理系统'),
    ('10.20.16', '财务管理系统', '财务管理系统'),
    ('10.20.17', '人事管理系统', '人事管理系统'),
    ('10.20.18', '校园网络', '校园网络'),
    ('10.20.19', '公共服务平台', '公共服务平台');

UPDATE policy_group_alias a
SET resolved_name = coalesce(
        (SELECT h.host_group
         FROM hosts h
         WHERE h.ip_address LIKE a.subnet || '.%' AND h.host_group IS NOT NULL
         ORDER BY h.hostname
         LIMIT 1),
        a.canonical_name);

CREATE TEMP TABLE microsegmentation_policy_seed (
    ordinal integer PRIMARY KEY,
    name varchar(100) NOT NULL UNIQUE,
    policy_type varchar(16) NOT NULL,
    source_type varchar(16) NOT NULL,
    source_value varchar(100) NOT NULL,
    destination_type varchar(16) NOT NULL,
    destination_value varchar(100) NOT NULL,
    service_name varchar(64),
    destination_port integer,
    active_from time,
    active_to time,
    frequency_limit integer,
    frequency_window_seconds integer,
    enabled boolean NOT NULL,
    description varchar(1000) NOT NULL
) ON COMMIT DROP;

INSERT INTO microsegmentation_policy_seed VALUES
    (1, 'deny-teaching-academic-mysql', 'BLACKLIST', 'GROUP', '在线教学平台', 'GROUP', '教务管理系统',
     NULL, 3306, NULL, NULL, NULL, NULL, true,
     '教学平台主机禁止直接访问教务 MySQL 3306 端口'),
    (2, 'deny-student-affairs-finance-rdp', 'BLACKLIST', 'GROUP', '学工管理系统', 'GROUP', '财务管理系统',
     'RDP', NULL, NULL, NULL, NULL, NULL, true,
     '学工主机禁止远程桌面连接财务系统 3389 端口'),
    (3, 'deny-public-network-telnet', 'BLACKLIST', 'GROUP', '公共服务平台', 'GROUP', '校园网络',
     'TELNET', NULL, NULL, NULL, NULL, NULL, true,
     '公共平台禁止使用明文 Telnet 23 登录网络设备'),
    (4, 'deny-teaching-network-ssh-night', 'BLACKLIST', 'GROUP', '在线教学平台', 'GROUP', '校园网络',
     'SSH', NULL, '22:00', '06:00', NULL, NULL, true,
     '教学平台夜间 22:00 至次日 06:00 禁止 SSH 22 登录网络设备'),
    (5, 'deny-research-personnel-smb', 'BLACKLIST', 'GROUP', '科研计算平台', 'GROUP', '人事管理系统',
     'SMB', NULL, NULL, NULL, NULL, NULL, true,
     '科研主机禁止通过 SMB 445 访问人事共享目录'),
    (6, 'deny-academic-shared-redis', 'BLACKLIST', 'IP', '10.20.11.13', 'IP', '10.20.19.12',
     'REDIS', NULL, NULL, NULL, NULL, NULL, true,
     '选课服务禁止直连公共平台共享缓存 Redis 6379'),
    (7, 'deny-personnel-archive-smb', 'BLACKLIST', 'IP', '10.20.17.11', 'IP', '10.20.17.15',
     'SMB', NULL, NULL, NULL, NULL, NULL, true,
     '人事服务禁止横向访问档案共享 445 端口'),
    (8, 'deny-classroom-rdp-inbound', 'BLACKLIST', 'IP', '203.0.113.30', 'IP', '10.20.10.15',
     'RDP', NULL, NULL, NULL, NULL, NULL, true,
     '禁止互联网地址 203.0.113.30 远程桌面 3389 访问智慧教室中控主机'),
    (9, 'deny-gateway-broker-10911', 'BLACKLIST', 'IP', '10.20.19.14', 'IP', '10.20.19.13',
     NULL, 10911, NULL, NULL, NULL, NULL, true,
     'API 网关禁止直连消息队列 10911 端口'),
    (10, 'deny-library-telnet-legacy', 'BLACKLIST', 'GROUP', '图书馆系统', 'GROUP', '校园网络',
     'TELNET', NULL, NULL, NULL, NULL, NULL, false,
     '图书馆旧系统 Telnet 23 明文登录策略，迁移完成后重新启用'),
    (11, 'allow-teaching-academic-https', 'WHITELIST', 'GROUP', '在线教学平台', 'GROUP', '教务管理系统',
     'HTTPS', NULL, '08:00', '18:00', 600, 3600, true,
     '教学平台仅在工作时段 08:00 至 18:00 允许 HTTPS 443 访问教务系统，每小时最多 600 次'),
    (12, 'allow-teaching-web-db', 'WHITELIST', 'IP', '10.20.10.11', 'IP', '10.20.10.12',
     'POSTGRESQL', NULL, NULL, NULL, 60, 60, true,
     '教学 Web 应用访问 PostgreSQL 5432，每分钟最多 60 次'),
    (13, 'allow-academic-dameng', 'WHITELIST', 'IP', '10.20.11.11', 'IP', '10.20.11.12',
     'DAMENG', NULL, NULL, NULL, 120, 60, true,
     '教务 Web 应用访问达梦 5236，每分钟最多 120 次'),
    (14, 'allow-academic-dns', 'WHITELIST', 'GROUP', '教务管理系统', 'GROUP', '校园网络',
     'DNS', NULL, NULL, NULL, 3000, 60, true,
     '教务系统向校园 DNS 查询 53 端口，每分钟最多 3000 次'),
    (15, 'allow-research-kingbase', 'WHITELIST', 'IP', '10.20.12.13', 'IP', '10.20.12.14',
     'KINGBASE', NULL, NULL, NULL, 120, 60, true,
     '科研项目服务访问人大金仓 54321，每分钟最多 120 次'),
    (16, 'allow-network-snmp-monitor', 'WHITELIST', 'IP', '10.20.18.13', 'IP', '10.20.18.11',
     'SNMP', NULL, NULL, NULL, 600, 60, true,
     '网络监控向 DNS 主机采集 SNMP 161，每分钟最多 600 次'),
    (17, 'allow-audit-syslog-tls', 'WHITELIST', 'IP', '10.20.19.13', 'IP', '10.20.18.14',
     NULL, 6514, NULL, NULL, 600, 60, true,
     '消息队列向日志服务器转发 6514 加密 Syslog，每分钟最多 600 条'),
    (18, 'allow-portal-ingress-https', 'WHITELIST', 'IP', '198.51.100.23', 'IP', '10.20.19.15',
     'HTTPS', NULL, NULL, NULL, 1200, 60, true,
     '校园门户对外 HTTPS 443 入口，每分钟最多 1200 次'),
    (19, 'allow-library-proxy-8443', 'WHITELIST', 'IP', '203.0.113.26', 'IP', '10.20.14.13',
     NULL, 8443, NULL, NULL, 600, 60, true,
     '图书馆电子资源反向代理 8443 入口，每分钟最多 600 次'),
    (20, 'allow-network-es-indexing', 'WHITELIST', 'GROUP', '校园网络', 'GROUP', '公共服务平台',
     'ELASTICSEARCH', NULL, NULL, NULL, 500, 60, true,
     '日志服务器向 Elasticsearch 9200 写入索引，每分钟最多 500 次'),
    (21, 'allow-campus-portal-http', 'WHITELIST', 'IP', '203.0.113.24', 'IP', '10.20.15.13',
     'HTTP', NULL, NULL, NULL, 1200, 60, true,
     '就业服务对外 HTTP 80 入口，每分钟最多 1200 次'),
    (22, 'allow-research-ntp', 'WHITELIST', 'GROUP', '科研计算平台', 'GROUP', '校园网络',
     'NTP', NULL, NULL, NULL, 120, 60, true,
     '计算节点向校园 NTP 同步 123 端口，每分钟最多 120 次'),
    (23, 'allow-finance-account-dameng', 'WHITELIST', 'IP', '10.20.16.11', 'IP', '10.20.16.12',
     'DAMENG', NULL, NULL, NULL, 60, 60, false,
     '财务核算访问达梦 5236 策略，对账窗口期启用'),
    (24, 'deny-finance-oracle-cross', 'BLACKLIST', 'GROUP', '财务管理系统', 'GROUP', '科研计算平台',
     'ORACLE', NULL, NULL, NULL, NULL, NULL, false,
     '财务系统禁止访问科研 Oracle 1521，审计整改期间暂停启用');

INSERT INTO microsegmentation_policies (
    id, name, policy_type, source_type, source_value, destination_type, destination_value,
    service_name, destination_port, active_from, active_to,
    frequency_limit, frequency_window_seconds, enabled, description, created_at, updated_at
)
SELECT
    md5('university-policy-selftest:' || s.name)::uuid,
    s.name,
    s.policy_type,
    s.source_type,
    coalesce((SELECT a.resolved_name FROM policy_group_alias a
              WHERE a.canonical_name = s.source_value), s.source_value),
    s.destination_type,
    coalesce((SELECT a.resolved_name FROM policy_group_alias a
              WHERE a.canonical_name = s.destination_value), s.destination_value),
    s.service_name,
    s.destination_port,
    s.active_from,
    s.active_to,
    s.frequency_limit,
    s.frequency_window_seconds,
    s.enabled,
    s.description,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
FROM microsegmentation_policy_seed s
ORDER BY s.ordinal
ON CONFLICT (name) DO NOTHING;

-- 任一策略缺失或分组端点无法对应主机清单时整体回滚，避免留下半套策略。
DO $$
DECLARE
    expected_count constant integer := 24;
    seeded_count integer;
    unresolved_count integer;
BEGIN
    SELECT count(*) INTO seeded_count
    FROM microsegmentation_policies p
    JOIN microsegmentation_policy_seed s ON s.name = p.name;

    IF seeded_count <> expected_count THEN
        RAISE EXCEPTION 'Expected % self-test policies, found %', expected_count, seeded_count;
    END IF;

    IF EXISTS (SELECT 1 FROM hosts WHERE host_group IS NOT NULL) THEN
        SELECT count(*) INTO unresolved_count
        FROM microsegmentation_policies p
        WHERE p.name IN (SELECT s.name FROM microsegmentation_policy_seed s)
            AND ((p.source_type = 'GROUP'
                    AND p.source_value NOT IN (SELECT host_group FROM hosts WHERE host_group IS NOT NULL))
                OR (p.destination_type = 'GROUP'
                    AND p.destination_value NOT IN (SELECT host_group FROM hosts WHERE host_group IS NOT NULL)));

        IF unresolved_count <> 0 THEN
            RAISE EXCEPTION 'Found % policies whose group endpoint is not present in hosts.host_group',
                unresolved_count;
        END IF;
    END IF;
END
$$;

SELECT p.policy_type, count(*) AS policy_count, count(*) FILTER (WHERE p.enabled) AS enabled_count
FROM microsegmentation_policies p
WHERE p.name IN (SELECT s.name FROM microsegmentation_policy_seed s)
GROUP BY p.policy_type
ORDER BY p.policy_type;

COMMIT;
