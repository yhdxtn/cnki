<template>
  <div class="access-page">
    <header class="access-heading"><h1>开放接入</h1><p>下载文献中心的 JSON 文件，供外部工具读取，也可以将文件重新导入文献中心。</p></header>
    <div class="access-grid">
      <section class="access-panel"><h2>文献数据交换</h2><p>在文献中心选择“导入 / 导出”，上传文件并确认预览，可重新导入第 1 或第 2 版文献 JSON。</p>
        <div class="access-actions"><button :disabled="busy||!account.email" @click="exportReferences">{{busy?'正在导出…':'导出文献 JSON'}}</button><router-link to="/library?import=1">前往文献中心导入</router-link></div>
        <details class="format-guide"><summary>查看 JSON 格式与字段</summary><p>顶层 <code>format</code> 固定为 <code>cnki-help-references</code>，<code>version</code> 为 <code>2</code>，<code>exportedAt</code> 为 ISO 8601 时间。<code>references</code> 是文献数组。</p><dl><dt>type、title、authors、year</dt><dd>文献类型、题名、作者及出版年。未知年份为 <code>null</code>。</dd><dt>source、publisher、volume、issue、pages</dt><dd>来源名称、出版社或学校、卷、期和页码。</dd><dt>doi、url、language、notes、citationStyle</dt><dd>DOI、网址、语言代码、备注和引用样式。</dd></dl><p>除年份外，文献字段均为字符串。条目编号和账号信息独立于交换文件。</p></details>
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
import {exportReferenceJson,type Reference} from '../libraryRecords'

const busy=ref(false),checking=ref(false),message=ref(''),error=ref(''),health=ref('')

async function exportReferences(){
  busy.value=true;message.value='';error.value=''
  try{
    const references=await request<Reference[]>('library')
    const url=URL.createObjectURL(new Blob([exportReferenceJson(references)],{type:'application/json;charset=utf-8'}))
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
.format-guide{margin-top:18px;padding:12px;border-radius:10px;background:var(--paper2);overflow-wrap:anywhere;line-height:1.55}.format-guide summary{cursor:pointer;font-weight:800}.format-guide dt{font-weight:800;margin-top:8px}.format-guide dd{margin:0;color:var(--ink2)}
@media(max-width:760px){.access-grid{grid-template-columns:1fr}.access-heading,.access-panel{padding:17px}}
</style>
