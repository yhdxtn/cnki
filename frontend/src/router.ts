import { createRouter, createWebHistory } from 'vue-router'
import Home from './views/Home.vue'

import { refreshAccount } from './account'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: () => import('./views/Login.vue') },
    { path: '/register', component: () => import('./views/Login.vue') },
    { path: '/', component: Home },
    { path: '/create', component: () => import('./views/Create.vue') },
    { path: '/workspace', component: () => import('./views/Workspace.vue') },
    { path: '/slides', component: () => import('./views/Slides.vue') },
    { path: '/library', component: () => import('./views/Library.vue') },
    { path: '/admin', component: () => import('./views/Admin.vue') },
    { path: '/admin/integrations', component: () => import('./views/Integrations.vue') },
  ],
})

router.beforeEach(async to => {
  const admin = to.path.startsWith('/admin')
  if (!admin && to.path !== '/create') return true
  const user = await refreshAccount()
  if (admin ? !user.admin : !user.email)
    return {path:'/login', query:{next:admin ? '/admin' : '/create'}}
})
export default router
