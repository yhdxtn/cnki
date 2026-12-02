<template>
  <section class="project-materials">
    <h2>参考资料</h2>
    <router-link v-if="bundleTarget" :to="{path:'/tools/materials',query:bundleTarget}">打开项目的资料整合稿 ›</router-link>
    <label>选择文件
      <input type="file" multiple accept=".docx,.txt,.md,.csv" :disabled="uploading" @change="chooseFiles">
    </label>
    <p class="muted">支持 DOCX（8 MB 以内）和 UTF-8 TXT、Markdown、CSV（每份 2 MB 以内），每个项目最多 12 份。保存后可下载原件，文字预览最多 50,000 字符。</p>
    <p v-if="loading" role="status">正在读取已保存资料…</p>
    <p v-if="notice" role="status">{{notice}} <button v-if="endpoint" type="button" @click="load">重新读取</button></p>
    <ul v-if="files.length || saved.length">
      <li v-for="item in saved" :key="item.id">
        <div class="material-summary"><b>{{item.file_name}}</b><span>{{Math.ceil(item.file_size/1024)}} KB · 已保存到项目</span></div>
        <div class="material-actions"><button type="button" :disabled="previewing===item.id" @click="read(item)">{{previewId===item.id?'收起文字':'查看提取文字'}}</button><a :href="'/api/'+endpoint+'/'+item.id+'/original'">下载原件</a></div>
        <pre v-if="previewId===item.id">{{previewText}}</pre>
      </li>
      <li v-for="item in files" :key="item.key">
        <div class="material-summary"><b>{{item.file.name}}</b><span>{{item.error || (uploadingKey===item.key?'正在上传并解析…':'待保存')}}</span></div>
        <div class="material-actions">
          <button v-if="endpoint && item.error && !item.invalid" type="button" :disabled="uploading" @click="uploadQueued([item])">重试</button>
          <button type="button" :disabled="uploading" @click="files=files.filter(file=>file.key!==item.key)">移除</button>
        </div>
      </li>
    </ul>
    <button v-if="endpoint && files.some(item=>!item.invalid)" type="button" :disabled="uploading" @click="uploadQueued()">保存待上传资料</button>
    <p v-else-if="!loading&&!files.length&&!saved.length" class="muted">暂无参考资料。</p>
  </section>
</template>

<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import {request} from '../commerce'

export type SavedMaterial={id:number;file_name:string;file_size:number;text_length:number}
type QueuedMaterial={key:string;file:File;error:string;invalid:boolean}
const props=defineProps<{endpoint?:string}>()
const bundleTarget=computed(()=>{
  const [scope,id]=props.endpoint?.split('/')||[]
  return id&&(scope==='projects'||scope==='proposals')?{scope,id}:null
})
const files=ref<QueuedMaterial[]>([])
const saved=ref<SavedMaterial[]>([])
const loading=ref(false),uploading=ref(false),uploadingKey=ref(''),notice=ref('')
const previewId=ref<number|null>(null),previewing=ref<number|null>(null),previewText=ref('')

function chooseFiles(event:Event){
  const input=event.target as HTMLInputElement
  const remaining=Math.max(0,12-files.value.length-saved.value.length)
  const selected=Array.from(input.files||[])
  notice.value=selected.length>remaining?'每个项目最多保存 12 份资料。':''
  for(const file of selected.slice(0,remaining)){
    const extension=file.name.split('.').pop()?.toLowerCase()
    let error=''
    if(!['docx','txt','md','csv'].includes(extension||''))error='格式不支持'
    else if(!file.size||file.size>(extension==='docx'?8:2)*1024*1024)error='文件为空或超过大小限制'
    files.value.push({key:crypto.randomUUID(),file,error,invalid:!!error})
  }
  input.value=''
}

async function load(){
  const endpoint=props.endpoint
  if(!endpoint)return
  loading.value=true;notice.value=''
  try{
    const items=await request<SavedMaterial[]>(endpoint)
    if(endpoint===props.endpoint){
      const loadedIds=new Set(items.map(item=>item.id))
      saved.value=[...items,...saved.value.filter(item=>!loadedIds.has(item.id))]
    }
  }catch(error){
    if(endpoint===props.endpoint)notice.value=error instanceof Error?error.message:'资料读取失败'
  }finally{if(endpoint===props.endpoint)loading.value=false}
}

async function uploadQueued(items=files.value){
  const endpoint=props.endpoint
  if(!endpoint||uploading.value)return false
  uploading.value=true;notice.value=''
  try{
    for(const item of items.filter(file=>!file.invalid)){
      if(endpoint!==props.endpoint)break
      uploadingKey.value=item.key;item.error=''
      try{
        const form=new FormData()
        form.append('file',item.file)
        form.append('clientId',item.key)
        const response=await fetch('/api/'+endpoint,{method:'POST',credentials:'same-origin',body:form})
        const data=await response.json().catch(()=>({}))
        if(!response.ok)throw new Error(response.status===401?'会话已过期，请登录后重试':data.message|| (response.status===413?'文件超过服务器大小限制':'上传失败，请重试'))
        if(endpoint!==props.endpoint)break
        saved.value=[...saved.value.filter(file=>file.id!==data.id),data]
        files.value=files.value.filter(file=>file.key!==item.key)
      }catch(error){item.error=error instanceof Error?error.message:'上传失败，请重试'}
    }
    return !files.value.length
  }finally{uploadingKey.value='';uploading.value=false}
}

async function read(item:SavedMaterial){
  if(previewId.value===item.id){previewId.value=null;return}
  const endpoint=props.endpoint
  previewing.value=item.id;notice.value=''
  try{
    const result=await request<{extracted_text:string}>(endpoint+'/'+item.id)
    if(endpoint!==props.endpoint)return
    previewText.value=result.extracted_text
    previewId.value=item.id
  }catch(error){notice.value=error instanceof Error?error.message:'资料预览失败'}
  finally{previewing.value=null}
}

watch(()=>props.endpoint,()=>{
  saved.value=[];previewId.value=null
  void load()
},{immediate:true})
defineExpose({uploadQueued})
</script>

<style scoped>
.project-materials{min-width:0}.project-materials h2{font-size:18px;margin:0 0 10px}
label{display:grid;gap:7px;font-weight:800}input{max-width:100%;font:inherit}p{line-height:1.6}
ul{list-style:none;padding:0;margin:12px 0;display:grid;gap:8px}
li{padding:10px 12px;border:1px solid var(--line2);border-radius:10px;background:#fff}
.material-summary{display:grid;gap:4px;overflow-wrap:anywhere}.material-summary span{font-size:12px;color:var(--ink2)}
.material-actions{display:flex;flex-wrap:wrap;gap:8px;margin-top:8px}
button,a{display:inline-block;border:1px solid var(--ink);border-radius:8px;background:var(--paper2);padding:7px 10px;font:inherit;color:var(--ink)}
pre{white-space:pre-wrap;overflow-wrap:anywhere;max-height:340px;overflow:auto;font:inherit;line-height:1.6}
</style>
