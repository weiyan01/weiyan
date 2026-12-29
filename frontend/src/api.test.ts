import { afterEach, describe, expect, it, vi } from 'vitest'
import {
  getAlerts, getComplianceOverview, getHostDefenseOverview, getHosts, getMicrosegmentationFlows,
  getMicrosegmentationPolicies, setMicrosegmentationPolicyEnabled,
  type ComplianceOverview, type HostDefenseOverview, type MicrosegmentationFlow, type MicrosegmentationPolicy,
} from './api'

afterEach(() => vi.unstubAllGlobals())

describe('read-only API', () => {
  const flow: MicrosegmentationFlow = {
    id: '1', hostIp: '10.0.0.1', sourceIp: '10.0.0.1', destinationIp: '8.8.8.8',
    sourcePort: null, destinationPort: 0, protocol: null, direction: null,
    eventType: 'OTHER', severity: 'LOW', status: 'BLOCKED', policyName: null, action: null, description: null,
    detectedAt: '2026-12-28T00:00:00Z', createdAt: '2026-12-28T00:00:00Z', updatedAt: '2026-12-28T00:00:00Z',
    trafficType: 'INTERNET',
  }

  it('reads exact flow records, including null fields and zero ports, through the PostgreSQL route', async () => {
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify([flow])))
    vi.stubGlobal('fetch', fetch)
    expect(await getMicrosegmentationFlows()).toEqual([flow])
    expect(fetch).toHaveBeenCalledWith('/api/microsegmentation/flows', expect.any(Object))
  })

  it('rejects malformed flow ports and missing or non-string traffic classifications', async () => {
    for (const data of [
      { ...flow, destinationPort: '443' }, { ...flow, sourcePort: -1 }, { ...flow, destinationPort: 65536 },
      { ...flow, trafficType: ['INTERNET'] }, { ...flow, trafficType: undefined },
    ]) {
      vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify([data]))))
      await expect(getMicrosegmentationFlows()).rejects.toThrow('微隔离流量接口返回的数据格式不正确')
    }
  })

  const policy: MicrosegmentationPolicy = {
    id: 'policy-1', name: 'deny-lms-to-jwgl', type: 'BLACKLIST',
    sourceType: 'GROUP', sourceValue: '在线教学平台',
    destinationType: 'GROUP', destinationValue: '教务管理系统',
    port: null, service: 'HTTPS', activeFrom: '22:00:00', activeTo: '06:00:00',
    frequencyLimit: null, frequencyWindowSeconds: null, enabled: true, description: '夜间禁止访问',
    createdAt: '2026-12-28T00:00:00Z', updatedAt: '2026-12-28T00:00:00Z',
  }

  it('reads microsegmentation policies through the gateway and keeps the enabled flag', async () => {
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify([policy])))
    vi.stubGlobal('fetch', fetch)
    expect(await getMicrosegmentationPolicies()).toEqual([policy])
    expect(fetch).toHaveBeenCalledWith('/api/microsegmentation/policies', expect.any(Object))
  })

  it('rejects malformed policies and toggles enabled state with a PATCH body', async () => {
    for (const data of [
      [{ ...policy, type: 'GREYLIST' }], [{ ...policy, enabled: 'true' }],
      [{ ...policy, sourceType: 'HOSTNAME' }], [{ ...policy, frequencyLimit: '5' }],
    ]) {
      vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(data))))
      await expect(getMicrosegmentationPolicies()).rejects.toThrow('微隔离策略接口返回的数据格式不正确')
    }

    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify({ ...policy, enabled: false })))
    vi.stubGlobal('fetch', fetch)
    expect(await setMicrosegmentationPolicyEnabled('policy-1', false)).toEqual({ ...policy, enabled: false })
    expect(fetch).toHaveBeenCalledWith('/api/microsegmentation/policies/policy-1/enabled', {
      method: 'PATCH',
      headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
      body: JSON.stringify({ enabled: false }),
    })
  })

  it('reports toggle failures and rejects a malformed toggle response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 503 })))
    await expect(setMicrosegmentationPolicyEnabled('policy-1', true)).rejects.toThrow('HTTP 503')

    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ ...policy, enabled: null }))))
    await expect(setMicrosegmentationPolicyEnabled('policy-1', true)).rejects.toThrow('微隔离策略接口返回的数据格式不正确')
  })

  const defense: HostDefenseOverview = {
    selectedItem: 'DDOS',
    items: ([
      'BRUTE_FORCE', 'ILLEGAL_IP_LOGIN', 'ILLEGAL_ACCOUNT_LOGIN', 'REVERSE_SHELL', 'ROOTKIT',
      'DDOS', 'APPLICATION_WHITELIST', 'EXTERNAL_DEVICE', 'PING_ATTACK', 'BUFFER_OVERFLOW',
      'DISK_FORMAT', 'PROCESS_PROTECTION',
    ] as const).map(type => ({ type, label: type, tableName: `${type.toLowerCase()}_test`, total: type === 'DDOS' ? 2 : 0 })),
    hosts: [{ hostId: '1', hostname: 'teaching-db', hostIp: '192.0.2.10', hostGroup: '教学', tags: ['数据库'], findingCount: 2 }],
  }

  it('uses the dedicated host defense query route and preserves selected counts', async () => {
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify(defense)))
    vi.stubGlobal('fetch', fetch)
    expect(await getHostDefenseOverview('DDOS')).toEqual(defense)
    expect(fetch).toHaveBeenCalledWith('/api/host-defense/hosts?item=DDOS', expect.any(Object))
  })

  it('rejects incomplete defense counters and classifications from another service', async () => {
    for (const data of [
      { ...defense, items: defense.items.slice(0, 11) },
      { ...defense, items: defense.items.map(() => defense.items[0]) },
      { ...defense, items: defense.items.map(item => ({ ...item, type: 'VULNERABILITY' })) },
      { ...defense, selectedItem: null },
    ]) {
      vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(data))))
      await expect(getHostDefenseOverview('DDOS')).rejects.toThrow('主机防御接口返回的数据格式不正确')
    }
  })

  const compliance: ComplianceOverview = {
    selectedItem: 'WEAK_PASSWORD',
    items: [
      { type: 'VULNERABILITY', label: '漏洞', tableName: 'vulnerabilities', total: 2 },
      { type: 'WEAK_PASSWORD', label: '弱口令', tableName: 'weak_passwords', total: 1 },
      { type: 'HIGH_RISK_PORT', label: '高危端口', tableName: 'high_risk_ports', total: 0 },
      { type: 'MALWARE', label: '恶意代码', tableName: 'malware_findings', total: 0 },
      { type: 'FILE_INTEGRITY', label: '文件完整性', tableName: 'file_integrity_findings', total: 0 },
      { type: 'BASELINE', label: '合规基线', tableName: 'compliance_baselines', total: 0 },
    ],
    hosts: [{ hostId: '1', hostname: 'teaching-db', hostIp: '192.0.2.10', hostGroup: '教学', tags: ['数据库'], findingCount: 1 }],
  }

  it('reads PostgreSQL host compliance through the gateway with the selected item', async () => {
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify(compliance)))
    vi.stubGlobal('fetch', fetch)
    expect(await getComplianceOverview('WEAK_PASSWORD')).toEqual(compliance)
    expect(fetch).toHaveBeenCalledWith('/api/compliance/hosts?item=WEAK_PASSWORD', expect.any(Object))
  })

  it('rejects malformed compliance totals, host counts, and mismatched selections', async () => {
    for (const data of [
      { ...compliance, items: [] },
      { ...compliance, items: compliance.items.map(item => ({ ...item, total: -1 })) },
      { ...compliance, hosts: [{ ...compliance.hosts[0], findingCount: 0 }] },
      { ...compliance, hosts: [{ ...compliance.hosts[0], tags: '数据库' }] },
      { ...compliance, selectedItem: null },
    ]) {
      vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(data))))
      await expect(getComplianceOverview('WEAK_PASSWORD')).rejects.toThrow('合规接口返回的数据格式不正确')
    }
  })

  const host = {
    id: 'host-1', hostname: 'worker-01', ipAddress: '192.0.2.10',
    operatingSystem: 'Linux', status: 'ACTIVE',
    createdAt: '2026-12-28T00:00:00Z', updatedAt: '2026-12-28T00:00:00Z',
  }

  it.each([
    { hostGroup: '教学', tags: ['数据库', '课程资源'] },
    { hostGroup: null, tags: [] },
  ])('reads host groups and tag arrays without changing their values: %j', async fields => {
    const data = [{ ...host, ...fields }]
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(data))))
    expect(await getHosts()).toEqual(data)
  })

  it.each([
    { hostGroup: 42, tags: [] },
    { hostGroup: '教学', tags: '数据库;课程资源' },
    { hostGroup: '教学', tags: ['数据库', null] },
    {},
  ])('rejects malformed or missing host group and tag fields: %j', async fields => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify([{ ...host, ...fields }]))))
    await expect(getHosts()).rejects.toThrow('主机接口返回的数据格式不正确')
  })

  it('sends category and pagination to the gateway without client-side filtering', async () => {
    const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify({
      alerts: [{ id: '1', source: { title: '策略告警' } }], totalHits: 41, page: 1, size: 20,
    })))
    vi.stubGlobal('fetch', fetch)
    const result = await getAlerts(1, 'policy', 'MICROSEGMENTATION')
    expect(fetch).toHaveBeenCalledWith('/api/alerts?page=1&size=20&q=policy&category=MICROSEGMENTATION', expect.any(Object))
    expect(result.totalHits).toBe(41)
    expect(result.alerts[0]?.source.title).toBe('策略告警')
  })

  it('reports HTTP failures instead of returning an empty list', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 503 })))
    await expect(getHosts()).rejects.toThrow('HTTP 503')
  })

  it('rejects invalid response shapes', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ alerts: [], totalHits: 0 }))))
    await expect(getAlerts(0, '')).rejects.toThrow('数据格式')
  })
})