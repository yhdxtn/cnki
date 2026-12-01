<template>
  <div class="app-shell">
    <header class="topbar">
      <div class="brand" @click="$router.push('/')">
        <span class="brand-icon"><img src="/mascot-book.svg" alt="" /></span>
        <span>学术写作与演示平台</span>
      </div>
      <details ref="mobileMenu" class="mobile-menu"><summary>菜单 <span aria-hidden="true">☰</span></summary>
        <nav aria-label="手机主导航" @click="closeMobileMenu">
          <router-link to="/" :class="active('/')">首页</router-link>
          <router-link to="/workspace" :class="active('/workspace')">写作中心</router-link>
          <router-link to="/polish" :class="active('/polish')">学术润色</router-link>
          <router-link to="/slides" :class="active('/slides')">演示中心</router-link>
          <router-link to="/library" :class="active('/library')">文献中心</router-link>
          <router-link to="/create" :class="active('/create')">新建项目</router-link>
          <router-link v-if="account.admin" to="/admin/integrations">开放能力</router-link>
          <router-link v-if="account.admin" to="/admin">管理后台</router-link>
        </nav>
      </details>
      <nav id="primary-nav" aria-label="主导航">
        <router-link to="/" :class="active('/')">首页</router-link>
        <router-link to="/workspace" :class="active('/workspace')">写作中心</router-link>
        <router-link to="/polish" :class="active('/polish')">学术润色</router-link>
        <router-link to="/slides" :class="active('/slides')">演示中心</router-link>
        <router-link to="/library" :class="active('/library')">文献中心</router-link>
        <router-link to="/create" :class="active('/create')">新建项目</router-link>
        <router-link v-if="account.admin" to="/admin/integrations">开放能力</router-link>
        <router-link v-if="account.admin" to="/admin">管理后台</router-link>
      </nav>
      <button v-if="!account.email" class="topup-link" type="button" @click="openRecharge">积分充值</button>
      <div class="user" :class="{'signed-in':account.email}">
        <template v-if="account.email">
          <span class="user-avatar" :title="account.email" aria-label="用户头像">{{account.email.charAt(0).toUpperCase()}}</span>
          <span class="user-points" aria-label="当前积分">积分 <strong>{{walletBalance===null?'—':walletBalance}}</strong></span>
          <span class="user-name" :title="account.email">{{account.email}}</span>
          <button class="recharge-button" type="button" @click="openRecharge">充值</button>
          <button type="button" @click="logout">退出</button>
        </template>
        <template v-else><router-link to="/login">登录</router-link>　<router-link to="/register">注册</router-link></template>
      </div>
    </header>
    <div v-if="routeLoading" class="route-progress" role="progressbar" aria-label="页面加载中"></div>
    <main><router-view/></main>
    <footer class="site-footer">
      <nav class="footer-links" aria-label="底部导航">
        <a href="https://www.cnki.net/gycnki/gycnki.htm" target="_blank" rel="noopener noreferrer">关于我们</a>
        <a href="https://www.cnki.net/other/gonggao/gongsirongyu.html" target="_blank" rel="noopener noreferrer">CNKI 荣誉</a>
        <a href="https://service.cnki.net/" target="_blank" rel="noopener noreferrer">客服中心</a>
        <a href="https://service.cnki.net/home?flag=1" target="_blank" rel="noopener noreferrer">用户建议</a>
        <a href="https://piccache.cnki.net/index/cnkirecruit/index.html" target="_blank" rel="noopener noreferrer">知网招聘</a>
        <a href="https://a.cnki.net/" target="_blank" rel="noopener noreferrer">知网推广</a>
      </nav>
      <p>© 1998-2026 中国知网（CNKI）</p>
      <div class="footer-licenses">
        <a href="https://beian.miit.gov.cn/" target="_blank" rel="noopener noreferrer">京ICP备11019815号-4</a>
        <span>京ICP证040431号</span>
        <a href="https://piccache.cnki.net/index/images/gb/416.jpg" target="_blank" rel="noopener noreferrer">网络出版服务许可证网出证(京)字第416号</a>
        <a href="https://piccache.cnki.net/index/images/gb/170001.jpg" target="_blank" rel="noopener noreferrer">出版物经营许可证</a>
        <span>京公网安备11010802020460号</span>
        <span>互联网宗教信息服务许可证：京（2026）0000014</span>
      </div>
      <p>同方知网数字科技有限公司　KDN 平台基础技术由 AIKBase 提供.</p>
    </footer>
  </div>
</template>
<script setup lang="ts">
import {onMounted,ref,watch} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {account,refreshAccount,refreshWallet,walletBalance} from './account'
import {preloadWorkspaceRoutes,routeLoading} from './router'
const router=useRouter(),route=useRoute()
const mobileMenu=ref<HTMLDetailsElement|null>(null)
const closeMobileMenu=()=>{mobileMenu.value?.removeAttribute('open')}
watch(()=>route.fullPath,closeMobileMenu)
onMounted(()=>{refreshAccount().catch(()=>{});setTimeout(preloadWorkspaceRoutes,800)})
watch(()=>account.email,()=>{walletBalance.value=null;refreshWallet().catch(()=>{})})
async function logout(){const r=await fetch('/account/logout',{method:'POST'});if(r.ok){Object.assign(account,{email:null,admin:false});walletBalance.value=null;await router.replace('/')}}
function openRecharge(){router.push(account.email?'/workspace?recharge=1':{path:'/login',query:{next:'/workspace?recharge=1'}})}
const active=(p:string)=>route.path===p||(p==='/workspace'&&route.path==='/thesis')?'selected':''
</script>
