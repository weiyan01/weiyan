'use strict';

const assert = require('assert/strict');
const fs = require('fs');
const os = require('os');
const path = require('path');
const http = require('http');
const crypto = require('crypto');
const { spawn } = require('child_process');
const { Simulator, options, validateHosts, profile, complianceChecks, defenseEvent, flowEvent,
    requestJson } = require('./security-simulator.cjs');

function host(index, overrides = {}) {
    return { id: `00000000-0000-4000-8000-${String(index).padStart(12, '0')}`,
        hostname: `campus-web${index}`, ipAddress: `10.80.1.${index}`,
        operatingSystem: 'openEuler 24.03 LTS', hostGroup: 'Teaching', status: 'ACTIVE',
        tags: ['Web application'], ...overrides };
}
function child(command, args) {
    return new Promise((resolve, reject) => {
        const process = spawn(command, args);
        let output = '';
        process.stdout.on('data', data => { output += data; });
        process.stderr.on('data', data => { output += data; });
        process.on('error', reject);
        process.on('close', code => resolve({ code, output }));
    });
}

async function tests() {
    const directory = fs.mkdtempSync(path.join(os.tmpdir(), 'campus-simulator-test-'));
    let assets = [
        host(1, { tags: ['Web应用', '校园门户', '对外服务'] }),
        host(2, { hostname: 'academic-db', tags: ['数据库', '达梦DM8'] }),
        host(3, { hostname: 'research-db', tags: ['数据库', '人大金仓'] }),
        host(4, { status: 'INACTIVE' }),
        host(5, { operatingSystem: 'Windows Server 2022', tags: ['文件存储'] }),
    ];
    const requests = [];
    const observations = new Map();
    let failNext = false;
    let malformedAck = false;
    let onRequest = () => {};
    const server = http.createServer((request, response) => {
        let text = '';
        request.on('data', data => { text += data; });
        request.on('end', () => {
            if (request.method === 'GET' && request.url === '/api/hosts') {
                response.setHeader('Content-Type', 'application/json');
                response.end(JSON.stringify(assets));
                return;
            }
            const body = JSON.parse(text);
            requests.push({ method: request.method, route: request.url, body, time: Date.now() });
            response.setHeader('Content-Type', 'application/json');
            if (failNext) {
                failNext = false;
                response.writeHead(503).end('{"error":"upstream unavailable"}');
                return;
            }
            let id = crypto.randomUUID();
            if (request.method === 'PUT') {
                const key = request.url.split('/').pop();
                if (observations.has(key)) id = observations.get(key).id;
                observations.set(key, { id, ...body });
            }
            response.writeHead(request.method === 'POST' ? 201 : 200)
                .end(JSON.stringify(malformedAck ? { accepted: true } : { id, index: 'alerts' }));
            onRequest();
        });
    });
    await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
    const baseUrl = `http://127.0.0.1:${server.address().port}`;
    const logs = [];
    const create = (name, extra = {}) => new Simulator({ baseUrl, flowCount: 24, ...extra },
        { stateFile: path.join(directory, `${name}.json`), random: () => 0, log: line => logs.push(line) });
    try {
        assert.throws(() => options(['--flow-count', '0']));
        assert.throws(() => options(['--timeout', '31']));
        assert.throws(() => options(['--base-url', 'http://localhost:8080/api']));
        assert.throws(() => options(['--base-url', 'http://user:secret@localhost']));
        assert.equal(options(['--dry-run']).once, true);
        assert.throws(() => validateHosts([host(1), host(1)]));
        assert.throws(() => validateHosts([host(1, { ipAddress: 'bad IP' })]));
        assert.equal(profile(assets[1]).service.port, 5236);
        assert.equal(profile(assets[2]).service.port, 54321);
        assert.equal(profile(assets[4]).windows, true);
        assert.equal(complianceChecks(assets[1]).length, 6);
        assert(!complianceChecks(assets[4])[0].alert.finding.affectedComponent.includes('openssh'));
        const types = new Set(Array.from({ length: 12 }, (_, i) => defenseEvent(assets[0], i).findingType));
        assert.equal(types.size, 12);
        const eastWest = flowEvent(assets.filter(asset => asset.status === 'ACTIVE'), 2);
        assert.equal(eastWest.alert.sourceIp, assets[0].ipAddress);
        assert.equal(eastWest.alert.destinationPort, 5236);
        const single = flowEvent([assets[0]], 2);
        assert.equal(single.direction, 'OUTBOUND');
        assert(single.alert.destinationIp.startsWith('203.0.113.'));
        console.log('PASS validation, role-based templates, all twelve defense classes and single-host fallback');

        const simulator = create('state');
        await simulator.refresh();
        await simulator.compliance();
        const ids = [...observations.values()].map(value => value.id);
        const total = observations.size;
        assert(total > 0);
        assert(![...observations.values()].some(value => value.alert.hostIp === assets[3].ipAddress));
        await simulator.compliance();
        assert.equal(observations.size, total);
        assert([...observations.values()].every(value => value.status === 'RESOLVED'));
        const restarted = create('state');
        restarted.loadState();
        await restarted.refresh();
        await restarted.compliance();
        assert([...observations.values()].every(value => value.status === 'OPEN'));
        assert.deepEqual([...observations.values()].map(value => value.id), ids);
        assert.equal(fs.statSync(restarted.stateFile).mode & 0o777, 0o600);
        console.log('PASS actual HTTP observation create/recover/reopen with stable keys across restart');

        const beforeEvents = requests.length;
        await restarted.defense();
        await restarted.flows();
        const emitted = requests.slice(beforeEvents);
        const flows = emitted.filter(value => value.route.endsWith('/microsegmentation'));
        assert.equal(flows.length, 24);
        for (const direction of ['INBOUND', 'OUTBOUND', 'EAST_WEST']) {
            assert.equal(flows.filter(value => value.body.details.trafficDirection === direction).length, 8);
        }
        assert(flows.some(value => value.body.destinationPort === 5236));
        assert(flows.some(value => value.body.destinationPort === 54321));
        assert(flows.some(value => value.body.protocol === 'UDP'));
        assert.equal(emitted.filter(value => value.route.endsWith('/host-defense')).length, 4);
        for (const { body } of emitted) {
            assert.equal(body.details.testData, true);
            assert(!/self.?test|synthetic/i.test(JSON.stringify({ ...body, details: undefined })));
            assert(assets.some(asset => asset.status === 'ACTIVE' && asset.ipAddress === body.hostIp));
        }
        console.log('PASS registered active hosts, balanced 24 flows, role ports, hidden markers and defense events');

        assets = [host(6, { hostname: 'new-teaching-host', tags: ['DNS'] })];
        await restarted.refresh();
        const beforeRefresh = requests.length;
        await restarted.defense();
        await restarted.flows();
        assert(requests.slice(beforeRefresh).every(value => value.body.hostIp === '10.80.1.6'));
        assets = { unexpected: 'shape' };
        await assert.rejects(() => restarted.refresh(), /array/);
        const beforeMalformed = requests.length;
        await restarted.flows();
        await restarted.defense();
        await restarted.compliance();
        assert.equal(requests.length, beforeMalformed);
        assets = [host(6)];
        console.log('PASS dynamic asset refresh, removed/inactive hosts excluded, malformed refresh pauses emission');

        const healthy = create('healthy');
        healthy.random = () => 0.5;
        await healthy.refresh();
        const beforeHealthy = requests.length;
        await healthy.compliance();
        assert.equal(Object.keys(healthy.state.observations).length, 5);
        healthy.random = () => 0.1;
        await healthy.compliance();
        assert.equal(requests.length, beforeHealthy);
        console.log('PASS healthy checks are remembered and subsequent scans use the lower incident rate');

        const failed = create('failure');
        await failed.refresh();
        const beforeFailure = requests.length;
        failNext = true;
        await assert.rejects(() => failed.flows(), /HTTP 503/);
        assert.equal(requests.length, beforeFailure + 1);
        assert(!fs.existsSync(failed.stateFile));
        malformedAck = true;
        await assert.rejects(() => failed.flows(), /unconfirmed/);
        malformedAck = false;
        fs.writeFileSync(path.join(directory, 'invalid.json'), '{"version":1}');
        assert.throws(() => create('invalid').loadState(), /Invalid simulator state/);
        console.log('PASS HTTP 503, malformed acknowledgement and invalid state are explicit, no immediate retry');

        const preview = create('preview', { dryRun: true, once: true });
        const beforePreview = requests.length;
        await preview.run();
        assert.equal(requests.length, beforePreview);
        assert(!fs.existsSync(preview.stateFile));
        const cli = await child('bash', [path.join(__dirname, 'security-simulator.sh'),
            'once', '--dry-run', '--base-url', baseUrl]);
        assert.equal(cli.code, 0, cli.output);
        assert(cli.output.includes('/api/ingest/microsegmentation'));
        assert.equal(requests.length, beforePreview);
        console.log('PASS CLI dry-run reads assets but never writes or creates persistent state');

        const periodic = create('periodic', { flowCount: 3, flowInterval: 0.03,
            defenseInterval: 0.05, complianceInterval: 0.06, refreshInterval: 0.04 });
        let initialFailure = true;
        periodic.request = (...args) => {
            if (initialFailure && args[1] === 'GET') {
                initialFailure = false;
                return Promise.reject(new Error('temporary asset outage'));
            }
            return requestJson(...args);
        };
        const beforePeriodic = requests.length;
        onRequest = () => {
            const cycles = requests.slice(beforePeriodic);
            if (cycles.filter(value => value.route.endsWith('/microsegmentation')).length >= 9
                    && cycles.filter(value => value.route.endsWith('/host-defense')).length >= 2
                    && cycles.filter(value => value.method === 'PUT').length >= 8) periodic.stop();
        };
        const running = periodic.run();
        const stop = setTimeout(() => periodic.stop(), 3000);
        try { await running; } finally { clearTimeout(stop); periodic.stop(); }
        const cycles = requests.slice(beforePeriodic);
        assert(cycles.filter(value => value.route.endsWith('/microsegmentation')).length >= 9);
        assert(cycles.filter(value => value.route.endsWith('/host-defense')).length >= 2);
        assert(cycles.filter(value => value.method === 'PUT').length >= 8);
        assert.equal(periodic.waits.size, 0);
        assert(logs.some(line => line.includes('assets refreshed')));
        assert(logs.some(line => line.includes('temporary asset outage')));
        console.log('PASS startup outage recovery, independent continuous cycles and clean stop');
    } finally {
        await new Promise(resolve => server.close(resolve));
        fs.rmSync(directory, { recursive: true });
    }
}

tests().catch(error => { console.error(error); process.exitCode = 1; });
