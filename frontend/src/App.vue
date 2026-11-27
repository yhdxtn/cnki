<template><div class="app-shell"><header class="topbar"><div class="brand" @click="$router.push('/')"><span class="brand-icon">▰</span>学术写作与演示平台</div><nav><a :class="active('/')" @click="$router.push('/')">首页</a><a :class="active('/workspace')" @click="$router.push('/workspace')">写作中心</a><a :class="active('/slides')" @click="$router.push('/slides')">演示中心</a><a :class="active('/library')" @click="$router.push('/library')">文献中心</a><a @click="$router.push('/create')">模板库</a><a v-if="account.admin" @click="$router.push('/admin/integrations')">开放能力</a><a v-if="account.admin" @click="$router.push('/admin')">项目管理</a></nav><div class="user"><template v-if="account.email">{{account.email}}　<button @click="logout">退出</button></template><template v-else><router-link to="/login">登录</router-link>　<router-link to="/register">注册账号</router-link></template></div></header><main><router-view/></main></div></template>
<script setup lang="ts">import {onMounted} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {account,refreshAccount} from './account'
const router=useRouter()
onMounted(()=>refreshAccount().catch(()=>{}))
async function logout(){const r=await fetch('/account/logout',{method:'POST'});if(r.ok){Object.assign(account,{email:null,admin:false});await router.replace('/')}}
const route=useRoute();const active=(p:string)=>route.path===p?'selected':'';</script>
