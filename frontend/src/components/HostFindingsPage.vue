<script setup lang="ts" generic="T extends string">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { text, type HostFindingsOverview } from '../api'

const props = defineProps<{
  kind: 'compliance' | 'host-defense'
  loadOverview: (item?: T, signal?: AbortSignal) => Promise<HostFindingsOverview<T>>
}>()
const config = {
  compliance: {
    title: '合规管理', subject: '合规', eyebrow: 'HOST COMPLIANCE', statsLabel: '合规项统计',
    description: '按主机查看六类不合规项，仅统计未处理（OPEN）记录，不执行检测或修复。',
    source: '六类合规明细表', totalLabel: '不合规项总数', resetLabel: '全部合规项',
  },
  'host-defense': {
    title: '主机防御', subject: '防御', eyebrow: 'HOST DEFENSE', statsLabel: '防御项统计',
    description: '按主机查看五类入侵防御与七类主动防御，仅统计未处理（OPEN）记录，不执行防御处置。',
    source: '十二类防御明细表', totalLabel: '防御项总数', resetLabel: '全部防御项',
  },
}
const view = computed(() => config[props.kind])
const overview = shallowRef<HostFindingsOverview<T> | null>(null)
const selected = shallowRef<T>()
const query = ref('')
const loading = ref(true)
const error = ref('')
let controller: AbortController | undefined
const selectedInfo = computed(() => overview.value?.items.find(item => item.type === selected.value))
const hosts = computed(() => (overview.value?.hosts ?? []).filter(host =>
  [host.hostIp, host.hostGroup ?? '', ...host.tags].some(value => value.toLowerCase().includes(query.value.toLowerCase()))))

async function load() {
  controller?.abort()
  const request = new AbortController()
  controller = request
  loading.value = true
  error.value = ''
  try {
    const data = await props.loadOverview(selected.value, request.signal)
    if (!request.signal.aborted) overview.value = data
  } catch (cause) {
    if (!request.signal.aborted) error.value = cause instanceof Error ? cause.message : `无法读取主机${view.value.subject}信息。`
  } finally {
    if (!request.signal.aborted) loading.value = false
  }
}

function select(item?: T) {
  selected.value = item
  void load()
}

onMounted(load)
onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <section>
    <div class="page-heading">
      <div><span class="eyebrow">{{ view.eyebrow }}</span><h1>{{ view.title }}</h1><p>{{ view.description }}</p></div>
      <button @click="load" :disabled="loading">↻ 刷新数据</button>
    </div>
    <div v-if="overview" class="metrics finding-metrics" :class="`${kind}-metrics`" :aria-label="view.statsLabel">
      <button v-for="item in overview.items" :key="item.type" :aria-pressed="selected === item.type"
        :disabled="loading" :class="{ active: selected === item.type }" @click="select(item.type)">
        <span>{{ item.label }}</span><strong>{{ loading || error ? '—' : item.total }}</strong><small>未处理记录总数 · 点击按主机查看</small>
      </button>
    </div>
    <div class="panel">
      <div class="panel-heading">
        <div>
          <h2>{{ selectedInfo ? `${selectedInfo.label}主机列表` : `主机${view.subject}概览` }}</h2>
          <span>{{ selectedInfo ? `数据表：${selectedInfo.tableName} · 仅显示有该项 OPEN 记录的主机` : `数据来源：PostgreSQL ${view.source} · 展示全部主机` }}</span>
        </div>
        <div class="host-controls">
          <button v-if="selected" @click="select()" :disabled="loading">{{ view.resetLabel }}</button>
          <input v-model="query" :aria-label="`搜索${view.subject}主机`" placeholder="搜索 IP、分组或标签" type="search" />
        </div>
      </div>
      <div v-if="loading" class="empty" role="status">正在读取主机{{ view.subject }}信息…</div>
      <div v-else-if="error" class="empty error" role="alert">{{ error }}<button @click="load">重新加载</button></div>
      <div v-else-if="!hosts.length" class="empty">
        {{ query ? '没有匹配的主机。' : selectedInfo ? `暂无${selectedInfo.label}未处理记录对应的主机。` : `暂无主机资产或未处理${view.subject}记录。` }}
      </div>
      <div v-else class="table-scroll">
        <table>
          <thead><tr><th>主机 IP</th><th>分组</th><th>标签</th><th>{{ selectedInfo ? `${selectedInfo.label}项数` : view.totalLabel }}</th></tr></thead>
          <tbody>
            <tr v-for="host in hosts" :key="host.hostId ?? host.hostIp">
              <td class="mono">{{ host.hostIp }}<small v-if="!host.hostId" class="row-id">未登记资产</small></td>
              <td>{{ text(host.hostGroup) }}</td>
              <td><div v-if="host.tags.length" class="host-tags"><span v-for="(tag, index) in host.tags" :key="index" class="badge">{{ tag }}</span></div><span v-else>—</span></td>
              <td><span class="badge" :class="{ 'severity-high': host.findingCount > 0 }">{{ host.findingCount }}</span></td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </section>
</template>

<style scoped>
.finding-metrics { grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); }
.finding-metrics button { text-align: left; white-space: normal; padding: 20px; border-radius: 11px; }
.finding-metrics button.active { border-color: #4877e9; background: #f0f5ff; box-shadow: inset 0 3px #4877e9; }
.finding-metrics button > span { color: #75849b; font-size: 12px; }
.finding-metrics button small { color: #8d9ab0; font-size: 10px; }
.host-controls { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; }
.host-controls input { min-width: 0; width: 240px; max-width: 100%; }
.host-tags { display: flex; flex-wrap: wrap; gap: 6px; max-width: 400px; white-space: normal; }
.host-tags .badge { overflow-wrap: anywhere; }
</style>
