<template>
  <div class="access-page">
    <header class="access-heading"><h1>开放接入</h1><p>将文献中心的数据导出为 JSON，供外部流程工具读取；也可以在文献中心导入 RIS、BibTeX 或 CSV 文件。</p></header>
    <div class="access-grid">
      <section class="access-panel"><h2>文献数据交换</h2><p>导出的文件包含文献题名、作者、年份、来源、DOI、链接和备注。可以在下载前到文献中心检查条目。</p>
        <div class="access-actions"><button :disabled="busy||!account.email" @click="exportReferences">{{busy?'正在导出…':'导出文献 JSON'}}</button><router-link to="/library">打开文献中心</router-link></div>
        <p v-if="!account.email">请先<router-link :to="{path:'/login',query:{next:'/tools/access'}}">登录</router-link>后导出自己的文献。</p>
        <p v-if="message" role="status">{{message}}</p><p v-if="error" class="access-error" role="alert">{{error}}</p>
      </section>
      <section class="access-panel"><h2>服务状态</h2><p>使用公开的健康检查地址验证平台服务是否可用。</p><div class="access-actions"><button @click="checkHealth" :disabled="checking">{{checking?'正在检查…':'检查服务'}}</button><button @click="copyHealth">复制检查地址</button></div><p v-if="health" role="status">{{health}}</p></section>
    </div>
  </div>
</template>

<script setup lang="ts">
import {onMounted,ref} from 'vue'
import {account} from '../account'
import {request} from '../commerce'

type Reference={title:string;authors:string;year:number|null;source:string;doi:string;url:string;notes:string;citationStyle:string}
const busy=ref(false),checking=ref(false),message=ref(''),error=ref(''),health=ref('')

async function exportReferences(){
  busy.value=true;message.value='';error.value=''
  try{
    const references=await request<Reference[]>('library')
    const payload={format:'cnki-help-references',version:1,exportedAt:new Date().toISOString(),references}
    const url=URL.createObjectURL(new Blob([JSON.stringify(payload,null,2)],{type:'application/json;charset=utf-8'}))
    const link=document.createElement('a');link.href=url;link.download='references.json';link.click()
    setTimeout(()=>URL.revokeObjectURL(url),1000)
    message.value=`已导出 ${references.length} 条文献。`
  }catch(cause){error.value=cause instanceof Error?cause.message:'导出失败'}
  finally{busy.value=false}
}

async function checkHealth(){
  checking.value=true;health.value=''
  try{const response=await fetch('/api/health',{cache:'no-store'});const data=await response.json();health.value=response.ok&&data.status==='UP'?'平台服务运行正常':'平台服务状态异常'}
  catch{health.value='暂时无法连接平台服务'}
  finally{checking.value=false}
}

async function copyHealth(){
  try{await navigator.clipboard.writeText(new URL('/api/health',window.location.origin).href);health.value='检查地址已复制。'}
  catch{health.value='复制失败，请在浏览器地址栏输入 /api/health。'}
}

onMounted(checkHealth)
</script>

<style scoped>
.access-page{max-width:1100px;margin:0 auto;padding:26px clamp(14px,3vw,36px) 60px;color:var(--ink)}
.access-heading{padding:24px 28px;background:var(--lake2);border:2px solid var(--ink);border-radius:20px;box-shadow:0 4px 0 var(--ink);margin-bottom:18px}.access-heading h1{margin:0 0 7px}.access-heading p{margin:0;line-height:1.7;color:var(--ink2)}
.access-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px}.access-panel{background:#fffefa;padding:22px;border:2px solid var(--ink);border-radius:18px;box-shadow:0 3px 0 var(--ink)}.access-panel h2{margin:0 0 9px}.access-panel p{line-height:1.7;color:var(--ink2)}.access-actions{display:flex;flex-wrap:wrap;gap:9px;margin-top:18px}.access-actions button,.access-actions a{display:inline-flex;align-items:center;justify-content:center;min-height:42px;padding:8px 13px;border:1.5px solid var(--ink);border-radius:9px;background:var(--orange2);color:var(--ink);font:inherit;font-weight:900;cursor:pointer}.access-actions button:disabled{opacity:.5;cursor:default}.access-error{color:#a32230!important}
@media(max-width:760px){.access-grid{grid-template-columns:1fr}.access-heading,.access-panel{padding:17px}}
</style>
