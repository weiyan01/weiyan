<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, ref } from 'vue'
import { date, getHosts, text, type Host } from '../api'

const hosts = ref<Host[]>([])
const query = ref('')
const loading = ref(true)
const error = ref('')
const updated = ref('')
let controller: AbortController | undefined
const filtered = computed(() => hosts.value.filter(host =>
  [host.hostname, host.ipAddress, host.operatingSystem, host.status].some(value => value.toLowerCase().includes(query.value.toLowerCase()))))
const systems = computed(() => new Set(hosts.value.map(host => host.operatingSystem)).size)

async function load() {
  // 取消上次读取，避免较慢的旧响应覆盖新数据。
  controller?.abort()
  const request = new AbortController()
  controller = request
  loading.value = true
  error.value = ''
  hosts.value = []
  try {
    const data = await getHosts(request.signal)
    if (request.signal.aborted) return
    hosts.value = data
    updated.value = new Date().toLocaleTimeString('zh-CN', { hour12: false })
  } catch (cause) {
    if (!request.signal.aborted) error.value = cause instanceof Error ? cause.message : '无法读取主机信息。'
  } finally {
    if (!request.signal.aborted) loading.value = false
  }
}
onMounted(load)
onBeforeUnmount(() => controller?.abort())
</script>

<template>
  <section>
    <div class="page-heading"><div><span class="eyebrow">ASSET INVENTORY</span><h1>主机资产</h1><p>查看已登记主机的资产信息与运行状态。</p></div><button @click="load" :disabled="loading">↻ 刷新数据</button></div>
    <div class="metrics">
      <article><span>登记主机</span><strong>{{ loading || error ? '—' : hosts.length }}</strong><small>资源服务完整清单</small></article>
      <article><span>操作系统类型</span><strong>{{ loading || error ? '—' : systems }}</strong><small>根据资产记录统计</small></article>
      <article><span>当前筛选结果</span><strong>{{ loading || error ? '—' : filtered.length }}</strong><small>按主机名、IP 或状态搜索</small></article>
    </div>
    <div class="panel">
      <div class="panel-heading"><div><h2>资产清单</h2><span>{{ updated && !error ? `最近读取 ${updated}` : '数据来源：主机资源服务' }}</span></div><input v-model="query" aria-label="搜索主机" placeholder="搜索主机名、IP、系统或状态" type="search" /></div>
      <div v-if="loading" class="empty" role="status">正在读取主机资产…</div>
      <div v-else-if="error" class="empty error" role="alert">{{ error }}<button @click="load">重新加载</button></div>
      <div v-else-if="!filtered.length" class="empty">{{ hosts.length ? '没有匹配的主机。' : '暂无主机资产，请先在资源服务中登记主机。' }}</div>
      <div v-else class="table-scroll">
        <table><thead><tr><th>主机名称</th><th>IP 地址</th><th>操作系统</th><th>状态</th><th>分组</th><th>标签</th><th>创建时间</th><th>更新时间</th></tr></thead>
          <tbody><tr v-for="host in filtered" :key="host.id"><td><strong>{{ host.hostname }}</strong><small class="row-id">{{ host.id }}</small></td><td class="mono">{{ host.ipAddress }}</td><td>{{ host.operatingSystem }}</td><td><span class="badge">{{ host.status }}</span></td><td>{{ text(host.hostGroup) }}</td><td><div v-if="host.tags.length" class="host-tags"><span v-for="(tag, index) in host.tags" :key="index" class="badge">{{ tag }}</span></div><span v-else>—</span></td><td>{{ date(host.createdAt) }}</td><td>{{ date(host.updatedAt) }}</td></tr></tbody>
        </table>
      </div>
    </div>
  </section>
</template>

<style scoped>
.host-tags { display: flex; flex-wrap: wrap; gap: 6px; width: 240px; white-space: normal; }
.host-tags .badge { overflow-wrap: anywhere; }
</style>
