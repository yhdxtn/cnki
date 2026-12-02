<template>
  <div class="page create-project-page">
    <section class="page-banner"><h1>新建写作项目</h1><p>选择项目类型，填写信息并添加参考资料。</p></section>
    <form @submit.prevent="submit">
      <section class="panel create-project-form">
        <label>项目类型
          <select v-model="projectType" :disabled="locked"><option value="PROPOSAL">开题报告</option><option value="THESIS">毕业论文</option><option value="PRESENTATION">答辩演示</option></select>
        </label>
        <label>项目标题<input v-model.trim="title" required maxlength="300" :disabled="locked"></label>
        <label>写作语言<select v-model="language" :disabled="locked"><option value="ZH">中文</option><option value="EN">English</option></select></label>
        <details class="create-project-options">
          <summary>专业、字数与写作要求</summary>
          <div class="create-project-form">
            <label>学科 / 专业<input v-model.trim="discipline" maxlength="120" :disabled="locked"></label>
            <label>学位层次<select v-model="degree" :disabled="locked"><option>本科</option><option>硕士</option><option>博士</option></select></label>
            <label>预计字数<input v-model.number="targetWords" type="number" :min="projectType==='PROPOSAL'?1500:500" :max="projectType==='PROPOSAL'?8000:200000" :disabled="locked"></label>
            <label>引用格式<select v-model="citationStyle" :disabled="locked"><option>GB/T 7714</option><option>APA 7th</option><option>MLA</option><option>Chicago</option></select></label>
            <label class="create-project-options">补充要求<textarea v-model.trim="requirements" maxlength="8000" rows="4" :disabled="locked"></textarea></label>
          </div>
        </details>
        <div class="create-project-options">
          <label>学校 Word 模板（选填）
            <input type="file" accept=".docx" :disabled="locked||templateBusy" @change="readTemplate">
          </label>
          <p class="muted">支持 DOCX，最大 8 MB。模板中的文字用于识别格式和写作要求。</p>
          <p v-if="templateBusy" role="status">正在解析模板…</p>
          <p v-if="templateError" class="create-status" role="alert">{{templateError}}</p>
          <details v-if="template">
            <summary>查看已解析的模板 · {{template.fileName}}</summary>
            <p>{{template.notice}}</p><pre>{{template.extractedText}}</pre>
            <button type="button" :disabled="locked" @click="template=null">移除模板</button>
          </details>
        </div>
      </section>
      <div class="panel create-project-files"><ProjectMaterials ref="materials" :endpoint="endpoint"/></div>
      <p v-if="status" class="create-status" role="status">{{status}}</p>
      <div class="create-project-actions">
        <router-link to="/">返回首页</router-link>
        <button v-if="!created" class="primary" :disabled="creating||templateBusy">{{creating?'正在创建并保存…':'创建项目'}}</button>
        <button v-else class="primary" type="button" :disabled="creating" @click="openWorkspace">打开工作台</button>
      </div>
    </form>
  </div>
</template>

<script setup lang="ts">
import {computed,nextTick,ref,watch} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {request} from '../commerce'
import ProjectMaterials from './ProjectMaterials.vue'

type ProjectType='PROPOSAL'|'THESIS'|'PRESENTATION'
type TemplateResult={fileName:string;extractedText:string;promptContext:string;notice:string}
const router=useRouter(),route=useRoute()
const requestedType=route.query.type
const projectType=ref<ProjectType>(requestedType==='PRESENTATION'||requestedType==='PROPOSAL'?requestedType:'THESIS'),title=ref(''),language=ref<'ZH'|'EN'>('ZH')
const discipline=ref(''),degree=ref('本科'),targetWords=ref<number|string>(10000),citationStyle=ref('GB/T 7714'),requirements=ref('')
const materials=ref<InstanceType<typeof ProjectMaterials>|null>(null)
const template=ref<TemplateResult|null>(null),templateBusy=ref(false),templateError=ref('')
const status=ref(''),creating=ref(false),created=ref<string|number|null>(null),locked=computed(()=>creating.value||created.value!==null)
const endpoint=computed(()=>created.value===null?'':(projectType.value==='PROPOSAL'?'proposals':'projects')+'/'+created.value+'/materials')
let previousCreate:{body:string;id:string}|undefined
watch(projectType,(kind)=>{targetWords.value=kind==='PROPOSAL'?3000:10000},{immediate:true})

async function readTemplate(event:Event){
  const input=event.target as HTMLInputElement
  const file=input.files?.[0]
  input.value=''
  if(!file)return
  templateError.value=''
  if(!file.name.toLowerCase().endsWith('.docx')||!file.size||file.size>8*1024*1024){
    templateError.value='请选择 8 MB 以内的 DOCX 模板。'
    return
  }
  templateBusy.value=true
  try{
    const body=new FormData()
    body.append('file',file)
    const response=await fetch('/api/templates/analyze',{method:'POST',credentials:'same-origin',body})
    const data=await response.json().catch(()=>({}))
    if(!response.ok)throw new Error(data.message||'模板解析失败，请检查文件或登录状态。')
    template.value=data
  }catch(error){templateError.value=error instanceof Error?error.message:'模板读取失败'}
  finally{templateBusy.value=false}
}

async function submit(){
  if(locked.value||!title.value)return
  creating.value=true;status.value=''
  try{
    const proposal=projectType.value==='PROPOSAL'
    const commons={title:title.value,language:language.value,discipline:discipline.value,
      targetWords:targetWords.value===''?null:Number(targetWords.value),templateRequirements:template.value?.promptContext}
    const payload=proposal?{...commons,degree:degree.value,brief:requirements.value}
      :{...commons,projectType:projectType.value,degreeLevel:degree.value,citationStyle:citationStyle.value,writingRequirements:requirements.value}
    const body=JSON.stringify(payload)
    if(previousCreate?.body!==body)previousCreate={body,id:crypto.randomUUID()}
    const result=await request<{id:string|number}>(proposal?'proposals':'projects',{...payload,requestId:previousCreate.id})
    created.value=result.id
    await nextTick()
    const saved=await materials.value?.uploadQueued()
    status.value=saved?'项目与已选资料已保存。':'项目已创建。请检查资料列表，逐项重试失败的上传。'
    if(saved)await openWorkspace()
  }catch(error){status.value=error instanceof Error?error.message:'项目保存失败，请重试。'}
  finally{creating.value=false}
}

async function openWorkspace(){
  if(created.value===null)return
  const path={PROPOSAL:'/workspace',THESIS:'/thesis',PRESENTATION:'/slides'}[projectType.value]
  await router.push({path,query:{id:String(created.value)}})
}
</script>

<style scoped>
.create-project-page{max-width:1050px}
.create-project-form{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14px}
.create-project-form label{display:grid;gap:6px;font-weight:800;min-width:0}
.create-project-options{grid-column:1/-1}.create-project-options summary{cursor:pointer;font-weight:800;margin:6px 0 12px}
input,select,textarea{width:100%;max-width:100%;border:1px solid var(--line2);border-radius:8px;background:#fff;color:var(--ink);padding:9px;font:inherit}
textarea{resize:vertical}pre{white-space:pre-wrap;overflow-wrap:anywhere;max-height:280px;overflow:auto;font:inherit}
.create-project-files{margin-top:14px}.create-project-actions{display:flex;align-items:center;justify-content:flex-end;gap:15px;margin-top:16px}
.create-status{padding:9px 12px;background:var(--orange2);border-radius:8px;line-height:1.6}
@media(max-width:670px){.create-project-form{grid-template-columns:1fr}}
</style>
