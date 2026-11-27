<template>
<div class="slides-page">
 <div class="slides-title">
  <div><h2>▤　答辩演示工作台</h2><small class="muted">编辑大纲与页面内容，导出可在 PowerPoint 中继续修改的文件</small></div>
  <div class="slide-actions"><button @click="addSlide">＋ 新增页面</button><button class="primary" @click="exportPptx" :disabled="exporting">{{exporting?'正在导出…':'↓ 导出 PPTX'}}</button></div>
 </div>
 <div class="slide-layout">
  <aside class="thumbs">
   <div v-for="(s,i) in slides" :key="s.id" :class="['thumb',{active:slideIndex===i}]" @click="slideIndex=i">
    <b>{{String(i+1).padStart(2,'0')}}</b><div><strong>{{s.title || '未命名页面'}}</strong><small>{{s.bullets.length}} 个要点</small></div>
   </div>
  </aside>
  <section class="slide-editor">
   <div class="slide-tools">
    <button class="el-button" @click="moveSlide(-1)" :disabled="slideIndex===0">↑ 上移</button>
    <button class="el-button" @click="moveSlide(1)" :disabled="slideIndex===slides.length-1">↓ 下移</button>
    <button class="el-button" @click="removeSlide" :disabled="slides.length<=1">删除本页</button>
    <button class="el-button" @click="addSlide">＋ 新增</button>
   </div>
   <div class="slide-canvas" :class="{cover:current.kind==='cover'}">
    <div class="slide-kicker">{{current.kind==='cover'?'毕业论文答辩':'学术写作与演示平台　/　答辩汇报'}}</div>
    <h1>{{current.title}}</h1>
    <p v-if="current.subtitle" class="slide-subtitle">{{current.subtitle}}</p>
    <ul v-if="current.bullets.length"><li v-for="(b,i) in current.bullets" :key="i">{{b}}</li></ul>
    <div v-if="current.kind==='cover'" class="cover-stamp">校园手绘 · 学术蓝</div>
    <div class="slide-number">{{slideIndex+1}} / {{slides.length}}</div>
   </div>
   <div class="slide-bottom">16:9　｜　{{slides.length}} 页　｜　主题：校园手绘笔记　｜　预览与导出共用同一份数据</div>
  </section>
  <aside class="slide-settings panel">
   <h2>页面编辑</h2>
   <div class="slide-edit-form">
    <label>页面标题</label><input v-model="current.title" maxlength="100" placeholder="输入本页标题">
    <label>副标题 / 备注</label><input v-model="current.subtitle" maxlength="160" placeholder="可选">
    <label>要点（每行一条）</label><textarea v-model="bulletText" placeholder="输入要点，每行一条"></textarea>
    <div v-if="current.bullets.length>5" class="slide-warning">本页要点较多（{{current.bullets.length}} 条），建议拆分页面；内容超过版面容量时会提示调整。</div>
    <div v-if="current.title.length>32" class="slide-warning">标题较长，预览和导出会自动换行。</div>
    <div class="slide-actions"><button @click="addSlide">＋ 新增页</button><button @click="duplicateSlide">复制本页</button></div>
   </div>
   <h3 style="margin-top:24px">结构大纲</h3>
   <p v-for="(s,i) in slides" :key="s.id" @click="slideIndex=i" :style="{background:slideIndex===i?'var(--lake2)':'transparent'}">{{i+1}}　{{s.title}}</p>
   <p class="muted" style="font-size:12px">没有提供的研究结果、数据和文献均以「待补充」显示，不自动编造。</p>
  </aside>
 </div>
</div>
</template>
<script setup lang="ts">
import {computed,ref} from 'vue'
import {ElMessage} from 'element-plus'
import 'element-plus/es/components/message/style/css.mjs'

type DeckSlide={id:number;kind:'cover'|'content';title:string;subtitle:string;bullets:string[]}
let nextId=9
const slides=ref<DeckSlide[]>([
 {id:1,kind:'cover',title:'毕业论文答辩',subtitle:'论文题目：请填写论文题目',bullets:['答辩人：待补充','指导教师：待补充','专业与日期：待补充']},
 {id:2,kind:'content',title:'汇报目录',subtitle:'本次答辩主要内容',bullets:['研究背景与问题提出','研究目标与研究问题','研究方法与技术路线','研究结果与讨论','结论与展望']},
 {id:3,kind:'content',title:'研究背景与问题提出',subtitle:'研究缘起与现实问题',bullets:['研究背景：待补充','现实问题：待补充','研究价值：待补充']},
 {id:4,kind:'content',title:'研究目标与研究问题',subtitle:'明确研究范围和核心问题',bullets:['总体目标：待补充','核心问题一：待补充','核心问题二：待补充']},
 {id:5,kind:'content',title:'研究方法与技术路线',subtitle:'研究设计与实施步骤',bullets:['研究对象与资料来源：待补充','研究方法：待补充','技术路线：待补充']},
 {id:6,kind:'content',title:'研究结果与讨论',subtitle:'请依据真实研究材料填写',bullets:['主要结果：待补充','数据与图表：待补充','结果讨论：待补充']},
 {id:7,kind:'content',title:'结论与展望',subtitle:'研究结论、局限与后续工作',bullets:['主要结论：待补充','研究局限：待补充','未来展望：待补充']},
 {id:8,kind:'content',title:'致谢',subtitle:'感谢各位老师的指导与聆听',bullets:['感谢指导教师与评审老师','感谢参与研究和提供帮助的同学及伙伴']}
])
const slideIndex=ref(0),exporting=ref(false)
const current=computed(()=>slides.value[slideIndex.value])
const bulletText=computed({
 get:()=>current.value.bullets.join('\n'),
 set:(value:string)=>{current.value.bullets=value.split(/\r?\n/)}
})
function addSlide(){const n:DeckSlide={id:nextId++,kind:'content',title:'新页面标题',subtitle:'',bullets:['待补充']};slides.value.splice(slideIndex.value+1,0,n);slideIndex.value++}
function removeSlide(){if(slides.value.length<=1)return;slides.value.splice(slideIndex.value,1);slideIndex.value=Math.max(0,slideIndex.value-1)}
function moveSlide(delta:number){const to=slideIndex.value+delta;if(to<0||to>=slides.value.length)return;const [item]=slides.value.splice(slideIndex.value,1);slides.value.splice(to,0,item);slideIndex.value=to}
function duplicateSlide(){const c=current.value;const copy={...c,id:nextId++,bullets:[...c.bullets],title:c.title+'（副本）'};slides.value.splice(slideIndex.value+1,0,copy);slideIndex.value++}
function safeFontSize(text:string,max:number,min:number){return Math.max(min,Math.min(max,max-(Math.max(0,text.length-22)*0.32)))}
async function exportPptx(){

 if(!slides.value.length){ElMessage.warning('请先添加幻灯片');return}
 exporting.value=true
 try{
  const {default:pptxgen}=await import('pptxgenjs')
  const pptx=new pptxgen()
  pptx.layout='LAYOUT_WIDE'
  pptx.author='学术写作与演示平台'
  pptx.subject='中文论文答辩演示'
  pptx.title=slides.value[0]?.title||'毕业论文答辩'
  pptx.company='Academic Writing & Presentation'

  pptx.theme={headFontFace:'Microsoft YaHei',bodyFontFace:'Microsoft YaHei'}
  pptx.defineSlideMaster({title:'NOTEBOOK',background:{color:'FFFCF4'},objects:[
   {line:{x:0.55,y:0.52,w:12.2,h:0,line:{color:'B9DDE8',width:1.4}}},
   {text:{text:'学术写作与演示平台',options:{x:0.62,y:7.12,w:4,h:0.2,fontFace:'Microsoft YaHei',fontSize:8,color:'7890A0',margin:0}}},
   {text:{text:'校园手绘笔记',options:{x:10.3,y:7.12,w:2.2,h:0.2,fontFace:'Microsoft YaHei',fontSize:8,color:'7890A0',align:'right',margin:0}}}
  ],slideNumber:{x:12.35,y:7.1,color:'7890A0',fontFace:'Microsoft YaHei',fontSize:8}})
  for(const data of slides.value){
   const bullets=data.bullets.filter(b=>b.trim())
   const budget=data.kind==='cover'?6:9
   const needed=bullets.reduce((n,b)=>n+Math.max(1,Math.ceil(b.length/48)),0)
   if(needed>budget){ElMessage.warning('“'+(data.title||'未命名页面')+'”内容较多，请拆分页面后导出');return}
  }
  slides.value.forEach((data)=>{
   const slide=pptx.addSlide(data.kind==='cover'?undefined:'NOTEBOOK')
   if(data.kind==='cover'){
    slide.background={color:'EAF6F8'}
    slide.addShape(pptx.ShapeType.roundRect,{x:.65,y:.55,w:12.05,h:6.25,fill:{color:'FFFCF4'},line:{color:'203A59',width:1.5}})
    slide.addShape(pptx.ShapeType.ellipse,{x:9.8,y:.9,w:1.9,h:1.9,fill:{color:'FFF0D4',transparency:5},line:{color:'F2B85D',width:1.5,dashType:'dash'}})
    slide.addText('✎',{x:10.25,y:1.22,w:1,h:.8,fontFace:'Microsoft YaHei',fontSize:34,color:'2588B8',align:'center',margin:0})
    slide.addText(data.title,{x:1.2,y:2.05,w:9.9,h:1.25,fontFace:'Microsoft YaHei',fontSize:safeFontSize(data.title,34,20),bold:true,color:'203A59',breakLine:false,fit:'shrink',margin:.04, valign:'middle'})
    if(data.subtitle)slide.addText(data.subtitle,{x:1.25,y:3.5,w:9.5,h:.65,fontFace:'Microsoft YaHei',fontSize:19,color:'45617A',fit:'shrink',margin:.04})
    slide.addText(data.bullets.join('\n'),{x:1.3,y:4.35,w:10.4,h:1.6,fontFace:'Microsoft YaHei',fontSize:13,color:'45617A',fit:'shrink',margin:0,breakLine:false})

    slide.addShape(pptx.ShapeType.line,{x:1.2,y:6.3,w:3.2,h:0,line:{color:'F2B85D',width:3,beginArrowType:'none',endArrowType:'none'}})
   }else{
    slide.addText(data.title,{x:.72,y:.82,w:11.8,h:.75,fontFace:'Microsoft YaHei',fontSize:safeFontSize(data.title,27,17),bold:true,color:'203A59',fit:'shrink',margin:.03,breakLine:false})
    if(data.subtitle)slide.addText(data.subtitle,{x:.75,y:1.68,w:11.5,h:.38,fontFace:'Microsoft YaHei',fontSize:12,color:'2588B8',fit:'shrink',margin:0})
    const availableH=4.05, gap=Math.min(.95,availableH/Math.max(1,data.bullets.length))
    const fs=data.bullets.length>7?14:data.bullets.length>5?16:18
    data.bullets.forEach((b,i)=>{
     const y=2.25+i*gap
     slide.addShape(pptx.ShapeType.ellipse,{x:.9,y:y+.1,w:.12,h:.12,fill:{color:'F2B85D'},line:{color:'203A59',width:.6}})
     slide.addText(b,{x:1.25,y:y,w:10.85,h:Math.max(.15,gap-.06),fontFace:'Microsoft YaHei',fontSize:fs,color:'29445F',breakLine:false,fit:'shrink',valign:'middle',margin:.04})
    })
    if(data.bullets.length>7)slide.addText('提示：本页要点较多，建议拆分为多页。',{x:.8,y:6.55,w:10,h:.28,fontFace:'Microsoft YaHei',fontSize:9,color:'B16D24',margin:0})
   }
  })
  await pptx.writeFile({fileName:'学术答辩演示.pptx'})
  ElMessage.success('PPTX 已下载，可在 PowerPoint 中编辑文字与形状')
 }catch(e){console.error(e);ElMessage.error('导出失败，请检查浏览器下载权限或重试')}
 finally{exporting.value=false}
}
</script>
