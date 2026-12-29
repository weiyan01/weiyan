<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import FlowDiagram from '../components/FlowDiagram.vue'
import {
  date, getMicrosegmentationFlows, getMicrosegmentationPolicies, setMicrosegmentationPolicyEnabled,
  text, type MicrosegmentationFlow, type MicrosegmentationPolicy,
} from '../api'

const records = ref<MicrosegmentationFlow[]>([])
const view = ref<'diagram' | 'table'>('diagram')
const tab = ref<'flows' | 'policies'>('flows')
const query = ref('')
const page = ref(0)
const loading = ref(true)
const error = ref('')
let controller: AbortController | undefined
const filtered = computed(() => records.value.filter(record =>
  [record.sourceIp, record.destinationIp, record.protocol ?? '', record.policyName ?? '', record.direction ?? '',
    String(record.sourcePort ?? ''), String(record.destinationPort ?? '')]
    .some(value => value.toLowerCase().includes(query.value.toLowerCase()))))
const internet = computed(() => filtered.value.filter(record => record.trafficType === 'INTERNET'))
const eastWest = computed(() => filtered.value.filter(record => record.trafficType === 'EAST_WEST'))
const unknown = computed(() => filtered.value.filter(record => record.trafficType === 'UNKNOWN').length)
const pages = computed(() => Math.max(1, Math.ceil(filtered.value.length / 20)))
const rows = computed(() => filtered.value.slice(page.value * 20, (page.value + 1) * 20))
const columns: { key: keyof MicrosegmentationFlow; title: string; date?: boolean }[] = [
  { key: 'sourceIp', title: '源 IP' }, { key: 'destinationIp', title: '目的 IP' },
  { key: 'sourcePort', title: '源端口' }, { key: 'destinationPort', title: '目的端口' },
  { key: 'protocol', title: '协议' }, { key: 'direction', title: '方向（数据库）' },
  { key: 'hostIp', title: '主机 IP' }, { key: 'eventType', title: '事件类型' },
  { key: 'severity', title: '级别' }, { key: 'status', title: '状态' },
  { key: 'policyName', title: '策略名称' }, { key: 'action', title: '动作' },
  { key: 'description', title: '描述' }, { key: 'detectedAt', title: '检测时间', date: true },
  { key: 'createdAt', title: '创建时间', date: true }, { key: 'updatedAt', title: '更新时间', date: true },
  { key: 'id', title: '记录 ID' },
]

const policies = ref<MicrosegmentationPolicy[]>([])
const policyQuery = ref('')
const policyLoading = ref(true)
const policyError = ref('')
const toggleError = ref('')
const toggling = ref('')
let policyController: AbortController | undefined
const enabledCount = computed(() => policies.value.filter(item => item.enabled).length)
const policyRows = computed(() => policies.value.filter(item =>
  [item.name, item.sourceValue, item.destinationValue, item.service ?? '', item.description ?? '',
    policyTypeName(item.type)]
    .some(value => value.toLowerCase().includes(policyQuery.value.toLowerCase()))))

function policyTypeName(type: MicrosegmentationPolicy['type']): string {
  return type === 'BLACKLIST' ? '黑名单' : '白名单'
}

function endpoint(type: MicrosegmentationPolicy['sourceType'], value: string): string {
  return `${type === 'GROUP' ? '分组' : 'IP'} ${value}`
}

function rule(item: MicrosegmentationPolicy): string {
  return item.service ? `服务 ${item.service}` : `端口 ${text(item.port)}`
}

function activeWindow(item: MicrosegmentationPolicy): string {
  if (!item.activeFrom || !item.activeTo) return '全天'
  return `${item.activeFrom.slice(0, 5)} – ${item.activeTo.slice(0, 5)}`
}

function frequency(item: MicrosegmentationPolicy): string {
  if (item.frequencyLimit === null || item.frequencyWindowSeconds === null) return '不限'
  return `${item.frequencyLimit} 次 / ${item.frequencyWindowSeconds} 秒`
}

async function load() {
  controller?.abort()
  const request = new AbortController()
  controller = request
  loading.value = true
  error.value = ''
  records.value = []
  page.value = 0
  try {
    const data = await getMicrosegmentationFlows(request.signal)
    if (!request.signal.aborted) records.value = data
  } catch (cause) {
    if (!request.signal.aborted) error.value = cause instanceof Error ? cause.message : '无法读取微隔离流量。'
  } finally {
    if (!request.signal.aborted) loading.value = false
  }
}

async function loadPolicies() {
  policyController?.abort()
  const request = new AbortController()
  policyController = request
  policyLoading.value = true
  policyError.value = ''
  toggleError.value = ''
  try {
    const data = await getMicrosegmentationPolicies(request.signal)
    if (!request.signal.aborted) policies.value = data
  } catch (cause) {
    if (!request.signal.aborted) policyError.value = cause instanceof Error ? cause.message : '无法读取微隔离策略。'
  } finally {
    if (!request.signal.aborted) policyLoading.value = false
  }
}

/** 切换启用状态后写回列表；失败时保留原状态并提示，避免页面与数据库不一致。 */
async function togglePolicy(item: MicrosegmentationPolicy) {
  if (toggling.value) return
  toggling.value = item.id
  toggleError.value = ''
  try {
    const updated = await setMicrosegmentationPolicyEnabled(item.id, !item.enabled)
    policies.value = policies.value.map(policy => policy.id === updated.id ? updated : policy)
  } catch (cause) {
    toggleError.value = cause instanceof Error ? cause.message : '无法切换策略状态。'
  } finally {
    toggling.value = ''
  }
}

function refresh() {
  if (tab.value === 'flows') load()
  else loadPolicies()
}

watch(query, () => { page.value = 0 })
onMounted(() => {
  load()
  loadPolicies()
})
onBeforeUnmount(() => {
  controller?.abort()
  policyController?.abort()
})
</script>

<template>
  <section>
    <div class="page-heading">
      <div><span class="eyebrow">MICROSEGMENTATION FLOWS</span><h1>微隔离</h1><p>展示 PostgreSQL 流量记录与策略定义；启用策略命中流量会标记 BLOCKED，页面不执行其他隔离操作。</p></div>
      <button @click="refresh" :disabled="loading || policyLoading">↻ 刷新数据</button>
    </div>
    <div class="page-tabs" role="group" aria-label="页面切换">
      <button :aria-pressed="tab === 'flows'" @click="tab = 'flows'">流量视图</button>
      <button :aria-pressed="tab === 'policies'" @click="tab = 'policies'">策略管理</button>
    </div>
    <template v-if="tab === 'flows'">
      <div class="metrics">
        <article><span>匹配流量记录</span><strong>{{ loading || error ? '—' : filtered.length }}</strong><small>图形与表格使用同一份数据</small></article>
        <article><span>互联网流向</span><strong>{{ loading || error ? '—' : internet.length }}</strong><small>至少一端为非内网地址</small></article>
        <article><span>东西流向</span><strong>{{ loading || error ? '—' : eastWest.length }}</strong><small>来源与目的均为内网地址</small></article>
      </div>
      <div class="flow-toolbar">
        <div class="view-switch" role="group" aria-label="视图切换">
          <button :aria-pressed="view === 'diagram'" @click="view = 'diagram'">流向视图</button>
          <button :aria-pressed="view === 'table'" @click="view = 'table'">表格视图</button>
        </div>
        <input v-model="query" aria-label="搜索流量" placeholder="搜索 IP、端口、协议或策略" type="search" />
      </div>
      <p class="flow-note">按地址范围划分：IPv4 私网、IPv6 ULA 和本地地址视为内网。图中连线表示记录条数，不代表字节流量；图形汇总全部匹配记录，不受表格分页影响。</p>
      <div v-if="loading" class="panel empty" role="status">正在读取微隔离流量…</div>
      <div v-else-if="error" class="panel empty error" role="alert">{{ error }}<button @click="load">重新加载</button></div>
      <template v-else>
        <p v-if="unknown" class="classification-warning" role="status">{{ unknown }} 条记录的 IP 无法分类，已保留在表格视图中。</p>
        <div v-if="view === 'diagram'" class="flow-panels">
          <FlowDiagram title="互联网流向" :records="internet" />
          <FlowDiagram title="东西流向" :records="eastWest" />
        </div>
        <section v-else class="panel" aria-label="流量明细表">
          <div class="panel-heading"><div><h2>流量明细</h2><span>数据表：microsegmentation_flows · 全部状态 · 每页 20 条</span></div></div>
          <div v-if="!filtered.length" class="empty">{{ records.length ? '没有匹配的流量记录。' : '暂无微隔离流量记录。' }}</div>
          <div v-else class="table-scroll">
            <table><thead><tr><th v-for="column in columns" :key="column.key">{{ column.title }}</th></tr></thead>
              <tbody><tr v-for="record in rows" :key="record.id">
                <td v-for="column in columns" :key="column.key" :title="text(record[column.key])">
                  {{ column.date ? date(record[column.key]) : text(record[column.key]) }}
                </td>
              </tr></tbody>
            </table>
          </div>
          <div class="pagination"><span>共 {{ filtered.length }} 条 · 第 {{ page + 1 }} / {{ pages }} 页</span><div><button :disabled="page === 0" @click="page--">上一页</button><button :disabled="page + 1 >= pages" @click="page++">下一页</button></div></div>
        </section>
      </template>
    </template>
    <template v-else>
      <div class="metrics">
        <article><span>策略总数</span><strong>{{ policyLoading || policyError ? '—' : policies.length }}</strong><small>黑名单与白名单合计</small></article>
        <article><span>启用中策略</span><strong>{{ policyLoading || policyError ? '—' : enabledCount }}</strong><small>参与流量匹配并标记 BLOCKED</small></article>
        <article><span>已停用策略</span><strong>{{ policyLoading || policyError ? '—' : policies.length - enabledCount }}</strong><small>只展示策略定义，不标记流量</small></article>
      </div>
      <div class="flow-toolbar">
        <input v-model="policyQuery" aria-label="搜索策略" placeholder="搜索策略名称、分组、服务或描述" type="search" />
      </div>
      <p class="flow-note">策略的源与目的可以是 IP 或主机分组，规则为端口或服务名；启用后命中黑名单、或白名单访问频次超限的流量会被标记 BLOCKED，停用时只展示策略定义。</p>
      <div v-if="policyLoading" class="panel empty" role="status">正在读取微隔离策略…</div>
      <div v-else-if="policyError" class="panel empty error" role="alert">{{ policyError }}<button @click="loadPolicies">重新加载</button></div>
      <section v-else class="panel" aria-label="策略管理">
        <div class="panel-heading"><div><h2>策略管理</h2><span>数据表：microsegmentation_policies · 共 {{ policies.length }} 条 · 启用 {{ enabledCount }} 条</span></div></div>
        <p v-if="toggleError" class="classification-warning" role="status">{{ toggleError }}</p>
        <div v-if="!policyRows.length" class="empty">{{ policies.length ? '没有匹配的策略。' : '暂无微隔离策略。' }}</div>
        <div v-else class="table-scroll">
          <table>
            <thead><tr><th>策略名称</th><th>类型</th><th>来源</th><th>目的</th><th>规则</th><th>生效时段</th><th>访问频次</th><th>状态</th><th>操作</th></tr></thead>
            <tbody><tr v-for="item in policyRows" :key="item.id">
              <td :title="item.name">{{ item.name }}</td>
              <td><span class="policy-tag" :class="item.type === 'BLACKLIST' ? 'blacklist' : 'whitelist'">{{ policyTypeName(item.type) }}</span></td>
              <td :title="item.sourceValue">{{ endpoint(item.sourceType, item.sourceValue) }}</td>
              <td :title="item.destinationValue">{{ endpoint(item.destinationType, item.destinationValue) }}</td>
              <td>{{ rule(item) }}</td>
              <td>{{ activeWindow(item) }}</td>
              <td>{{ frequency(item) }}</td>
              <td><span class="policy-state" :class="item.enabled ? 'on' : 'off'">{{ item.enabled ? '启用中' : '已停用' }}</span></td>
              <td><button class="policy-toggle" :disabled="toggling === item.id" @click="togglePolicy(item)">{{ item.enabled ? '停用' : '启用' }}</button></td>
            </tr></tbody>
          </table>
        </div>
      </section>
    </template>
  </section>
</template>

<style scoped>
.page-tabs { display: flex; gap: 6px; margin-bottom: 18px; }
.page-tabs button[aria-pressed="true"] { background: #2c508e; color: white; border-color: #2c508e; }
.flow-toolbar { display: flex; justify-content: space-between; align-items: center; gap: 16px; flex-wrap: wrap; margin-bottom: 14px; }
.view-switch { display: flex; gap: 6px; }
.view-switch button[aria-pressed="true"] { background: #2c508e; color: white; border-color: #2c508e; }
.flow-note { margin-bottom: 18px; }
.flow-panels { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px; }
.classification-warning { padding: 12px 16px; color: #a15c16; background: #fff5e8; border-radius: 7px; margin-bottom: 16px; }
.policy-tag { display: inline-block; padding: 2px 8px; border-radius: 10px; font-size: 12px; }
.policy-tag.blacklist { color: #b42318; background: #fdecea; }
.policy-tag.whitelist { color: #1f6f43; background: #e8f5ec; }
.policy-state { font-size: 12px; }
.policy-state.on { color: #1f6f43; }
.policy-state.off { color: #6b7280; }
td { max-width: 320px; overflow: hidden; text-overflow: ellipsis; }
@media (max-width: 1100px) { .flow-panels { grid-template-columns: 1fr; } }
@media (max-width: 650px) { .flow-toolbar input { width: 100%; min-width: 0; } }
</style>