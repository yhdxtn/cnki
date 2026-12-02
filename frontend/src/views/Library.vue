<template>
 <div class="page library-page">
  <section class="page-banner"><div><span class="eyebrow">REFERENCE LIBRARY</span><h1>文献中心</h1><p>集中管理来源、校验元数据，并为写作项目生成规范引用。</p></div><div class="library-count"><b>{{filtered.length}}</b><span>条文献</span></div></section>
  <section class="library-workspace">
   <section class="library-guide" aria-labelledby="library-guide-title">
    <div class="library-guide-head"><div><h2 id="library-guide-title">文献整理使用教程</h2><p>先查找并核对题录，再导入文献中心，最后选择引用格式。</p></div><div class="library-source-links"><a href="https://xueshu.baidu.com/" target="_blank" rel="noopener noreferrer">打开百度学术 ↗</a><a href="https://kns.cnki.net/kns8s/AdvSearch" target="_blank" rel="noopener noreferrer">打开知网高级检索 ↗</a></div></div>
    <ol><li><b>查找文献</b><span>用题名、作者或关键词检索，核对原始记录中的作者、年份、来源和 DOI。</span></li><li><b>准备题录</b><span>百度学术可在“引用”或“批量引用”中选 BibTeX。也可上传其他来源提供的 RIS 或 CSV。</span></li><li><b>导入并校对</b><span>先预览条目、缺失字段和疑似重复项，再确认导入。没有题录文件时可以手动添加。</span></li><li><b>生成引用</b><span>选择引用格式，选中文献后复制引用、下载引用文本或导出题录。</span></li></ol>
   </section>
   <div class="library-main panel">
    <div class="library-toolbar">
     <el-input v-model="keyword" clearable placeholder="搜索题名、作者、关键词、DOI" @keyup.enter="load" />
     <el-button type="primary" @click="load">搜索</el-button><el-button :disabled="!account.email" @click="openNew">＋ 添加文献</el-button>
     <el-dropdown><el-button :loading="parsing">导入 / 导出</el-button><template #dropdown><el-dropdown-menu><el-dropdown-item :disabled="!account.email" @click="triggerImport">导入 RIS / BibTeX / CSV / JSON</el-dropdown-item><el-dropdown-item :disabled="!selection.length" @click="exportCsv">导出 CSV</el-dropdown-item><el-dropdown-item :disabled="!selection.length" @click="exportBib">导出 BibTeX</el-dropdown-item><el-dropdown-item :disabled="!selection.length" @click="exportJson">导出 JSON</el-dropdown-item></el-dropdown-menu></template></el-dropdown>
     <input ref="importInput" hidden type="file" accept=".ris,.bib,.bibtex,.csv,.txt,.json" @change="importFile" />
    </div>
    <p v-if="!account.email" class="library-status">登录后可管理自己的文献。<router-link :to="{path:'/login',query:{next:'/library'}}">登录 / 注册</router-link></p>
    <p v-if="loadError" class="library-status" role="alert">{{loadError}} <button @click="load">重试</button></p>
    <div class="library-filters"><span>全部文献</span><span>按最近更新排序</span><span v-if="loading">正在同步…</span><span v-else>{{filtered.length}} 条结果</span></div>
    <el-table :data="filtered" stripe empty-text="暂无文献，添加或导入你的第一条参考文献">
     <el-table-column width="46"><template #header><input type="checkbox" aria-label="选中全部当前结果" :checked="allSelected" @change="toggleAll"></template><template #default="{row}"><input type="checkbox" :checked="selectedIds.has(row.id)" :aria-label="'选中 '+row.title" @change="toggleSelection(row.id)"></template></el-table-column><el-table-column prop="title" label="题名" min-width="230" show-overflow-tooltip/>
     <el-table-column prop="authors" label="作者" min-width="140" show-overflow-tooltip/><el-table-column prop="year" label="年份" width="76"/>
     <el-table-column prop="source" label="来源" min-width="140" show-overflow-tooltip/><el-table-column prop="doi" label="DOI" min-width="120" show-overflow-tooltip/>
     <el-table-column label="操作" width="150" fixed="right"><template #default="scope"><el-button link type="primary" @click="edit(scope.row as Reference)">编辑</el-button><el-button link type="danger" @click="remove(scope.row as Reference)">删除</el-button></template></el-table-column>
    </el-table>
    <div class="library-mobile-list" aria-label="文献列表">
     <p v-if="!filtered.length" class="library-mobile-empty">{{loading?'正在加载文献…':'暂无文献，添加或导入你的第一条参考文献。'}}</p>
     <article v-for="item in filtered" :key="item.id" class="library-mobile-card">
      <label class="mobile-reference-title"><input type="checkbox" :checked="selectedIds.has(item.id)" @change="toggleSelection(item.id)"><strong>{{item.title}}</strong></label><p>{{item.authors||'作者待补充'}} <span v-if="item.year">· {{item.year}}</span></p><p>{{referenceTypes[item.type]}}<span v-if="item.source"> · {{item.source}}</span></p>
      <div class="mobile-card-actions"><button @click="copyOne(item)">复制引用</button><button @click="edit(item)">编辑</button><button @click="remove(item)">删除</button></div>
     </article>
    </div>
    <div class="library-batch-actions"><label><input type="checkbox" :checked="allSelected" :disabled="!filtered.length" @change="toggleAll"> 全选当前结果</label><span>选中 {{selectedRows.length}} 条</span><el-button size="small" :disabled="!selectedRows.length" @click="exportSelected">下载选中引用</el-button><el-button size="small" :disabled="!selectedRows.length" @click="copyCitations()">复制选中引用</el-button></div>
   </div>
   <aside class="panel citation-panel"><h2>引用格式</h2><el-select v-model="citationStyle" @change="saveStyle"><el-option v-for="(label,value) in citationStyles" :key="value" :label="label" :value="value"/></el-select><p>引用预览</p><blockquote>{{previewCitation}}</blockquote><small v-if="firstReference&&referenceIssues(firstReference).length">当前预览条目缺少 {{referenceIssues(firstReference).join('、')}}。</small><el-button type="primary" :disabled="!selection.length || formatting" @click="copyCitations()">复制参考文献表</el-button><small>正式提交前请核对原始出版物及 DOI。</small></aside>
  </section>
  <el-dialog v-model="dialog" :title="editing?'编辑文献':'添加文献'" width="min(680px, calc(100vw - 28px))" destroy-on-close>
   <el-form :model="form" label-position="top" class="reference-form">
    <el-form-item label="文献题名" required><el-input v-model="form.title" maxlength="600" placeholder="输入完整题名"/></el-form-item>
    <div class="form-row"><el-form-item label="文献类型"><el-select v-model="form.type"><el-option v-for="(label,value) in referenceTypes" :key="value" :label="label" :value="value"/></el-select></el-form-item><el-form-item label="出版年份"><el-input-number v-model="form.year" :min="1000" :max="2100" :controls="false"/></el-form-item></div>
    <el-form-item label="作者"><el-input v-model="form.authors" maxlength="800" placeholder="用分号隔开，例如 张三；Smith, Anne"/></el-form-item>
    <div class="form-row"><el-form-item label="刊名／书名／会议名称"><el-input v-model="form.source" maxlength="500"/></el-form-item><el-form-item label="出版社／学校"><el-input v-model="form.publisher" maxlength="400"/></el-form-item></div>
    <div class="form-row"><el-form-item label="卷"><el-input v-model="form.volume" maxlength="60"/></el-form-item><el-form-item label="期"><el-input v-model="form.issue" maxlength="60"/></el-form-item><el-form-item label="页码"><el-input v-model="form.pages" maxlength="100"/></el-form-item></div>
    <div class="form-row"><el-form-item label="DOI"><el-input v-model="form.doi" maxlength="200"/></el-form-item><el-form-item label="URL"><el-input v-model="form.url" maxlength="1000"/></el-form-item></div>
    <el-form-item label="语言代码"><el-input v-model="form.language" maxlength="40" placeholder="例如 zh-CN 或 en"/></el-form-item>
    <el-form-item label="摘要或个人备注"><el-input v-model="form.notes" type="textarea" :rows="3" maxlength="10000"/></el-form-item>
   </el-form>
   <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存文献</el-button></template>
  </el-dialog>
  <el-dialog v-model="importDialog" title="预览导入文献" width="min(760px, calc(100vw - 28px))" :close-on-click-modal="!importing" :close-on-press-escape="!importing" :show-close="!importing">
   <p role="status" class="library-status">共 {{importRows.length}} 条 · 有效 {{validRows}} 条 · 疑似重复 {{duplicateRows}} 条 · 格式错误 {{importRows.length-validRows}} 条</p>
   <ul v-if="importErrors.length" class="import-errors" role="alert"><li v-for="(error,index) in importErrors" :key="index">{{error}}</li></ul>
   <div class="import-rows">
    <article v-for="row in importRows" :key="row.key" class="import-row">
     <strong>{{row.reference.title||'缺少文献题名'}}</strong>
     <small>来源第 {{row.line}} 行／项 · {{referenceTypes[row.reference.type]}}<template v-if="row.reference.authors"> · {{row.reference.authors}}</template></small>
     <p v-if="row.missing.length">缺少 {{row.missing.join('、')}}</p>
     <p v-if="row.errors.length||row.failure" class="import-errors">{{[...row.errors,row.failure].filter(Boolean).join('；')}}</p>
     <p v-if="row.duplicate">疑似重复（{{row.duplicate.reason}}）《{{row.duplicate.item.title}}》</p>
     <p v-if="row.done" role="status">{{row.done==='saved'?'已导入':'已合并'}}</p>
     <label v-else-if="row.duplicate" class="import-decision">处理方式 <select v-model="row.action" :disabled="importing"><option value="skip">暂不导入</option><option value="add">保留为独立文献</option><option v-if="row.duplicate.item.id" value="merge">合并，仅补齐已有文献的空白字段</option></select></label>
     <label v-else-if="!row.errors.length"><input type="checkbox" :checked="row.action==='add'" :disabled="importing" @change="row.action=row.action==='add'?'skip':'add'"> 导入这条文献</label>
    </article>
   </div>
   <template #footer><el-button :disabled="importing" @click="importDialog=false">关闭</el-button><el-button type="primary" :disabled="!pendingImports.length" :loading="importing" @click="confirmImport">{{pendingImports.some(row=>row.failure)?'重试失败条目':'确认导入'}}（{{pendingImports.length}} 条）</el-button></template>
  </el-dialog>
  <el-alert v-if="notice" :title="notice" type="success" show-icon closable @close="notice=''" class="library-notice"/>
 </div>
</template>
<style scoped>
.library-guide{grid-column:1/-1;padding:19px 21px;background:#eaf4f6;border:2px solid var(--ink);border-radius:17px}
.library-guide-head{display:flex;align-items:start;justify-content:space-between;gap:18px}
.library-guide h2{margin:0 0 5px;font-size:19px}.library-guide p{margin:0;color:var(--ink2);font-size:13px;line-height:1.6}
.library-source-links{display:flex;flex-wrap:wrap;justify-content:flex-end;gap:8px}
.library-source-links a{display:inline-flex;align-items:center;min-height:38px;padding:7px 11px;border:1.5px solid var(--ink);border-radius:9px;background:#fff;color:var(--ink);font-weight:900;white-space:nowrap}
.library-guide ol{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:10px;margin:16px 0 0;padding:0;list-style:none;counter-reset:step}
.library-guide li{min-width:0;padding:12px;background:#fff;border:1px solid var(--line2);border-radius:10px;counter-increment:step}
.library-guide li b{display:block;margin-bottom:5px}.library-guide li b::before{content:counter(step) '. ';color:var(--lake)}
.library-guide li span{display:block;color:var(--ink2);font-size:12px;line-height:1.6}
.library-status{margin:12px 0;padding:10px 12px;border-radius:8px;background:var(--lake2);line-height:1.5}
.library-status a{margin-left:.4em;text-decoration:underline}
.library-batch-actions,.mobile-reference-title{display:flex;align-items:center;gap:8px;flex-wrap:wrap}
.library-batch-actions{margin-top:12px;font-size:13px}
.library-batch-actions label,.mobile-reference-title{padding:8px 0}
.mobile-reference-title{flex-wrap:nowrap}
.library-batch-actions .el-button{margin-left:0}
.library-batch-actions input,.mobile-reference-title input{width:18px;height:18px;flex:none;accent-color:var(--lake)}
.import-rows{display:grid;gap:10px;max-height:50vh;overflow:auto;padding:2px}
.import-row{padding:12px;border:1px solid var(--line2);border-radius:10px;overflow-wrap:anywhere}
.import-row small{display:block;margin-top:5px}.import-row p{margin:6px 0}.import-row select{max-width:100%;min-height:36px}
.import-errors{color:#9d2233}.import-decision{display:flex;align-items:center;gap:8px;flex-wrap:wrap}
.citation-panel blockquote{overflow-wrap:anywhere}
@media(max-width:1100px){.library-guide ol{grid-template-columns:repeat(2,minmax(0,1fr))}}
@media(max-width:760px){.library-guide{padding:15px}.library-guide-head{flex-direction:column}.library-source-links{justify-content:flex-start}.library-guide ol{grid-template-columns:1fr}}
</style>
<script setup lang="ts">
import {computed,onMounted,reactive,ref,watch} from 'vue'
import {ElMessage,ElMessageBox,ElAlert,ElButton,ElDialog,ElDropdown,ElDropdownItem,ElDropdownMenu,ElForm,ElFormItem,ElInput,ElInputNumber,ElOption,ElSelect,ElTable,ElTableColumn} from 'element-plus'
import 'element-plus/es/components/alert/style/css.mjs'
import 'element-plus/es/components/button/style/css.mjs'
import 'element-plus/es/components/dialog/style/css.mjs'
import 'element-plus/es/components/dropdown/style/css.mjs'
import 'element-plus/es/components/dropdown-item/style/css.mjs'
import 'element-plus/es/components/dropdown-menu/style/css.mjs'
import 'element-plus/es/components/form/style/css.mjs'
import 'element-plus/es/components/form-item/style/css.mjs'
import 'element-plus/es/components/input/style/css.mjs'
import 'element-plus/es/components/input-number/style/css.mjs'
import 'element-plus/es/components/message/style/css.mjs'
import 'element-plus/es/components/message-box/style/css.mjs'
import 'element-plus/es/components/option/style/css.mjs'
import 'element-plus/es/components/select/style/css.mjs'
import 'element-plus/es/components/table/style/css.mjs'
import 'element-plus/es/components/table-column/style/css.mjs'
import {account} from '../account'
import {request, ApiRequestError} from '../commerce'
import {
  emptyReference, exportReferenceCsv, exportReferenceJson, findReferenceDuplicate,
  readReferenceFile, referenceIssues, referenceTypes, type ImportEntry, type Reference, type ReferenceFields,
} from '../libraryRecords'
import {citationStyles, formatBibliography, formatBibtex, type CitationStyle} from '../libraryCitations'

type Duplicate = { item: ReferenceFields & {id?:string}; reason:string }
type ImportRow = ImportEntry & {
  key:string; action:'add'|'merge'|'skip'; duplicate?:Duplicate; failure:string; done?:'saved'|'merged'
}

const rows=ref<Reference[]>([])
const keyword=ref(''), loading=ref(false), loadError=ref('')
const dialog=ref(false), saving=ref(false), editId=ref('')
const editing=computed(()=>Boolean(editId.value))
const form=reactive<ReferenceFields>(emptyReference())
const selectedIds=ref(new Set<string>())
const notice=ref(''), citationStyle=ref<CitationStyle>('APA 7th'), previewCitation=ref('暂未选中文献')
const formatting=ref(false), importing=ref(false), parsing=ref(false), importDialog=ref(false)
const importInput=ref<HTMLInputElement>(), importRows=ref<ImportRow[]>([]), importErrors=ref<string[]>([])

const filtered=computed(()=>{
  const search=keyword.value.trim().toLowerCase()
  return rows.value.filter(item=>!search||[item.title,item.authors,item.source,item.doi,item.notes].join(' ').toLowerCase().includes(search))
})
const selectedRows=computed(()=>rows.value.filter(item=>selectedIds.value.has(item.id)))
const selection=computed(()=>selectedRows.value.length?selectedRows.value:filtered.value)
const allSelected=computed(()=>filtered.value.length>0&&filtered.value.every(item=>selectedIds.value.has(item.id)))
const firstReference=computed(()=>selection.value[0])
const validRows=computed(()=>importRows.value.filter(row=>!row.errors.length).length)
const duplicateRows=computed(()=>importRows.value.filter(row=>row.duplicate).length)
const pendingImports=computed(()=>importRows.value.filter(row=>!row.errors.length&&row.action!=='skip'&&!row.done))

function toggleSelection(id:string){
  if(selectedIds.value.has(id))selectedIds.value.delete(id)
  else selectedIds.value.add(id)
}

function toggleAll(){
  const selected=!allSelected.value
  filtered.value.forEach(item=>selected?selectedIds.value.add(item.id):selectedIds.value.delete(item.id))
}

let loadVersion=0
async function load(){
  if(!account.email)return
  const owner=account.email
  const version=++loadVersion
  loading.value=true
  loadError.value=''
  try{
    const records=await request<Reference[]>('library')
    if(account.email!==owner||version!==loadVersion)return
    rows.value=records.map(item=>({...item, ...Object.fromEntries(Object.entries(emptyReference()).map(([key, fallback])=>[key, item[key as keyof ReferenceFields]??fallback]))}))
    const ids=new Set(rows.value.map(item=>item.id))
    selectedIds.value=new Set([...selectedIds.value].filter(id=>ids.has(id)))
  }catch(error){
    if(version===loadVersion)loadError.value=error instanceof Error?error.message:'文献加载失败'
  }finally{if(version===loadVersion)loading.value=false}
}

function openNew(){
  editId.value=''
  Object.assign(form,emptyReference())
  dialog.value=true
}

function edit(item:Reference){
  editId.value=item.id
  for(const key of Object.keys(form) as (keyof ReferenceFields)[])Object.assign(form,{[key]:item[key]})
  dialog.value=true
}

async function saveReference(reference:ReferenceFields, id='', key='', style=citationStyle.value):Promise<Reference>{
  const headers:Record<string,string>={'Content-Type':'application/json'}
  if(key)headers['X-Cnki-Import-Key']=key
  const response=await fetch(id?'/api/library/'+id:'/api/library',{
    method:id?'PUT':'POST', credentials:'same-origin', headers,
    body:JSON.stringify({...reference,title:reference.title.trim(),citationStyle:style}),
  })
  const data=await response.json().catch(()=>({}))
  if(!response.ok)throw new ApiRequestError(response.status,response.status===401?'请登录后继续':data.message||'文献保存失败')
  return data
}

async function save(){
  if(!form.title.trim()||saving.value)return
  saving.value=true
  try{
    await saveReference(form,editId.value)
    dialog.value=false
    await load()
    notice.value='文献已保存'
  }catch(error){ElMessage.error(error instanceof Error?error.message:'保存失败')}
  finally{saving.value=false}
}

async function remove(item:Reference){
  try{
    await ElMessageBox.confirm(`确定删除《${item.title}》？`,'删除文献',{type:'warning'})
    const response=await fetch('/api/library/'+item.id,{method:'DELETE',credentials:'same-origin'})
    if(!response.ok)throw new Error('删除失败')
    await load()
  }catch(error){if(error!=='cancel'&&error!=='close')ElMessage.error(error instanceof Error?error.message:'操作失败')}
}

function triggerImport(){importInput.value?.click()}

async function importFile(event:Event){
  const input=event.target as HTMLInputElement
  const file=input.files?.[0]
  input.value=''
  if(!file||parsing.value)return
  if(file.size>2*1024*1024){ElMessage.warning('题录文件最大支持 2 MB');return}
  parsing.value=true
  try{
    const { entries,errors }=await readReferenceFile(file)
    if(entries.length>500){ElMessage.warning('单次最多导入 500 条文献，请拆分文件后重试');return}
    const candidates:(ReferenceFields&{id?:string})[]=[...rows.value]
    importRows.value=entries.map(entry=>{
      const duplicate=findReferenceDuplicate(entry.reference,candidates)
      if(!entry.errors.length)candidates.push(entry.reference)
      return {...entry,key:crypto.randomUUID(),action:duplicate||entry.errors.length?'skip':'add',duplicate,failure:''}
    })
    importErrors.value=errors
    importDialog.value=true
  }catch(error){ElMessage.error(error instanceof Error?error.message:'无法读取题录文件')}
  finally{parsing.value=false}
}

async function confirmImport(){
  if(importing.value||!pendingImports.value.length)return
  importing.value=true
  const pending=[...pendingImports.value]
  const owner=account.email
  try{
    for(const row of pending){
      if(account.email!==owner)break
      row.failure=''
      try{
        const style=(row.citationStyle&&Object.prototype.hasOwnProperty.call(citationStyles,row.citationStyle)?row.citationStyle:citationStyle.value) as CitationStyle
        if(row.action==='merge'){
          const target=rows.value.find(item=>item.id===row.duplicate?.item.id)
          if(!target)throw new Error('原文献已移除，请关闭窗口后重新导入')
          const saved=await request<Reference>('library/'+target.id+'/merge',row.reference)
          rows.value=rows.value.map(item=>item.id===target.id?saved:item)
          row.done='merged'
        }else{
          await saveReference(row.reference,'',row.key,style)
          row.done='saved'
        }
      }catch(error){row.failure=error instanceof Error?error.message:'保存失败，请重试'}
    }
    await load()
    const done=importRows.value.filter(row=>row.done).length
    const failed=importRows.value.filter(row=>row.failure).length
    notice.value=`已处理 ${done} 条文献，${failed} 条保存失败`
  }finally{importing.value=false}
}

function download(name:string,content:string,type='text/plain;charset=utf-8'){
  const link=document.createElement('a')
  const url=URL.createObjectURL(new Blob([content],{type}))
  link.href=url; link.download=name; link.click()
  setTimeout(()=>URL.revokeObjectURL(url),1000)
}

async function exportCsv(){
  try{download('references.csv',await exportReferenceCsv(selection.value),'text/csv;charset=utf-8')}
  catch{ElMessage.error('CSV 导出失败')}
}

async function exportBib(){
  try{download('references.bib',await formatBibtex(selection.value))}
  catch{ElMessage.error('BibTeX 导出失败')}
}

function exportJson(){download('references.json',exportReferenceJson(selection.value),'application/json;charset=utf-8')}

async function withBibliography(references:Reference[], use:(text:string)=>Promise<void>|void){
  if(formatting.value||!references.length)return
  if(references.length>500){ElMessage.warning('每次最多生成 500 条引用，请分批选择文献');return}
  formatting.value=true
  try{await use(await formatBibliography(references,citationStyle.value))}
  catch(error){ElMessage.error(error instanceof Error?error.message:'引用生成失败，请重试')}
  finally{formatting.value=false}
}

function exportSelected(){
  return withBibliography(selectedRows.value,text=>download('selected-references.txt',text))
}

function copyCitations(references=selection.value){
  return withBibliography(references,async text=>{
    try{await navigator.clipboard.writeText(text);ElMessage.success('引用已复制')}
    catch{download('references.txt',text)}
  })
}

function copyOne(item:Reference){return copyCitations([item])}

function saveStyle(){localStorage.setItem('cnki-citation-style',citationStyle.value)}

watch([firstReference,citationStyle],async([item,style],_,onCleanup)=>{
  let current=true
  onCleanup(()=>{current=false})
  if(!item){previewCitation.value='添加文献后可查看引用预览。';return}
  previewCitation.value='正在生成引用…'
  try{
    const preview=await formatBibliography([item],style)
    if(current)previewCitation.value=preview
  }catch{if(current)previewCitation.value='引用预览暂不可用，请更新条目或重新选择格式。'}
},{immediate:true})

watch(()=>account.email,()=>{
  loadVersion++
  loadError.value=''
  loading.value=false
  rows.value=[]
  selectedIds.value=new Set()
  importRows.value=[]
  importErrors.value=[]
  importDialog.value=false
  if(account.email)void load()
})
onMounted(()=>{
  const choice=localStorage.getItem('cnki-citation-style')
  if(choice&&Object.prototype.hasOwnProperty.call(citationStyles,choice))citationStyle.value=choice as CitationStyle
  void load()
  if(new URLSearchParams(window.location.search).get('import')==='1'&&account.email)notice.value='请选择“导入 / 导出”，然后选择导出的文献 JSON 文件。'
})
</script>
