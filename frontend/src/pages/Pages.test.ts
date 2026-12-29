import { mount, flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import HostsPage from './HostsPage.vue'
import AlertsPage from './AlertsPage.vue'
import CompliancePage from './CompliancePage.vue'
import HostDefensePage from './HostDefensePage.vue'
import MicrosegmentationPage from './MicrosegmentationPage.vue'
import {
  getAlerts, getComplianceOverview, getHostDefenseOverview, getHosts, getMicrosegmentationFlows,
  getMicrosegmentationPolicies, setMicrosegmentationPolicyEnabled,
  type ComplianceOverview, type HostDefenseOverview, type MicrosegmentationFlow, type MicrosegmentationPolicy,
} from '../api'

vi.mock('../api', async importOriginal => {
  const original = await importOriginal<typeof import('../api')>()
  return {
    ...original,
    getHosts: vi.fn(), getAlerts: vi.fn(), getComplianceOverview: vi.fn(), getHostDefenseOverview: vi.fn(),
    getMicrosegmentationFlows: vi.fn(), getMicrosegmentationPolicies: vi.fn(), setMicrosegmentationPolicyEnabled: vi.fn(),
  }
})

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(getMicrosegmentationFlows).mockResolvedValue([])
  vi.mocked(getMicrosegmentationPolicies).mockResolvedValue([])
})

const complianceData: ComplianceOverview = {
  selectedItem: null,
  items: [
    { type: 'VULNERABILITY', label: '漏洞', tableName: 'vulnerabilities', total: 2 },
    { type: 'WEAK_PASSWORD', label: '弱口令', tableName: 'weak_passwords', total: 1 },
    { type: 'HIGH_RISK_PORT', label: '高危端口', tableName: 'high_risk_ports', total: 0 },
    { type: 'MALWARE', label: '恶意代码', tableName: 'malware_findings', total: 0 },
    { type: 'FILE_INTEGRITY', label: '文件完整性', tableName: 'file_integrity_findings', total: 0 },
    { type: 'BASELINE', label: '合规基线', tableName: 'compliance_baselines', total: 0 },
  ],
  hosts: [
    { hostId: 'host-1', hostname: 'teaching-db', hostIp: '192.0.2.10', hostGroup: '教学', tags: ['数据库'], findingCount: 3 },
    { hostId: 'host-2', hostname: 'library-web', hostIp: '192.0.2.11', hostGroup: null, tags: [], findingCount: 0 },
  ],
}

const defenseData: HostDefenseOverview = {
  selectedItem: null,
  items: [
    { type: 'BRUTE_FORCE', label: '暴力破解', tableName: 'brute_force_attacks', total: 1 },
    { type: 'ILLEGAL_IP_LOGIN', label: '非法 IP 登录', tableName: 'illegal_ip_logins', total: 0 },
    { type: 'ILLEGAL_ACCOUNT_LOGIN', label: '非法账号登录', tableName: 'illegal_account_logins', total: 0 },
    { type: 'REVERSE_SHELL', label: '反弹 Shell', tableName: 'reverse_shell_detections', total: 0 },
    { type: 'ROOTKIT', label: 'Rootkit 检测', tableName: 'rootkit_detections', total: 0 },
    { type: 'DDOS', label: 'DDoS 攻击', tableName: 'ddos_attack_defenses', total: 2 },
    { type: 'APPLICATION_WHITELIST', label: '应用白名单', tableName: 'application_whitelist_violations', total: 0 },
    { type: 'EXTERNAL_DEVICE', label: '外设管控', tableName: 'external_device_controls', total: 0 },
    { type: 'PING_ATTACK', label: 'Ping 攻击', tableName: 'ping_attack_defenses', total: 0 },
    { type: 'BUFFER_OVERFLOW', label: '缓冲区溢出', tableName: 'buffer_overflow_defenses', total: 0 },
    { type: 'DISK_FORMAT', label: '磁盘格式化', tableName: 'disk_format_blocks', total: 0 },
    { type: 'PROCESS_PROTECTION', label: '进程保护', tableName: 'process_protection_events', total: 0 },
  ],
  hosts: complianceData.hosts,
}

describe('read-only pages', () => {
  it('switches from separate flow diagrams to the same original database records', async () => {
    const record: MicrosegmentationFlow = {
      id: 'flow-1', hostIp: '10.20.10.11', sourceIp: '10.20.10.11', destinationIp: '8.8.8.8',
      sourcePort: 49152, destinationPort: 443, protocol: 'TCP', direction: null,
      eventType: 'TRAFFIC_BLOCKED', severity: 'HIGH', status: 'BLOCKED', policyName: 'test-policy',
      action: 'BLOCKED', description: 'test-description',
      detectedAt: '2026-12-28T00:00:00Z', createdAt: '2026-12-28T00:00:00Z', updatedAt: '2026-12-28T00:00:00Z',
      trafficType: 'INTERNET',
    }
    vi.mocked(getMicrosegmentationFlows).mockResolvedValue([
      record, { ...record, id: 'flow-2', destinationIp: '10.20.11.11', destinationPort: 0, trafficType: 'EAST_WEST' },
      { ...record, id: 'flow-3', sourceIp: 'not-an-ip', trafficType: 'UNKNOWN' },
    ])
    const wrapper = mount(MicrosegmentationPage)
    await flushPromises()
    expect(wrapper.findAll('svg')).toHaveLength(2)
    expect(wrapper.findAll('.flow-link')).toHaveLength(2)
    expect(wrapper.text()).toContain('1 条记录的 IP 无法分类')
    await wrapper.findAll('.view-switch button')[1]!.trigger('click')
    expect(wrapper.findAll('tbody tr')).toHaveLength(3)
    expect(wrapper.findAll('tbody tr')[0]!.findAll('td').slice(0, 6).map(cell => cell.text()))
      .toEqual(['10.20.10.11', '8.8.8.8', '49152', '443', 'TCP', '—'])
    expect(wrapper.findAll('tbody tr')[1]!.findAll('td')[3]!.text()).toBe('0')
    expect(wrapper.get('tbody').text()).toContain('BLOCKED')
    await wrapper.findAll('.view-switch button')[0]!.trigger('click')
    expect(wrapper.findAll('svg')).toHaveLength(2)
    expect(getMicrosegmentationFlows).toHaveBeenCalledTimes(1)
    expect(getAlerts).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('summarizes all matched flows rather than the current table page and reports failures', async () => {
    const record: MicrosegmentationFlow = {
      id: 'flow-1', hostIp: '10.0.0.1', sourceIp: '10.0.0.1', destinationIp: '8.8.8.8',
      sourcePort: null, destinationPort: 443, protocol: 'TCP', direction: null,
      eventType: 'OTHER', severity: 'LOW', status: 'OPEN', policyName: null, action: null, description: null,
      detectedAt: '2026-12-28T00:00:00Z', createdAt: '2026-12-28T00:00:00Z', updatedAt: '2026-12-28T00:00:00Z',
      trafficType: 'INTERNET',
    }
    vi.mocked(getMicrosegmentationFlows).mockRejectedValueOnce(new Error('数据库不可用'))
      .mockResolvedValueOnce(Array.from({ length: 23 }, (_, index) => ({ ...record, id: `flow-${index}` })))
    const wrapper = mount(MicrosegmentationPage)
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('数据库不可用')
    await wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()
    expect(wrapper.get('svg').attributes('aria-label')).toContain('23 条记录')
    await wrapper.findAll('.view-switch button')[1]!.trigger('click')
    expect(wrapper.findAll('tbody tr')).toHaveLength(20)
    await wrapper.findAll('.pagination button')[1]!.trigger('click')
    expect(wrapper.findAll('tbody tr')).toHaveLength(3)
    await wrapper.get('input').setValue('not-found')
    expect(wrapper.text()).toContain('没有匹配的流量记录')
    wrapper.unmount()
  })

  it('lists policies with their rule fields and toggles the enabled flag without reloading flows', async () => {
    const enabledPolicy: MicrosegmentationPolicy = {
      id: 'policy-1', name: 'deny-lms-to-jwgl', type: 'BLACKLIST',
      sourceType: 'GROUP', sourceValue: '在线教学平台',
      destinationType: 'GROUP', destinationValue: '教务管理系统',
      port: null, service: 'HTTPS', activeFrom: '22:00:00', activeTo: '06:00:00',
      frequencyLimit: null, frequencyWindowSeconds: null, enabled: true, description: '夜间禁止访问',
      createdAt: '2026-12-28T00:00:00Z', updatedAt: '2026-12-28T00:00:00Z',
    }
    const disabledPolicy: MicrosegmentationPolicy = {
      ...enabledPolicy, id: 'policy-2', name: 'allow-office-hours', type: 'WHITELIST',
      sourceType: 'IP', sourceValue: '10.20.10.11', destinationType: 'IP', destinationValue: '10.20.11.11',
      port: 3306, service: null, activeFrom: null, activeTo: null,
      frequencyLimit: 5, frequencyWindowSeconds: 60, enabled: false, description: null,
    }
    vi.mocked(getMicrosegmentationPolicies).mockResolvedValue([enabledPolicy, disabledPolicy])
    vi.mocked(setMicrosegmentationPolicyEnabled).mockResolvedValue({ ...enabledPolicy, enabled: false })
    const wrapper = mount(MicrosegmentationPage)
    await flushPromises()

    await wrapper.findAll('.page-tabs button')[1]!.trigger('click')
    expect(wrapper.findAll('.page-tabs button')[1]!.attributes('aria-pressed')).toBe('true')
    expect(wrapper.findAll('.metrics strong').map(counter => counter.text())).toEqual(['2', '1', '1'])
    expect(wrapper.findAll('thead th').map(cell => cell.text()))
      .toEqual(['策略名称', '类型', '来源', '目的', '规则', '生效时段', '访问频次', '状态', '操作'])
    expect(wrapper.findAll('tbody tr')[0]!.findAll('td').slice(0, 8).map(cell => cell.text()))
      .toEqual(['deny-lms-to-jwgl', '黑名单', '分组 在线教学平台', '分组 教务管理系统', '服务 HTTPS',
        '22:00 – 06:00', '不限', '启用中'])
    expect(wrapper.findAll('tbody tr')[1]!.findAll('td').slice(4, 8).map(cell => cell.text()))
      .toEqual(['端口 3306', '全天', '5 次 / 60 秒', '已停用'])
    expect(wrapper.findAll('.policy-toggle').map(button => button.text())).toEqual(['停用', '启用'])

    await wrapper.findAll('.policy-toggle')[0]!.trigger('click')
    await flushPromises()
    expect(setMicrosegmentationPolicyEnabled).toHaveBeenCalledWith('policy-1', false)
    expect(wrapper.findAll('.policy-state').map(state => state.text())).toEqual(['已停用', '已停用'])
    expect(wrapper.findAll('.metrics strong').map(counter => counter.text())).toEqual(['2', '0', '2'])
    expect(getMicrosegmentationFlows).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('reports policy query and toggle failures while keeping the stored state', async () => {
    const policy: MicrosegmentationPolicy = {
      id: 'policy-1', name: 'deny-lms-to-jwgl', type: 'BLACKLIST',
      sourceType: 'IP', sourceValue: '10.20.10.11', destinationType: 'IP', destinationValue: '10.20.11.11',
      port: 443, service: null, activeFrom: null, activeTo: null,
      frequencyLimit: null, frequencyWindowSeconds: null, enabled: true, description: null,
      createdAt: '2026-12-28T00:00:00Z', updatedAt: '2026-12-28T00:00:00Z',
    }
    vi.mocked(getMicrosegmentationPolicies).mockRejectedValueOnce(new Error('策略表不可用'))
      .mockResolvedValueOnce([policy])
    vi.mocked(setMicrosegmentationPolicyEnabled).mockRejectedValueOnce(new Error('策略更新失败'))
    const wrapper = mount(MicrosegmentationPage)
    await flushPromises()

    await wrapper.findAll('.page-tabs button')[1]!.trigger('click')
    expect(wrapper.get('[role="alert"]').text()).toContain('策略表不可用')
    await wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('tbody tr')).toHaveLength(1)

    await wrapper.get('.policy-toggle').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('策略更新失败')
    expect(wrapper.get('.policy-state').text()).toBe('启用中')

    await wrapper.get('input').setValue('not-found')
    expect(wrapper.text()).toContain('没有匹配的策略')
    wrapper.unmount()
  })

  it('shows twelve defense counters and selected per-host counts from the defense database', async () => {
    vi.mocked(getHostDefenseOverview).mockResolvedValueOnce(defenseData)
      .mockResolvedValueOnce({ ...defenseData, selectedItem: 'DDOS', hosts: [{ ...defenseData.hosts[0]!, findingCount: 2 }] })
      .mockResolvedValueOnce(defenseData)
    const wrapper = mount(HostDefensePage)
    await flushPromises()
    expect(wrapper.findAll('.host-defense-metrics button')).toHaveLength(12)
    expect(wrapper.findAll('thead th').map(cell => cell.text())).toEqual(['主机 IP', '分组', '标签', '防御项总数'])
    expect(wrapper.findAll('tbody tr')).toHaveLength(2)
    expect(wrapper.findAll('tbody tr')[0]!.findAll('td').map(cell => cell.text())).toEqual(['192.0.2.10', '教学', '数据库', '3'])
    await wrapper.findAll('.host-defense-metrics button')[5]!.trigger('click')
    await flushPromises()
    expect(getHostDefenseOverview).toHaveBeenLastCalledWith('DDOS', expect.any(AbortSignal))
    expect(wrapper.findAll('.host-defense-metrics button')[5]!.attributes('aria-pressed')).toBe('true')
    expect(wrapper.text()).toContain('ddos_attack_defenses')
    expect(wrapper.findAll('tbody tr')).toHaveLength(1)
    expect(wrapper.get('tbody tr').findAll('td')[3]!.text()).toBe('2')
    expect(wrapper.findAll('.host-defense-metrics strong').map(counter => counter.text())).toEqual(['1', '0', '0', '0', '0', '2', '0', '0', '0', '0', '0', '0'])
    await wrapper.findAll('button').find(button => button.text() === '全部防御项')!.trigger('click')
    await flushPromises()
    expect(getHostDefenseOverview).toHaveBeenLastCalledWith(undefined, expect.any(AbortSignal))
    expect(wrapper.findAll('tbody tr')).toHaveLength(2)
    expect(getComplianceOverview).not.toHaveBeenCalled()
    expect(getAlerts).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('reports defense query errors and shows a real empty item after retry', async () => {
    vi.mocked(getHostDefenseOverview).mockRejectedValueOnce(new Error('数据库不可用'))
      .mockResolvedValueOnce(defenseData)
      .mockResolvedValueOnce({ ...defenseData, selectedItem: 'ROOTKIT', hosts: [] })
    const wrapper = mount(HostDefensePage)
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('数据库不可用')
    await wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()
    await wrapper.findAll('.host-defense-metrics button')[4]!.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('暂无Rootkit 检测未处理记录对应的主机')
    expect(wrapper.findAll('tbody tr')).toHaveLength(0)
    wrapper.unmount()
  })

  it('shows six compliance totals and inventory hosts with their open finding counts', async () => {
    vi.mocked(getComplianceOverview).mockResolvedValue(complianceData)
    const wrapper = mount(CompliancePage)
    await flushPromises()
    expect(wrapper.findAll('.compliance-metrics button')).toHaveLength(6)
    expect(wrapper.findAll('.compliance-metrics strong').map(counter => counter.text())).toEqual(['2', '1', '0', '0', '0', '0'])
    const rows = wrapper.findAll('tbody tr')
    expect(rows).toHaveLength(2)
    expect(rows[0]!.findAll('td').map(cell => cell.text())).toEqual(['192.0.2.10', '教学', '数据库', '3'])
    expect(rows[1]!.findAll('td').map(cell => cell.text())).toEqual(['192.0.2.11', '—', '—', '0'])
    expect(getAlerts).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('selects a compliance table and shows only its affected hosts and item counts', async () => {
    vi.mocked(getComplianceOverview)
      .mockResolvedValueOnce(complianceData)
      .mockResolvedValueOnce({
        ...complianceData, selectedItem: 'WEAK_PASSWORD',
        hosts: [{ ...complianceData.hosts[0]!, findingCount: 1 }],
      })
      .mockResolvedValueOnce(complianceData)
    const wrapper = mount(CompliancePage)
    await flushPromises()
    await wrapper.findAll('.compliance-metrics button')[1]!.trigger('click')
    await flushPromises()
    expect(getComplianceOverview).toHaveBeenLastCalledWith('WEAK_PASSWORD', expect.any(AbortSignal))
    expect(wrapper.findAll('.compliance-metrics button')[1]!.attributes('aria-pressed')).toBe('true')
    expect(wrapper.text()).toContain('weak_passwords')
    expect(wrapper.findAll('tbody tr')).toHaveLength(1)
    expect(wrapper.get('tbody tr').findAll('td')[3]!.text()).toBe('1')
    expect(wrapper.findAll('.compliance-metrics strong').map(counter => counter.text())).toEqual(['2', '1', '0', '0', '0', '0'])
    const reset = wrapper.findAll('button').find(button => button.text() === '全部合规项')!
    await reset.trigger('click')
    await flushPromises()
    expect(getComplianceOverview).toHaveBeenLastCalledWith(undefined, expect.any(AbortSignal))
    expect(wrapper.findAll('tbody tr')).toHaveLength(2)
    wrapper.unmount()
  })

  it('shows real empty selections and reports compliance query failures', async () => {
    vi.mocked(getComplianceOverview).mockResolvedValueOnce(complianceData)
      .mockResolvedValueOnce({ ...complianceData, selectedItem: 'BASELINE', hosts: [] })
      .mockRejectedValueOnce(new Error('数据库不可用'))
      .mockResolvedValueOnce({ ...complianceData, selectedItem: 'BASELINE', hosts: [] })
    const wrapper = mount(CompliancePage)
    await flushPromises()
    await wrapper.findAll('.compliance-metrics button')[5]!.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('暂无合规基线未处理记录对应的主机')
    await wrapper.findAll('button')[0]!.trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('数据库不可用')
    await wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    wrapper.unmount()
  })

  it('displays host assets and filters the full inventory', async () => {
    vi.mocked(getHosts).mockResolvedValue([
      { id: 'host-1', hostname: 'worker-01', ipAddress: '192.0.2.10', operatingSystem: 'Linux', status: 'ACTIVE', hostGroup: '教学', tags: ['数据库', '课程资源'], createdAt: '2026-12-28T00:00:00Z', updatedAt: '2026-12-28T00:00:00Z' },
    ])
    const wrapper = mount(HostsPage)
    await flushPromises()
    expect(wrapper.text()).toContain('worker-01')
    expect(wrapper.findAll('thead th').map(cell => cell.text())).toContain('分组')
    expect(wrapper.findAll('thead th').map(cell => cell.text())).toContain('标签')
    expect(wrapper.findAll('tbody td')[4]!.text()).toBe('教学')
    expect(wrapper.findAll('.host-tags .badge').map(tag => tag.text())).toEqual(['数据库', '课程资源'])
    await wrapper.get('input').setValue('not-found')
    expect(wrapper.text()).toContain('没有匹配的主机')
    expect(wrapper.findAll('button').map(button => button.text())).not.toContain('删除')
    wrapper.unmount()
  })

  it('displays placeholders for hosts without a group or tags', async () => {
    vi.mocked(getHosts).mockResolvedValue([
      { id: 'host-1', hostname: 'worker-01', ipAddress: '192.0.2.10', operatingSystem: 'Linux', status: 'ACTIVE', hostGroup: null, tags: [], createdAt: '2026-12-28T00:00:00Z', updatedAt: '2026-12-28T00:00:00Z' },
    ])
    const wrapper = mount(HostsPage)
    await flushPromises()
    const cells = wrapper.findAll('tbody td')
    expect(cells[4]!.text()).toBe('—')
    expect(cells[5]!.text()).toBe('—')
    wrapper.unmount()
  })

  it('shows errors and allows read-only retry', async () => {
    vi.mocked(getHosts).mockRejectedValueOnce(new Error('服务不可用')).mockResolvedValueOnce([])
    const wrapper = mount(HostsPage)
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('服务不可用')
    await wrapper.get('[role="alert"] button').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('暂无主机资产')
    wrapper.unmount()
  })

  it.each([
    ['alerts', undefined],
  ] as const)('loads %s using the correct server-side category', async (section, category) => {
    vi.mocked(getAlerts).mockResolvedValue({ alerts: [], totalHits: 0, page: 0, size: 20 })
    const wrapper = mount(AlertsPage, { props: { section } })
    await flushPromises()
    expect(getAlerts).toHaveBeenCalledWith(0, '', category, expect.any(AbortSignal))
    expect(wrapper.text()).toContain('暂无匹配告警')
    wrapper.unmount()
  })

  it('uses server pagination and shows selected alert details', async () => {
    vi.mocked(getAlerts).mockResolvedValue({
      alerts: [{ id: 'alert-1', source: { title: '策略告警', severity: 'HIGH', details: { rule: 'test-rule' } } }],
      totalHits: 21, page: 0, size: 20,
    })
    const wrapper = mount(AlertsPage, { props: { section: 'alerts' } })
    await flushPromises()
    await wrapper.get('.text-button').trigger('click')
    expect(wrapper.get('pre').text()).toContain('test-rule')
    const next = wrapper.findAll('.pagination button')[1]!
    await next.trigger('click')
    await flushPromises()
    expect(getAlerts).toHaveBeenLastCalledWith(1, '', undefined, expect.any(AbortSignal))
    wrapper.unmount()
  })
})