-- 大学校园主机自测数据：主机名、分组、标签均按真实校园资产命名与业务归属习惯编写，
-- 全部为物理服务器，操作系统以国产化为主。重复执行不会覆盖已有主机记录。
BEGIN;

ALTER TABLE hosts
    ADD COLUMN IF NOT EXISTS host_group varchar(100),
    ADD COLUMN IF NOT EXISTS tags varchar(2000);

CREATE TEMP TABLE university_host_seed (
    ordinal integer PRIMARY KEY,
    hostname varchar(255) NOT NULL UNIQUE,
    operating_system varchar(100) NOT NULL,
    host_group varchar(100) NOT NULL,
    tags varchar(2000) NOT NULL,
    status varchar(32) NOT NULL
) ON COMMIT DROP;

INSERT INTO university_host_seed VALUES
    (1, 'lms-web01', '银河麒麟高级服务器操作系统 V10 SP3', '在线教学平台', '自测;物理机;生产环境;核心业务;等保三级;Web应用;在线教学', 'ACTIVE'),
    (2, 'lms-db01', '统信服务器操作系统 V20 (1050a)', '在线教学平台', '自测;物理机;生产环境;数据库;PostgreSQL;主从复制;等保三级', 'ACTIVE'),
    (3, 'vod-nginx01', 'openEuler 24.03 LTS', '在线教学平台', '自测;物理机;生产环境;流媒体;课程直播;录播回放;高带宽', 'ACTIVE'),
    (4, 'vlab-gpu01', 'Anolis OS 8.9', '在线教学平台', '自测;物理机;生产环境;虚拟仿真;GPU计算;实验教学;计算节点', 'ACTIVE'),
    (5, 'smartclass-ctrl01', '银河麒麟桌面操作系统 V10 SP1', '在线教学平台', '自测;物理机;维护中;智慧教室;中控主机;多媒体教室', 'MAINTENANCE'),
    (6, 'jwgl-web01', '银河麒麟高级服务器操作系统 V10 SP3', '教务管理系统', '自测;物理机;生产环境;核心业务;等保三级;Web应用;教务管理', 'ACTIVE'),
    (7, 'jwgl-db01', '统信服务器操作系统 V20 (1050a)', '教务管理系统', '自测;物理机;生产环境;数据库;达梦DM8;学籍数据;等保三级', 'ACTIVE'),
    (8, 'xk-web01', 'openEuler 22.03 LTS SP4', '教务管理系统', '自测;物理机;生产环境;选课系统;高并发;Nginx;等保三级', 'ACTIVE'),
    (9, 'pk-sched01', '统信服务器操作系统 V20 (1050a)', '教务管理系统', '自测;物理机;生产环境;智能排课;定时任务;应用服务', 'ACTIVE'),
    (10, 'jwgl-report01', '中标麒麟高级服务器操作系统 V7.0', '教务管理系统', '自测;物理机;生产环境;成绩报表;历史系统;待迁移', 'ACTIVE'),
    (11, 'hpc-login01', 'openEuler 24.03 LTS', '科研计算平台', '自测;物理机;生产环境;高性能计算;登录节点;Slurm;计算集群', 'ACTIVE'),
    (12, 'hpc-mgmt01', 'OpenCloudOS 9.2', '科研计算平台', '自测;物理机;生产环境;作业调度;监控管理;计算集群', 'ACTIVE'),
    (13, 'kyxm-web01', '银河麒麟高级服务器操作系统 V10 SP3', '科研计算平台', '自测;物理机;生产环境;Web应用;科研项目;经费申报;校内服务', 'ACTIVE'),
    (14, 'kyxm-db01', '统信服务器操作系统 V20 (1050a)', '科研计算平台', '自测;物理机;生产环境;数据库;人大金仓;科研成果;重要数据', 'ACTIVE'),
    (15, 'lab-instrument01', 'deepin 23', '科研计算平台', '自测;物理机;生产环境;实验仪器;数据采集;实验室;串口采集', 'ACTIVE'),
    (16, 'ykt-db01', '银河麒麟高级服务器操作系统 V10 SP3', '一卡通平台', '自测;物理机;生产环境;数据库;达梦DM8;一卡通;交易流水;等保三级', 'ACTIVE'),
    (17, 'ykt-app01', '统信服务器操作系统 V20 (1050a)', '一卡通平台', '自测;物理机;生产环境;一卡通;充值消费;应用服务;等保三级', 'ACTIVE'),
    (18, 'mj-ctrl01', '麒麟信安服务器操作系统 V3', '一卡通平台', '自测;物理机;生产环境;门禁系统;物联网;设备接入;校园安防', 'ACTIVE'),
    (19, 'dorm-web01', 'openEuler 22.03 LTS SP4', '一卡通平台', '自测;物理机;生产环境;Web应用;宿舍管理;住宿分配;学生服务', 'ACTIVE'),
    (20, 'energy-col01', 'Anolis OS 8.9', '一卡通平台', '自测;物理机;生产环境;能耗监测;数据采集;物联网;绿色校园', 'ACTIVE'),
    (21, 'tsg-opac01', '统信服务器操作系统 V20 (1050a)', '图书馆系统', '自测;物理机;生产环境;书目检索;OPAC;馆藏数据;核心业务', 'ACTIVE'),
    (22, 'tsg-db01', '银河麒麟高级服务器操作系统 V10 SP3', '图书馆系统', '自测;物理机;生产环境;数据库;达梦DM8;馆藏数据;备份对象', 'ACTIVE'),
    (23, 'tsg-eres01', 'openEuler 24.03 LTS', '图书馆系统', '自测;物理机;生产环境;电子资源;校外访问;反向代理;CARSI', 'ACTIVE'),
    (24, 'tsg-selfcheck01', 'Windows Server 2022', '图书馆系统', '自测;物理机;生产环境;自助借还;设备配套;借阅管理', 'ACTIVE'),
    (25, 'tsg-backup01', 'OpenCloudOS 9.2', '图书馆系统', '自测;物理机;停机备用;备份服务;馆藏数据;灾难恢复', 'INACTIVE'),
    (26, 'xg-web01', '统信服务器操作系统 V20 (1050a)', '学工管理系统', '自测;物理机;生产环境;Web应用;学生管理;个人信息;等保三级', 'ACTIVE'),
    (27, 'zxdk-db01', '银河麒麟高级服务器操作系统 V10 SP3', '学工管理系统', '自测;物理机;生产环境;数据库;人大金仓;奖助学金;敏感数据', 'ACTIVE'),
    (28, 'jy-web01', 'Anolis OS 8.9', '学工管理系统', '自测;物理机;生产环境;Web应用;就业服务;招聘信息;对外服务', 'ACTIVE'),
    (29, 'xlzx-app01', '统信服务器操作系统 V20 (1050a)', '学工管理系统', '自测;物理机;生产环境;心理咨询;预约系统;敏感数据;受限访问', 'ACTIVE'),
    (30, 'yx-report01', 'openEuler 24.03 LTS', '学工管理系统', '自测;物理机;生产环境;迎新系统;报到服务;高并发;移动端', 'ACTIVE'),
    (31, 'cwc-account01', 'Windows Server 2019', '财务管理系统', '自测;物理机;生产环境;财务核算;核心业务;受限访问;历史系统', 'ACTIVE'),
    (32, 'cwc-pay-db01', '银河麒麟高级服务器操作系统 V10 SP3', '财务管理系统', '自测;物理机;生产环境;数据库;达梦DM8;学费缴纳;支付对账', 'ACTIVE'),
    (33, 'cwc-budget01', 'openEuler 22.03 LTS SP4', '财务管理系统', '自测;物理机;生产环境;Web应用;预算管理;经费管理;校内服务', 'ACTIVE'),
    (34, 'cwc-bx01', '统信服务器操作系统 V20 (1050a)', '财务管理系统', '自测;物理机;生产环境;网上报销;审批流程;票据管理', 'ACTIVE'),
    (35, 'cwc-audit01', '中标麒麟高级服务器操作系统 V7.0', '财务管理系统', '自测;物理机;维护中;审计分析;报表服务;只读查询;受限访问', 'MAINTENANCE'),
    (36, 'rsc-web01', '统信服务器操作系统 V20 (1050a)', '人事管理系统', '自测;物理机;生产环境;Web应用;人事管理;教职工信息;等保三级', 'ACTIVE'),
    (37, 'rsc-salary-db01', '银河麒麟高级服务器操作系统 V10 SP3', '人事管理系统', '自测;物理机;生产环境;数据库;达梦DM8;薪酬管理;敏感数据', 'ACTIVE'),
    (38, 'kq-col01', '中科方德服务器操作系统 V7.0', '人事管理系统', '自测;物理机;生产环境;考勤管理;设备接入;应用服务', 'ACTIVE'),
    (39, 'rsc-zp01', 'Anolis OS 8.9', '人事管理系统', '自测;物理机;生产环境;Web应用;人才招聘;材料审核;对外服务', 'ACTIVE'),
    (40, 'rsc-archive01', '银河麒麟高级服务器操作系统 V10 SP3', '人事管理系统', '自测;物理机;生产环境;档案管理;文件存储;长期保留;备份对象', 'ACTIVE'),
    (41, 'net-dns01', 'openEuler 24.03 LTS', '校园网络', '自测;物理机;生产环境;DNS;域名解析;基础网络;核心基础设施', 'ACTIVE'),
    (42, 'net-dhcp01', '统信服务器操作系统 V20 (1050a)', '校园网络', '自测;物理机;生产环境;DHCP;地址分配;基础网络;校园接入', 'ACTIVE'),
    (43, 'net-nms01', 'OpenCloudOS 9.2', '校园网络', '自测;物理机;生产环境;网络监控;SNMP;指标采集;可观测性', 'ACTIVE'),
    (44, 'net-syslog01', 'Anolis OS 8.9', '校园网络', '自测;物理机;生产环境;日志管理;Syslog;安全审计;集中存储', 'ACTIVE'),
    (45, 'net-jump01', '银河麒麟高级服务器操作系统 V10 SP2', '校园网络', '自测;物理机;维护中;堡垒机;运维审计;访问控制;管理入口', 'MAINTENANCE'),
    (46, 'sso-cas01', '统信服务器操作系统 V20 (1050a)', '公共服务平台', '自测;物理机;生产环境;统一认证;单点登录;身份管理;等保三级', 'ACTIVE'),
    (47, 'data-db01', '银河麒麟高级服务器操作系统 V10 SP3', '公共服务平台', '自测;物理机;生产环境;数据库;达梦DM8;数据中台;共享数据', 'ACTIVE'),
    (48, 'mq-rocketmq01', 'openEuler 24.03 LTS', '公共服务平台', '自测;物理机;生产环境;消息队列;RocketMQ;异步任务;中间件', 'ACTIVE'),
    (49, 'apigw-node02', 'Anolis OS 8.9', '公共服务平台', '自测;物理机;停机备用;API网关;服务注册;微服务;备用节点', 'INACTIVE'),
    (50, 'portal-web01', '银河麒麟高级服务器操作系统 V10 SP3', '公共服务平台', '自测;物理机;生产环境;Web应用;校园门户;对外服务;访问入口', 'ACTIVE');

INSERT INTO hosts (
    id, hostname, ip_address, operating_system, status,
    host_group, tags, created_at, updated_at
)
SELECT
    md5('university-selftest:' || hostname)::uuid,
    hostname,
    '10.20.' || (10 + (ordinal - 1) / 5) || '.' || (11 + (ordinal - 1) % 5),
    operating_system,
    status,
    host_group,
    tags,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
FROM university_host_seed
ORDER BY ordinal
ON CONFLICT (hostname) DO NOTHING;

-- 同名记录与期望清单不一致时整体回滚，避免留下半套数据。
DO $$
BEGIN
    IF (SELECT count(*) FROM university_host_seed) <> 50
        OR (SELECT count(*)
            FROM hosts h JOIN university_host_seed s USING (hostname)
            WHERE h.operating_system = s.operating_system
                AND h.host_group = s.host_group
                AND h.tags = s.tags
                AND h.status = s.status
                AND h.ip_address = '10.20.' || (10 + (s.ordinal - 1) / 5)
                    || '.' || (11 + (s.ordinal - 1) % 5)) <> 50 THEN
        RAISE EXCEPTION 'Expected 50 matching university self-test hosts; no changes committed';
    END IF;
END
$$;

SELECT h.host_group, count(*) AS host_count
FROM hosts h JOIN university_host_seed s USING (hostname)
GROUP BY h.host_group
ORDER BY h.host_group;

COMMIT;