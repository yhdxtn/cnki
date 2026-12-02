<template>
 <section class="project-references">
  <h2>关联文献</h2>
  <p v-if="pending" role="status">正在读取文献…</p>
  <p v-if="status" role="status">{{status}}</p>
  <template v-if="ready">
   <p v-if="!library.length">文献中心还没有条目。<router-link to="/library">前往文献中心</router-link></p>
   <template v-else>
    <label class="reference-search">筛选我的文献 <input v-model.trim="keyword" placeholder="题名或作者"></label>
    <ul v-if="visible.length">
     <li v-for="item in visible" :key="item.id"><label><input type="checkbox" :value="item.id" v-model="selected" :disabled="pending||(!selected.includes(item.id)&&selected.length>=50)"> <span>{{item.title}} <small v-if="item.authors">{{item.authors}}</small></span></label></li>
    </ul>
    <p v-else>没有符合条件的文献。</p>
    <button type="button" :disabled="pending||!changed" @click="save">保存 {{selected.length}} 条关联</button>
    <button v-if="saved.length" type="button" :disabled="pending" @click="copy">复制已关联题录</button>
   </template>
  </template>
  <button v-else-if="!pending" type="button" @click="load">重新读取</button>
 </section>
</template>
<script setup lang="ts">
import {computed,onMounted,ref} from 'vue'
import {request} from '../commerce'
export type LinkedReference={id:string;title:string;authors?:string;year?:number;source?:string;doi?:string;url?:string}
const props=defineProps<{endpoint:string}>()
const emit=defineEmits<{updated:[LinkedReference[]]}>()
const library=ref<LinkedReference[]>([]),saved=ref<LinkedReference[]>([]),selected=ref<string[]>([]),keyword=ref('')
const pending=ref(false),ready=ref(false),status=ref('')
const visible=computed(()=>library.value.filter(item=>[item.title,item.authors||''].some(value=>value.toLowerCase().includes(keyword.value.toLowerCase()))))
const changed=computed(()=>selected.value.length!==saved.value.length||saved.value.some(item=>!selected.value.includes(item.id)))

async function load(){
 pending.value=true;status.value=''
 try{
  const [all,linked]=await Promise.all([request<LinkedReference[]>('library'),request<LinkedReference[]>(props.endpoint)])
  library.value=all;saved.value=linked;selected.value=linked.map(item=>item.id);ready.value=true
 }catch(error){status.value=error instanceof Error?error.message:'关联文献读取失败'}
 finally{pending.value=false}
}
async function save(){
 pending.value=true;status.value=''
 try{
  const response=await fetch('/api/'+props.endpoint,{method:'PUT',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify({ids:selected.value})})
  const data=await response.json().catch(()=>({}))
  if(!response.ok)throw new Error(response.status===401?'会话已过期，请重新登录':data.message||'保存关联失败')
  saved.value=data
  status.value='文献关联已保存。'
  emit('updated',saved.value)
 }catch(error){status.value=error instanceof Error?error.message:'保存关联失败'}
 finally{pending.value=false}
}
function referenceSummary(item:LinkedReference){
 return [item.authors,item.title,item.year,item.source,item.doi?'DOI '+item.doi:item.url].filter(Boolean).join(' · ')
}
async function copy(){
 try{await navigator.clipboard.writeText(saved.value.map(referenceSummary).join('\n'));status.value='题录已复制。'}
 catch{status.value='无法访问剪贴板，请在文献中心复制题录。'}
}
onMounted(load)
</script>
<style scoped>
.project-references{margin-top:18px;min-width:0}.project-references h2{font-size:18px;margin:0 0 8px}
.reference-search{display:grid;gap:6px}.reference-search input{width:100%;padding:8px;border:1px solid var(--line2);border-radius:8px;font:inherit}
ul{list-style:none;padding:0;margin:10px 0;max-height:225px;overflow:auto}
li label{display:flex;align-items:flex-start;gap:8px;min-height:40px;padding:6px 4px;overflow-wrap:anywhere}
li small{display:block;color:var(--muted)}button{margin:0 8px 6px 0;border:1px solid var(--ink);border-radius:8px;padding:8px 10px;background:var(--paper2);color:var(--ink);min-height:38px}
</style>
