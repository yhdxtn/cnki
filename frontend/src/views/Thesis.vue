<template>
 <div class="thesis-page">
  <header class="thesis-header"><div><span class="eyebrow">ACADEMIC WRITING</span><h1>论文写作系统</h1><p>按章节组织论文，逐段编辑并保存到账号。开题报告可在相邻工作台购买与撰写。</p></div><router-link class="thesis-link" to="/workspace">开题报告工作台 →</router-link></header>
  <p v-if="error" class="thesis-error" role="alert">{{error}}</p>
  <div class="thesis-layout">
   <aside class="thesis-sidebar"><router-link class="thesis-new" to="/create">＋ 新建论文项目</router-link><h2>我的论文 <span>{{projects.length}}</span></h2><p v-if="loading" class="thesis-muted">正在加载项目…</p><p v-else-if="!projects.length" class="thesis-muted">还没有论文项目，点击上方按钮开始。</p><button v-for="p in projects" :key="p.id" :class="['thesis-project',{chosen:selected?.project.id===p.id}]" @click="open(p.id)"><b>{{p.title}}</b><small>{{p.discipline||'未填写专业'}} · {{p.degreeLevel||'学位论文'}}</small></button></aside>
   <section class="thesis-main" v-if="selected"><div class="thesis-meta"><div><span class="step-badge">论文写作</span><h2>{{selected.project.title}}</h2><p>{{selected.project.discipline||'未填写专业'}} · {{selected.project.degreeLevel||'学位论文'}} · 目标 {{selected.project.targetWords||10000}} 字</p></div><button @click="downloadWord" :disabled="busy">导出 Word</button></div>
    <details class="thesis-materials" @toggle="showMaterials=($event.currentTarget as HTMLDetailsElement).open"><summary>写作要求与参考资料</summary>
      <p v-if="selected.project.writingRequirements" class="thesis-requirement">{{selected.project.writingRequirements}}</p>
      <details v-if="selected.project.templateRequirements"><summary>学校模板要求</summary><p class="thesis-requirement">{{selected.project.templateRequirements}}</p></details>
      <ProjectMaterials :key="selected.project.id" :endpoint="showMaterials?'projects/'+selected.project.id+'/materials':undefined"/>
      <ProjectReferences v-if="showMaterials" :key="selected.project.id" :endpoint="'projects/'+selected.project.id+'/references'"/>
    </details>
    <div class="thesis-editor-layout">
      <div><h3>章节目录</h3><button class="thesis-control" :disabled="busy" @click="editTitle('add')">添加章节</button>
        <nav class="thesis-outline" aria-label="论文章节"><button v-for="(s,i) in selected.sections" :key="s.id" :class="{chosen:activeIndex===i}" :disabled="busy" @click="choose(i)"><span>{{i+1}}　{{s.title}}</span><small>{{s.wordCount||0}} 字</small></button></nav>
      </div>
      <div class="thesis-document" v-if="active">
        <div class="thesis-document-head"><div><small>第 {{activeIndex+1}} 章 / 共 {{selected.sections.length}} 章</small><h3>{{active.title}}</h3></div><span>{{Array.from(draft.replace(/\p{White_Space}/gu,'')).length}} 字</span></div>
        <div class="thesis-actions"><div class="thesis-buttons">
          <button class="thesis-control" :disabled="busy||conflict" @click="editTitle('rename')">重命名</button>
          <button class="thesis-control" :disabled="busy||activeIndex===0" @click="moveChapter(-1)">上移</button>
          <button class="thesis-control" :disabled="busy||activeIndex===selected.sections.length-1" @click="moveChapter(1)">下移</button>
        </div></div>
        <form v-if="titleMode" class="thesis-actions" @submit.prevent="submitTitle"><label>章节名称 <input v-model.trim="chapterTitle" required maxlength="255"></label><div class="thesis-buttons"><button class="thesis-control" type="button" @click="titleMode=''">取消</button><button class="thesis-control" :disabled="busy">确认</button></div></form>
        <textarea v-model="draft" :aria-label="active.title+'正文'" placeholder="从这里开始写作。建议先列出本节论点、证据与引用来源。" maxlength="200000" spellcheck="false"></textarea>
        <details class="thesis-materials">
          <summary>生成本章写作建议</summary>
          <label>想聚焦的问题<textarea v-model.trim="chapterRequirements" rows="3" maxlength="2000" placeholder="例如，从研究对象、数据来源和分析步骤展开。"></textarea></label>
          <button type="button" class="thesis-control" :disabled="chapterPending||!chapterRequirements" @click="generateSuggestion">生成建议稿</button>
          <p v-if="chapterPending" role="status">建议稿{{chapterJob?.status==='RUNNING'?'处理中':'排队中'}}。可以离开本章后回来查看。</p>
          <p v-if="chapterError||chapterJob?.error" role="alert">{{chapterError||chapterJob?.error}} <button v-if="chapterJob?.retryable" type="button" class="thesis-control" :disabled="chapterPending" @click="retryChapter">重试任务</button></p>
          <template v-if="chapterJob?.status==='SUCCEEDED'&&chapterJob.result">
            <p v-if="chapterJob.result.baseRevision!==active.revision">生成后，云端章节已有修改。请先查看两份内容，再决定如何合并。</p>
            <p class="thesis-requirement">{{chapterJob.result.text}}</p>
            <button type="button" class="thesis-control" :disabled="busy" @click="appendSuggestion">追加到正文</button>
          </template>
        </details>
        <div v-if="conflict" class="thesis-conflict">
          <p>云端章节已经更新。本机草稿仍在编辑框，可查看云端内容后合并。</p>
          <details><summary>查看云端正文</summary><p class="thesis-requirement">{{active.content||'（空）'}}</p></details>
          <button class="thesis-control" :disabled="busy" @click="acknowledgeConflict">已比较，使用当前草稿作为下次保存内容</button>
        </div>
        <div class="thesis-actions"><span role="status">{{dirty?(stored?'已存于本机，尚未同步云端':'内容尚未保存'):'已保存到云端'}}</span><button class="thesis-save" :disabled="busy||!dirty||conflict" @click="save">{{busy?'正在保存…':'保存本章'}}</button></div>
      </div>
    </div>
   </section><section v-else class="thesis-empty"><h2>你的写作空间已就绪</h2><p>选择左侧论文项目，或新建论文项目。每个章节都可以独立保存和导出。</p><router-link to="/create">新建论文项目</router-link></section>
  </div>
 </div>
</template>
<script setup lang="ts">
import {computed,onMounted,onUnmounted,ref,watch} from 'vue'
import {onBeforeRouteLeave,useRoute,useRouter} from 'vue-router'
import {api} from '../api'
import {account} from '../account'
import {useGenerationJob} from '../generationJobs'
import {isAxiosError} from 'axios'
import ProjectMaterials from './ProjectMaterials.vue'
import ProjectReferences from './ProjectReferences.vue'
type Project={id:number;title:string;discipline:string;degreeLevel:string;targetWords:number;language:'ZH'|'EN';writingRequirements:string|null;templateRequirements:string|null}
type Section={id:number;title:string;content:string;wordCount:number;revision:number}
type Document={project:Project;sections:Section[]}
type LocalDraft={revision:number;content:string}
const route=useRoute(),router=useRouter()
const projects=ref<Project[]>([]),selected=ref<Document|null>(null),activeIndex=ref(0),draft=ref(''),busy=ref(false),loading=ref(false),error=ref('')
const stored=ref(false),conflict=ref(false),baseRevision=ref(0),titleMode=ref<''|'add'|'rename'>(''),chapterTitle=ref('')
const showMaterials=ref(false)
const editorOwner=account.email
const active=computed(()=>selected.value?.sections[activeIndex.value])
const chapterRequirements=ref('')
const chapterContext=computed(()=>selected.value&&active.value?'project-'+selected.value.project.id+'-section-'+active.value.id:'')
const {job:chapterJob,pending:chapterPending,error:chapterError,start:startChapter,retry:retryChapter}=useGenerationJob<
 {projectId:number;sectionId:number;requirements:string},{text:string;baseRevision:number}
>('thesis',chapterContext)
function generateSuggestion(){
 if(selected.value&&active.value&&chapterRequirements.value)void startChapter({projectId:selected.value.project.id,sectionId:active.value.id,requirements:chapterRequirements.value})
}
function appendSuggestion(){
 const text=chapterJob.value?.result?.text
 if(text&&draft.value.length+text.length+2<=200000)draft.value=[draft.value.trimEnd(),text].filter(Boolean).join('\n\n')
 else if(text)error.value='追加后会超过章节长度限制，请复制所需内容。'
}
const dirty=computed(()=>!!active.value&&draft.value!==active.value.content)
const draftKey=computed(()=>editorOwner&&selected.value&&active.value?`cnki:thesis:${editorOwner}:${selected.value.project.id}:${active.value.id}`:null)
function persist(){
 const key=draftKey.value
 stored.value=false
 if(!key)return
 try{
  if(dirty.value)localStorage.setItem(key,JSON.stringify({revision:baseRevision.value,content:draft.value}))
  else localStorage.removeItem(key)
  stored.value=dirty.value
 }catch{/* The current draft remains in memory if browser storage is full. */}
}
function mayLeave(){return busy.value?false:!dirty.value||stored.value||window.confirm('本机无法保存草稿，确定离开当前章节？')}
onBeforeRouteLeave(()=>mayLeave())
function unload(e:BeforeUnloadEvent){if(dirty.value&&!stored.value){e.preventDefault();e.returnValue=''}}
onMounted(async()=>{window.addEventListener('beforeunload',unload);loading.value=true;try{projects.value=(await api.get<Project[]>('/thesis')).data;const id=Number(route.query.id)||projects.value[0]?.id;if(id)await open(id)}catch{error.value='论文项目加载失败，请刷新页面重试。'}finally{loading.value=false}})
onUnmounted(()=>window.removeEventListener('beforeunload',unload))
let restoring=false
watch(draft,()=>{if(!restoring)persist()},{flush:'sync'})

function restoreSection(index:number){
 restoring=true
 activeIndex.value=index
 chapterRequirements.value=''
 titleMode.value=''
 conflict.value=false;stored.value=false
 baseRevision.value=active.value?.revision||0
 draft.value=active.value?.content||''
 try{
  const raw=draftKey.value?localStorage.getItem(draftKey.value):null
  const local=raw?JSON.parse(raw) as LocalDraft:null
  if(local&&typeof local.content==='string'&&Number.isInteger(local.revision)){
   draft.value=local.content
   baseRevision.value=local.revision
   conflict.value=dirty.value&&baseRevision.value!==active.value?.revision
   stored.value=dirty.value
  }
 }catch{/* A malformed or unavailable local draft does not affect the cloud version. */}
 restoring=false
}

async function open(id:number){
 if(busy.value||!mayLeave())return
 loading.value=true;error.value=''
 try{
  selected.value=(await api.get<Document>('/thesis/'+id)).data
  restoreSection(0)
  if(Number(route.query.id)!==id)await router.replace({path:'/thesis',query:{id:String(id)}})
 }catch(cause){handleFailure(cause,'论文项目打开失败，请重试。')}
 finally{loading.value=false}
}
function choose(index:number){if(mayLeave()&&index!==activeIndex.value)restoreSection(index)}
function editTitle(mode:'add'|'rename'){titleMode.value=mode;chapterTitle.value=mode==='rename'?active.value?.title||'':''}

async function handleFailure(cause:unknown,fallback:string){
 error.value=isAxiosError(cause)?cause.response?.data?.message||fallback:fallback
 if(isAxiosError(cause)&&cause.response?.status===401){
  error.value='会话已过期。请重新登录，浏览器会恢复已保存的本机草稿。'
  if(!dirty.value||stored.value)await router.replace({path:'/login',query:{next:route.fullPath},force:true})
 }
}

async function save(){
 if(!selected.value||!active.value||busy.value||conflict.value)return
 const projectId=selected.value.project.id,section=active.value,content=draft.value
 busy.value=true;error.value=''
 try{
  const result=await api.put<Pick<Section,'revision'|'wordCount'>>('/thesis/'+projectId+'/sections/'+section.id,{content,revision:baseRevision.value})
  Object.assign(section,result.data,{content})
  baseRevision.value=section.revision
  persist()
 }catch(cause){
  if(isAxiosError(cause)&&cause.response?.status===409){
   try{
    const updated=(await api.get<Document>('/thesis/'+projectId)).data
    const latest=updated.sections.find(item=>item.id===section.id)
    if(latest){Object.assign(section,latest);conflict.value=dirty.value;persist()}
   }catch{/* The local draft remains available. */}
  }
  busy.value=false
  await handleFailure(cause,'保存失败，正文仍在当前页面，请重试。')
 }finally{busy.value=false}
}

function acknowledgeConflict(){
 if(!active.value)return
 baseRevision.value=active.value.revision;conflict.value=false;error.value='';persist()
}

async function submitTitle(){
 if(!selected.value||!active.value||!chapterTitle.value||busy.value)return
 const path='/thesis/'+selected.value.project.id+'/sections'
 busy.value=true;error.value=''
 try{
  if(titleMode.value==='add'){
   const result=await api.post<Section[]>(path,{title:chapterTitle.value})
   const id=active.value.id
   selected.value.sections=result.data
   activeIndex.value=result.data.findIndex(item=>item.id===id)
  }else{
   const result=await api.put<Partial<Section>>(path+'/'+active.value.id,{title:chapterTitle.value,revision:active.value.revision})
   Object.assign(active.value,result.data)
   baseRevision.value=active.value.revision
   persist()
  }
  titleMode.value=''
 }catch(cause){busy.value=false;await handleFailure(cause,'章节名称保存失败，请重试。')}
 finally{busy.value=false}
}

async function moveChapter(direction:number){
 if(!selected.value||!active.value||busy.value)return
 const id=active.value.id,index=activeIndex.value+direction
 const ids=selected.value.sections.map(section=>section.id)
 if(index<0||index>=ids.length)return
 ids.splice(activeIndex.value,1);ids.splice(index,0,id)
 busy.value=true;error.value=''
 try{
  const result=await api.put<Section[]>('/thesis/'+selected.value.project.id+'/sections/order',{ids})
  selected.value.sections=result.data
  activeIndex.value=result.data.findIndex(item=>item.id===id)
  conflict.value=dirty.value&&baseRevision.value!==active.value?.revision
 }catch(cause){busy.value=false;await handleFailure(cause,'排序保存失败，请重试。')}
 finally{busy.value=false}
}

async function downloadWord(){
 if(!selected.value)return
 try{
  const content=selected.value.sections.map((section,index)=>{
   let text=index===activeIndex.value?draft.value:section.content||''
   if(index!==activeIndex.value&&editorOwner){
    try{
     const saved=localStorage.getItem(`cnki:thesis:${editorOwner}:${selected.value!.project.id}:${section.id}`)
     if(saved)text=(JSON.parse(saved) as LocalDraft).content
    }catch{/* Export the cloud text if local storage is unavailable. */}
   }
   return '# '+section.title+'\n\n'+text
  }).join('\n\n')
  const {exportDocx}=await import('../exportReport')
  await exportDocx(selected.value.project.title,content,{language:selected.value.project.language,tableOfContents:true})
 }catch(cause){await handleFailure(cause,'Word 导出失败，请重试。')}
}
</script>
<style scoped>
.thesis-page{max-width:1600px;margin:auto;padding:28px clamp(14px,3vw,48px) 60px}.thesis-header{display:flex;justify-content:space-between;align-items:end;gap:20px;margin-bottom:22px}.thesis-header h1{font-size:clamp(27px,3vw,40px);margin:6px 0}.thesis-header p,.thesis-meta p{color:#60758a;line-height:1.6}.eyebrow{font-size:11px;letter-spacing:.2em;color:#2b84a8;font-weight:900}.thesis-link,.thesis-new,.thesis-empty a{display:inline-block;background:#dff2f8;border:2px solid #203a59;border-radius:12px;padding:10px 15px;font-weight:800;white-space:nowrap}.thesis-layout{display:grid;grid-template-columns:260px minmax(0,1fr);gap:18px}.thesis-sidebar,.thesis-main,.thesis-empty{background:#fffdf7;border:2px solid #203a59;border-radius:18px;box-shadow:0 4px 0 #203a59;padding:20px}.thesis-sidebar{align-self:start}.thesis-new{display:block;text-align:center;background:#2588b8;color:#fff}.thesis-sidebar h2{font-size:18px;margin:24px 0 10px}.thesis-sidebar h2 span{color:#2588b8}.thesis-muted{color:#7b8da0;line-height:1.6}.thesis-project{display:block;width:100%;text-align:left;padding:12px;border:1px solid #cbdce5;border-radius:10px;background:white;margin:8px 0}.thesis-project.chosen,.thesis-outline button.chosen{background:#dff2f8;border-color:#2588b8}.thesis-project b,.thesis-project small{display:block}.thesis-project small{color:#6a7e91;margin-top:5px}.thesis-meta{display:flex;justify-content:space-between;align-items:center;gap:12px;border-bottom:1px solid #d4dfdf;padding-bottom:15px}.thesis-meta h2{font-size:24px;margin:6px 0}.thesis-meta button,.thesis-save{background:#2588b8;border:2px solid #203a59;border-radius:10px;padding:10px 16px;color:white;font-weight:800;white-space:nowrap}.step-badge{font-size:11px;color:#2588b8;font-weight:900}.thesis-editor-layout{display:grid;grid-template-columns:220px minmax(0,1fr);gap:18px;padding-top:20px}.thesis-outline{display:block}.thesis-outline h3{margin:0 0 12px}.thesis-outline button{display:flex;justify-content:space-between;gap:8px;width:100%;border:1px solid transparent;border-radius:9px;padding:11px 8px;text-align:left;background:none;color:#203a59}.thesis-outline small{color:#72879b;white-space:nowrap}.thesis-document{min-width:0;background:white;border:1px solid #cad9df;border-radius:14px;overflow:hidden}.thesis-document-head{display:flex;justify-content:space-between;align-items:center;padding:16px 20px;border-bottom:1px solid #e2ebed}.thesis-document-head small,.thesis-document-head span{color:#7b8da0}.thesis-document-head h3{margin:5px 0 0;font-size:20px}.thesis-document textarea{display:block;width:100%;min-height:520px;border:0;resize:vertical;padding:22px;font:16px/1.9 'Microsoft YaHei',sans-serif;color:#203a59;outline:0}.thesis-actions{display:flex;justify-content:space-between;align-items:center;gap:12px;border-top:1px solid #e2ebed;padding:12px 18px}.thesis-actions span{color:#60758a}.thesis-save:disabled{opacity:.55}.thesis-empty{min-height:300px}.thesis-empty p{color:#60758a}.thesis-error{padding:12px 16px;background:#fff1ef;color:#9f2929;border-radius:10px}@media(max-width:950px){.thesis-layout,.thesis-editor-layout{grid-template-columns:1fr}.thesis-outline{display:flex;gap:6px;overflow:auto}.thesis-outline h3{display:none}.thesis-outline button{min-width:160px}.thesis-header{align-items:start;flex-direction:column}.thesis-document textarea{min-height:420px}}
</style>
<style scoped>
.thesis-materials,.thesis-conflict{padding:12px 15px;margin:12px 0;background:#f5faff;border:1px solid #cad9df;border-radius:10px}
.thesis-materials summary,.thesis-conflict summary{cursor:pointer;font-weight:750;margin-bottom:8px}
.thesis-requirement{white-space:pre-wrap;overflow-wrap:anywhere;max-height:240px;overflow:auto}
.thesis-control{border:1px solid #203a59;border-radius:8px;background:#fff;color:#203a59;padding:8px 10px;min-height:38px}
.thesis-buttons{display:flex;gap:6px;flex-wrap:wrap}
.thesis-actions{flex-wrap:wrap}
.thesis-actions input{padding:8px;max-width:100%;border:1px solid #cad9df;border-radius:8px}
.thesis-materials textarea{min-height:85px;max-height:200px;border:1px solid #cad9df;border-radius:8px;padding:8px;margin:5px 0 9px;font:inherit}
.thesis-meta h2,.thesis-outline span,.thesis-project b{overflow-wrap:anywhere;min-width:0}
@media(max-width:450px){.thesis-meta{align-items:flex-start;flex-direction:column}.thesis-sidebar,.thesis-main{padding:13px}}
</style>
