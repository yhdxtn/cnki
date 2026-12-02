<template>
<div class="page">
 <section class="hero">
  <div>
   <h1>把灵感，写成好作品。</h1>
   <p>从开题报告、毕业论文到答辩演示，把资料整理、写作和展示放在一个工作台。</p><i></i>
   <div style="display:flex;gap:12px;flex-wrap:wrap;margin-top:22px">
    <button class="primary" @click="$router.push('/create')">✎　开始写作</button>
    <button class="el-button" @click="$router.push('/polish')">✦　独立写作与润色</button>
    <button class="el-button" @click="$router.push('/slides')">▤　制作答辩 PPT</button>
   </div>
  </div>
  <div class="hero-art"><img src="/mascot-book.svg" alt="卡通书本插画"></div>
 </section>
 <section class="entry-grid">
  <article v-for="c in entries" :key="c.title" class="entry-card" :class="c.color">
   <div class="entry-icon">{{c.icon}}</div><div><h2>{{c.title}}</h2><p>{{c.desc}}</p><button @click="$router.push(c.path)">进入 ›</button></div>
  </article>
 </section>
 <div class="section-head"><h2>✿ 最近开题报告</h2><a @click="$router.push('/workspace')">查看我的报告 ›</a></div>
 <p v-if="!projects.length" class="muted">登录后，新建的开题报告会显示在这里。</p><section class="project-grid"><article class="project-card" v-for="p in projects" :key="p.id" role="link" tabindex="0" @click="$router.push({path:'/workspace',query:{id:p.id}})" @keydown.enter="$router.push({path:'/workspace',query:{id:p.id}})">
  <div class="project-title"><span class="file-icon">▤</span><div><b>{{p.title}}</b><p><label>{{p.type}}</label> <small>{{p.status}}</small></p></div><span>•••</span></div>
  <p class="muted">项目进度</p><div class="progress"><span :style="{width:p.progress+'%'}"></span></div>
  <div class="project-meta"><span>◷　更新于 {{p.date}}</span><span>▱　文档数：{{p.docs}}</span></div>
 </article></section>
 <div class="section-head"><h2>✿ 常用工具</h2></div>
 <section class="feature-grid"><router-link v-for="f in features" :key="f.title" :to="f.path" class="feature-card" @pointerenter="prefetch(f.path)" @focus="prefetch(f.path)"><b>{{f.icon}}　{{f.title}}</b><p>{{f.desc}}</p></router-link></section>
</div></template>
<script setup lang="ts">
import {ref,watch} from 'vue'
import {account} from '../account'
import {request,type Proposal} from '../commerce'
function prefetch(path:string){
 if(path==='/library')void import('./Library.vue').catch(()=>{})
}
const entries=[
 {title:'开题报告',desc:'¥19.90 / 篇 · 专业结构 · 云端保存与版本管理',icon:'✎',color:'blue',path:'/workspace'},
 {title:'毕业论文',desc:'组织章节内容，规范论文表达',icon:'📚',color:'purple',path:'/thesis'},
 {title:'参考文献',desc:'整理来源、管理条目与引用格式',icon:'❝',color:'green',path:'/library'},
 {title:'答辩演示',desc:'制作可编辑、可下载的答辩 PPT',icon:'▤',color:'orange',path:'/slides'}
]
const projects=ref<any[]>([])
watch(()=>account.email,async email=>{
 projects.value=[]
 if(!email)return
 try{
  const reports=await request<Proposal[]>('proposals')
  if(account.email!==email)return
  projects.value=reports.slice(0,3).map(p=>({id:p.id,title:p.title,type:'开题报告',status:p.version?'已生成':p.purchased?'待生成':'待购买',
   progress:p.version?100:p.purchased?10:0,date:new Date(p.updated_at).toLocaleDateString('zh-CN'),docs:p.version?1:0}))
 }catch{/* Recent reports are optional; writing center displays account errors. */}
},{immediate:true})
const features=[
 {icon:'✎',title:'模板写作',desc:'上传 Word 模板，按要求生成开题报告',path:'/workspace?template=1'},
 {icon:'📚',title:'文献整理',desc:'导入、管理和导出参考文献',path:'/library'},
 {icon:'▤',title:'PPT 制作',desc:'编辑每一页并导出标准 PPTX',path:'/slides'},
 {icon:'W',title:'Word 导出',desc:'粘贴或导入正文，生成可编辑 DOCX',path:'/tools/word'},
 {icon:'▧',title:'资料整合',desc:'合并 Word、TXT 和 CSV 资料',path:'/tools/materials'},
 {icon:'⌘',title:'开放接入',desc:'导出文献 JSON，供外部流程使用',path:'/tools/access'}
]
</script>
