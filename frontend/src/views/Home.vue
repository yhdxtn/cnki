<template>
<div class="page">
 <section class="hero">
  <div>
   <h1>把灵感，写成好作品。</h1>
   <p>从开题报告、毕业论文到答辩演示，把资料整理、写作和展示放在一个工作台。</p><i></i>
   <div style="display:flex;gap:12px;flex-wrap:wrap;margin-top:22px">
    <button class="primary" @click="$router.push('/create')">✎　开始写作</button>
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
 <div class="section-head"><h2>✿ 最近项目</h2><a @click="$router.push('/admin')">查看全部项目 ›</a></div>
 <section class="project-grid"><article class="project-card" v-for="p in projects" :key="p.title">
  <div class="project-title"><span class="file-icon">▤</span><div><b>{{p.title}}</b><p><label>{{p.type}}</label> <small>{{p.status}}</small></p></div><span>•••</span></div>
  <p class="muted">项目进度</p><div class="progress"><span :style="{width:p.progress+'%'}"></span></div>
  <div class="project-meta"><span>◷　更新于 {{p.date}}</span><span>▱　文档数：{{p.docs}}</span></div>
 </article></section>
 <div class="section-head"><h2>✿ 常用工具</h2></div>
 <section class="feature-grid"><article v-for="f in features" :key="f.title"><b>{{f.icon}}　{{f.title}}</b><p>{{f.desc}}</p></article></section>
</div></template>
<script setup lang="ts">
const entries=[
 {title:'开题报告',desc:'梳理研究问题、目标与研究方案',icon:'✎',color:'blue',path:'/create'},
 {title:'毕业论文',desc:'组织章节内容，规范论文表达',icon:'📚',color:'purple',path:'/create'},
 {title:'参考文献',desc:'整理来源、管理条目与引用格式',icon:'❝',color:'green',path:'/library'},
 {title:'答辩演示',desc:'制作可编辑、可下载的答辩 PPT',icon:'▤',color:'orange',path:'/slides'}
]
const projects=[
 {title:'基于图像特征的医学影像分类研究',type:'毕业论文',status:'进行中',progress:72,date:'2026-11-27',docs:8},
 {title:'面向教育场景的学习分析方法研究',type:'答辩演示',status:'进行中',progress:50,date:'2026-11-26',docs:5},
 {title:'城市低碳发展路径与政策评估',type:'开题报告',status:'已完成',progress:100,date:'2026-11-25',docs:4}
]
const features=[
 {icon:'✎',title:'模板写作',desc:'开题、论文和常用学术文档模板'},
 {icon:'📚',title:'文献整理',desc:'管理来源、分类与引用格式'},
 {icon:'▤',title:'PPT 制作',desc:'编辑每一页并导出标准 PPTX'},
 {icon:'W',title:'Word 导出',desc:'生成便于修改和提交的文档'},
 {icon:'▧',title:'资料整合',desc:'整理文献、数据和图表资料'},
 {icon:'⌘',title:'开放接入',desc:'连接文献管理和流程编排工具'}
]
</script>