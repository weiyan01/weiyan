import { createRouter, createWebHashHistory } from 'vue-router'
import HostsPage from './pages/HostsPage.vue'
import AlertsPage from './pages/AlertsPage.vue'
import CompliancePage from './pages/CompliancePage.vue'
import HostDefensePage from './pages/HostDefensePage.vue'
import MicrosegmentationPage from './pages/MicrosegmentationPage.vue'

// Hash navigation works on a static server without history fallback configuration.
export const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', redirect: '/hosts' },
    { path: '/hosts', component: HostsPage },
    { path: '/compliance', component: CompliancePage },
    { path: '/host-defense', component: HostDefensePage },
    { path: '/microsegmentation', component: MicrosegmentationPage },
    { path: '/alerts', component: AlertsPage, props: { section: 'alerts' } },
    { path: '/:pathMatch(.*)*', redirect: '/hosts' },
  ],
})
