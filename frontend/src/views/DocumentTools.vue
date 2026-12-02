<template>
  <div class="document-tools-page">
    <header class="document-tools-heading">
      <h1>{{materialsMode?'资料整合':'Word 导出'}}</h1>
      <p>{{materialsMode?'按顺序整理 Word、TXT、Markdown 和 CSV 资料，编辑后导出一份文档。':'粘贴正文或导入 Word 文件，检查内容和格式后导出可编辑 DOCX。'}}</p>
    </header>

    <MaterialBundlePicker v-if="materialsMode" :content="bundleContent" :disabled="busy" @replace="restoreBundle" @append="sources.push(...$event)" />

    <div class="document-tools-grid">
      <section class="document-tools-panel">
        <label class="document-tools-label" for="document-title">文档标题</label>
        <input id="document-title" v-model.trim="title" maxlength="160" placeholder="请输入文档标题">
        <label class="document-tools-label" for="document-files">添加资料</label>
        <input id="document-files" type="file" :multiple="materialsMode" accept=".docx,.txt,.md,.csv,text/plain,text/csv,application/vnd.openxmlformats-officedocument.wordprocessingml.document" :disabled="busy" @change="addFiles">
        <p class="tool-hint">DOCX 最大 8 MB，TXT、Markdown 和 CSV 最大 2 MB。Word 解析需登录。</p>
        <p v-if="message" class="tool-message" role="status">{{message}}</p>
        <p v-if="error" class="tool-error" role="alert">{{error}} <router-link v-if="!account.email" :to="{path:'/login',query:{next:route.path}}">登录 / 注册</router-link></p>
        <ul v-if="failedFiles.length" class="tool-error" role="alert"><li v-for="failure in failedFiles" :key="failure.id">
          {{failure.file.name}} · {{failure.message}} <button type="button" :disabled="busy" @click="retryFile(failure)">重试文件</button>
        </li></ul>

        <template v-if="materialsMode">
          <div v-for="(source,index) in sources" :key="source.id" class="material-source">
            <div class="material-source-heading"><strong>{{source.name}}</strong><div><button type="button" :disabled="index===0" @click="move(index,-1)">上移</button><button type="button" :disabled="index===sources.length-1" @click="move(index,1)">下移</button><button type="button" @click="sources.splice(index,1)">移除</button></div></div>
            <textarea v-model="source.text" :aria-label="source.name+'内容'" rows="6" maxlength="50000"></textarea>
          </div>
          <label class="document-tools-label" for="document-content">补充说明</label>
        </template>
        <label v-else class="document-tools-label" for="document-content">文档正文</label>
        <textarea id="document-content" v-model="draft" rows="16" :maxlength="materialsMode?12000:undefined" :placeholder="materialsMode?'补充研究背景、数据说明或资料间的关系。':'粘贴要导出的正文，可以继续手动修改。'"></textarea>
      </section>

      <aside class="document-tools-panel document-tools-output">
        <h2>导出设置</h2>
        <label class="document-tools-label" for="word-font">中文字体</label>
        <select id="word-font" v-model="format.font"><option>宋体</option><option>仿宋</option><option>黑体</option></select>
        <label class="document-tools-label" for="word-font-latin">英文字体</label>
        <select id="word-font-latin" v-model="format.latinFont"><option>Times New Roman</option><option>Arial</option><option>Calibri</option></select>
        <label class="document-tools-label" for="word-size">字号</label>
        <select id="word-size" v-model.number="format.fontSize"><option :value="10.5">五号 · 10.5 pt</option><option :value="12">小四 · 12 pt</option><option :value="14">四号 · 14 pt</option></select>
        <label class="document-tools-label" for="word-spacing">行距</label>
        <select id="word-spacing" v-model.number="format.lineSpacing"><option :value="1.5">1.5 倍</option><option :value="2">2 倍</option></select>
        <details><summary>页面排版</summary>
          <label class="document-tools-label" for="word-indent">首行缩进（毫米）</label>
          <input id="word-indent" type="number" min="0" max="25" step="0.5" v-model.number="format.firstLineIndentMm">
          <label class="document-tools-label" for="word-margin">四边页边距（毫米）</label>
          <input id="word-margin" type="number" min="10" max="50" step="0.5" v-model.number="margin">
          <label class="document-tools-label"><input type="checkbox" v-model="format.tableOfContents"> 插入可更新的目录</label>
        </details>
        <p class="tool-hint">共 {{content.replace(/\s/g,'').length}} 字{{materialsMode?' · '+sources.length+' 份资料':''}}</p>
        <button class="tool-primary" type="button" :disabled="busy||!content.trim()" @click="downloadWord">{{busy?'正在导出…':'导出可编辑 Word'}}</button>
        <button type="button" :disabled="!content.trim()" @click="downloadText">下载 TXT</button>
        <button type="button" :disabled="!content.trim()" @click="copyText">复制全文</button>
        <router-link v-if="materialsMode" to="/library">整理参考文献 ›</router-link>
      </aside>
    </div>
  </div>
</template>

<script setup lang="ts">
import {computed,reactive,ref} from 'vue'
import {useRoute} from 'vue-router'
import {account} from '../account'
import MaterialBundlePicker from './MaterialBundlePicker.vue'
import type {BundleContent,BundleSource} from '../materialBundles'
import type {WordFormat} from '../exportReport'

type FailedFile={id:string;file:File;message:string}
const route=useRoute()
const materialsMode=computed(()=>route.path.endsWith('/materials'))
const title=ref(''),draft=ref(''),sources=reactive<BundleSource[]>([])
const failedFiles=ref<FailedFile[]>([])
const busy=ref(false),message=ref(''),error=ref('')
const format=reactive<WordFormat>({font:'宋体',latinFont:'Times New Roman',fontSize:12,lineSpacing:1.5,firstLineIndentMm:0,tableOfContents:false})
const margin=ref(25.4)
const bundleContent=computed<BundleContent>(()=>({title:title.value,draft:draft.value,sources}))
const content=computed(()=>materialsMode.value
  ? [...sources.map((source,index)=>`${index+1}. ${source.name}\n\n${source.text.trim()}`),draft.value.trim()].filter(Boolean).join('\n\n')
  : draft.value)

function restoreBundle(content:BundleContent){
  title.value=content.title
  draft.value=content.draft
  sources.splice(0,sources.length,...content.sources)
  failedFiles.value=[]
}

async function readFile(file:File){
  const extension=file.name.split('.').pop()?.toLowerCase()
  if(!['docx','txt','md','csv'].includes(extension||''))throw new Error('文件格式不支持')
  if(file.name.length>255)throw new Error('文件名称不可超过 255 个字符')
  if(file.size>(extension==='docx'?8:2)*1024*1024)throw new Error('文件超过大小限制')
  if(materialsMode.value&&sources.length>=12)throw new Error('一次最多整合 12 份资料')
  let text:string
  if(extension==='docx'){
    if(!account.email)throw new Error('导入 Word 文件前请先登录。')
    const form=new FormData();form.append('file',file)
    const response=await fetch('/api/templates/analyze',{method:'POST',credentials:'same-origin',body:form})
    const data=await response.json().catch(()=>({}))
    if(!response.ok)throw new Error(data.message||'Word 解析失败')
    text=data.extractedText||''
  }else{
    try{text=new TextDecoder('utf-8',{fatal:true}).decode(await file.arrayBuffer())}
    catch{throw new Error('无法读取文件，请另存为 UTF-8 编码。')}
  }
  if(!text.trim()||text.includes('\0'))throw new Error('没有可读取的文字')
  if(materialsMode.value){
    if(text.length>50000)throw new Error('资料正文超过 50,000 字符，请拆分后重新导入')
    sources.push({id:crypto.randomUUID(),name:file.name,text})
  }else{
    if(draft.value.trim()&&!window.confirm('导入内容将替换当前正文，是否继续？'))return
    draft.value=text
    if(!title.value)title.value=file.name.replace(/\.[^.]+$/,'').slice(0,160)
  }
  message.value=`已读取 ${file.name}，请核对导入内容。`
}

async function addFiles(event:Event){
  const input=event.target as HTMLInputElement
  const files=Array.from(input.files||[])
  input.value=''
  if(!files.length||busy.value)return
  busy.value=true;message.value='';error.value=''
  try{
    for(const file of files){
      try{await readFile(file)}
      catch(cause){
        const detail=cause instanceof Error?cause.message:'读取资料失败'
        if(materialsMode.value)failedFiles.value.push({id:crypto.randomUUID(),file,message:detail})
        else error.value=`${file.name} · ${detail}`
      }
    }
  }finally{busy.value=false}
}

async function retryFile(failure:FailedFile){
  if(busy.value)return
  busy.value=true
  try{await readFile(failure.file);failedFiles.value=failedFiles.value.filter(item=>item.id!==failure.id)}
  catch(cause){failure.message=cause instanceof Error?cause.message:'读取资料失败'}
  finally{busy.value=false}
}

function move(index:number,direction:number){
  const next=index+direction
  if(next<0||next>=sources.length)return
  const [source]=sources.splice(index,1)
  sources.splice(next,0,source)
}

async function downloadWord(){
  busy.value=true;error.value='';message.value=''
  try{
    const {exportDocx}=await import('../exportReport')
    const edge=Math.min(50,Math.max(10,Number(margin.value)||25.4))
    await exportDocx(title.value||'学术文档',content.value,{...format,marginTop:edge,marginRight:edge,marginBottom:edge,marginLeft:edge})
    message.value='Word 文档已生成。'
  }
  catch(cause){error.value=cause instanceof Error?cause.message:'导出失败'}
  finally{busy.value=false}
}

function downloadText(){
  const url=URL.createObjectURL(new Blob([content.value],{type:'text/plain;charset=utf-8'}))
  const link=document.createElement('a');link.href=url;link.download=(title.value||'学术文档').replace(/[\\/:*?"<>|]/g,'_')+'.txt';link.click()
  setTimeout(()=>URL.revokeObjectURL(url),1000)
}

async function copyText(){try{await navigator.clipboard.writeText(content.value);message.value='全文已复制。'}catch{error.value='复制失败，请选择正文手动复制。'}}
</script>

<style scoped>
.document-tools-page{max-width:1250px;margin:0 auto;padding:26px clamp(14px,3vw,36px) 60px;color:var(--ink)}
.document-tools-heading{padding:24px 28px;margin-bottom:18px;background:var(--lake2);border:2px solid var(--ink);border-radius:20px;box-shadow:0 4px 0 var(--ink)}
.document-tools-heading h1{margin:0 0 6px}.document-tools-heading p{margin:0;color:var(--ink2);line-height:1.7}
.document-tools-grid{display:grid;grid-template-columns:minmax(0,1fr) 260px;gap:16px;align-items:start}
.document-tools-panel{min-width:0;padding:22px;background:#fffefa;border:2px solid var(--ink);border-radius:18px;box-shadow:0 3px 0 var(--ink)}
.document-tools-label{display:block;margin:14px 0 7px;font-weight:900}
input,select,textarea{box-sizing:border-box;width:100%;min-width:0;border:1.5px solid var(--line2);border-radius:9px;background:#fff;padding:10px 12px;color:var(--ink);font:inherit}
textarea{resize:vertical;line-height:1.7}
.document-tools-panel button{min-height:38px;padding:6px 11px;border:1.5px solid var(--ink);border-radius:9px;background:#fff;font-weight:800;cursor:pointer}
.document-tools-panel button:disabled{opacity:.5;cursor:default}
.tool-hint{font-size:12px;line-height:1.6;color:var(--muted)}.tool-message,.tool-error{padding:9px 12px;border-radius:9px;background:var(--lake2);line-height:1.6}.tool-error{background:var(--orange2)}
.material-source{margin:14px 0;padding:12px;background:var(--paper2);border:1px solid var(--line2);border-radius:11px}
.material-source-heading{display:flex;align-items:center;justify-content:space-between;gap:10px;margin-bottom:9px}.material-source-heading strong{overflow-wrap:anywhere}.material-source-heading div{display:flex;gap:5px;flex:none}.material-source-heading button{font-size:12px}
.document-tools-output{display:flex;flex-direction:column;gap:8px}.document-tools-output h2{margin:0}.document-tools-output .document-tools-label{margin:8px 0 0}.document-tools-output .tool-primary{background:var(--lake);color:#fff}.document-tools-output a{font-weight:900;margin-top:5px}
@media(max-width:760px){.document-tools-grid{grid-template-columns:1fr}.document-tools-panel{padding:16px}.material-source-heading{align-items:stretch;flex-direction:column}.material-source-heading div{flex-wrap:wrap}}
</style>
