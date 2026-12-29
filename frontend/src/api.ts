export interface Host {
  id: string
  hostname: string
  ipAddress: string
  operatingSystem: string
  status: string
  hostGroup: string | null
  tags: string[]
  createdAt: string
  updatedAt: string
}

export interface Alert {
  id: string
  source: Record<string, unknown>
}

export interface AlertPage {
  alerts: Alert[]
  totalHits: number
  page: number
  size: number
}

export type Category = 'INTRUSION' | 'VULNERABILITY' | 'MICROSEGMENTATION'

const complianceTypes = ['VULNERABILITY', 'WEAK_PASSWORD', 'HIGH_RISK_PORT', 'MALWARE', 'FILE_INTEGRITY', 'BASELINE'] as const
export type ComplianceItem = typeof complianceTypes[number]

const hostDefenseTypes = [
  'BRUTE_FORCE', 'ILLEGAL_IP_LOGIN', 'ILLEGAL_ACCOUNT_LOGIN', 'REVERSE_SHELL', 'ROOTKIT',
  'DDOS', 'APPLICATION_WHITELIST', 'EXTERNAL_DEVICE', 'PING_ATTACK', 'BUFFER_OVERFLOW',
  'DISK_FORMAT', 'PROCESS_PROTECTION',
] as const
export type HostDefenseItem = typeof hostDefenseTypes[number]

export interface FindingTotal<T extends string> {
  type: T
  label: string
  tableName: string
  total: number
}

export interface FindingHost {
  hostId: string | null
  hostname: string | null
  hostIp: string
  hostGroup: string | null
  tags: string[]
  findingCount: number
}

export interface HostFindingsOverview<T extends string> {
  items: FindingTotal<T>[]
  hosts: FindingHost[]
  selectedItem: T | null
}

export type ComplianceTotal = FindingTotal<ComplianceItem>
export type ComplianceHost = FindingHost
export type ComplianceOverview = HostFindingsOverview<ComplianceItem>
export type HostDefenseOverview = HostFindingsOverview<HostDefenseItem>

export type FlowTrafficType = 'INTERNET' | 'EAST_WEST' | 'UNKNOWN'

const policyTypes = ['BLACKLIST', 'WHITELIST'] as const
export type PolicyType = typeof policyTypes[number]

const policyEndpointTypes = ['IP', 'GROUP'] as const
export type PolicyEndpointType = typeof policyEndpointTypes[number]

export interface MicrosegmentationPolicy {
  id: string
  name: string
  type: PolicyType
  sourceType: PolicyEndpointType
  sourceValue: string
  destinationType: PolicyEndpointType
  destinationValue: string
  port: number | null
  service: string | null
  activeFrom: string | null
  activeTo: string | null
  frequencyLimit: number | null
  frequencyWindowSeconds: number | null
  enabled: boolean
  description: string | null
  createdAt: string
  updatedAt: string
}

export interface MicrosegmentationFlow {
  id: string
  hostIp: string
  sourceIp: string
  destinationIp: string
  sourcePort: number | null
  destinationPort: number | null
  protocol: string | null
  direction: string | null
  eventType: string
  severity: string
  status: string
  policyName: string | null
  action: string | null
  description: string | null
  detectedAt: string
  createdAt: string
  updatedAt: string
  trafficType: FlowTrafficType
}

function record(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function host(value: unknown): value is Host {
  return record(value) && ['id', 'hostname', 'ipAddress', 'operatingSystem', 'status', 'createdAt', 'updatedAt']
    .every(key => typeof value[key] === 'string')
    && (value.hostGroup === null || typeof value.hostGroup === 'string')
    && Array.isArray(value.tags) && value.tags.every(tag => typeof tag === 'string')
}

function alert(value: unknown): value is Alert {
  return record(value) && typeof value.id === 'string' && record(value.source)
}

function findingItem<T extends string>(value: unknown, types: readonly T[]): value is T {
  return types.some(type => type === value)
}

function count(value: unknown): value is number {
  return typeof value === 'number' && Number.isSafeInteger(value) && value >= 0
}

function nullableText(value: unknown): value is string | null {
  return value === null || typeof value === 'string'
}

function port(value: unknown): value is number | null {
  return value === null || (count(value) && value <= 65535)
}

function flow(value: unknown): value is MicrosegmentationFlow {
  return record(value)
    && ['id', 'hostIp', 'sourceIp', 'destinationIp', 'eventType', 'severity', 'status', 'detectedAt', 'createdAt', 'updatedAt']
      .every(key => typeof value[key] === 'string')
    && ['protocol', 'direction', 'policyName', 'action', 'description'].every(key => nullableText(value[key]))
    && ['sourcePort', 'destinationPort'].every(key => port(value[key]))
    && typeof value.trafficType === 'string' && ['INTERNET', 'EAST_WEST', 'UNKNOWN'].includes(value.trafficType)
}

function policy(value: unknown): value is MicrosegmentationPolicy {
  return record(value)
    && ['id', 'name', 'sourceValue', 'destinationValue', 'createdAt', 'updatedAt'].every(key => typeof value[key] === 'string')
    && findingItem(value.type, policyTypes) && findingItem(value.sourceType, policyEndpointTypes)
    && findingItem(value.destinationType, policyEndpointTypes)
    && typeof value.enabled === 'boolean'
    && ['port', 'frequencyLimit', 'frequencyWindowSeconds'].every(key => port(value[key]))
    && ['service', 'activeFrom', 'activeTo', 'description'].every(key => nullableText(value[key]))
}

function findingsOverview<T extends string>(value: unknown, types: readonly T[]): value is HostFindingsOverview<T> {
  return record(value) && (value.selectedItem === null || findingItem(value.selectedItem, types))
    && Array.isArray(value.items) && value.items.length === types.length
    && value.items.every(item => record(item) && findingItem(item.type, types)
      && typeof item.label === 'string' && typeof item.tableName === 'string' && count(item.total))
    && new Set(value.items.map(item => item.type)).size === types.length
    && Array.isArray(value.hosts) && value.hosts.every(host => record(host)
      && nullableText(host.hostId) && nullableText(host.hostname) && typeof host.hostIp === 'string'
      && nullableText(host.hostGroup) && Array.isArray(host.tags) && host.tags.every(tag => typeof tag === 'string')
      && count(host.findingCount) && (value.selectedItem === null || host.findingCount > 0))
}

/** Only GET requests are exposed; HTTP and malformed-response failures remain visible. */
async function get(path: string, signal?: AbortSignal): Promise<unknown> {
  const response = await fetch(`/api${path}`, { signal, headers: { Accept: 'application/json' } })
  if (!response.ok) throw new Error(`请求失败（HTTP ${response.status}），请检查网关、服务和数据库连接。`)
  return response.json()
}

export async function getHosts(signal?: AbortSignal): Promise<Host[]> {
  const data = await get('/hosts', signal)
  if (!Array.isArray(data) || !data.every(host)) throw new Error('主机接口返回的数据格式不正确。')
  return data
}

export async function getComplianceOverview(item?: ComplianceItem, signal?: AbortSignal): Promise<ComplianceOverview> {
  return getFindingsOverview('/compliance/hosts', complianceTypes, '合规', item, signal)
}

export async function getHostDefenseOverview(item?: HostDefenseItem, signal?: AbortSignal): Promise<HostDefenseOverview> {
  return getFindingsOverview('/host-defense/hosts', hostDefenseTypes, '主机防御', item, signal)
}

export async function getMicrosegmentationFlows(signal?: AbortSignal): Promise<MicrosegmentationFlow[]> {
  const data = await get('/microsegmentation/flows', signal)
  if (!Array.isArray(data) || !data.every(flow)) throw new Error('微隔离流量接口返回的数据格式不正确。')
  return data
}

export async function getMicrosegmentationPolicies(signal?: AbortSignal): Promise<MicrosegmentationPolicy[]> {
  const data = await get('/microsegmentation/policies', signal)
  if (!Array.isArray(data) || !data.every(policy)) throw new Error('微隔离策略接口返回的数据格式不正确。')
  return data
}

/** 启用后策略参与流量标记，停用后仅保留策略展示；仅这一个写操作会修改服务端状态。 */
export async function setMicrosegmentationPolicyEnabled(id: string, enabled: boolean): Promise<MicrosegmentationPolicy> {
  const response = await fetch(`/api/microsegmentation/policies/${encodeURIComponent(id)}/enabled`, {
    method: 'PATCH',
    headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
    body: JSON.stringify({ enabled }),
  })
  if (!response.ok) throw new Error(`请求失败（HTTP ${response.status}），请检查网关、服务和数据库连接。`)
  const data: unknown = await response.json()
  if (!policy(data)) throw new Error('微隔离策略接口返回的数据格式不正确。')
  return data
}

async function getFindingsOverview<T extends string>(
  path: string, types: readonly T[], label: string, item?: T, signal?: AbortSignal,
): Promise<HostFindingsOverview<T>> {
  const params = new URLSearchParams()
  if (item) params.set('item', item)
  const data = await get(`${path}${params.size ? `?${params}` : ''}`, signal)
  if (!findingsOverview(data, types) || data.selectedItem !== (item ?? null)) {
    throw new Error(`${label}接口返回的数据格式不正确。`)
  }
  return data
}

export async function getAlerts(page: number, query: string, category?: Category, signal?: AbortSignal): Promise<AlertPage> {
  const params = new URLSearchParams({ page: String(page), size: '20' })
  if (query.trim()) params.set('q', query.trim())
  if (category) params.set('category', category)
  const data = await get(`/alerts?${params}`, signal)
  if (!record(data) || !Array.isArray(data.alerts) || !data.alerts.every(alert)
    || typeof data.totalHits !== 'number' || !Number.isSafeInteger(data.totalHits) || data.totalHits < 0
    || data.page !== page || data.size !== 20) throw new Error('告警接口返回的数据格式不正确。')
  return { alerts: data.alerts, totalHits: data.totalHits, page, size: 20 }
}

export function text(value: unknown): string {
  if (value === null || value === undefined || value === '') return '—'
  return typeof value === 'object' ? JSON.stringify(value) : String(value)
}

export function date(value: unknown): string {
  if (typeof value !== 'string' || !value) return '—'
  const time = new Date(value)
  return Number.isNaN(time.getTime()) ? value : time.toLocaleString('zh-CN', { hour12: false })
}

export function categoryName(value: unknown): string {
  return ({ INTRUSION: '合规管理', VULNERABILITY: '主机防御', MICROSEGMENTATION: '微隔离' } as Record<string, string>)[text(value)] || text(value)
}