<script setup lang="ts">
const navigation = [
  { path: '/hosts', title: '主机资产', icon: '▦', description: '资产清单' },
  { path: '/compliance', title: '合规管理', icon: '✓', description: '主机合规' },
  { path: '/host-defense', title: '主机防御', icon: '◇', description: '主机视角' },
  { path: '/microsegmentation', title: '微隔离', icon: '⊞', description: '流量与策略' },
  { path: '/alerts', title: '告警管理', icon: '◎', description: '统一告警视图' },
]
</script>

<template>
  <div class="shell">
    <aside class="sidebar">
      <div class="brand"><span class="brand-mark">A</span><div>AGENT STUDY<small>主机安全管理平台</small></div></div>
      <div class="nav-label">工作空间</div>
      <nav aria-label="主导航">
        <RouterLink v-for="item in navigation" :key="item.path" :to="item.path">
          <span class="nav-icon" aria-hidden="true">{{ item.icon }}</span>
          <span>{{ item.title }}<small>{{ item.description }}</small></span>
        </RouterLink>
      </nav>
      <div class="sidebar-note"><span class="readonly-dot"></span>只读工作台<small>展示真实数据 · 不执行处置</small></div>
    </aside>
    <div class="workspace">
      <header class="topbar"><span>安全运营 / 信息总览</span><span class="readonly-label">只读模式</span></header>
      <main><RouterView /></main>
      <footer>Agent Study · 数据来自服务网关 · 页面不提供资产或告警修改操作</footer>
    </div>
  </div>
</template>
