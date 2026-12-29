<script setup lang="ts">
import HostFindingsPage from '../components/HostFindingsPage.vue'
import { getComplianceOverview } from '../api'
</script>

<template>
  <HostFindingsPage kind="compliance" :load-overview="getComplianceOverview" />
</template>
