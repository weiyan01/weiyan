<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { categoryName, date, getAlerts, text, type Alert, type Category } from '../api'

type Section = 'alerts'
const props = defineProps<{ section: Section }>()
const config: Record<Section, { title: string; eyebrow: string; description: string; category?: Category; columns: { key: string; title: string }[] }> = {
  alerts: { title: '告警管理', eyebrow: 'ALERT CENTER', description: '集中查看所有服务写入的告警，可搜索并浏览原始信息。', columns: [{ key: 'category', title: '所属服务' }] },
}
const view = computed(() => config[props.section])
const alerts = ref<Alert[]>([])
const total = ref(0)
const page = ref(0)
const query = ref('')
const appliedQuery = ref('')
const loading = ref(true)
const error = ref('')
const selected = ref<Alert | null>(null)
let controller: AbortController | undefined
const accessiblePages = computed(() => Math.ceil(Math.min(total.value, 10000) / 20))
const urgent = computed(() => alerts.value.filter(item => ['HIGH', 'CRITICAL'].includes(text(item.source.severity))).length)

async function load() {
  // 分类在服务端分页前筛选；页面切换时取消旧查询。
  controller?.abort()
  const request = new AbortController()
  controller = request
  loading.value = true
  error.value = ''
  selected.value = null
  alerts.value = []
  total.value = 0
  try {
    const data = await getAlerts(page.value, appliedQuery.value, view.value.category, request.signal)
    if (request.signal.aborted) return
    alerts.value = data.alerts
    total.value = data.totalHits
  } catch (cause) {
    if (!request.signal.aborted) error.value = cause instanceof Error ? cause.message : '无法读取告警信息。'
  } finally {
    if (!request.signal.aborted) loading.value = false
  }
}
function search() {
  appliedQuery.value = query.value
  page.value = 0
  void load()
}
function navigate(next: number) {
  page.value = next
  void load()
}
watch(() => props.section, () => {
  page.value = 0
  query.value = ''
  appliedQuery.value = ''
  void load()
}, { immediate: true })
onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <section>
    <div class="page-heading"><div><span class="eyebrow">{{ view.eyebrow }}</span><h1>{{ view.title }}</h1><p>{{ view.description }}</p></div><button @click="load" :disabled="loading">↻ 刷新数据</button></div>
    <div class="metrics">
      <article><span>匹配告警总数</span><strong>{{ loading || error ? '—' : total }}</strong><small>服务端筛选后的命中数</small></article>
      <article><span>当前页高危告警</span><strong>{{ loading || error ? '—' : urgent }}</strong><small>HIGH / CRITICAL · 仅统计当前页</small></article>
      <article><span>当前页记录</span><strong>{{ loading || error ? '—' : alerts.length }}</strong><small>每页最多 20 条</small></article>
    </div>
    <div class="panel">
      <div class="panel-heading"><div><h2>告警信息</h2><span>只读查询 · 点击标题查看完整信息</span></div><form @submit.prevent="search"><input v-model="query" aria-label="搜索告警" maxlength="256" placeholder="搜索标题、主机或关键字" type="search" /><button :disabled="loading" type="submit">查询</button></form></div>
      <div v-if="loading" class="empty" role="status">正在读取告警信息…</div>
      <div v-else-if="error" class="empty error" role="alert">{{ error }}<button @click="load">重新加载</button></div>
      <div v-else-if="!alerts.length" class="empty">暂无匹配告警。可通过测试模拟器生成数据，或调整搜索条件。</div>
      <div v-else class="table-scroll">
        <table><thead><tr><th>告警标题 / 类型</th><th>主机</th><th>级别</th><th v-for="column in view.columns" :key="column.key">{{ column.title }}</th><th>状态</th><th>检测时间</th></tr></thead>
          <tbody><tr v-for="item in alerts" :key="item.id">
            <td><button class="text-button" @click="selected = item">{{ text(item.source.title) }}</button><small class="row-id">{{ text(item.source.type) }}</small></td>
            <td>{{ text(item.source.hostname) }}</td><td><span class="badge" :class="`severity-${text(item.source.severity).toLowerCase()}`">{{ text(item.source.severity) }}</span></td>
            <td v-for="column in view.columns" :key="column.key">{{ column.key === 'category' ? categoryName(item.source.category) : text(item.source[column.key]) }}</td>
            <td><span class="badge">{{ text(item.source.status) }}</span></td><td>{{ date(item.source.detectedAt) }}</td>
          </tr></tbody>
        </table>
      </div>
      <div v-if="!loading && !error" class="pagination"><span>第 {{ page + 1 }} 页 / {{ Math.max(accessiblePages, 1) }} 页<span v-if="total > 10000"> · ES 仅支持浏览前 10,000 条，请缩小查询范围</span></span><div><button :disabled="page === 0" @click="navigate(page - 1)">上一页</button><button :disabled="page + 1 >= accessiblePages" @click="navigate(page + 1)">下一页</button></div></div>
    </div>
    <section v-if="selected" class="panel detail-panel" aria-label="告警详情">
      <div class="panel-heading"><div><h2>告警详情</h2><span class="mono">{{ selected.id }}</span></div><button @click="selected = null">收起详情</button></div>
      <pre>{{ JSON.stringify(selected.source, null, 2) }}</pre>
    </section>
  </section>
</template>
