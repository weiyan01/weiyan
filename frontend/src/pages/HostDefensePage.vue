<script setup lang="ts">
import HostFindingsPage from '../components/HostFindingsPage.vue'
import { getHostDefenseOverview } from '../api'
</script>

<template>
  <HostFindingsPage kind="host-defense" :load-overview="getHostDefenseOverview" />
</template>
