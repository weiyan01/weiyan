package com.agentstudy.hostdefense.finding;

import com.agentstudy.common.finding.HostFindingItem;

/** 主机防御只读查询的十二类明细表白名单。 */
public enum HostDefenseItem implements HostFindingItem {
    BRUTE_FORCE("暴力破解", "brute_force_attacks"),
    ILLEGAL_IP_LOGIN("非法 IP 登录", "illegal_ip_logins"),
    ILLEGAL_ACCOUNT_LOGIN("非法账号登录", "illegal_account_logins"),
    REVERSE_SHELL("反弹 Shell", "reverse_shell_detections"),
    ROOTKIT("Rootkit 检测", "rootkit_detections"),
    DDOS("DDoS 攻击", "ddos_attack_defenses"),
    APPLICATION_WHITELIST("应用白名单", "application_whitelist_violations"),
    EXTERNAL_DEVICE("外设管控", "external_device_controls"),
    PING_ATTACK("Ping 攻击", "ping_attack_defenses"),
    BUFFER_OVERFLOW("缓冲区溢出", "buffer_overflow_defenses"),
    DISK_FORMAT("磁盘格式化", "disk_format_blocks"),
    PROCESS_PROTECTION("进程保护", "process_protection_events");

    private final String label;
    private final String tableName;

    HostDefenseItem(String label, String tableName) {
        this.label = label;
        this.tableName = tableName;
    }

    public String getLabel() {
        return label;
    }

    public String getTableName() {
        return tableName;
    }
}
