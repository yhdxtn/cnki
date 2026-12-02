<template>
 <div class="polish-page">
  <nav class="writing-switch" aria-label="写作类型"><router-link to="/workspace">开题报告 · ¥19.90 / 篇</router-link><router-link to="/thesis">毕业论文写作</router-link><router-link to="/polish" class="current">独立写作与润色</router-link></nav>
  <header class="polish-heading"><span class="polish-kicker">ACADEMIC WRITING STUDIO</span><h1>独立写作与润色</h1><p>给出具体要求，写出可编辑的短文；也可粘贴原稿，改善表达并保留原意。</p></header>
  <div v-if="!account.email" class="polish-notice">请先登录，再使用写作与润色。<router-link to="/login?next=/polish">登录 / 注册 →</router-link></div>
  <div class="polish-layout">
   <section class="polish-card polish-input"><div class="polish-card-head"><span>01</span><div><h2>告诉我怎么写</h2><p>描述主题、用途、读者、字数和写作重点。</p></div></div>
    <div class="polish-modes" role="group" aria-label="写作模式"><button type="button" :class="{chosen:mode==='DRAFT'}" @click="mode='DRAFT'">按要求写一段</button><button type="button" :class="{chosen:mode==='POLISH'}" @click="mode='POLISH'">润色已有文本</button></div>
    <label class="polish-label" for="writing-language">论文语言</label><select id="writing-language" v-model="language" class="polish-language"><option value="ZH">中文论文</option><option value="EN">英文论文</option></select>
    <label class="polish-label" for="requirements">写作要求 <small>必填 · 最多 2000 字</small></label><textarea id="requirements" v-model.trim="requirements" maxlength="2000" rows="6" placeholder="例：为教育学论文写一段研究方法说明，重点解释访谈对象选取原则和编码步骤。语气审慎，约 500 字。"></textarea>
    <template v-if="mode==='POLISH'"><label class="polish-label" for="source">原文 <small>必填 · 最多 6000 字</small></label><textarea id="source" v-model="sourceText" maxlength="6000" rows="10" placeholder="粘贴需要润色的原文；系统会尽量保留论点、事实、数据和引用。"></textarea></template>
    <div class="polish-action"><p>一次处理一段或短文。请核对事实、引文和数据。</p><button class="polish-primary" :disabled="busy||!account.email||!requirements||mode==='POLISH'&&!sourceText.trim()" @click="generate">{{busy?'正在写作，请稍候…':mode==='POLISH'?'润色文本':'生成文本'}}</button></div>
    <p v-if="busy" role="status">任务{{job?.status==='RUNNING'?'处理中':'排队中'}}。可以离开页面，回来后继续查看。</p>
    <p v-if="error||jobError||job?.error" class="polish-error" role="alert">{{error||jobError||job?.error}} <button v-if="job?.retryable" type="button" :disabled="busy" @click="retry">重试任务</button></p>
   </section>
   <section class="polish-card polish-output"><div class="polish-card-head"><span>02</span><div><h2>编辑与校对</h2><p>结果可继续手动修改，再复制或导出。</p></div></div>
    <div v-if="!result" class="polish-empty"><strong>✎</strong><p>填写要求后，文本会显示在这里。</p></div>
    <template v-else><textarea v-model="result" class="polish-result" aria-label="生成结果，可编辑" rows="18"></textarea><div class="polish-tools"><small>{{result.replace(/\s/g,'').length}} 字</small><button @click="copyResult">{{copied?'已复制':'复制文本'}}</button><button @click="downloadTxt">下载 TXT</button><button :disabled="exporting" @click="downloadWord">{{exporting?'导出中…':'导出 Word'}}</button></div>
     <div class="polish-check"><h3>{{language==='ZH'?'中文校对':'内容核查'}} <span v-if="language==='ZH'">{{issues.length}} 处建议</span></h3><p v-if="language==='EN'">英文稿请核对术语、事实、引文及所需引用格式。</p><p v-else-if="!issues.length">暂未发现常见标点、空格或重复用词问题。事实和论证仍需人工核查。</p><ul v-else><li v-for="(issue,index) in issues.slice(0,8)" :key="index"><b>第 {{issue.line}} 行</b> {{issue.message}} <small v-if="issue.suggestion">建议：{{issue.suggestion}}</small></li></ul><small v-if="issues.length>8">另有 {{issues.length-8}} 处建议；请按需检查全文。</small></div>
     <p v-if="missingNumbers.length" class="polish-warning">原文中的数字可能未全部保留：{{missingNumbers.join('、')}}。请逐项核对。</p>
    </template>
   </section>
  </div>
  <p class="polish-footnote">中文标点与用语建议使用开源 cnlint 校对规则，仅供参考，不会自动改写。模型生成结果不保证通过任何 AI 检测。</p>
 </div>
</template>
<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import {account} from '../account'
import {useGenerationJob} from '../generationJobs'
import {lintChineseText} from '../vendor/cnlint/browser-lint'
const mode=ref<'DRAFT'|'POLISH'>('DRAFT'),language=ref<'ZH'|'EN'>('ZH'),requirements=ref(''),sourceText=ref(''),result=ref(''),error=ref(''),exporting=ref(false),copied=ref(false)
const {job,pending:busy,error:jobError,start,retry}=useGenerationJob<{mode:string;language:string;requirements:string;sourceText:string},{text:string;language?:'ZH'|'EN'}>('polish',ref('default'))
watch(job,next=>{
 if(next?.status!=='SUCCEEDED'||!next.result?.text?.trim())return
 result.value=next.result.text.trim()
 if(next.result.language)language.value=next.result.language
})
const issues=computed(()=>language.value==='ZH'&&result.value?lintChineseText(result.value):[])
const missingNumbers=computed(()=>mode.value==='POLISH'&&result.value?[...new Set(sourceText.value.match(/\d+(?:\.\d+)?%?/g)||[])].filter(number=>!result.value.includes(number)).slice(0,12):[])
async function generate(){
 error.value='';copied.value=false
 await start({mode:mode.value,language:language.value,requirements:requirements.value,sourceText:mode.value==='POLISH'?sourceText.value:''})
}
async function copyResult(){try{await navigator.clipboard.writeText(result.value);copied.value=true;setTimeout(()=>copied.value=false,2500)}catch{error.value='复制失败，请选择文本手动复制'}}
function downloadTxt(){const url=URL.createObjectURL(new Blob([result.value],{type:'text/plain;charset=utf-8'}));const a=document.createElement('a');a.href=url;a.download='学术写作文本.txt';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000)}
async function downloadWord(){exporting.value=true;error.value='';try{const {exportDocx}=await import('../exportReport');await exportDocx(language.value==='EN'?'Academic draft':'学术写作文本',result.value,{language:language.value})}catch(e){error.value=e instanceof Error?e.message:'导出失败'}finally{exporting.value=false}}
</script>
<style scoped>
.polish-page{max-width:1400px;margin:0 auto;padding:26px clamp(14px,3vw,36px) 56px;color:var(--ink)}.polish-heading{padding:27px 30px;background:var(--lake2);border:2px solid var(--ink);border-radius:22px;box-shadow:0 4px 0 var(--ink);margin-bottom:20px}.polish-heading h1{font-size:clamp(27px,3vw,38px);margin:7px 0}.polish-heading p{margin:0;color:var(--ink2);line-height:1.7}.polish-kicker{font-size:12px;letter-spacing:.12em;font-weight:900;color:var(--lake)}.polish-layout{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:18px;align-items:start}.polish-card{min-width:0;background:#fffefa;border:2px solid var(--ink);border-radius:20px;padding:24px;box-shadow:0 4px 0 var(--ink)}.polish-card-head{display:flex;gap:12px;align-items:start;margin-bottom:22px}.polish-card-head>span{display:grid;place-items:center;flex:none;width:36px;height:36px;background:var(--orange2);border:1.5px solid var(--ink);border-radius:10px;font-weight:900}.polish-card-head h2{margin:0 0 5px;font-size:21px}.polish-card-head p{margin:0;color:var(--muted);font-size:13px}.polish-modes{display:flex;gap:8px;margin-bottom:20px}.polish-modes button,.polish-tools button{min-height:42px;padding:8px 13px;border:1.5px solid var(--ink);border-radius:10px;background:#fff;font-weight:800}.polish-modes button.chosen{background:var(--lake2);box-shadow:0 2px 0 var(--ink)}.polish-label{display:flex;justify-content:space-between;gap:8px;font-weight:900;margin:16px 0 8px}.polish-label small{font-weight:500;color:var(--muted)}.polish-card textarea{display:block;box-sizing:border-box;width:100%;padding:15px;border:1.5px solid var(--line2);border-radius:12px;background:#fff;resize:vertical;font:inherit;line-height:1.85;color:var(--ink)}.polish-card textarea:focus{outline:2px solid var(--lake);outline-offset:1px}.polish-action{display:flex;justify-content:space-between;align-items:center;gap:15px;margin-top:18px}.polish-action p{margin:0;font-size:12px;color:var(--muted);line-height:1.6}.polish-primary{flex:none;min-height:46px;background:var(--lake);color:#fff;border:2px solid var(--ink);border-radius:11px;padding:9px 21px;font-weight:900;box-shadow:0 3px 0 var(--ink)}.polish-primary:disabled{opacity:.55;cursor:default}.polish-notice,.polish-error,.polish-warning{padding:12px 15px;border-radius:11px;margin:0 0 18px;background:var(--orange2);border:1px solid var(--orange);line-height:1.6}.polish-notice a{font-weight:900;margin-left:8px}.polish-error{margin:18px 0 0}.polish-warning{margin:14px 0 0}.polish-empty{min-height:380px;display:grid;align-content:center;justify-items:center;color:var(--muted);text-align:center}.polish-empty strong{font-size:66px;font-weight:500;color:var(--lake3)}.polish-result{min-height:380px}.polish-tools{display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin:12px 0 20px}.polish-tools small{margin-right:auto;color:var(--muted)}.polish-check{border-top:1px solid var(--line2);padding-top:16px}.polish-check h3{font-size:16px;margin:0 0 8px}.polish-check h3 span{font-size:12px;color:var(--muted);font-weight:500}.polish-check p,.polish-check li{font-size:13px;line-height:1.7;color:var(--ink2)}.polish-check ul{padding-left:20px;margin:0}.polish-check li{margin:7px 0}.polish-check li small{display:block}.polish-footnote{font-size:12px;color:var(--muted);line-height:1.7;margin:18px 2px}
.polish-language{width:100%;min-height:45px;padding:8px 12px;border:1.5px solid var(--line2);border-radius:11px;background:#fff;color:var(--ink);font:inherit}
@media(max-width:820px){.polish-layout{grid-template-columns:1fr}.polish-card{padding:18px}.polish-heading{padding:20px}.polish-empty{min-height:200px}.polish-action{align-items:stretch;flex-direction:column}.polish-primary{width:100%}.polish-modes button{flex:1;min-width:0}}
</style>
