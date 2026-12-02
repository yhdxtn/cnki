<template>
<div class="slides-page pro-slides" :aria-busy="projectBusy">
  <header class="slides-head">
    <div><h2>答辩演示工作台</h2><p>根据研究材料制作幻灯片，逐页编辑并同步演讲稿。</p></div>
    <div class="head-actions"><button @click="downloadSpeech" :disabled="!speech||speechStale||projectUnavailable">导出演讲稿</button><button class="primary" @click="exportPptx" :disabled="exporting||!slides.length||projectUnavailable">{{exporting?'正在生成文件…':'导出可编辑 PPTX'}}</button></div>
  </header>
  <section class="panel presentation-projects">
    <label v-if="account.email">演示项目 <select :value="projectId||''" :disabled="projectBusy||generating||speechGenerating" @change="switchProject"><option value="">临时编辑</option><option v-for="project in projects" :key="project.id" :value="project.id">{{project.title}}</option></select></label>
    <router-link v-else :to="{path:'/login',query:{next:route.fullPath}}">登录后保存演示</router-link>
    <router-link v-if="account.email" to="/create?type=PRESENTATION">新建演示项目</router-link>
    <button v-if="projectId" type="button" :disabled="projectBusy||projectUnavailable" @click="saveProject">保存演示</button>
    <span role="status">{{projectStatus}}</span>
    <details v-if="projectId&&!projectUnavailable" @toggle="showSources=($event.currentTarget as HTMLDetailsElement).open"><summary>项目参考资料与文献</summary><ProjectMaterials :key="projectId" :endpoint="showSources?'projects/'+projectId+'/materials':undefined"/><ProjectReferences v-if="showSources" :key="projectId" :endpoint="'projects/'+projectId+'/references'"/></details>
  </section>
  <section class="panel presentation-projects" v-if="generating||speechGenerating||slideJobError||speechJobError||slideJob?.error||speechJob?.error">
    <p v-if="generating||speechGenerating" role="status">{{generating?'演示候选稿':'演讲稿'}}{{(generating?slideJob:speechJob)?.status==='RUNNING'?'处理中':'排队中'}}。可以离开页面，回来后继续查看。</p>
    <p v-if="slideJobError||slideJob?.error" role="alert">{{slideJobError||slideJob?.error}} <button v-if="slideJob?.retryable" :disabled="generating" @click="retrySlides">重试演示生成</button></p>
    <p v-if="speechJobError||speechJob?.error" role="alert">{{speechJobError||speechJob?.error}} <button v-if="speechJob?.retryable" :disabled="speechGenerating" @click="retrySpeech">重试讲稿生成</button></p>
  </section>

  <section v-if="projectId&&loadedProject!==projectId" class="panel" role="status">
    <p>{{projectBusy?'正在载入演示项目…':projectStatus||'请打开一个可访问的演示项目。'}}</p>
    <button v-if="!projectBusy&&account.email" type="button" @click="openProject">重试载入</button>
  </section>
  <template v-else>
  <section class="studio-toolbar">
    <div class="mode-tabs"><button :class="{active:mode==='template'}" @click="mode='template'">模板驱动生成</button><button :class="{active:mode==='ai'}" @click="mode='ai'">AI 创意生成</button></div>
  </section>

  <div class="studio-grid">
    <section class="left-workspace">
      <div class="panel source-panel">
        <div class="section-title"><div><b>研究材料</b><small>上传论文 Word（DOCX），或粘贴论文正文</small></div><label class="upload-btn"><input type="file" accept=".docx" @change="uploadDocx" :disabled="extracting">{{extracting?'正在读取…':'上传论文 Word（DOCX）'}}</label></div>
        <div v-if="sourceFile" class="file-pill">DOCX　{{sourceFile}}　<span>{{sourceText.length.toLocaleString()}} 字符</span></div>
        <textarea v-model="sourceText" class="source-text" placeholder="粘贴论文全文、开题报告或研究材料。建议包含摘要、研究方法、结果、结论和参考文献。" maxlength="60000"></textarea>
        <div class="source-foot"><span>{{sourceText.length.toLocaleString()}} / 60,000 字符</span><span>图表、公式和扫描图片请在生成后人工核对</span></div>
      </div>

      <div class="panel generation-panel">
        <div class="section-title"><div><b>生成设置</b><small>根据答辩场景选择结构、时长和页数</small></div></div>
        <div class="form-grid">
          <label>演示标题<input v-model="documentTitle" maxlength="180" placeholder="论文题目 / 汇报名称"></label>
          <label>任务类型<select v-model="task"><option value="DEFENSE">毕业论文答辩</option><option value="PROPOSAL">开题报告答辩</option><option value="PAPER_TALK">学术论文汇报</option><option value="SPEECH">仅生成演讲稿</option></select></label>
          <label>演讲时长<select v-model.number="minutes"><option :value="5">5 分钟</option><option :value="8">8 分钟</option><option :value="10">10 分钟</option><option :value="12">12 分钟</option><option :value="15">15 分钟</option><option :value="20">20 分钟</option></select></label>
          <label>目标页数<select v-model.number="slideCount"><option :value="8">8 页</option><option :value="10">10 页</option><option :value="12">12 页</option><option :value="15">15 页</option><option :value="18">18 页</option><option :value="20">20 页</option></select></label>
          <label>演示语言<select v-model="language"><option>中文</option><option>English</option><option>中英双语</option></select></label>
          <label>生成速度<select v-model="detailMode"><option value="FAST">快速初稿（推荐先生成）</option><option value="STANDARD">标准质量</option><option value="DEEP">深度学术版（耗时较长）</option></select></label>
        </div>
        <label class="block-label">额外要求</label><textarea v-model="requirements" class="requirements" placeholder="例如：本科毕业答辩，面向三位评审老师；重点突出研究方法和结果；避免营销风格，使用规范学术表达。"></textarea>
        <template v-if="mode==='template'">
          <div class="template-import"><div><b>上传 PPT 模板</b><small>读取模板主题色、字体与配色方案，生成同视觉风格的新演示文稿。</small></div><label class="upload-btn"><input type="file" accept=".pptx" @change="uploadPptTemplate">{{templateName||'选择 .pptx 模板'}}</label></div>
          <p class="template-notice">当前模板模式会提取主题字体和配色并重建页面；不会原样保留模板母版、复杂动画和原有占位符。请在 PowerPoint 中复核。</p>
        </template>
        <template v-else>
          <div class="style-options"><label>视觉方向<select v-model="visualStyle"><option>学术简约 · 白底蓝灰</option><option>高校答辩 · 深蓝金色</option><option>科研图表 · 期刊风格</option><option>现代极简 · 大留白</option><option>校园手绘 · 学术笔记</option></select></label><label>配图策略<select v-model="imageMode"><option>优先原论文图表，缺少时给出配图建议</option><option>允许 AI 生成概念插图</option><option>纯文字、图表和矢量形状</option></select></label></div>
        </template>
        <button class="generate-btn" @click="generate" :disabled="generating||speechGenerating||!sourceText.trim()">{{generating?'AI 正在分析论文并组织内容…':task==='SPEECH'?'生成答辩演讲稿':'生成候选幻灯片'}}</button>
        <p class="generation-tip">采用分阶段生成：先生成可编辑幻灯片和逐页备注；完整演讲稿可在右侧单独生成，避免首轮等待过长。原文缺失的数据会标注待补充。</p>
      </div>

      <div class="panel edit-panel">
        <div class="section-title"><div><b>幻灯片编辑</b><small>可直接修改页面标题、要点和讲稿</small></div><div class="small-actions"><button @click="addSlide" :disabled="slides.length>=100">＋ 页面</button><button @click="applyCandidate" :disabled="!candidateSlides.length">应用整套候选稿</button></div></div>
        <div class="slide-list"><button v-for="(s,i) in slides" :key="s.id" :class="{active:slideIndex===i}" @click="selectWorkingSlide(i)">{{String(i+1).padStart(2,'0')}}　{{s.title||'未命名页面'}}</button></div>
        <div v-if="current" class="edit-fields"><label>页面标题<input v-model="current.title" maxlength="100"></label><label>副标题<input v-model="current.subtitle" maxlength="180"></label><label>页面要点（每行一条）<textarea v-model="bulletText" rows="6"></textarea></label><label>演讲者备注 / 本页讲稿<textarea v-model="current.speakerNotes" rows="5"></textarea></label>
          <details :key="current.id" class="chart-editor" :open="!!current.chart"><summary>可编辑图表{{current.chart?'（已添加）':''}}</summary>
            <p>从电子表格复制数据。首行是表头，第一列为类别，后续列为数值。</p>
            <label>图表数据<textarea v-model="chartDraft.data" rows="5" maxlength="3000" placeholder="类别〔Tab〕数值&#10;第一组〔Tab〕12&#10;第二组〔Tab〕18"></textarea></label>
            <div class="form-grid"><label>数值单位<input v-model="chartDraft.unit" maxlength="30" placeholder="例如 人、%"></label><label>数据来源<input v-model="chartDraft.source" maxlength="160" placeholder="填写原始数据出处或注明演示数据"></label></div>
            <div class="small-actions"><button @click="saveChart">应用图表</button><button v-if="current.chart" @click="removeChart">移除图表</button></div>
            <p v-if="chartError" class="layout-warning" role="alert">{{chartError}}</p>
          </details>
          <p v-if="currentWarnings.length" class="layout-warning" aria-live="polite">{{currentWarnings.join(' ')}}</p><div class="small-actions"><button @click="removeSlide" :disabled="slides.length<=1">删除页面</button><button @click="moveSlide(-1)" :disabled="slideIndex===0">上移</button><button @click="moveSlide(1)" :disabled="slideIndex===slides.length-1">下移</button></div></div>
      </div>
    </section>

    <section class="right-preview">
      <div class="preview-top"><div><b>幻灯片预览</b><small>{{previewMode==='candidate'?'候选稿':'当前编辑版本'}}</small></div><div class="preview-switch"><button :class="{active:previewMode==='candidate'}" @click="previewMode='candidate';previewIndex=0" :disabled="!candidateSlides.length">候选稿</button><button :class="{active:previewMode==='working'}" @click="selectWorkingSlide(slideIndex)">编辑版本</button></div></div>
      <div v-if="previewLayout" class="slide-stage">
        <div class="slide-sheet" :style="{background:'#'+previewLayout.background,fontFamily:templateFont}">
          <template v-for="(item,index) in previewLayout.elements" :key="index">
            <img v-if="item.type==='image'" class="slide-element slide-image" :style="elementBounds(item)" :src="item.source" alt="AI 示意图">
            <div v-else-if="item.type==='rect'" class="slide-element" :style="{...elementBounds(item),background:'#'+item.color}" aria-hidden="true"></div>
            <svg v-else-if="item.type==='chart'&&previewChart" class="slide-element" :style="elementBounds(item)" viewBox="0 0 330 188" role="img" aria-label="柱状图预览">
              <line :x1="previewChart.plot.left" :x2="previewChart.plot.left" :y1="previewChart.plot.top" :y2="previewChart.plot.bottom" stroke="#7d8a99" />
              <line :x1="previewChart.plot.left" :x2="previewChart.plot.right" :y1="previewChart.zero" :y2="previewChart.zero" stroke="#7d8a99" />
              <text x="4" y="18" font-size="9">{{item.chart.unit}}</text><text x="34" :y="previewChart.plot.top+4" text-anchor="end" font-size="9">{{previewChart.high}}</text>
              <text v-if="previewChart.low!==previewChart.high" x="34" :y="previewChart.plot.bottom" text-anchor="end" font-size="9">{{previewChart.low}}</text>
              <g v-for="(group,g) in previewChart.groups" :key="g"><rect v-for="(bar,b) in group.bars" :key="b" :x="bar.x" :y="bar.y" :width="bar.w" :height="bar.h" :fill="bar.color"><title>{{item.chart.series[b].name}} {{item.chart.series[b].values[g]}}</title></rect><text :x="group.x" y="182" text-anchor="middle" font-size="9">{{group.label}}</text></g>
              <g v-if="item.chart.series.length>1"><text v-for="(series,i) in item.chart.series" :key="i" :x="72+i*83" y="13" :fill="'#'+previewChart.colors[i]" font-size="9">{{series.name}}</text></g>
            </svg>
            <div v-else-if="item.type==='text'" class="slide-element slide-text" :class="{'slide-bullet':item.bullet}" :style="{...elementBounds(item),color:'#'+item.color,fontSize:`${item.size/9.6}cqw`,lineHeight:item.spacing/item.size,fontWeight:item.bold?700:400,textAlign:item.align||'left'}">{{item.text}}</div>
          </template>
        </div>
        <p v-if="previewLayout.warnings.length" class="layout-warning" aria-live="polite">{{previewLayout.warnings.join(' ')}}</p>
        <div class="preview-nav"><button @click="stepPreview(-1)" :disabled="previewIndex===0">上一页</button><span>第 {{previewIndex+1}} 页，共 {{previewSlides.length}} 页</span><button @click="stepPreview(1)" :disabled="previewIndex>=previewSlides.length-1">下一页</button></div>
        <div class="notes-preview"><b>本页演讲备注</b><p>{{previewCurrent.speakerNotes||'尚未添加演讲备注。'}}</p><p v-if="previewCurrent.visualSuggestion" class="visual-hint">{{previewCurrent.visualSuggestion}}</p><button v-if="previewMode==='candidate'" @click="generateImage" :disabled="imageBusy">{{imageBusy?'正在生成配图…':'生成 AI 示意图'}}</button></div>
        <div v-if="previewMode==='candidate'" class="apply-row"><button class="primary" @click="applyCandidate">应用整套候选稿</button><button @click="applyCurrentCandidate" :disabled="slides.length>=100">仅应用当前页</button></div>
      </div>
      <div v-else class="empty-preview"><div class="empty-icon">▤</div><b>等待生成演示文稿</b><p>上传论文 Word（DOCX） 或粘贴研究材料后，生成结果将在右侧显示。确认后可应用到左侧继续编辑。</p></div>
      <div v-if="previewSlides.length" class="speech-card"><div><b>完整答辩演讲稿</b><div class="small-actions"><button @click="generateSpeech" :disabled="speechGenerating||!sourceText.trim()">{{speechGenerating?'正在生成演讲稿…':speech?'按当前演示更新讲稿':'生成演讲稿'}}</button><button v-if="speech" :disabled="speechStale" @click="downloadSpeech">下载 TXT</button></div></div><p v-if="speechStale" class="visual-hint">演示页已更新，请重新生成讲稿后导出。</p><pre v-if="speech">{{speech}}</pre><p v-else class="visual-hint">讲稿使用左侧编辑版本的页面顺序与备注。</p></div>
      <div v-if="missingEvidence.length" class="evidence-card"><b>需要人工补充或核对</b><ul><li v-for="(x,i) in missingEvidence" :key="i">{{x}}</li></ul></div>
      <div v-if="qaQuestions.length" class="evidence-card"><b>模拟答辩问题</b><details v-for="(q,i) in qaQuestions" :key="i"><summary>{{q.question}}</summary><p>{{(q.answerPoints||[]).join('；')}}</p></details></div>
    </section>
  </div>
  </template>
</div>
</template>

<script setup lang="ts">
import {computed,onMounted,onUnmounted,reactive,ref,watch} from 'vue'
import {onBeforeRouteLeave,useRoute,useRouter} from 'vue-router'
import {account,refreshAccount} from '../account'
import {request} from '../commerce'
import {useGenerationJob} from '../generationJobs'
import ProjectMaterials from './ProjectMaterials.vue'
import type {SavedMaterial} from './ProjectMaterials.vue'
import ProjectReferences from './ProjectReferences.vue'
import type {LinkedReference} from './ProjectReferences.vue'
import {chartDataText,chartPreview,createPresentation,makeSlideLayout,parseChartData,slideHeight,slideWidth,type DeckSlide} from '../presentationExport'
import {ElMessage} from 'element-plus'
import 'element-plus/es/components/message/style/css.mjs'

type QA={question:string;answerPoints:string[]}
const mode=ref<'template'|'ai'>('ai'),task=ref('DEFENSE'),minutes=ref(10),slideCount=ref(12),language=ref('中文'),requirements=ref(''),visualStyle=ref('学术简约 · 白底蓝灰'),imageMode=ref('优先原论文图表，缺少时给出配图建议'),detailMode=ref<'FAST'|'STANDARD'|'DEEP'>('FAST')
const defaultTheme={bg:'FFFFFF',primary:'24476B',accent:'2D91A8',text:'24364B',muted:'718096'}
const sourceText=ref(''),sourceFile=ref(''),documentTitle=ref(''),extracting=ref(false),exporting=ref(false),templateName=ref(''),templateFont=ref('Microsoft YaHei'),theme=ref({...defaultTheme})
const slides=ref<DeckSlide[]>([{id:1,kind:'cover',title:'毕业论文答辩',subtitle:'论文题目：待填写',bullets:['答辩人：待补充','专业：待补充','指导教师：待补充'],speakerNotes:'各位评审老师好，下面由我汇报本次毕业论文的研究工作。'}])
const candidateSlides=ref<DeckSlide[]>([]),speech=ref(''),missingEvidence=ref<string[]>([]),qaQuestions=ref<QA[]>([]),slideIndex=ref(0),previewIndex=ref(0),previewMode=ref<'candidate'|'working'>('working'),nextId=ref(2),imageBusy=ref(false)
const route=useRoute(),router=useRouter()
type Presentation={id:number;title:string;projectType:string;language:'ZH'|'EN';writingRequirements:string|null;templateRequirements:string|null}
const initialSlides=JSON.stringify(slides.value)
const projects=ref<Presentation[]>([]),projectBusy=ref(false),projectStatus=ref(''),revision=ref(0)
const loadedProject=ref<number|null>(null)
const showSources=ref(false)
const projectId=computed(()=>Number(route.query.id)||null)
const projectUnavailable=computed(()=>!!projectId.value&&loadedProject.value!==projectId.value)
const generationContext=computed(()=>projectId.value?'project-'+projectId.value:'default')
type SlideInput={title:string;sourceText:string;task:string;minutes:number;slideCount:number;requirements:string;language:string;detailMode:string}
type SpeechInput={title:string;sourceText:string;deckOutline:string;minutes:number;language:string;requirements:string}
const {job:slideJob,pending:generating,error:slideJobError,start:startSlides,retry:retrySlides}=useGenerationJob<SlideInput,{raw:string}>('slides',generationContext)
const {job:speechJob,pending:speechGenerating,error:speechJobError,start:startSpeech,retry:retrySpeech}=useGenerationJob<SpeechInput,{speech:string;deckFingerprint:string}>('speech',generationContext)
const outlineSignature=computed(()=>JSON.stringify(slides.value.map(({title,subtitle,bullets,speakerNotes,chart})=>({title,subtitle,bullets,speakerNotes,chart}))))
const speechSignature=ref('')
const speechStale=computed(()=>!!speech.value&&speechSignature.value!==outlineSignature.value)
const snapshot=()=>({sourceText:sourceText.value,sourceFile:sourceFile.value,title:documentTitle.value,
  slides:slides.value,speech:speech.value,speechSignature:speechSignature.value,language:language.value,task:task.value,
  minutes:minutes.value,slideCount:slideCount.value,requirements:requirements.value,theme:theme.value,templateFont:templateFont.value,
  templateName:templateName.value,mode:mode.value,detailMode:detailMode.value,visualStyle:visualStyle.value,imageMode:imageMode.value})
type PresentationDocument=ReturnType<typeof snapshot>
let savedSnapshot=''
const unsaved=()=>!!savedSnapshot&&JSON.stringify(snapshot())!==savedSnapshot
function protectOnRefresh(event:BeforeUnloadEvent){
  if(!unsaved())return
  event.preventDefault()
  event.returnValue=''
}
onBeforeRouteLeave(()=>!unsaved()||window.confirm('演示还有未保存的编辑。确定离开？'))
onUnmounted(()=>window.removeEventListener('beforeunload',protectOnRefresh))

async function switchProject(event:Event){
  const select=event.target as HTMLSelectElement
  if(unsaved()&&!window.confirm('演示还有未保存的编辑。确定切换？')){
    select.value=String(projectId.value||'');return
  }
  await router.replace({path:'/slides',query:select.value?{id:select.value}:{}})
}

async function openProject(){
  const id=projectId.value
  if(projectBusy.value)return
  projectBusy.value=true;projectStatus.value=''
  loadedProject.value=null
  try{
    if(id){
      const data=await request<{project:Presentation;revision:number;document?:PresentationDocument}>('projects/'+id+'/presentation')
      if(id!==projectId.value)return
      revision.value=data.revision
      const doc=data.document
      documentTitle.value=doc?.title||data.project.title
      sourceText.value=doc?.sourceText||'';sourceFile.value=doc?.sourceFile||''
      requirements.value=doc?.requirements??[data.project.writingRequirements,data.project.templateRequirements].filter(Boolean).join('\n\n').slice(0,1700)
      language.value=doc?.language||(data.project.language==='EN'?'English':'中文')
      task.value=doc?.task||'DEFENSE';minutes.value=doc?.minutes||10;slideCount.value=doc?.slideCount||12
      slides.value=doc?.slides||JSON.parse(initialSlides)
      if(!doc&&slides.value[0]){
        slides.value[0].title=data.project.title
        slides.value[0].subtitle=data.project.language==='EN'?'Thesis defense':'毕业论文答辩'
        slides.value[0].bullets=[]
        slides.value[0].speakerNotes=''
      }
      speech.value=doc?.speech||'';speechSignature.value=doc?.speechSignature||''
      theme.value=doc?.theme||{...defaultTheme}
      templateFont.value=doc?.templateFont||'Microsoft YaHei'
      templateName.value=doc?.templateName||'';mode.value=doc?.mode||'ai';detailMode.value=doc?.detailMode||'FAST'
      visualStyle.value=doc?.visualStyle||'学术简约 · 白底蓝灰';imageMode.value=doc?.imageMode||'优先原论文图表，缺少时给出配图建议'
      nextId.value=Math.max(0,...slides.value.map(item=>item.id))+1
      if(!doc){
        const endpoint='projects/'+id+'/materials'
        const [materials,bundle]=await Promise.all([
          request<SavedMaterial[]>(endpoint),
          request<{revision:number;content:{title:string;draft:string;sources:{name:string;text:string}[]}}>(endpoint+'/bundle').catch(()=>null),
        ])
        const evidence:string[]=[]
        let characters=0
        if(bundle?.revision){
          const {title,draft,sources}=bundle.content
          for(const text of [title,draft,...sources.map(source=>`${source.name}\n${source.text}`)].filter(Boolean)){
            if(characters>=60000)break
            const excerpt=text.slice(0,60000-characters)
            evidence.push(excerpt);characters+=excerpt.length+2
          }
        }
        for(const material of materials){
          if(characters>=60000||id!==projectId.value)break
          const content=await request<{extracted_text:string}>(endpoint+'/'+material.id)
          const excerpt=(material.file_name+'\n'+content.extracted_text).slice(0,Math.min(50000,60000-characters))
          evidence.push(excerpt);characters+=excerpt.length+2
        }
        if(id===projectId.value)sourceText.value=evidence.join('\n\n').slice(0,60000)
      }
      projectStatus.value=doc?'已打开已保存演示':'项目信息已载入，编辑后可保存到云端'
    }else{
      revision.value=0;slides.value=JSON.parse(initialSlides);candidateSlides.value=[];speech.value='';speechSignature.value=''
      sourceText.value='';sourceFile.value='';documentTitle.value='';requirements.value='';language.value='中文';nextId.value=2
      task.value='DEFENSE';minutes.value=10;slideCount.value=12;mode.value='ai';detailMode.value='FAST'
      templateFont.value='Microsoft YaHei';templateName.value='';theme.value={...defaultTheme}
      visualStyle.value='学术简约 · 白底蓝灰';imageMode.value='优先原论文图表，缺少时给出配图建议'
    }
    candidateSlides.value=[];missingEvidence.value=[];qaQuestions.value=[];selectWorkingSlide(0)
    savedSnapshot=JSON.stringify(snapshot())
    loadedProject.value=id
  }catch(error){projectStatus.value=error instanceof Error?error.message:'演示读取失败'}
  finally{projectBusy.value=false;if(id!==projectId.value&&account.email)void openProject()}
}
async function saveProject(){
  const id=projectId.value
  if(!id||id!==loadedProject.value||projectBusy.value)return
  projectBusy.value=true;projectStatus.value='正在保存…'
  const document=snapshot(),packed=JSON.stringify(document)
  try{
    const response=await fetch('/api/projects/'+id+'/presentation',{method:'PUT',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify({revision:revision.value,document})})
    const data=await response.json().catch(()=>({}))
    if(!response.ok)throw new Error(response.status===401?'会话已过期，当前演示仍可导出。':data.message||'演示保存失败，请重试')
    revision.value=data.revision;savedSnapshot=packed
    projectStatus.value=savedSnapshot===JSON.stringify(snapshot())?'演示已保存到云端':'编辑区有新内容，可再次保存'
  }catch(error){projectStatus.value=error instanceof Error?error.message:'保存失败'}
  finally{projectBusy.value=false}
}
function moveSlide(direction:number){
  const next=slideIndex.value+direction
  if(next<0||next>=slides.value.length)return
  const [item]=slides.value.splice(slideIndex.value,1)
  slides.value.splice(next,0,item);selectWorkingSlide(next)
}
onMounted(async()=>{
  window.addEventListener('beforeunload',protectOnRefresh)
  savedSnapshot=JSON.stringify(snapshot())
  try{
    await refreshAccount()
    if(!account.email)return
    projects.value=(await request<Presentation[]>('projects')).filter(item=>item.projectType==='PRESENTATION')
    if(projectId.value)await openProject()
  }catch(error){projectStatus.value=error instanceof Error?error.message:'项目列表读取失败'}
})
watch(projectId,()=>{if(account.email)void openProject()})
const current=computed(()=>slides.value[slideIndex.value])
const previewSlides=computed(()=>previewMode.value==='candidate'&&candidateSlides.value.length?candidateSlides.value:slides.value)
const previewCurrent=computed(()=>previewSlides.value[Math.min(previewIndex.value,previewSlides.value.length-1)]||slides.value[0])
const previewLayout=computed(()=>previewCurrent.value?makeSlideLayout(previewCurrent.value,previewIndex.value,previewSlides.value.length,theme.value):null)
const previewChart=computed(()=>previewCurrent.value?.chart?chartPreview(previewCurrent.value.chart,theme.value):null)
const currentWarnings=computed(()=>current.value?makeSlideLayout(current.value,slideIndex.value,slides.value.length,theme.value).warnings:[])
const chartDraft=reactive({data:'',unit:'',source:''}),chartError=ref('')
watch([()=>current.value?.id,()=>current.value?.chart],([,chart])=>{
  Object.assign(chartDraft,{data:chart?chartDataText(chart):'',unit:chart?.unit||'',source:chart?.source||''})
  chartError.value=''
})
function saveChart(){
  if(!current.value)return
  try{current.value.chart=parseChartData(chartDraft.data,chartDraft.unit,chartDraft.source);chartError.value=''}
  catch(error){chartError.value=error instanceof Error?error.message:'图表数据无法读取'}
}
function removeChart(){if(current.value)delete current.value.chart}
const bulletText=computed({get:()=>current.value?.bullets.join('\n')||'',set:(value:string)=>{if(current.value)current.value.bullets=value.split(/\r?\n/)}})
function elementBounds(item:{x:number;y:number;w:number;h:number}){
  return {left:`${item.x/slideWidth*100}%`,top:`${item.y/slideHeight*100}%`,width:`${item.w/slideWidth*100}%`,height:`${item.h/slideHeight*100}%`}
}
function selectWorkingSlide(index:number){
  slideIndex.value=index;previewMode.value='working';previewIndex.value=index
}
function stepPreview(direction:number){
  const next=Math.max(0,Math.min(previewSlides.value.length-1,previewIndex.value+direction))
  if(previewMode.value==='working')selectWorkingSlide(next)
  else previewIndex.value=next
}
async function uploadDocx(e:Event){const file=(e.target as HTMLInputElement).files?.[0];if(!file)return;extracting.value=true;try{const fd=new FormData();fd.append('file',file);const r=await fetch('/api/slides/extract-docx',{method:'POST',credentials:'same-origin',body:fd});const d=await r.json();if(!r.ok)throw new Error(d.message||'读取 Word 失败');sourceText.value=d.text;sourceFile.value=file.name;ElMessage.success(`已读取 ${d.characters} 个字符；检测到 ${d.embeddedImageCount||0} 张嵌入图片`);if(d.notice)ElMessage.info(d.notice)}catch(err){ElMessage.error(err instanceof Error?err.message:'Word 解析失败')}finally{extracting.value=false;(e.target as HTMLInputElement).value=''}}
async function uploadPptTemplate(e:Event){const file=(e.target as HTMLInputElement).files?.[0];if(!file)return;try{const {default:JSZip}=await import('jszip');const zip=await JSZip.loadAsync(file);const xml=await zip.file('ppt/theme/theme1.xml')?.async('text');if(!xml)throw new Error('未找到 PowerPoint 主题信息');const pick=(name:string,fallback:string)=>{const m=xml.match(new RegExp(`<a:${name}[^>]*>\\s*<a:srgbClr val="([0-9A-Fa-f]{6})"`,'i'))||xml.match(new RegExp(`<a:${name}[^>]*>\\s*<a:sysClr[^>]*lastClr="([0-9A-Fa-f]{6})"`,'i'));return (m?.[1]||fallback).toUpperCase()};theme.value={bg:pick('lt1','FFFFFF'),primary:pick('dk2','24476B'),accent:pick('accent1','2D91A8'),text:pick('dk1','24364B'),muted:pick('lt2','718096')};const f=xml.match(/<a:latin[^>]*typeface="([^"]+)"/);if(f?.[1])templateFont.value=f[1];templateName.value=file.name;ElMessage.success('已提取模板主题色与字体')}catch(err){ElMessage.error(err instanceof Error?err.message:'模板解析失败')}finally{(e.target as HTMLInputElement).value=''}}
function parseCandidate(raw:string){let t=raw.trim().replace(/^```(?:json)?\s*/i,'').replace(/```$/,'').trim();const a=t.indexOf('{'),b=t.lastIndexOf('}');if(a>=0&&b>a)t=t.slice(a,b+1);const obj=JSON.parse(t);const list=Array.isArray(obj.slides)?obj.slides:[];if(list.length>100)throw new Error('候选稿超过 100 页，请缩小目标页数后重试');return {slides:list.map((s:any,i:number)=>({id:1000+i,kind:s.kind||'content',title:String(s.title||`第${i+1}页`),subtitle:String(s.subtitle||''),bullets:Array.isArray(s.bullets)?s.bullets.map(String):[],speakerNotes:String(s.speakerNotes||''),visualSuggestion:String(s.visualSuggestion||'')})),missing:Array.isArray(obj.missingEvidence)?obj.missingEvidence.map(String):[],qa:Array.isArray(obj.qaQuestions)?obj.qaQuestions:[]}}
function generateTemplateDeck(){
  const english=language.value==='English'
  const rawLines=sourceText.value.split(/\r?\n/).map(x=>x.trim()).filter(Boolean)
  const sections:{title:string;body:string[]}[]=[]
  const heading=/^(?:##\s+|第[一二三四五六七八九十0-9]+[章节部分、.]|[一二三四五六七八九十]+、|\d+(?:\.\d+)*[、.\s]+)/
  for(const line of rawLines){
    if(heading.test(line)){
      const title=line.replace(/^##\s*/, '').replace(/^(?:第[一二三四五六七八九十0-9]+[章节部分、.]|[一二三四五六七八九十]+、|\d+(?:\.\d+)*[、.\s]+)/,'').trim()||line
      sections.push({title,body:[]})
    }else{
      if(!sections.length||(!sections[sections.length-1].title.startsWith('第')&&sections[sections.length-1].body.length>=5&& !rawLines.some(x=>heading.test(x))))sections.push({title:sections.length?'研究内容概述 '+(sections.length+1):'研究内容概述',body:[]})
      sections[sections.length-1].body.push(line.replace(/^[-*•]\s*/,''))
    }
  }
  if(!sections.length)throw new Error('没有提取到可用于排版的正文内容')
  const infer=(title:string,body:string)=>{
    if(english)return {title,kind:'content'}
    const t=(title+' '+body).toLowerCase()
    if(/研究方法|研究设计|技术路线|实验方法|数据来源|问卷|访谈/.test(t))return {title:'研究方法与技术路线',kind:'method'}
    if(/研究结果|实证结果|实验结果|数据分析|结果分析|发现/.test(t))return {title:'研究结果与分析',kind:'result'}
    if(/结论|研究总结|研究展望|不足与展望/.test(t))return {title:'研究结论与展望',kind:'conclusion'}
    if(/背景|意义|问题提出|研究缘起|研究现状/.test(t))return {title:'研究背景与问题',kind:'content'}
    if(/文献|理论基础|概念界定/.test(t))return {title:'理论基础与文献依据',kind:'content'}
    if(/目标|研究内容|核心问题/.test(t))return {title:'研究目标与核心问题',kind:'content'}
    return {title:title||'研究内容概述',kind:'content'}
  }
  const subtitles=english?{PROPOSAL:'Research proposal',PAPER_TALK:'Research presentation',DEFENSE:'Thesis defense'}
    :{PROPOSAL:'开题报告答辩',PAPER_TALK:'学术论文汇报',DEFENSE:'毕业论文答辩'}
  const built:DeckSlide[]=[{id:1000,kind:'cover',title:documentTitle.value.trim()||sourceFile.value.replace(/\.docx?$/i,'')||subtitles.DEFENSE,
    subtitle:subtitles[task.value as keyof typeof subtitles]||subtitles.DEFENSE,bullets:[],speakerNotes:''}]
  const usable=sections.filter(x=>x.body.join('').trim()).slice(0,Math.max(1,slideCount.value-1))
  usable.forEach((section,i)=>{
    const joined=section.body.join(' '),meta=infer(section.title,joined)
    const boundary=english?/(?<=[.!?;])\s+/:/(?<=[。！？；;])\s*/
    let sentences=joined.split(boundary).map(x=>x.trim()).filter(Boolean)
    if(!sentences.length&&joined)sentences=[joined]
    const bullets=sentences.slice(0,5).map(x=>x.length>150?x.slice(0,147)+'…':x)
    if(!bullets.length)bullets.push('［待补充：该部分正文内容未提取到］')
    const visualSuggestion=meta.kind==='method'?'可将原文中的研究步骤整理为流程图；不得新增研究环节。':meta.kind==='result'?'如原文包含真实统计数据，可使用表格或图表；未提供数据时保持文字说明。':meta.kind==='conclusion'?'使用结论要点卡片，区分研究结论与未来展望。':'采用标题与要点布局，保留原文术语和研究对象。'
    built.push({id:1001+i,kind:meta.kind,title:meta.title,subtitle:section.title===meta.title?'':section.title,bullets,
      speakerNotes:bullets.join('\n'),visualSuggestion:english?'':visualSuggestion})
  })
  candidateSlides.value=built
  missingEvidence.value=[]
  const text=sourceText.value
  if(!/研究方法|研究设计|技术路线|问卷|访谈|实验方法/.test(text))missingEvidence.value.push('原文中未识别到明确的研究方法或技术路线，请核对并补充。')
  if(!/研究结果|实验结果|数据分析|结果分析|研究发现/.test(text)&&task.value!=='PROPOSAL')missingEvidence.value.push('原文中未识别到明确的研究结果或数据分析，答辩前请补充真实结果。')
  if(!/^##\s/m.test(sourceText.value))missingEvidence.value.push('Word 标题样式未能完整识别，已按正文段落规则分组；请检查章节顺序。')
  qaQuestions.value=[]
  previewMode.value='candidate';previewIndex.value=0
  ElMessage.success('程序模板引擎已完成初稿，无需调用文本模型；请检查内容后应用到左侧。')
}
const presentationTitle=()=>documentTitle.value.trim()||sourceFile.value.replace(/\.docx?$/i,'')||'学术研究答辩'
async function generationSource(){
 const id=projectId.value,text=sourceText.value
 if(!id)return text
 const references=await request<LinkedReference[]>('projects/'+id+'/references')
 if(!references.length)return text
 const bibliography=references.slice(0,20).map(item=>[item.authors,item.title,item.year,item.source,item.doi?'DOI '+item.doi:item.url].filter(Boolean).join(' · ')).join('\n')
 return text.slice(0,53000)+'\n\n【用户关联的参考文献题录】\n'+bibliography.slice(0,6500)
}
async function generate(){
 if(!sourceText.value.trim()){ElMessage.warning('请先上传论文 Word（DOCX）或粘贴正文');return}
 if(task.value==='SPEECH'){await generateSpeech();return}
 if(mode.value==='template'){
  try{generateTemplateDeck()}catch(error){ElMessage.error(error instanceof Error?error.message:'模板生成失败')}
  return
 }
 if(!account.email){ElMessage.warning('请先登录后生成演示');return}
 try{
  const source=await generationSource()
  await startSlides({title:presentationTitle(),sourceText:source,task:task.value,minutes:minutes.value,
   slideCount:slideCount.value,requirements:[requirements.value,'视觉方向：'+visualStyle.value+'；配图策略：'+imageMode.value].filter(Boolean).join('\n'),
   language:language.value,detailMode:detailMode.value})
 }catch(error){ElMessage.error(error instanceof Error?error.message:'无法读取关联文献')}
}
let displayedSlidesTask=''
watch([slideJob,projectUnavailable,projectBusy],([job,unavailable,loading])=>{
 if(unavailable||loading||job?.status!=='SUCCEEDED'||!job.result||displayedSlidesTask===job.id)return
 displayedSlidesTask=job.id
 try{
  const parsed=parseCandidate(job.result.raw)
  if(!parsed.slides.length)throw new Error('模型没有返回有效的幻灯片，请重新生成')
  candidateSlides.value=parsed.slides;missingEvidence.value=parsed.missing;qaQuestions.value=parsed.qa
  previewMode.value='candidate';previewIndex.value=0
 }catch(error){ElMessage.error(error instanceof Error?error.message:'候选稿读取失败')}
})
function speechOutline(){
 return JSON.stringify(slides.value.map(({title,subtitle,bullets,speakerNotes,chart},i)=>({page:i+1,title,subtitle,bullets,speakerNotes,chart})))
}
async function generateSpeech(){
 if(!sourceText.value.trim()){ElMessage.warning('请先上传论文 Word（DOCX）或粘贴正文');return}
 if(!account.email){ElMessage.warning('请先登录后生成演讲稿');return}
 try{
  const source=await generationSource()
  await startSpeech({title:presentationTitle(),sourceText:source,deckOutline:speechOutline(),minutes:minutes.value,
   language:language.value,requirements:requirements.value})
 }catch(error){ElMessage.error(error instanceof Error?error.message:'无法读取关联文献')}
}
let displayedSpeechTask=''
watch([speechJob,projectUnavailable,projectBusy],async ([job,unavailable,loading])=>{
 if(unavailable||loading||job?.status!=='SUCCEEDED'||!job.result?.speech||displayedSpeechTask===job.id)return
 const signature=outlineSignature.value
 const bytes=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(speechOutline()))
 if(speechJob.value?.id!==job.id||projectUnavailable.value)return
 displayedSpeechTask=job.id
 const hash=Array.from(new Uint8Array(bytes),byte=>byte.toString(16).padStart(2,'0')).join('')
 if(hash===job.result.deckFingerprint){
  speech.value=job.result.speech;speechSignature.value=signature
 }else if(!speech.value){
  speech.value=job.result.speech;speechSignature.value=''
 }
})
watch(generationContext,()=>{displayedSlidesTask='';displayedSpeechTask=''})
function copyCandidate(slide:DeckSlide){return {...slide,id:nextId.value++,bullets:[...slide.bullets]}}
function applyCandidate(){
  if(!candidateSlides.value.length)return
  if(JSON.stringify(slides.value)!==initialSlides&&!window.confirm('应用整套候选稿会替换当前编辑版本。确定继续？'))return
  slides.value=candidateSlides.value.map(copyCandidate)
  selectWorkingSlide(0)
  ElMessage.success('整套候选稿已应用，可以继续逐页修改')
}
function applyCurrentCandidate(){
  const slide=candidateSlides.value[previewIndex.value]
  if(!slide||slides.value.length>=100)return
  const index=slideIndex.value+1
  slides.value.splice(index,0,copyCandidate(slide))
  selectWorkingSlide(index)
  ElMessage.success('候选页已插入当前页后')
}
function addSlide(){
  if(slides.value.length>=100)return
  const index=slideIndex.value+1
  slides.value.splice(index,0,{id:nextId.value++,kind:'content',title:'新页面标题',subtitle:'',bullets:['待补充'],speakerNotes:''})
  selectWorkingSlide(index)
}
function removeSlide(){
  if(slides.value.length<=1)return
  slides.value.splice(slideIndex.value,1)
  selectWorkingSlide(Math.min(slideIndex.value,slides.value.length-1))
}
async function generateImage(){const s=previewCurrent.value;if(!s)return;const prompt=`Academic presentation slide illustration, clean editorial scientific infographic, no text, no watermark. Topic: ${s.title}. Context: ${s.subtitle}. Visual idea: ${s.visualSuggestion||s.bullets.join('; ')}. Style: restrained academic, clear composition, suitable for a university thesis defense.`;imageBusy.value=true;try{const r=await fetch('/api/slides/image',{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify({prompt,size:'1024x1024'})});const d=await r.json();if(!r.ok)throw new Error(d.message||'图片生成失败');const target=previewMode.value==='candidate'?candidateSlides.value[previewIndex.value]:slides.value[previewIndex.value];if(!target)throw new Error('找不到当前页面');if(d.dataUrl){target.imageData=d.dataUrl;target.imageUrl=''}else if(d.url){target.imageUrl=d.url;target.imageData='';try{const response=await fetch(d.url);if(response.ok){const blob=await response.blob();if(blob.size<=8*1024*1024&&blob.type.startsWith('image/')){target.imageData=await new Promise<string>((resolve,reject)=>{const reader=new FileReader();reader.onload=()=>resolve(String(reader.result));reader.onerror=()=>reject(new Error('图片读取失败'));reader.readAsDataURL(blob)})}}}catch{/* Cross-origin image URLs may be preview-only if CORS prevents embedding. */}}else throw new Error('图片服务没有返回可显示的图片');ElMessage.success(target.imageData?'当前页配图已生成并可嵌入 PPTX':'当前页配图已生成；服务商图片地址不允许跨域读取时，仅可预览，导出时请另行插入图片')}catch(e){ElMessage.error(e instanceof Error?e.message:'图片生成失败，请检查图片中转配置')}finally{imageBusy.value=false}}
function downloadSpeech(){if(!speech.value||speechStale.value)return;const url=URL.createObjectURL(new Blob([speech.value],{type:'text/plain;charset=utf-8'}));const a=document.createElement('a');a.href=url;a.download='答辩演讲稿.txt';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000)}
async function exportPptx(){
  if(exporting.value||!slides.value.length)return
  const pages=JSON.parse(JSON.stringify(slides.value)) as DeckSlide[]
  const currentTheme={...theme.value}
  const font=templateFont.value
  const warnings=pages.flatMap((page,index)=>{
    const notes=makeSlideLayout(page,index,pages.length,currentTheme).warnings
    return notes.length?[index+1]:[]
  })
  if(warnings.length&&!window.confirm(`第 ${warnings.join('、')} 页有排版或配图提示。确定继续导出？`))return
  exporting.value=true
  try{
    const deck=await createPresentation(pages,currentTheme,font)
    await deck.writeFile({fileName:'学术答辩演示.pptx'})
    ElMessage.success('PPTX 已导出，标题、要点和演讲备注可在演示软件中编辑')
  }catch(error){
    ElMessage.error(error instanceof Error?error.message:'导出失败，请检查页面内容和配图格式')
  }finally{exporting.value=false}
}
</script>

<style scoped>
.presentation-projects{display:flex;align-items:center;gap:10px;flex-wrap:wrap;margin-bottom:15px}
.presentation-projects label{display:grid;gap:4px;min-width:0}
.presentation-projects select{max-width:100%;min-height:38px}.presentation-projects details{width:100%}
.presentation-projects summary{cursor:pointer;font-weight:800}
.pro-slides .slide-sheet{height:auto;min-height:0;padding:0;container-type:inline-size}
.slide-element{position:absolute;display:block}
.slide-text{overflow:hidden;overflow-wrap:anywhere;white-space:pre-wrap}
.slide-image{object-fit:contain}
.slide-bullet{padding-left:1.6cqw}
.slide-bullet::before{content:'•';position:absolute;left:.2cqw}
.layout-warning{margin:9px 0 0;padding:7px 10px;border:1px solid #e5c58d;border-radius:7px;color:#704810;background:#fff7e8;font-size:12px;line-height:1.6}
.left-workspace,.right-preview,.pro-slides .panel{min-width:0}
.pro-slides .head-actions,.pro-slides .small-actions,.pro-slides .preview-switch{flex-wrap:wrap}
.pro-slides .slide-list button{max-width:100%;overflow:hidden;text-overflow:ellipsis;flex:none}
.pro-slides .notes-preview p{white-space:pre-wrap;overflow-wrap:anywhere}
.chart-editor{padding:9px 11px;border:1px solid #d8e2e9;border-radius:8px}
.chart-editor summary{cursor:pointer;font-weight:750}
.chart-editor p{font-size:12px;line-height:1.55}
.chart-editor .form-grid,.chart-editor .small-actions{margin-top:9px}
.pro-slides{max-width:1500px;margin:0 auto;padding:28px 30px 60px;color:#24364b}.slides-head{display:flex;justify-content:space-between;align-items:center;gap:24px;margin-bottom:22px}.eyebrow{font-size:10px;letter-spacing:2px;color:#478899;font-weight:800}.slides-head h2{font-size:25px;margin:7px 0}.slides-head p,.section-title small,.preview-top small{display:block;color:#718096;font-size:12px;margin-top:5px}.head-actions,.small-actions,.slide-actions{display:flex;gap:9px;align-items:center}.pro-slides button,.upload-btn{border:1px solid #cbd8e2;border-radius:9px;background:#fff;padding:9px 13px;color:#29445f;font-size:12px;cursor:pointer;transition:transform .22s cubic-bezier(.2,.8,.2,1),box-shadow .22s,border-color .22s}.pro-slides button:hover,.upload-btn:hover{transform:translateY(-2px);box-shadow:0 8px 20px #233b5314;border-color:#80a9b8}.pro-slides button:disabled{opacity:.45;cursor:not-allowed;transform:none;box-shadow:none}.pro-slides button.primary,.generate-btn{background:#245e69;color:#fff;border-color:#245e69}.studio-toolbar{display:flex;justify-content:space-between;align-items:center;padding:12px 14px;background:#f2f7f7;border:1px solid #dce8e8;border-radius:12px;margin-bottom:18px}.mode-tabs{display:flex;gap:5px}.mode-tabs button{border:0;background:transparent}.mode-tabs button.active,.preview-switch button.active{background:#fff;box-shadow:0 2px 8px #20364c14;color:#1e6370}.price-hint{font-size:12px;color:#536b7b}.studio-grid{display:grid;grid-template-columns:minmax(480px,1fr) minmax(420px,.95fr);gap:18px;align-items:start}.left-workspace{display:flex;flex-direction:column;gap:15px}.panel,.right-preview{background:#fff;border:1px solid #e0e8ed;border-radius:14px;box-shadow:0 8px 30px #24384b08;padding:17px}.section-title,.preview-top{display:flex;justify-content:space-between;align-items:center;gap:12px;margin-bottom:13px}.section-title b,.preview-top b{font-size:14px}.upload-btn{display:inline-flex;align-items:center;white-space:nowrap}.upload-btn input{display:none}.source-text,.requirements,.edit-fields textarea{width:100%;border:1px solid #d8e2e9;border-radius:9px;padding:12px;resize:vertical;font:13px/1.7 inherit;color:#29445f;outline:none}.source-text{min-height:160px}.source-text:focus,.requirements:focus,.edit-fields input:focus,.edit-fields textarea:focus{border-color:#70a9b5;box-shadow:0 0 0 3px #70a9b51b}.source-foot{display:flex;justify-content:space-between;color:#8795a3;font-size:11px;margin-top:7px}.file-pill{background:#eef6f7;border-radius:7px;padding:7px 10px;font-size:11px;margin-bottom:8px}.file-pill span{color:#718096}.form-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px}.form-grid label,.style-options label,.edit-fields label{display:flex;flex-direction:column;gap:6px;font-size:12px;font-weight:650;color:#42586b}.form-grid select,.style-options select,.edit-fields input{height:36px;border:1px solid #d8e2e9;border-radius:8px;background:#fff;padding:0 9px;color:#29445f;min-width:0}.block-label{display:block;font-size:12px;font-weight:650;margin:14px 0 6px}.requirements{min-height:68px}.template-import{display:flex;justify-content:space-between;align-items:center;gap:12px;margin-top:15px;padding:12px;background:#f6f8fa;border-radius:9px}.template-import small{display:block;color:#718096;font-size:11px;margin-top:4px}.template-notice,.generation-tip{font-size:11px;line-height:1.6;color:#84919c}.generate-btn{width:100%;padding:13px;margin-top:12px;border-radius:9px;font-weight:700}.style-options{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin-top:14px}.generation-tip{margin:8px 0 0}.slide-list{display:flex;gap:6px;overflow:auto;padding-bottom:9px}.slide-list button{white-space:nowrap;font-size:11px;padding:7px 9px}.slide-list button.active{background:#e9f3f4;border-color:#83aeb6;color:#245e69}.edit-fields{display:grid;gap:10px}.edit-fields textarea{font-family:inherit}.small-actions button{padding:7px 10px}.right-preview{position:sticky;top:14px}.preview-switch{display:flex;gap:4px}.preview-switch button{padding:7px 9px;font-size:11px}.slide-stage{padding:4px}.slide-sheet{position:relative;aspect-ratio:16/9;background:var(--slide-bg);border:1px solid #e3e9ec;border-radius:5px;box-shadow:0 10px 32px #1e32451c;padding:5.5% 6%;overflow:hidden;color:var(--slide-text)}.slide-brand{font-size:8px;letter-spacing:1.5px;color:var(--slide-accent);font-weight:800}.slide-rule{height:2px;background:var(--slide-accent);opacity:.75;margin:2.5% 0 6%}.slide-sheet h1{font-size:clamp(19px,2.3vw,32px);line-height:1.25;color:var(--slide-primary);margin:0 0 2%}.slide-sheet h3{font-size:clamp(10px,1.1vw,15px);font-weight:500;color:var(--slide-accent);margin:0 0 3%}.slide-sheet ul{margin:3% 0 0;padding-left:1.5em;display:grid;gap:1.2%;font-size:clamp(10px,1.15vw,16px);line-height:1.45}.slide-sheet li::marker{color:var(--slide-accent)}.slide-footer{position:absolute;bottom:4%;left:6%;right:6%;display:flex;justify-content:space-between;color:var(--slide-muted);font-size:9px}.preview-nav{display:flex;justify-content:space-between;align-items:center;margin:12px 0;color:#718096;font-size:11px}.preview-nav button{padding:6px 10px}.notes-preview,.speech-card,.evidence-card{border-top:1px solid #edf1f3;padding-top:12px;margin-top:12px}.notes-preview b,.speech-card b,.evidence-card b{font-size:12px}.notes-preview p{font-size:12px;line-height:1.7;color:#627487;max-height:110px;overflow:auto}.apply-row{display:flex;gap:8px;flex-wrap:wrap}.speech-card>div{display:flex;justify-content:space-between;align-items:center}.speech-card pre{white-space:pre-wrap;max-height:260px;overflow:auto;font:12px/1.7 inherit;color:#52687a;background:#f7f9fa;padding:10px;border-radius:8px}.evidence-card ul,.evidence-card p{font-size:12px;line-height:1.6;color:#65798b}.evidence-card details{margin-top:8px;font-size:12px}.visual-hint{color:#718096;font-size:11px}.generated-visual{display:block;max-width:100%;max-height:240px;object-fit:contain;border-radius:8px;margin:10px auto}.empty-preview{min-height:380px;display:flex;flex-direction:column;justify-content:center;align-items:center;text-align:center;color:#758696;padding:30px}.empty-preview p{max-width:320px;font-size:12px;line-height:1.7}.empty-icon{font-size:42px;color:#91b9c0;margin-bottom:14px}
@media(max-width:1050px){.studio-grid{grid-template-columns:1fr}.right-preview{position:static}.slides-head{align-items:flex-start;flex-direction:column}}@media(max-width:620px){.pro-slides{padding:18px 12px}.studio-toolbar{align-items:flex-start;flex-direction:column;gap:8px}.form-grid,.style-options{grid-template-columns:1fr}.section-title{align-items:flex-start;flex-direction:column}.source-foot{gap:8px;flex-direction:column}.head-actions{width:100%}.head-actions button{flex:1}}
</style>
