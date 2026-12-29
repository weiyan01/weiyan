<script setup lang="ts">
import { computed } from 'vue'
import { buildFlowDiagram, type FlowConnection } from '../flow-diagram'

const props = defineProps<{ title: string; records: readonly FlowConnection[] }>()
const diagram = computed(() => buildFlowDiagram(props.records))
function short(label: string) {
  return label.length > 16 ? `${label.slice(0, 13)}…` : label
}
</script>

<template>
  <section class="panel flow-panel" :aria-label="title">
    <div class="panel-heading"><div><h2>{{ title }}</h2><span>{{ diagram.total }} 条记录 · 连线宽度按记录条数计算</span></div></div>
    <div class="flow-legend"><span><i class="source" />源 IP</span><span><i class="port" />协议 / 目的端口</span><span><i class="destination" />目的 IP</span></div>
    <div v-if="!diagram.total" class="empty">暂无{{ title }}记录。</div>
    <div v-else class="chart-scroll">
      <svg class="flow-svg" :viewBox="`0 0 ${diagram.width} ${diagram.height}`" role="img" :aria-label="`${title}，${diagram.total} 条记录`">
        <title>{{ title }}：源 IP → 协议 / 目的端口 → 目的 IP</title>
        <g v-for="link in diagram.links" :key="link.id" class="flow-link">
          <title>{{ link.label }} · {{ link.count }} 条记录</title>
          <path class="flow-band source-band" :d="link.leftPath" />
          <path class="flow-band destination-band" :d="link.rightPath" />
        </g>
        <g v-for="node in diagram.nodes" :key="node.id" class="flow-node">
          <title>{{ node.label }} · {{ node.weight }} 条记录</title>
          <rect :x="node.x" :y="node.y" width="12" :height="node.height" :class="['source', 'port', 'destination'][node.column]" />
          <text :x="node.column === 0 ? node.x - 8 : node.x + 20" :y="node.y + node.height / 2"
            :text-anchor="node.column === 0 ? 'end' : 'start'" dominant-baseline="middle">{{ short(node.label) }}</text>
        </g>
      </svg>
    </div>
  </section>
</template>

<style scoped>
.flow-panel { min-width: 0; }
.flow-legend { display: flex; justify-content: space-between; gap: 8px; padding: 16px 20px 0; color: #75849b; font-size: 11px; }
.flow-legend span { display: flex; align-items: center; gap: 6px; }
.flow-legend i { width: 8px; height: 8px; display: inline-block; }
.source { fill: #27bba8; background: #27bba8; }
.port { fill: #16b5ed; background: #16b5ed; }
.destination { fill: #068fd0; background: #068fd0; }
.chart-scroll { overflow: auto; max-height: 480px; padding: 0 10px 10px; }
.flow-svg { display: block; width: 100%; }
.flow-node text { fill: #425770; font-size: 22px; }
.source-band { fill: #83dccd; }
.destination-band { fill: #8bd7fa; }
.flow-band { opacity: .6; }
.flow-link:hover .flow-band { opacity: .95; }
@media (max-width: 650px) { .flow-svg { min-width: 720px; } }
</style>
