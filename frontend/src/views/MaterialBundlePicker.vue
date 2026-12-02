<template>
  <section class="bundle-panel" aria-labelledby="bundle-title">
    <h2 id="bundle-title">保存整合稿到项目</h2>
    <p v-if="!account.email" class="bundle-hint">登录后可保存到云端。<router-link :to="{path:'/login',query:{next:route.fullPath}}">登录 / 注册</router-link></p>
    <template v-else>
      <label for="bundle-project">所属项目</label>
      <div class="bundle-controls">
        <select id="bundle-project" v-model="selected" :disabled="busy || disabled">
          <option value="">请选择项目</option>
          <option v-for="project in options" :key="project.key" :value="project.key">{{project.label}}</option>
        </select>
        <button type="button" :disabled="busy||disabled||!selected" @click="openProject">打开项目</button>
        <button type="button" class="bundle-save" :disabled="busy||disabled||!active||!dirty||selected!==active" @click="save">保存到云端</button>
        <button type="button" :disabled="busy||disabled||!active||selected!==active" @click="appendOriginals">添加项目资料</button>
        <router-link v-if="active" :to="writingRoute" @click="protectLink">返回项目工作台 ›</router-link>
      </div>
      <p v-if="!options.length&&!busy&&!error" class="bundle-hint">请先<router-link to="/create">新建项目</router-link>。</p>
      <p class="bundle-hint" aria-live="polite">{{busy?'正在读取或保存…':status}}</p>
      <p v-if="error" class="bundle-error" role="alert">{{error}} <button v-if="!options.length" type="button" @click="listProjects">重试项目列表</button></p>
    </template>
  </section>
</template>

<script setup lang="ts">
import {computed,onMounted,onUnmounted,ref,watch} from 'vue'
import {useRoute} from 'vue-router'
import {account} from '../account'
import {request,ApiRequestError} from '../commerce'
import type {BundleContent,BundleSource,MaterialBundle} from '../materialBundles'

const props=defineProps<{content:BundleContent;disabled:boolean}>()
const emit=defineEmits<{replace:[BundleContent];append:[BundleSource[]]}>()
const route=useRoute()
const options=ref<{key:string;label:string;path:string}[]>([])
const selected=ref(''),active=ref(''),revision=ref(0),baseline=ref(''),updatedAt=ref<string|null>(null)
const busy=ref(false),error=ref(''),notice=ref('')
const identity=()=>account.email
let operation=0
const snapshot=computed(()=>JSON.stringify(props.content))
const dirty=computed(()=>baseline.value?snapshot.value!==baseline.value:!!(props.content.title||props.content.draft||props.content.sources.length))
const writingRoute=computed(()=>({
  path:options.value.find(project=>project.key===active.value)?.path||'/create',query:{id:active.value.split('/')[1]},
}))
const status=computed(()=>{
  if(notice.value)return notice.value
  if(!active.value)return dirty.value?'当前内容还未保存，可打开项目后保存。':'打开项目即可恢复已保存的整合稿。'
  if(dirty.value)return '有改动待保存。'
  return updatedAt.value?'已保存在项目中 · '+new Date(updatedAt.value).toLocaleString():'此项目暂无云端整合稿。'
})

function errorMessage(cause:unknown,fallback:string){return cause instanceof Error?cause.message:fallback}

function protectLink(event:MouseEvent){
  if(dirty.value&&!window.confirm('整合稿还有未保存改动。确定返回项目吗？'))event.preventDefault()
}

function protectRefresh(event:BeforeUnloadEvent){
  if(dirty.value){event.preventDefault();event.returnValue=''}
}

async function listProjects(){
  const owner=identity()
  if(!owner||busy.value)return
  const sequence=++operation
  busy.value=true;error.value=''
  try{
    const [projects,proposals]=await Promise.all([
      request<{id:number;title:string;projectType:string}[]>('projects'),
      request<{id:string;title:string}[]>('proposals'),
    ])
    if(identity()!==owner||operation!==sequence)return
    options.value=[
      ...projects.map(project=>({key:'projects/'+project.id,path:project.projectType==='PRESENTATION'?'/slides':'/thesis',label:(project.projectType==='PRESENTATION'?'答辩演示':'论文项目')+' · '+project.title})),
      ...proposals.map(proposal=>({key:'proposals/'+proposal.id,path:'/workspace',label:'开题报告 · '+proposal.title})),
    ]
    const requested=typeof route.query.scope==='string'&&typeof route.query.id==='string' ? route.query.scope+'/'+route.query.id : ''
    if(options.value.some(project=>project.key===requested))selected.value=requested
  }catch(cause){if(operation===sequence)error.value=errorMessage(cause,'项目列表暂不可用')}
  finally{if(operation===sequence)busy.value=false}
  if(selected.value&&!active.value&&!error.value&&!dirty.value)await openProject()
}

async function openProject(){
  if(!selected.value||busy.value)return
  const key=selected.value
  const sequence=++operation
  busy.value=true;error.value='';notice.value=''
  try{
    const bundle=await request<MaterialBundle>(key+'/materials/bundle')
    if(operation!==sequence)return
    const keepNewDraft=dirty.value&&!active.value&&bundle.revision===0
    if(!keepNewDraft&&dirty.value&&!window.confirm('打开云端整合稿会替换当前未保存内容。确定打开吗？'))return
    active.value=key;revision.value=bundle.revision;updatedAt.value=bundle.updatedAt
    baseline.value=JSON.stringify(bundle.content)
    if(!keepNewDraft)emit('replace',bundle.content)
  }catch(cause){if(operation===sequence)error.value=errorMessage(cause,'无法打开整合稿')}
  finally{if(operation===sequence)busy.value=false}
}

async function save(){
  if(busy.value||!active.value||selected.value!==active.value)return
  const sequence=++operation
  busy.value=true;error.value='';notice.value=''
  const savedSnapshot=snapshot.value
  try{
    const response=await fetch('/api/'+active.value+'/materials/bundle',{
      method:'PUT', credentials:'same-origin', headers:{'Content-Type':'application/json'},
      body:JSON.stringify({revision:revision.value,content:JSON.parse(savedSnapshot)}),
    })
    const data=await response.json().catch(()=>({}))
    if(!response.ok)throw new ApiRequestError(response.status,data.message||'整合稿保存失败，请重试')
    if(operation!==sequence)return
    revision.value=data.revision;updatedAt.value=data.updatedAt;baseline.value=savedSnapshot
  }catch(cause){
    if(operation===sequence)error.value=cause instanceof ApiRequestError&&cause.status===409
      ?'云端整合稿已更新，当前内容仍在编辑区。可先复制或下载，再打开项目查看云端版本。'
      :errorMessage(cause,'整合稿保存失败，请重试')
  }finally{if(operation===sequence)busy.value=false}
}

async function appendOriginals(){
  if(busy.value||!active.value||active.value!==selected.value)return
  const available=12-props.content.sources.length
  if(available<=0){error.value='一次最多整合 12 份资料';return}
  const sequence=++operation
  const path=active.value+'/materials'
  busy.value=true;error.value='';notice.value=''
  try{
    const files=await request<{id:number;client_id:string;file_name:string}[]>(path)
    const current=new Set(props.content.sources.map(source=>source.id))
    const absent=files.filter(file=>!current.has(file.client_id))
    if(!absent.length){notice.value='项目资料都已加入，或尚未上传资料。';return}
    const added=await Promise.allSettled(absent.slice(0,available).map(async file=>{
      const entry=await request<{extracted_text:string}>(path+'/'+file.id)
      return {id:file.client_id,name:file.file_name,text:entry.extracted_text}
    }))
    if(operation!==sequence)return
    const sources=added.flatMap(result=>result.status==='fulfilled'?[result.value]:[])
    const failed=added.length-sources.length
    if(sources.length)emit('append',sources)
    if(failed)error.value=`${failed} 份资料读取失败，点击添加项目资料重试。`
    if(absent.length>available)notice.value='已添加可容纳的项目资料，整合稿最多存 12 份。'
  }catch(cause){if(operation===sequence)error.value=errorMessage(cause,'无法读取项目资料')}
  finally{if(operation===sequence)busy.value=false}
}

watch(identity,()=>{
  operation++
  if(active.value)emit('replace',{title:'',draft:'',sources:[]})
  options.value=[];active.value='';selected.value='';revision.value=0;baseline.value='';updatedAt.value=null
  busy.value=false;error.value='';notice.value=''
  void listProjects()
})
watch(snapshot,()=>{notice.value=''})
onMounted(()=>{void listProjects();window.addEventListener('beforeunload',protectRefresh)})
onUnmounted(()=>window.removeEventListener('beforeunload',protectRefresh))
</script>

<style scoped>
.bundle-panel{margin:0 0 18px;padding:15px 18px;border:1.5px solid var(--ink);border-radius:13px;background:var(--paper2)}
.bundle-panel h2{margin:0 0 8px;font-size:17px}.bundle-panel label{display:block;margin-bottom:6px;font-weight:800}
.bundle-controls{display:flex;align-items:center;gap:8px;flex-wrap:wrap}.bundle-controls select{flex:1;min-width:min(100%,220px);max-width:100%;text-overflow:ellipsis}
.bundle-controls button,.bundle-controls select,.bundle-error button{min-height:40px;padding:7px 10px;border:1.5px solid var(--ink);border-radius:8px;background:#fff;color:var(--ink);font:inherit}
.bundle-controls .bundle-save{background:var(--lake2);font-weight:800}.bundle-controls button:disabled{opacity:.5}
.bundle-hint,.bundle-error{margin:8px 0 0;color:var(--ink2);font-size:13px;line-height:1.5}.bundle-error{color:#9d2233}.bundle-hint a{text-decoration:underline}
</style>
