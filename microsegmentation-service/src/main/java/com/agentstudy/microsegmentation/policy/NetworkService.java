package com.agentstudy.microsegmentation.policy;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** 常用服务名目录：把策略中的服务名解析为标准端口，支持大小写与常见别名。 */
public enum NetworkService {
    HTTP(80, "www"),
    HTTPS(443, "ssl", "tls"),
    SSH(22, "scp", "sftp"),
    TELNET(23),
    SMTP(25, "mail"),
    DNS(53, "domain"),
    NTP(123),
    SNMP(161),
    LDAP(389),
    LDAPS(636),
    SMB(445, "cifs"),
    SYSLOG(514, "rsyslog"),
    RDP(3389, "mstsc"),
    VNC(5900),
    MYSQL(3306),
    POSTGRESQL(5432, "postgres", "pgsql"),
    ORACLE(1521),
    REDIS(6379),
    ELASTICSEARCH(9200, "es"),
    ROCKETMQ(9876, "namesrv"),
    DAMENG(5236, "dm", "dm8", "达梦"),
    KINGBASE(54321, "kingbasees", "人大金仓"),
    ZABBIX(10051);

    private static final Map<String, NetworkService> ALIASES = buildAliases();

    private final int port;

    private final String[] aliases;

    NetworkService(int port, String... aliases) {
        this.port = port;
        this.aliases = aliases;
    }

    /** 解析服务名，未收录的名称返回空，由调用方转换为 HTTP 400。 */
    public static Optional<NetworkService> resolve(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(ALIASES.get(name.trim().toLowerCase(Locale.ROOT)));
    }

    private static Map<String, NetworkService> buildAliases() {
        Map<String, NetworkService> aliases = new HashMap<>();
        for (NetworkService service : values()) {
            aliases.put(service.name().toLowerCase(Locale.ROOT), service);
            for (String alias : service.aliases) {
                aliases.put(alias, service);
            }
        }
        return Map.copyOf(aliases);
    }

    /** 服务对应的标准端口。 */
    public int port() {
        return port;
    }
}