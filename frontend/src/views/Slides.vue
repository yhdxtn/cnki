<template>
<div class="slides-page pro-slides">
  <header class="slides-head">
    <div><div class="eyebrow">ACADEMIC PRESENTATION STUDIO</div><h2>论文 · 答辩 · 演讲一体化工作台</h2><p>模板驱动与 AI 创作双引擎；论文原文、幻灯片和演讲稿保持关联。</p></div>
    <div class="head-actions"><button @click="downloadSpeech" :disabled="!speech">导出演讲稿</button><button class="primary" @click="exportPptx" :disabled="exporting||!slides.length">{{exporting?'正在生成文件…':'导出可编辑 PPTX'}}</button></div>
  </header>

  <section class="studio-toolbar">
    <div class="mode-tabs"><button :class="{active:mode==='template'}" @click="mode='template'">模板驱动生成</button><button :class="{active:mode==='ai'}" @click="mode='ai'">AI 创意生成</button></div>
    <div class="price-hint">开题报告 ¥19.90 / 篇，可直接支付；AI 修改 10 积分 / 次</div>
  </section>

  <div class="studio-grid">
    <section class="left-workspace">
      <div class="panel source-panel">
        <div class="section-title"><div><b>01　研究材料</b><small>上传论文 Word（DOCX），或粘贴论文正文</small></div><label class="upload-btn"><input type="file" accept=".docx" @change="uploadDocx" :disabled="extracting">{{extracting?'正在读取…':'上传论文 Word（DOCX）'}}</label></div>
        <div v-if="sourceFile" class="file-pill">DOCX　{{sourceFile}}　<span>{{sourceText.length.toLocaleString()}} 字符</span></div>
        <textarea v-model="sourceText" class="source-text" placeholder="粘贴论文全文、开题报告或研究材料。建议包含摘要、研究方法、结果、结论和参考文献。" maxlength="60000"></textarea>
        <div class="source-foot"><span>{{sourceText.length.toLocaleString()}} / 60,000 字符</span><span>图表、公式和扫描图片请在生成后人工核对</span></div>
      </div>

      <div class="panel generation-panel">
        <div class="section-title"><div><b>02　生成设置</b><small>根据答辩场景控制结构、时长和页面密度</small></div></div>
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
        <button class="generate-btn" @click="generate" :disabled="generating||!sourceText.trim()">{{generating?'AI 正在分析论文并组织内容…':task==='SPEECH'?'生成答辩演讲稿':'分析论文并生成 PPT 与演讲稿'}}</button>
        <p class="generation-tip">采用分阶段生成：先生成可编辑幻灯片和逐页备注；完整演讲稿可在右侧单独生成，避免首轮等待过长。原文缺失的数据会标注待补充。</p>
      </div>

      <div class="panel edit-panel">
        <div class="section-title"><div><b>03　左侧内容编辑区</b><small>可直接修改页面标题、要点和讲稿</small></div><div class="small-actions"><button @click="addSlide">＋ 页面</button><button @click="applyCandidate" :disabled="!candidateSlides.length">应用 AI 结果到左侧</button></div></div>
        <div class="slide-list"><button v-for="(s,i) in slides" :key="s.id" :class="{active:slideIndex===i}" @click="slideIndex=i">{{String(i+1).padStart(2,'0')}}　{{s.title||'未命名页面'}}</button></div>
        <div v-if="current" class="edit-fields"><label>页面标题<input v-model="current.title" maxlength="100"></label><label>副标题<input v-model="current.subtitle" maxlength="180"></label><label>页面要点（每行一条）<textarea v-model="bulletText" rows="6"></textarea></label><label>演讲者备注 / 本页讲稿<textarea v-model="current.speakerNotes" rows="5"></textarea></label><div class="small-actions"><button @click="removeSlide" :disabled="slides.length<=1">删除页面</button><button @click="slideIndex=Math.min(slides.length-1,slideIndex+1)">下一页 →</button></div></div>
      </div>
    </section>

    <section class="right-preview">
      <div class="preview-top"><div><b>04　成品预览</b><small>{{candidateSlides.length?'AI 生成候选版本 · 尚未应用到左侧':'当前左侧编辑版本'}}</small></div><div class="preview-switch"><button :class="{active:previewMode==='candidate'}" @click="previewMode='candidate'" :disabled="!candidateSlides.length">AI 候选</button><button :class="{active:previewMode==='working'}" @click="previewMode='working'">编辑版本</button></div></div>
      <div v-if="previewSlides.length" class="slide-stage">
        <div class="slide-sheet" :class="{cover:previewCurrent.kind==='cover'}" :style="slideTheme">
          <div class="slide-brand">{{previewCurrent.kind==='cover'?'ACADEMIC DEFENSE':'ACADEMIC PRESENTATION'}}</div>
          <div class="slide-rule"></div>
          <h1>{{previewCurrent.title}}</h1><h3 v-if="previewCurrent.subtitle">{{previewCurrent.subtitle}}</h3>
          <ul><li v-for="(b,i) in previewCurrent.bullets" :key="i">{{b}}</li></ul>
          <div class="slide-footer"><span>学术写作与演示平台</span><span>{{previewIndex+1}} / {{previewSlides.length}}</span></div>
        </div>
        <div class="preview-nav"><button @click="previewIndex=Math.max(0,previewIndex-1)" :disabled="previewIndex===0">上一页</button><span>第 {{previewIndex+1}} 页，共 {{previewSlides.length}} 页</span><button @click="previewIndex=Math.min(previewSlides.length-1,previewIndex+1)" :disabled="previewIndex>=previewSlides.length-1">下一页</button></div>
        <div class="notes-preview"><b>本页演讲备注</b><p>{{previewCurrent.speakerNotes||'尚未添加演讲备注。'}}</p><p v-if="previewCurrent.visualSuggestion" class="visual-hint">配图建议：{{previewCurrent.visualSuggestion}}</p><button v-if="previewMode==='candidate'" @click="generateImage" :disabled="imageBusy">{{imageBusy?'正在生成配图…':'为当前页生成 AI 配图'}}</button><img v-if="previewCurrent.imageData||previewCurrent.imageUrl" class="generated-visual" :src="previewCurrent.imageData||previewCurrent.imageUrl" alt="当前页 AI 配图" /></div>
        <div class="apply-row"><button class="primary" @click="applyCandidate" :disabled="!candidateSlides.length">将整套 AI 结果应用到左侧编辑区</button><button @click="applyCurrentCandidate" :disabled="!candidateSlides.length">仅应用当前页</button></div>
      </div>
      <div v-else class="empty-preview"><div class="empty-icon">▤</div><b>等待生成演示文稿</b><p>上传论文 Word（DOCX） 或粘贴研究材料后，生成结果将在右侧显示。确认后可应用到左侧继续编辑。</p></div>
      <div v-if="previewSlides.length" class="speech-card"><div><b>完整答辩演讲稿</b><div class="small-actions"><button @click="generateSpeech" :disabled="speechGenerating||!sourceText.trim()">{{speechGenerating?'正在生成演讲稿…':speech?'重新生成演讲稿':'单独生成完整演讲稿'}}</button><button v-if="speech" @click="downloadSpeech">下载 TXT</button></div></div><pre v-if="speech">{{speech}}</pre><p v-else class="visual-hint">先完成 PPT，再根据确认后的页面顺序生成完整演讲稿。</p></div>
      <div v-if="missingEvidence.length" class="evidence-card"><b>需要人工补充或核对</b><ul><li v-for="(x,i) in missingEvidence" :key="i">{{x}}</li></ul></div>
      <div v-if="qaQuestions.length" class="evidence-card"><b>模拟答辩问题</b><details v-for="(q,i) in qaQuestions" :key="i"><summary>{{q.question}}</summary><p>{{(q.answerPoints||[]).join('；')}}</p></details></div>
    </section>
  </div>
</div>
</template>

<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import {ElMessage} from 'element-plus'
import 'element-plus/es/components/message/style/css.mjs'

type DeckSlide={id:number;kind:string;title:string;subtitle:string;bullets:string[];speakerNotes:string;visualSuggestion?:string;imageData?:string;imageUrl?:string}
type QA={question:string;answerPoints:string[]}
const mode=ref<'template'|'ai'>('ai'),task=ref('DEFENSE'),minutes=ref(10),slideCount=ref(12),language=ref('中文'),requirements=ref(''),visualStyle=ref('学术简约 · 白底蓝灰'),imageMode=ref('优先原论文图表，缺少时给出配图建议'),detailMode=ref<'FAST'|'STANDARD'|'DEEP'>('FAST')
const sourceText=ref(''),sourceFile=ref(''),documentTitle=ref(''),extracting=ref(false),generating=ref(false),speechGenerating=ref(false),exporting=ref(false),templateName=ref(''),templateFont=ref('Microsoft YaHei'),theme=ref({bg:'FFFFFF',primary:'24476B',accent:'2D91A8',text:'24364B',muted:'718096'})
const slides=ref<DeckSlide[]>([{id:1,kind:'cover',title:'毕业论文答辩',subtitle:'论文题目：待填写',bullets:['答辩人：待补充','专业：待补充','指导教师：待补充'],speakerNotes:'各位评审老师好，下面由我汇报本次毕业论文的研究工作。'}])
const candidateSlides=ref<DeckSlide[]>([]),speech=ref(''),missingEvidence=ref<string[]>([]),qaQuestions=ref<QA[]>([]),slideIndex=ref(0),previewIndex=ref(0),previewMode=ref<'candidate'|'working'>('candidate'),nextId=ref(2),imageBusy=ref(false)
const current=computed(()=>slides.value[slideIndex.value]),previewSlides=computed(()=>previewMode.value==='candidate'&&candidateSlides.value.length?candidateSlides.value:slides.value),previewCurrent=computed(()=>previewSlides.value[Math.min(previewIndex.value,previewSlides.value.length-1)]||slides.value[0]),bulletText=computed({get:()=>current.value?.bullets.join('\n')||'',set:(v:string)=>{if(current.value)current.value.bullets=v.split(/\r?\n/).filter(x=>x.trim())}}),slideTheme=computed(()=>({'--slide-bg':'#'+theme.value.bg,'--slide-primary':'#'+theme.value.primary,'--slide-accent':'#'+theme.value.accent,'--slide-text':'#'+theme.value.text,'--slide-muted':'#'+theme.value.muted} as any))
watch(previewMode,()=>previewIndex.value=0)
async function uploadDocx(e:Event){const file=(e.target as HTMLInputElement).files?.[0];if(!file)return;extracting.value=true;try{const fd=new FormData();fd.append('file',file);const r=await fetch('/api/slides/extract-docx',{method:'POST',credentials:'same-origin',body:fd});const d=await r.json();if(!r.ok)throw new Error(d.message||'读取 Word 失败');sourceText.value=d.text;sourceFile.value=file.name;ElMessage.success(`已读取 ${d.characters} 个字符；检测到 ${d.embeddedImageCount||0} 张嵌入图片`);if(d.notice)ElMessage.info(d.notice)}catch(err){ElMessage.error(err instanceof Error?err.message:'Word 解析失败')}finally{extracting.value=false;(e.target as HTMLInputElement).value=''}}
async function uploadPptTemplate(e:Event){const file=(e.target as HTMLInputElement).files?.[0];if(!file)return;try{const {default:JSZip}=await import('jszip');const zip=await JSZip.loadAsync(file);const xml=await zip.file('ppt/theme/theme1.xml')?.async('text');if(!xml)throw new Error('未找到 PowerPoint 主题信息');const pick=(name:string,fallback:string)=>{const m=xml.match(new RegExp(`<a:${name}[^>]*>\\s*<a:srgbClr val="([0-9A-Fa-f]{6})"`,'i'))||xml.match(new RegExp(`<a:${name}[^>]*>\\s*<a:sysClr[^>]*lastClr="([0-9A-Fa-f]{6})"`,'i'));return (m?.[1]||fallback).toUpperCase()};theme.value={bg:pick('lt1','FFFFFF'),primary:pick('dk2','24476B'),accent:pick('accent1','2D91A8'),text:pick('dk1','24364B'),muted:pick('lt2','718096')};const f=xml.match(/<a:latin[^>]*typeface="([^"]+)"/);if(f?.[1])templateFont.value=f[1];templateName.value=file.name;ElMessage.success('已提取模板主题色与字体')}catch(err){ElMessage.error(err instanceof Error?err.message:'模板解析失败')}finally{(e.target as HTMLInputElement).value=''}}
function parseCandidate(raw:string){let t=raw.trim().replace(/^```(?:json)?\s*/i,'').replace(/```$/,'').trim();const a=t.indexOf('{'),b=t.lastIndexOf('}');if(a>=0&&b>a)t=t.slice(a,b+1);const obj=JSON.parse(t);const list=Array.isArray(obj.slides)?obj.slides:[];return {slides:list.map((s:any,i:number)=>({id:1000+i,kind:s.kind||'content',title:String(s.title||`第${i+1}页`),subtitle:String(s.subtitle||''),bullets:Array.isArray(s.bullets)?s.bullets.map(String):[],speakerNotes:String(s.speakerNotes||''),visualSuggestion:String(s.visualSuggestion||'')})),speech:String(obj.speech||''),missing:Array.isArray(obj.missingEvidence)?obj.missingEvidence.map(String):[],qa:Array.isArray(obj.qaQuestions)?obj.qaQuestions:[]}}
function generateTemplateDeck(){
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
    const t=(title+' '+body).toLowerCase()
    if(/研究方法|研究设计|技术路线|实验方法|数据来源|问卷|访谈/.test(t))return {title:'研究方法与技术路线',kind:'method'}
    if(/研究结果|实证结果|实验结果|数据分析|结果分析|发现/.test(t))return {title:'研究结果与分析',kind:'result'}
    if(/结论|研究总结|研究展望|不足与展望/.test(t))return {title:'研究结论与展望',kind:'conclusion'}
    if(/背景|意义|问题提出|研究缘起|研究现状/.test(t))return {title:'研究背景与问题',kind:'content'}
    if(/文献|理论基础|概念界定/.test(t))return {title:'理论基础与文献依据',kind:'content'}
    if(/目标|研究内容|核心问题/.test(t))return {title:'研究目标与核心问题',kind:'content'}
    return {title:title||'研究内容概述',kind:'content'}
  }
  const built:DeckSlide[]=[{id:1000,kind:'cover',title:documentTitle.value.trim()||sourceFile.value.replace(/\.docx?$/i,'')||'学术研究答辩',subtitle:task.value==='PROPOSAL'?'开题报告答辩':'毕业论文答辩',bullets:['答辩人：待填写','专业：待填写','指导教师：待填写'],speakerNotes:'各位评审老师好，下面汇报本研究的主要内容。请根据实际信息补充答辩人、专业和指导教师。'}]
  const usable=sections.filter(x=>x.body.join('').trim()).slice(0,Math.max(1,slideCount.value-1))
  usable.forEach((section,i)=>{
    const joined=section.body.join(' '),meta=infer(section.title,joined)
    let sentences=joined.split(/(?<=[。！？；;])\s*/).map(x=>x.trim()).filter(Boolean)
    if(!sentences.length&&joined)sentences=[joined]
    const bullets=sentences.slice(0,5).map(x=>x.length>150?x.slice(0,147)+'…':x)
    if(!bullets.length)bullets.push('［待补充：该部分正文内容未提取到］')
    const visualSuggestion=meta.kind==='method'?'可将原文中的研究步骤整理为流程图；不得新增研究环节。':meta.kind==='result'?'如原文包含真实统计数据，可使用表格或图表；未提供数据时保持文字说明。':meta.kind==='conclusion'?'使用结论要点卡片，区分研究结论与未来展望。':'采用标题与要点布局，保留原文术语和研究对象。'
    built.push({id:1001+i,kind:meta.kind,title:meta.title,subtitle:section.title===meta.title?'':section.title,bullets,speakerNotes:`本页介绍${meta.title}。${bullets.join('。')}`,visualSuggestion})
  })
  candidateSlides.value=built
  speech.value=''
  missingEvidence.value=[]
  const text=sourceText.value
  if(!/研究方法|研究设计|技术路线|问卷|访谈|实验方法/.test(text))missingEvidence.value.push('原文中未识别到明确的研究方法或技术路线，请核对并补充。')
  if(!/研究结果|实验结果|数据分析|结果分析|研究发现/.test(text)&&task.value!=='PROPOSAL')missingEvidence.value.push('原文中未识别到明确的研究结果或数据分析，答辩前请补充真实结果。')
  if(!/^##\s/m.test(sourceText.value))missingEvidence.value.push('Word 标题样式未能完整识别，已按正文段落规则分组；请检查章节顺序。')
  qaQuestions.value=[]
  previewMode.value='candidate';previewIndex.value=0
  ElMessage.success('程序模板引擎已完成初稿，无需调用文本模型；请检查内容后应用到左侧。')
}
async function generate(){if(!sourceText.value.trim()){ElMessage.warning('请先上传论文 Word（DOCX）或粘贴正文');return}if(task.value==='SPEECH'){await generateSpeech();return}if(mode.value==='template'){try{generateTemplateDeck()}catch(err){ElMessage.error(err instanceof Error?err.message:'模板生成失败')}return}generating.value=true;try{const r=await fetch('/api/slides/generate',{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify({title:documentTitle.value.trim()||sourceFile.value.replace(/\.docx?$/i,'')||'学术研究答辩',sourceText:sourceText.value,task:task.value,minutes:minutes.value,slideCount:slideCount.value,requirements:[requirements.value,'视觉方向：'+visualStyle.value+'；配图策略：'+imageMode.value].filter(Boolean).join('\n'),language:language.value,detailMode:detailMode.value})});const d=await r.json();if(!r.ok)throw new Error(d.message||'AI 生成失败');const parsed=parseCandidate(d.raw||'');if(!parsed.slides.length)throw new Error('模型返回内容未包含有效 slides，请重试或切换标准质量档');candidateSlides.value=parsed.slides;speech.value='';missingEvidence.value=parsed.missing;qaQuestions.value=parsed.qa;previewMode.value='candidate';previewIndex.value=0;ElMessage.success(`${detailMode.value==='FAST'?'快速':detailMode.value==='DEEP'?'深度':'标准'}版 AI 候选 PPT 已生成，请检查后应用到左侧`)}catch(err){ElMessage.error(err instanceof Error?err.message:'生成失败，请检查文本模型中转配置')}finally{generating.value=false}}
async function generateSpeech(){if(!sourceText.value.trim()){ElMessage.warning('请先上传论文 Word（DOCX） 或粘贴正文');return}speechGenerating.value=true;try{const selectedSlides=previewMode.value==='candidate'&&candidateSlides.value.length?candidateSlides.value:slides.value.filter(s=>!(slides.value.length===1&&s.title==='毕业论文答辩'&&s.bullets.includes('待补充')));const outline=selectedSlides.map((s,i)=>({page:i+1,title:s.title,subtitle:s.subtitle,bullets:s.bullets,speakerNotes:s.speakerNotes}));const r=await fetch('/api/slides/generate-speech',{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify({title:documentTitle.value.trim()||sourceFile.value.replace(/\.docx?$/i,'')||'学术研究答辩',sourceText:sourceText.value,deckOutline:JSON.stringify(outline),minutes:minutes.value,language:language.value,requirements:requirements.value})});const d=await r.json();if(!r.ok)throw new Error(d.message||'演讲稿生成失败');speech.value=d.speech||'';if(!speech.value)throw new Error('模型没有返回演讲稿');ElMessage.success('完整演讲稿已生成，可下载或继续修改')}catch(err){ElMessage.error(err instanceof Error?err.message:'演讲稿生成失败')}finally{speechGenerating.value=false}}
function applyCandidate(){if(!candidateSlides.value.length)return;slides.value=candidateSlides.value.map(s=>({...s,id:nextId.value++}));slideIndex.value=0;previewMode.value='working';previewIndex.value=0;ElMessage.success('生成内容已应用到左侧，可继续编辑')}
function applyCurrentCandidate(){if(!candidateSlides.value.length)return;const s=candidateSlides.value[previewIndex.value];if(!s)return;const found=slides.value.findIndex(x=>x.title===s.title);if(found>=0)slides.value[found]={...s,id:slides.value[found].id};else slides.value.splice(Math.min(slideIndex.value+1,slides.value.length),0,{...s,id:nextId.value++});slideIndex.value=Math.max(0,slides.value.findIndex(x=>x.title===s.title));previewMode.value='working';ElMessage.success('当前页已应用')}
function addSlide(){slides.value.splice(slideIndex.value+1,0,{id:nextId.value++,kind:'content',title:'新页面标题',subtitle:'',bullets:['待补充'],speakerNotes:''});slideIndex.value++}
function removeSlide(){if(slides.value.length<=1)return;slides.value.splice(slideIndex.value,1);slideIndex.value=Math.max(0,slideIndex.value-1)}
async function generateImage(){const s=previewCurrent.value;if(!s)return;const prompt=`Academic presentation slide illustration, clean editorial scientific infographic, no text, no watermark. Topic: ${s.title}. Context: ${s.subtitle}. Visual idea: ${s.visualSuggestion||s.bullets.join('; ')}. Style: restrained academic, clear composition, suitable for a university thesis defense.`;imageBusy.value=true;try{const r=await fetch('/api/slides/image',{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify({prompt,size:'1024x1024'})});const d=await r.json();if(!r.ok)throw new Error(d.message||'图片生成失败');const target=previewMode.value==='candidate'?candidateSlides.value[previewIndex.value]:slides.value[previewIndex.value];if(!target)throw new Error('找不到当前页面');if(d.dataUrl){target.imageData=d.dataUrl;target.imageUrl=''}else if(d.url){target.imageUrl=d.url;target.imageData='';try{const response=await fetch(d.url);if(response.ok){const blob=await response.blob();if(blob.size<=8*1024*1024&&blob.type.startsWith('image/')){target.imageData=await new Promise<string>((resolve,reject)=>{const reader=new FileReader();reader.onload=()=>resolve(String(reader.result));reader.onerror=()=>reject(new Error('图片读取失败'));reader.readAsDataURL(blob)})}}}catch{/* Cross-origin image URLs may be preview-only if CORS prevents embedding. */}}else throw new Error('图片服务没有返回可显示的图片');ElMessage.success(target.imageData?'当前页配图已生成并可嵌入 PPTX':'当前页配图已生成；服务商图片地址不允许跨域读取时，仅可预览，导出时请另行插入图片')}catch(e){ElMessage.error(e instanceof Error?e.message:'图片生成失败，请检查图片中转配置')}finally{imageBusy.value=false}}
function downloadSpeech(){if(!speech.value)return;const url=URL.createObjectURL(new Blob([speech.value],{type:'text/plain;charset=utf-8'}));const a=document.createElement('a');a.href=url;a.download='答辩演讲稿.txt';a.click();URL.revokeObjectURL(url)}
async function exportPptx(){
  if(!slides.value.length)return
  exporting.value=true
  try{
    const {default:pptxgen}=await import('pptxgenjs');const pptx=new pptxgen();pptx.layout='LAYOUT_WIDE';pptx.author='学术写作与演示平台';pptx.subject='论文答辩演示';pptx.title=slides.value[0].title
    pptx.theme={headFontFace:templateFont.value,bodyFontFace:templateFont.value}
    const c=theme.value
    for(let index=0;index<slides.value.length;index++){
      const data=slides.value[index],slide=pptx.addSlide();slide.background={color:data.kind==='cover'?c.bg:'FFFFFF'}
      slide.addText(data.kind==='cover'?'ACADEMIC DEFENSE':'ACADEMIC PRESENTATION',{x:.55,y:.25,w:6,h:.22,fontFace:templateFont.value,fontSize:8,bold:true,color:c.accent,margin:0,charSpacing:1.2})
      slide.addShape(pptx.ShapeType.line,{x:.55,y:.58,w:12.2,h:0,line:{color:c.accent,width:1.2}})
      if(data.kind==='cover'){
        slide.addText(data.title,{x:.9,y:1.65,w:11.5,h:1.35,fontFace:templateFont.value,fontSize:32,bold:true,color:c.primary,fit:'shrink',margin:.08,align:'center',valign:'middle'})
        if(data.subtitle)slide.addText(data.subtitle,{x:1.1,y:3.05,w:11.1,h:.55,fontFace:templateFont.value,fontSize:18,color:c.text,align:'center',fit:'shrink'})
        slide.addText(data.bullets.join('\n'),{x:2,y:4.15,w:9.3,h:1.45,fontFace:templateFont.value,fontSize:15,color:c.text,align:'center',fit:'shrink',margin:.08,breakLine:false})
      }else if(data.kind==='method'){
        slide.addText(data.title,{x:.75,y:.82,w:11.7,h:.65,fontFace:templateFont.value,fontSize:25,bold:true,color:c.primary,fit:'shrink',margin:.03})
        if(data.subtitle)slide.addText(data.subtitle,{x:.8,y:1.52,w:11.2,h:.35,fontFace:templateFont.value,fontSize:12,color:c.accent,fit:'shrink',margin:0})
        const items=data.bullets.slice(0,4),gap=.18,cardW=(11.6-gap*(Math.max(1,items.length)-1))/Math.max(1,items.length)
        items.forEach((b,i)=>{const x=.8+i*(cardW+gap);slide.addShape(pptx.ShapeType.rect,{x,y:2.65,w:cardW,h:2.35,fill:{color:i%2===0?'F0F5F8':'F6F8FA'},line:{color:c.accent,width:1}});slide.addShape(pptx.ShapeType.ellipse,{x:x+cardW/2-.18,y:2.38,w:.36,h:.36,fill:{color:c.accent},line:{color:c.accent}});slide.addText(String(i+1),{x:x+cardW/2-.16,y:2.43,w:.32,h:.18,fontFace:templateFont.value,fontSize:10,bold:true,color:'FFFFFF',align:'center',margin:0});slide.addText(b,{x:x+.16,y:3.05,w:cardW-.32,h:1.55,fontFace:templateFont.value,fontSize:15,bold:true,color:c.text,fit:'shrink',valign:'middle',align:'center',margin:.08});if(i<items.length-1)slide.addShape(pptx.ShapeType.line,{x:x+cardW,y:3.8,w:gap,h:0,line:{color:c.accent,width:1.8,beginArrowType:'none',endArrowType:'triangle'}})})
      }else if(data.kind==='result'||data.kind==='chart'){
        slide.addText(data.title,{x:.75,y:.82,w:11.7,h:.65,fontFace:templateFont.value,fontSize:25,bold:true,color:c.primary,fit:'shrink',margin:.03})
        if(data.subtitle)slide.addText(data.subtitle,{x:.8,y:1.52,w:11.2,h:.35,fontFace:templateFont.value,fontSize:12,color:c.accent,fit:'shrink',margin:0})
        const items=data.bullets.slice(0,4),cols=items.length>2?2:1,rows=Math.ceil(items.length/cols),cw=cols===2?5.55:11.25,ch=rows===2?1.65:3.1
        items.forEach((b,i)=>{const col=i%cols,row=Math.floor(i/cols),x=.85+col*5.8,y=2.25+row*1.85;slide.addShape(pptx.ShapeType.rect,{x,y,w:cw,h:ch,fill:{color:'F7F9FB'},line:{color:'DCE5EC',width:1}});slide.addShape(pptx.ShapeType.rect,{x,y,w:.08,h:ch,fill:{color:c.accent},line:{color:c.accent}});slide.addText(b,{x:x+.24,y:y+.18,w:cw-.45,h:ch-.35,fontFace:templateFont.value,fontSize:16,bold:false,color:c.text,fit:'shrink',valign:'middle',margin:.04})})
      }else{
        slide.addText(data.title,{x:.75,y:.82,w:11.7,h:.65,fontFace:templateFont.value,fontSize:25,bold:true,color:c.primary,fit:'shrink',margin:.03})
        if(data.subtitle)slide.addText(data.subtitle,{x:.8,y:1.52,w:11.2,h:.35,fontFace:templateFont.value,fontSize:12,color:c.accent,fit:'shrink',margin:0})
        const hasImage=!!data.imageData,items=data.bullets.slice(0,7),availableW=hasImage?7.4:11.1,top=2.2,space=4.2/Math.max(1,items.length),fontSize=items.length>5?14:17
        items.forEach((b,i)=>{const y=top+i*space;slide.addShape(pptx.ShapeType.ellipse,{x:.9,y:y+.13,w:.12,h:.12,fill:{color:c.accent},line:{color:c.accent}});slide.addText(b,{x:1.22,y,w:availableW,h:Math.max(.34,space-.07),fontFace:templateFont.value,fontSize,color:c.text,fit:'shrink',valign:'middle',margin:.04})})
        if(data.imageData)slide.addImage({data:data.imageData,x:9.0,y:2.2,w:3.1,h:3.5,transparency:0})
      }
      slide.addText('学术写作与演示平台',{x:.6,y:7.12,w:4,h:.18,fontFace:templateFont.value,fontSize:8,color:c.muted,margin:0})
      slide.addText(`${index+1} / ${slides.value.length}`,{x:11.7,y:7.12,w:1,h:.18,fontFace:templateFont.value,fontSize:8,color:c.muted,align:'right',margin:0})
      if(data.speakerNotes)slide.addNotes(data.speakerNotes)
    }
    await pptx.writeFile({fileName:'学术答辩演示.pptx'});ElMessage.success('PPTX 已导出，文字、卡片、流程形状和备注均可继续编辑')
  }catch(e){console.error(e);ElMessage.error('导出失败，请检查页面内容和配图格式')}finally{exporting.value=false}
}
</script>

<style scoped>
.pro-slides{max-width:1500px;margin:0 auto;padding:28px 30px 60px;color:#24364b}.slides-head{display:flex;justify-content:space-between;align-items:center;gap:24px;margin-bottom:22px}.eyebrow{font-size:10px;letter-spacing:2px;color:#478899;font-weight:800}.slides-head h2{font-size:25px;margin:7px 0}.slides-head p,.section-title small,.preview-top small{display:block;color:#718096;font-size:12px;margin-top:5px}.head-actions,.small-actions,.slide-actions{display:flex;gap:9px;align-items:center}.pro-slides button,.upload-btn{border:1px solid #cbd8e2;border-radius:9px;background:#fff;padding:9px 13px;color:#29445f;font-size:12px;cursor:pointer;transition:transform .22s cubic-bezier(.2,.8,.2,1),box-shadow .22s,border-color .22s}.pro-slides button:hover,.upload-btn:hover{transform:translateY(-2px);box-shadow:0 8px 20px #233b5314;border-color:#80a9b8}.pro-slides button:disabled{opacity:.45;cursor:not-allowed;transform:none;box-shadow:none}.pro-slides button.primary,.generate-btn{background:#245e69;color:#fff;border-color:#245e69}.studio-toolbar{display:flex;justify-content:space-between;align-items:center;padding:12px 14px;background:#f2f7f7;border:1px solid #dce8e8;border-radius:12px;margin-bottom:18px}.mode-tabs{display:flex;gap:5px}.mode-tabs button{border:0;background:transparent}.mode-tabs button.active,.preview-switch button.active{background:#fff;box-shadow:0 2px 8px #20364c14;color:#1e6370}.price-hint{font-size:12px;color:#536b7b}.studio-grid{display:grid;grid-template-columns:minmax(480px,1fr) minmax(420px,.95fr);gap:18px;align-items:start}.left-workspace{display:flex;flex-direction:column;gap:15px}.panel,.right-preview{background:#fff;border:1px solid #e0e8ed;border-radius:14px;box-shadow:0 8px 30px #24384b08;padding:17px}.section-title,.preview-top{display:flex;justify-content:space-between;align-items:center;gap:12px;margin-bottom:13px}.section-title b,.preview-top b{font-size:14px}.upload-btn{display:inline-flex;align-items:center;white-space:nowrap}.upload-btn input{display:none}.source-text,.requirements,.edit-fields textarea{width:100%;border:1px solid #d8e2e9;border-radius:9px;padding:12px;resize:vertical;font:13px/1.7 inherit;color:#29445f;outline:none}.source-text{min-height:160px}.source-text:focus,.requirements:focus,.edit-fields input:focus,.edit-fields textarea:focus{border-color:#70a9b5;box-shadow:0 0 0 3px #70a9b51b}.source-foot{display:flex;justify-content:space-between;color:#8795a3;font-size:11px;margin-top:7px}.file-pill{background:#eef6f7;border-radius:7px;padding:7px 10px;font-size:11px;margin-bottom:8px}.file-pill span{color:#718096}.form-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px}.form-grid label,.style-options label,.edit-fields label{display:flex;flex-direction:column;gap:6px;font-size:12px;font-weight:650;color:#42586b}.form-grid select,.style-options select,.edit-fields input{height:36px;border:1px solid #d8e2e9;border-radius:8px;background:#fff;padding:0 9px;color:#29445f;min-width:0}.block-label{display:block;font-size:12px;font-weight:650;margin:14px 0 6px}.requirements{min-height:68px}.template-import{display:flex;justify-content:space-between;align-items:center;gap:12px;margin-top:15px;padding:12px;background:#f6f8fa;border-radius:9px}.template-import small{display:block;color:#718096;font-size:11px;margin-top:4px}.template-notice,.generation-tip{font-size:11px;line-height:1.6;color:#84919c}.generate-btn{width:100%;padding:13px;margin-top:12px;border-radius:9px;font-weight:700}.style-options{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin-top:14px}.generation-tip{margin:8px 0 0}.slide-list{display:flex;gap:6px;overflow:auto;padding-bottom:9px}.slide-list button{white-space:nowrap;font-size:11px;padding:7px 9px}.slide-list button.active{background:#e9f3f4;border-color:#83aeb6;color:#245e69}.edit-fields{display:grid;gap:10px}.edit-fields textarea{font-family:inherit}.small-actions button{padding:7px 10px}.right-preview{position:sticky;top:14px}.preview-switch{display:flex;gap:4px}.preview-switch button{padding:7px 9px;font-size:11px}.slide-stage{padding:4px}.slide-sheet{position:relative;aspect-ratio:16/9;background:var(--slide-bg);border:1px solid #e3e9ec;border-radius:5px;box-shadow:0 10px 32px #1e32451c;padding:5.5% 6%;overflow:hidden;color:var(--slide-text)}.slide-brand{font-size:8px;letter-spacing:1.5px;color:var(--slide-accent);font-weight:800}.slide-rule{height:2px;background:var(--slide-accent);opacity:.75;margin:2.5% 0 6%}.slide-sheet h1{font-size:clamp(19px,2.3vw,32px);line-height:1.25;color:var(--slide-primary);margin:0 0 2%}.slide-sheet h3{font-size:clamp(10px,1.1vw,15px);font-weight:500;color:var(--slide-accent);margin:0 0 3%}.slide-sheet ul{margin:3% 0 0;padding-left:1.5em;display:grid;gap:1.2%;font-size:clamp(10px,1.15vw,16px);line-height:1.45}.slide-sheet li::marker{color:var(--slide-accent)}.slide-footer{position:absolute;bottom:4%;left:6%;right:6%;display:flex;justify-content:space-between;color:var(--slide-muted);font-size:9px}.preview-nav{display:flex;justify-content:space-between;align-items:center;margin:12px 0;color:#718096;font-size:11px}.preview-nav button{padding:6px 10px}.notes-preview,.speech-card,.evidence-card{border-top:1px solid #edf1f3;padding-top:12px;margin-top:12px}.notes-preview b,.speech-card b,.evidence-card b{font-size:12px}.notes-preview p{font-size:12px;line-height:1.7;color:#627487;max-height:110px;overflow:auto}.apply-row{display:flex;gap:8px;flex-wrap:wrap}.speech-card>div{display:flex;justify-content:space-between;align-items:center}.speech-card pre{white-space:pre-wrap;max-height:260px;overflow:auto;font:12px/1.7 inherit;color:#52687a;background:#f7f9fa;padding:10px;border-radius:8px}.evidence-card ul,.evidence-card p{font-size:12px;line-height:1.6;color:#65798b}.evidence-card details{margin-top:8px;font-size:12px}.visual-hint{color:#718096;font-size:11px}.generated-visual{display:block;max-width:100%;max-height:240px;object-fit:contain;border-radius:8px;margin:10px auto}.empty-preview{min-height:380px;display:flex;flex-direction:column;justify-content:center;align-items:center;text-align:center;color:#758696;padding:30px}.empty-preview p{max-width:320px;font-size:12px;line-height:1.7}.empty-icon{font-size:42px;color:#91b9c0;margin-bottom:14px}
@media(max-width:1050px){.studio-grid{grid-template-columns:1fr}.right-preview{position:static}.slides-head{align-items:flex-start;flex-direction:column}}@media(max-width:620px){.pro-slides{padding:18px 12px}.studio-toolbar{align-items:flex-start;flex-direction:column;gap:8px}.form-grid,.style-options{grid-template-columns:1fr}.section-title{align-items:flex-start;flex-direction:column}.source-foot{gap:8px;flex-direction:column}.head-actions{width:100%}.head-actions button{flex:1}}
</style>
