import { createRouter, createWebHistory } from 'vue-router'
import Home from './views/Home.vue'
import Workspace from './views/Workspace.vue'
import Thesis from './views/Thesis.vue'
import { ref } from 'vue'

import { refreshAccount } from './account'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: () => import('./views/Login.vue') },
    { path: '/register', component: () => import('./views/Login.vue') },
    { path: '/', component: Home },
    { path: '/create', component: () => import('./views/Create.vue') },
    { path: '/workspace', component: Workspace },
    { path: '/thesis', component: Thesis },
    { path: '/polish', component: () => import('./views/Polish.vue') },
    { path: '/slides', component: () => import('./views/Slides.vue') },
    { path: '/library', component: () => import('./views/Library.vue') },
    { path: '/tools/word', component: () => import('./views/DocumentTools.vue') },
    { path: '/tools/materials', component: () => import('./views/DocumentTools.vue') },
    { path: '/tools/access', component: () => import('./views/OpenAccess.vue') },
    { path: '/admin', component: () => import('./views/Admin.vue') },
    { path: '/admin/integrations', component: () => import('./views/Integrations.vue') },
  ],
})

export const routeLoading = ref(false)
export function preloadWorkspaceRoutes() {
  void import('./views/Create.vue')
  void import('./views/Slides.vue')
  void import('./views/Library.vue')
}
router.beforeEach(async to => {
  routeLoading.value = true
  const admin = to.path.startsWith('/admin')
  if (!admin && to.path !== '/create' && to.path !== '/thesis') return true
  const user = await refreshAccount()
  if (admin ? !user.admin : !user.email)
    return {path:'/login', query:{next:admin ? '/admin' : to.path}}
})
router.afterEach(() => { routeLoading.value = false })
router.onError(() => { routeLoading.value = false })
export default router
