<template><div class="admin-shell"><aside class="admin-nav"><h2>▰ 后台管理系统</h2><a @click="$router.push('/admin')">⌂　首页总览</a><a>▱　项目管理</a><a>▤　模板配置</a><a class="active">↗　接入管理</a><a>☷　技能编排</a><a>⚙　系统设置</a></aside><section class="admin-main"><h1>模板配置与接入管理</h1><p class="muted">管理写作与演示模板、配置外部服务接入、编排生成流程</p><div class="integration-grid"><article class="panel" v-for="x in items" :key="x.name"><h2>{{x.name}}</h2><p>{{x.desc}}</p><el-tag :type="x.state==='已启用'?'success':'info'">{{x.state}}</el-tag><div v-if="x.name!=='模型中转站'"><el-button size="small">配置</el-button><el-switch v-model="x.enabled"/></div></article></div><section class="panel pipeline"><h2>技能编排</h2><div class="pipeline-row"><span>读取模板</span>→<span>解析规则</span>→<span>收集资料</span>→<span>生成正文</span>→<span>检查格式</span>→<span>导出文档/演示</span></div></section></section></div></template>
<script setup lang="ts">
import { ElButton, ElSwitch, ElTag } from 'element-plus'
import 'element-plus/es/components/button/style/css.mjs'
import 'element-plus/es/components/switch/style/css.mjs'
import 'element-plus/es/components/tag/style/css.mjs'
import {reactive,onMounted} from 'vue';const items=reactive([{name:'Word 导出服务',desc:'生成并导出符合学术规范的 Word 文档',state:'已启用',enabled:true},{name:'PPT 导出服务',desc:'生成学术演示并导出 PPTX',state:'已启用',enabled:true},{name:'文献服务',desc:'文献检索、元数据获取与引用规范化',state:'待配置',enabled:false},{name:'在线文档',desc:'多人在线协作编辑与版本管理',state:'待配置',enabled:false},{name:'流程编排',desc:'连接 Dify、n8n、Flowise 等流程工具',state:'可接入',enabled:false},{name:'模型中转站',desc:'配置 OpenAI 兼容接口与模型名称',state:'待配置',enabled:false}]);
onMounted(async()=>{
 const item=items.find(x=>x.name==='模型中转站')!
 try {
  const r=await fetch('/api/writing/model')
  if(!r.ok)throw new Error()
  const data=await r.json()
  item.desc=data.model;item.enabled=data.configured;item.state=data.configured?'已启用':'待配置'
 }catch{item.state='状态未知'}
})
</script>
