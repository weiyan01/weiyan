#!/usr/bin/env node
'use strict';

const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const net = require('net');
const http = require('http');
const https = require('https');

const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const defaults = {
    baseUrl: 'http://127.0.0.1:8080', refreshInterval: 60, complianceInterval: 300,
    defenseInterval: 60, flowInterval: 5, flowCount: 3, timeout: 5,
    once: false, dryRun: false,
};
const numericOptions = {
    '--refresh-interval': 'refreshInterval', '--compliance-interval': 'complianceInterval',
    '--defense-interval': 'defenseInterval', '--flow-interval': 'flowInterval',
    '--flow-count': 'flowCount', '--timeout': 'timeout',
};

function options(args) {
    const result = { ...defaults };
    for (let i = 0; i < args.length; i++) {
        const name = args[i];
        if (name === '--once') result.once = true;
        else if (name === '--dry-run') result.dryRun = result.once = true;
        else if (name === '--check-options') result.checkOptions = true;
        else if (name === '--help') result.help = true;
        else if (name === '--base-url' || numericOptions[name]) {
            if (++i >= args.length) throw new Error(`Missing value for ${name}`);
            if (name === '--base-url') result.baseUrl = args[i];
            else {
                if (!/^[1-9][0-9]{0,4}$/.test(args[i])) throw new Error(`${name} must be an integer from 1 to 86400`);
                const value = Number(args[i]);
                if (value > 86400 || (name === '--flow-count' && value > 100)
                        || (name === '--timeout' && value > 30)) throw new Error(`Value too large for ${name}`);
                result[numericOptions[name]] = value;
            }
        } else throw new Error(`Unknown option: ${name}`);
    }
    const url = new URL(result.baseUrl);
    if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password
            || url.search || url.hash || url.pathname !== '/') {
        throw new Error('base-url must be an HTTP(S) gateway origin without credentials, path, query or fragment');
    }
    result.baseUrl = url.origin;
    return result;
}

function requestJson(baseUrl, method, route, body, timeout) {
    const url = new URL(route, baseUrl);
    return new Promise((resolve, reject) => {
        const data = body === undefined ? undefined : JSON.stringify(body);
        const request = (url.protocol === 'https:' ? https : http).request(url, {
            method, headers: { Accept: 'application/json', ...(data === undefined ? {} : {
                'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(data),
            }) },
        }, response => {
            let text = '';
            response.setEncoding('utf8');
            response.on('data', chunk => {
                text += chunk;
                if (Buffer.byteLength(text) > 2 * 1024 * 1024) {
                    request.destroy(new Error(`${method} ${route}: response exceeds 2 MiB`));
                }
            });
            response.on('error', reject);
            response.on('end', () => {
                const expected = method === 'POST' ? 201 : 200;
                if (response.statusCode !== expected) {
                    reject(new Error(`${method} ${route}: HTTP ${response.statusCode}: ${text.slice(0, 500)}`));
                    return;
                }
                try { resolve(JSON.parse(text)); }
                catch (error) { reject(new Error(`${method} ${route}: invalid JSON: ${error.message}`)); }
            });
        });
        const deadline = setTimeout(() => request.destroy(
            new Error(`${method} ${route}: exceeded ${timeout}s timeout`)), timeout * 1000);
        request.on('error', reject);
        request.on('close', () => clearTimeout(deadline));
        if (data !== undefined) request.write(data);
        request.end();
    });
}

function validateHosts(value) {
    if (!Array.isArray(value)) throw new Error('Host API must return an array');
    const ids = new Set();
    const ips = new Set();
    for (const host of value) {
        if (!host || typeof host.id !== 'string' || !uuidPattern.test(host.id)
                || typeof host.hostname !== 'string' || !host.hostname || host.hostname.length > 255
                || typeof host.ipAddress !== 'string' || !net.isIP(host.ipAddress)
                || typeof host.operatingSystem !== 'string'
                || !['ACTIVE', 'INACTIVE', 'MAINTENANCE'].includes(host.status)
                || !(host.hostGroup === null || typeof host.hostGroup === 'string')
                || !Array.isArray(host.tags) || !host.tags.every(tag => typeof tag === 'string')
                || ids.has(host.id) || ips.has(host.ipAddress)) {
            throw new Error('Host API contains invalid or duplicate assets; no events will be sent');
        }
        ids.add(host.id);
        ips.add(host.ipAddress);
    }
    return value;
}

function profile(host) {
    const tags = `${host.hostname} ${host.tags.join(' ')}`.toLowerCase();
    const windows = /windows/i.test(host.operatingSystem);
    let service = { name: 'HTTPS', port: 443, protocol: 'TCP' };
    const database = /数据库|postgres|mysql|达梦|金仓|kingbase|\bdb\b|-db/.test(tags);
    if (database) {
        const port = /达梦|dameng/.test(tags) ? 5236 : /金仓|kingbase/.test(tags) ? 54321
            : /mysql/.test(tags) ? 3306 : 5432;
        service = { name: ({5236: 'Dameng', 54321: 'Kingbase', 3306: 'MySQL', 5432: 'PostgreSQL'})[port],
            port, protocol: 'TCP' };
    } else if (/dns|域名解析/.test(tags)) service = { name: 'DNS', port: 53, protocol: 'UDP' };
    else if (/dhcp/.test(tags)) service = { name: 'DHCP', port: 67, protocol: 'UDP' };
    else if (/snmp|网络监控/.test(tags)) service = { name: 'SNMP', port: 161, protocol: 'UDP' };
    else if (/syslog|日志管理/.test(tags)) service = { name: 'Syslog TLS', port: 6514, protocol: 'TCP' };
    else if (/rocketmq|消息队列/.test(tags)) service = { name: 'RocketMQ', port: 10911, protocol: 'TCP' };
    else if (/redis|缓存/.test(tags)) service = { name: 'Redis', port: 6379, protocol: 'TCP' };
    else if (/mqtt|物联网|能耗/.test(tags)) service = { name: 'MQTT TLS', port: 8883, protocol: 'TCP' };
    else if (/档案|文件存储/.test(tags) || windows) service = { name: 'SMB', port: 445, protocol: 'TCP' };
    const restricted = /受限访问|校内服务|敏感数据/.test(tags);
    return { windows, database, service,
        public: !restricted && /对外服务|校外访问|校园门户|招聘|portal/.test(tags),
        web: /web|nginx|应用服务|门户/.test(tags), tags };
}

function keyFor(host, type, finding) {
    const hex = crypto.createHash('sha256').update(JSON.stringify([
        'campus-security-v1', host.id, host.ipAddress, type, finding,
    ])).digest('hex').slice(0, 32);
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function complianceChecks(host) {
    const p = profile(host);
    const checks = [
        ['VULNERABILITY', 'Server component vulnerability',
            { cveId: 'CVE-2024-6387', cvssScore: 8.1, affectedComponent: 'openssh' }],
        ['FILE_INTEGRITY', 'Security configuration changed',
            { filePath: p.windows ? 'C:\\Windows\\System32\\drivers\\etc\\hosts' : '/etc/ssh/sshd_config',
                changeType: 'MODIFIED', expectedHash: '6'.repeat(64), actualHash: 'a'.repeat(64) }],
        ['BASELINE', 'Server security baseline mismatch',
            { baselineName: 'Campus server security baseline',
                checkItem: p.windows ? 'Password minimum length' : 'SSH PermitRootLogin',
                expectedValue: p.windows ? '12' : 'no', actualValue: p.windows ? '6' : 'yes' }],
        ['MALWARE', 'Suspicious service file',
            { malwareName: 'service-update-loader', malwareType: 'SUSPICIOUS_SCRIPT',
                filePath: p.windows ? 'C:\\ProgramData\\service-update.ps1' : '/var/tmp/service-update.sh' }],
    ];
    if (p.windows) checks[0] = ['VULNERABILITY', 'Outdated server component',
        { affectedComponent: 'Windows Server security updates', cvssScore: 7.5 }];
    if (p.database || /堡垒机|登录节点|jump|login/.test(p.tags)) {
        checks.push(['WEAK_PASSWORD', 'Service account weak credential',
            { serviceName: p.windows ? 'RDP' : 'SSH', port: p.windows ? 3389 : 22, accountName: 'svc-operations' }]);
    }
    if (p.database || p.web) checks.push(['HIGH_RISK_PORT', 'Unapproved service listener',
        { port: p.windows ? 3389 : 23, protocol: 'TCP', serviceName: p.windows ? 'RDP' : 'Telnet' }]);
    return checks.map(([type, title, finding]) => ({ key: keyFor(host, type, finding), alert: {
        type: 'OTHER', severity: type === 'VULNERABILITY' ? 'HIGH' : 'MEDIUM',
        title: `${title}: ${host.hostname}`.slice(0, 255), description: `${title} on ${host.hostname}`,
        hostname: host.hostname, hostIp: host.ipAddress, destinationIp: host.ipAddress,
        findingType: type, finding,
    } }));
}

const defenseTypes = [
    'BRUTE_FORCE', 'ILLEGAL_IP_LOGIN', 'ILLEGAL_ACCOUNT_LOGIN', 'REVERSE_SHELL', 'ROOTKIT',
    'DDOS', 'APPLICATION_WHITELIST', 'EXTERNAL_DEVICE', 'PING_ATTACK', 'BUFFER_OVERFLOW',
    'DISK_FORMAT', 'PROCESS_PROTECTION',
];
function defenseEvent(host, sequence) {
    const p = profile(host);
    let type = defenseTypes[sequence % defenseTypes.length];
    if (p.windows && type === 'ROOTKIT') type = 'APPLICATION_WHITELIST';
    const remote = `198.51.100.${20 + sequence % 180}`;
    const processName = p.windows ? 'powershell.exe' : 'bash';
    const findings = {
        BRUTE_FORCE: { sourceIp: remote, serviceName: p.windows ? 'RDP' : 'SSH',
            servicePort: p.windows ? 3389 : 22, accountName: 'svc-operations', attemptCount: 10 + sequence % 40 },
        ILLEGAL_IP_LOGIN: { sourceIp: remote, accountName: 'svc-application', authType: 'PASSWORD',
            ipLocation: 'Outside campus network' },
        ILLEGAL_ACCOUNT_LOGIN: { sourceIp: remote, accountName: 'temporary-operator', accountReason: 'DISABLED' },
        REVERSE_SHELL: { processName, processId: 1000 + sequence % 30000, remoteIp: remote, remotePort: 4444 },
        ROOTKIT: { rootkitName: 'unapproved-driver', rootkitType: 'KERNEL_MODULE', kernelModule: 'unknown_netfilter' },
        DDOS: { sourceIp: remote, attackType: 'SYN_FLOOD', protocol: 'TCP', targetPort: p.service.port,
            packetsPerSecond: 1000 + sequence % 10000, bandwidthMbps: 12.5 },
        APPLICATION_WHITELIST: { processName, action: 'BLOCKED', publisher: 'Unknown' },
        EXTERNAL_DEVICE: { deviceType: 'USB_STORAGE', deviceName: 'USB Mass Storage', action: 'BLOCKED' },
        PING_ATTACK: { sourceIp: remote, icmpType: 'ECHO_REQUEST', packetCount: 1200, action: 'RATE_LIMITED' },
        BUFFER_OVERFLOW: { processName: p.web ? (p.windows ? 'w3wp.exe' : 'nginx') : processName,
            targetModule: 'request-handler', overflowTechnique: 'STACK_OVERFLOW' },
        DISK_FORMAT: { devicePath: p.windows ? '\\\\.\\PhysicalDrive1' : '/dev/sdb', processName },
        PROCESS_PROTECTION: { protectedProcess: p.windows ? 'lsass.exe' : 'sshd',
            operation: 'TERMINATE_ATTEMPT', processName },
    };
    return { type: 'OTHER', severity: ['HIGH', 'MEDIUM', 'HIGH', 'CRITICAL'][sequence % 4],
        title: `${type.replace(/_/g, ' ')}: ${host.hostname}`.slice(0, 255),
        description: `Host security event on ${host.hostname}`, hostname: host.hostname,
        hostIp: host.ipAddress, findingType: type, finding: findings[type],
        fixSuggestion: 'Review the security event and host access policy' };
}

const externalServices = [
    ['HTTPS', 443, 'TCP'], ['HTTP', 80, 'TCP'], ['DNS', 53, 'UDP'], ['NTP', 123, 'UDP'],
    ['SMTP submission', 587, 'TCP'], ['IMAPS', 993, 'TCP'], ['Git', 9418, 'TCP'], ['MQTT TLS', 8883, 'TCP'],
];
function flowEvent(hosts, sequence) {
    let host = hosts[Math.floor(sequence / 3) % hosts.length];
    let sourceIp = host.ipAddress;
    let destinationIp = `203.0.113.${20 + sequence % 180}`;
    let direction = ['INBOUND', 'OUTBOUND', 'EAST_WEST'][sequence % 3];
    let service = profile(host).service;
    let type = 'OTHER';
    if (direction === 'INBOUND') {
        const publicHosts = hosts.filter(asset => profile(asset).public);
        if (publicHosts.length) host = publicHosts[Math.floor(sequence / 3) % publicHosts.length];
        else type = 'UNAUTHORIZED_CONNECTION';
        sourceIp = `198.51.100.${20 + sequence % 180}`;
        destinationIp = host.ipAddress;
        service = profile(host).public ? { name: 'HTTPS', port: 443, protocol: 'TCP' }
            : { name: profile(host).windows ? 'RDP' : 'SSH', port: profile(host).windows ? 3389 : 22, protocol: 'TCP' };
    } else if (direction === 'EAST_WEST') {
        const candidates = hosts.filter(asset => asset.id !== host.id);
        const sameGroup = candidates.filter(asset => asset.hostGroup === host.hostGroup);
        const databases = sameGroup.filter(asset => profile(asset).database);
        const targets = profile(host).web && databases.length ? databases : sameGroup.length ? sameGroup : candidates;
        if (targets.length) {
            const target = targets[Math.floor(sequence / 3) % targets.length];
            destinationIp = target.ipAddress;
            service = profile(target).service;
        } else direction = 'OUTBOUND';
    }
    if (direction === 'OUTBOUND') {
        const [name, port, protocol] = externalServices[Math.floor(sequence / 3) % externalServices.length];
        service = /dns|域名解析/.test(profile(host).tags) ? { name: 'DNS', port: 53, protocol: 'UDP' }
            : { name, port, protocol };
    }
    const sourcePort = 32768 + crypto.randomInt(28232);
    return { direction, alert: {
        type, severity: type === 'OTHER' ? 'LOW' : 'HIGH', hostname: host.hostname, hostIp: host.ipAddress,
        sourceIp, destinationIp, sourcePort, destinationPort: service.port, protocol: service.protocol,
        title: `${service.name} ${direction.toLowerCase().replace('_', '-')}: ${host.hostname}`.slice(0, 255),
        description: `${sourceIp}:${sourcePort} -> ${destinationIp}:${service.port} (${service.protocol})`,
        policyName: `${service.name.toLowerCase().replace(/\s/g, '-')}-service-access`,
    } };
}

class Simulator {
    constructor(config, dependencies = {}) {
        this.config = { ...defaults, ...config };
        this.random = dependencies.random || Math.random;
        this.request = dependencies.request || requestJson;
        this.log = dependencies.log || (message => console.log(`${new Date().toISOString()} ${message}`));
        const suffix = crypto.createHash('sha256').update(this.config.baseUrl).digest('hex').slice(0, 12);
        this.stateFile = dependencies.stateFile || path.resolve(__dirname, '..', '.runtime',
            `security-simulator-state-${suffix}.json`);
        this.state = { version: 1, baseUrl: this.config.baseUrl, observations: {}, flowSequence: 0, defenseSequence: 0 };
        this.hosts = [];
        this.ready = false;
        this.stopping = false;
        this.waits = new Set();
        this.session = crypto.randomUUID();
        this.eventSequence = 0;
    }

    loadState() {
        if (!fs.existsSync(this.stateFile)) return;
        const state = JSON.parse(fs.readFileSync(this.stateFile, 'utf8'));
        if (!this.validState(state)) throw new Error(`Invalid simulator state: ${this.stateFile}`);
        this.state = state;
    }

    validState(state) {
        const types = ['VULNERABILITY', 'FILE_INTEGRITY', 'BASELINE', 'MALWARE', 'WEAK_PASSWORD', 'HIGH_RISK_PORT'];
        return state && state.version === 1 && state.baseUrl === this.config.baseUrl
            && state.observations && typeof state.observations === 'object' && !Array.isArray(state.observations)
            && [state.flowSequence, state.defenseSequence].every(value => Number.isSafeInteger(value) && value >= 0)
            && Object.entries(state.observations).every(([key, value]) => uuidPattern.test(key)
                && value && typeof value.active === 'boolean' && uuidPattern.test(value.hostId)
                && value.alert && typeof value.alert.hostIp === 'string' && net.isIP(value.alert.hostIp)
                && types.includes(value.alert.findingType) && value.alert.finding
                && typeof value.alert.finding === 'object' && !Array.isArray(value.alert.finding)
                && typeof value.alert.title === 'string'
                && key === keyFor({ id: value.hostId, ipAddress: value.alert.hostIp },
                    value.alert.findingType, value.alert.finding));
    }

    saveState() {
        if (this.config.dryRun) return;
        fs.mkdirSync(path.dirname(this.stateFile), { recursive: true, mode: 0o700 });
        const temporary = `${this.stateFile}.${this.session}.tmp`;
        try {
            fs.writeFileSync(temporary, JSON.stringify(this.state), { mode: 0o600 });
            fs.renameSync(temporary, this.stateFile);
        } finally {
            if (fs.existsSync(temporary)) fs.unlinkSync(temporary);
        }
    }

    metadata(extra = {}) {
        return { testData: true, testBatchId: `campus-${this.session}`,
            sequence: ++this.eventSequence, ...extra };
    }

    async refresh() {
        try {
            this.hosts = validateHosts(await this.request(this.config.baseUrl, 'GET', '/api/hosts',
                undefined, this.config.timeout));
            this.ready = true;
            this.log(`assets refreshed: ${this.hosts.length} registered, ${this.activeHosts().length} active`);
        } catch (error) {
            this.ready = false;
            throw error;
        }
    }

    activeHosts() { return this.ready ? this.hosts.filter(host => host.status === 'ACTIVE') : []; }

    currentHost(host) {
        return this.ready && this.hosts.some(asset => asset.id === host.id
            && asset.ipAddress === host.ipAddress && asset.status === 'ACTIVE');
    }

    async send(method, route, body) {
        if (this.config.dryRun) {
            this.log(`${method} ${route} ${JSON.stringify(body)}`);
            return;
        }
        const response = await this.request(this.config.baseUrl, method, route, body, this.config.timeout);
        if (!response || typeof response.id !== 'string' || !uuidPattern.test(response.id)
                || typeof response.index !== 'string' || !response.index) {
            throw new Error(`${method} ${route}: invalid acknowledgement; delivery is unconfirmed`);
        }
        this.log(`${method} ${route}: acknowledged ${response.id}`);
    }

    async compliance() {
        if (!this.ready) { this.log('SKIP compliance: asset snapshot unavailable'); return; }
        for (const host of this.activeHosts()) {
            const checks = complianceChecks(host);
            const current = new Map(checks.map(check => [check.key, check]));
            for (const [key, previous] of Object.entries(this.state.observations)) {
                if (previous.hostId === host.id && previous.active && !current.has(key)) {
                    current.set(key, { key, alert: previous.alert, obsolete: true });
                }
            }
            for (const check of current.values()) {
                if (this.stopping || !this.ready) return;
                if (!this.currentHost(host)) break;
                const previous = this.state.observations[check.key];
                const active = check.obsolete ? false : previous && previous.active
                    ? this.random() >= 0.10 : this.random() < (previous ? 0.02 : 0.20);
                if (!active && (!previous || !previous.active)) {
                    if (!previous) this.state.observations[check.key] = {
                        hostId: host.id, active: false, alert: check.alert,
                    };
                    continue;
                }
                const alert = { ...check.alert, detectedAt: new Date().toISOString(),
                    details: this.metadata({ observationKey: check.key }) };
                await this.send('PUT', `/api/ingest/compliance/observations/${check.key}`,
                    { alert, status: active ? 'OPEN' : 'RESOLVED' });
                this.state.observations[check.key] = { hostId: host.id, active, alert };
                this.saveState();
            }
        }
        this.saveState();
        this.log('compliance scan complete');
    }

    async defense() {
        if (!this.ready) { this.log('SKIP host-defense: asset snapshot unavailable'); return; }
        for (const host of this.activeHosts()) {
            if (this.stopping || !this.ready) return;
            if (!this.currentHost(host)) continue;
            if (this.random() >= 0.10) continue;
            const alert = defenseEvent(host, this.state.defenseSequence++);
            await this.send('POST', '/api/ingest/host-defense', { ...alert,
                discoveredAt: new Date().toISOString(), details: this.metadata() });
            this.saveState();
        }
        this.log('host-defense cycle complete');
    }

    async flows() {
        if (!this.ready) { this.log('SKIP microsegmentation: asset snapshot unavailable'); return; }
        for (let i = 0; i < this.config.flowCount && !this.stopping && this.ready; i++) {
            const hosts = this.activeHosts();
            if (!hosts.length) return;
            const { alert, direction } = flowEvent(hosts, this.state.flowSequence++);
            await this.send('POST', '/api/ingest/microsegmentation', { ...alert,
                detectedAt: new Date().toISOString(), details: this.metadata({ trafficDirection: direction }) });
            this.saveState();
        }
    }

    stop() {
        this.stopping = true;
        for (const wake of this.waits) wake();
    }

    delay(milliseconds) {
        if (this.stopping) return Promise.resolve();
        return new Promise(resolve => {
            const wake = () => { clearTimeout(timer); this.waits.delete(wake); resolve(); };
            const timer = setTimeout(wake, milliseconds);
            this.waits.add(wake);
        });
    }

    async loop(name, interval, action, initialDelay = false) {
        if (initialDelay) await this.delay(interval * 1000);
        while (!this.stopping) {
            const started = Date.now();
            let failed = false;
            try { await action(); }
            catch (error) {
                failed = true;
                this.log(`ERROR ${name}: ${error.message}; no immediate retry`);
            }
            await this.delay(failed ? interval * 1000
                : Math.max(250, interval * 1000 - (Date.now() - started)));
        }
    }

    async run() {
        this.loadState();
        try { await this.refresh(); }
        catch (error) {
            if (this.config.once) throw error;
            this.log(`ERROR assets: ${error.message}; waiting for next refresh`);
        }
        if (this.config.once) {
            await this.compliance();
            await this.defense();
            await this.flows();
            return;
        }
        await Promise.all([
            this.loop('assets', this.config.refreshInterval, () => this.refresh(), true),
            this.loop('compliance', this.config.complianceInterval, () => this.compliance()),
            this.loop('host-defense', this.config.defenseInterval, () => this.defense()),
            this.loop('microsegmentation', this.config.flowInterval, () => this.flows()),
        ]);
    }
}

async function main() {
    const config = options(process.argv.slice(2));
    if (config.help) {
        console.log('Usage: node scripts/security-simulator.cjs [--once] [--dry-run] [--base-url URL]\n'
            + '  --refresh-interval 60 --compliance-interval 300 --defense-interval 60\n'
            + '  --flow-interval 5 --flow-count 3 --timeout 5\n'
            + 'Only use against test environments. Dry-run fetches assets but never writes.');
        return;
    }
    if (config.checkOptions) return;
    const simulator = new Simulator(config);
    const lock = `${simulator.stateFile}.lock`;
    let locked = false;
    if (!config.dryRun) {
        fs.mkdirSync(path.dirname(lock), { recursive: true, mode: 0o700 });
        try {
            fs.writeFileSync(lock, `${process.pid}\n${simulator.session}`, { flag: 'wx', mode: 0o600 });
            locked = true;
        } catch (error) {
            if (error.code !== 'EEXIST') throw error;
            throw new Error(`Simulator state is locked: ${lock}. Stop the other runner first; `
                + 'after an abnormal exit, confirm its PID is no longer running before removing this lock.');
        }
    }
    const stop = () => simulator.stop();
    process.on('SIGINT', stop);
    process.on('SIGTERM', stop);
    try { await simulator.run(); }
    finally {
        process.removeListener('SIGINT', stop);
        process.removeListener('SIGTERM', stop);
        if (locked) fs.unlinkSync(lock);
    }
}

module.exports = { options, validateHosts, profile, keyFor, complianceChecks, defenseEvent, flowEvent,
    Simulator, requestJson };
if (require.main === module) main().catch(error => {
    console.error(`${new Date().toISOString()} FATAL ${error.message}`);
    process.exitCode = 1;
});
