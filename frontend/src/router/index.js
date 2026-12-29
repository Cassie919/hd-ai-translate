import { createRouter, createWebHistory } from 'vue-router'
import Landing from '@/views/Landing.vue'
import Workflow from '@/views/Workflow.vue'

const routes = [
  { path: '/', name: 'Landing', component: Landing },
  { path: '/workflow', name: 'Workflow', component: Workflow }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

export default router
