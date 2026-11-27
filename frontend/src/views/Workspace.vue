<template><div class="workspace"><div class="crumb">⌂　学术写作与演示平台　/　毕业论文</div><aside class="outline panel"><h2>▤ 项目信息</h2><b>本科毕业论文</b><label class="topic">论文题目<input v-model.trim="title" maxlength="300"></label><el-tag>毕业论文</el-tag><hr><h2>◇ 章节大纲</h2><div v-for="(s,i) in sections" :key="s" :class="['outline-item',{current:current===i}]" @click="current=i">▸　{{s}} <span>●</span></div></aside><section class="editor panel"><div class="editor-head"><h2>{{sections[current]}}</h2><span>本页草稿</span></div><div class="toolbar">↶　↷　│　<b>B</b>　<i>I</i>　U　│　H1　H2　│　☷　☰　❝　│　☷　▧</div><article v-for="(heading,i) in sections" :key="heading" v-show="current===i" :data-section="i" contenteditable="true" class="editable"><h2>{{i===2?'2.1 国内研究现状':heading}}</h2><p>近年来，国内学者围绕相关研究主题开展了较为系统的研究，主要集中在理论框架、影响因素、评价方法与实践应用等方面。现有成果为本研究提供了重要的理论基础和方法借鉴。</p><h2>2.2 国外研究现状</h2><p>国外相关研究起步较早，研究体系相对成熟，研究主题主要涉及理论模型、方法应用及实践效果。不同研究从多种视角分析问题，为进一步研究提供了参考。</p><h2>2.3 研究评述</h2><p>综合国内外研究可以发现，现有成果为本研究奠定了基础，但仍存在进一步拓展的空间。本研究将在梳理现有文献的基础上，明确研究问题与研究方法。</p></article></section><aside class="writing-panel panel"><h2>◇ 写作面板</h2><el-tabs><el-tab-pane label="生成"><h3>当前章节：{{sections[current]}}</h3><label class="instructions">写作要求<textarea v-model="instructions" maxlength="4000" rows="4"/></label>
<el-button type="primary" style="width:100%" :loading="pending!==null" @click="generate">{{pending!==null?'正在生成':drafts[current]?'重新生成':'生成本节草稿'}}</el-button>
<div v-if="drafts[current]" class="draft"><h3>生成草稿</h3><p>{{drafts[current]}}</p><el-button @click="insertDraft">插入本节末尾</el-button></div></el-tab-pane><el-tab-pane label="优化">选择段落后可执行学术表达优化。</el-tab-pane><el-tab-pane label="审查">检查结构、引用、逻辑与重复内容。</el-tab-pane></el-tabs><div class="decor">▱　▰</div></aside></div></template>
<script setup lang="ts">
import { ElButton, ElProgress, ElTabPane, ElTabs, ElTag } from 'element-plus'
import 'element-plus/es/components/button/style/css.mjs'
import 'element-plus/es/components/progress/style/css.mjs'
import 'element-plus/es/components/tab-pane/style/css.mjs'
import 'element-plus/es/components/tabs/style/css.mjs'
import 'element-plus/es/components/tag/style/css.mjs'
import 'element-plus/es/components/message/style/css.mjs'
import {ref} from 'vue'
import {useRouter} from 'vue-router'
import {ElMessage} from 'element-plus'
const router=useRouter()
const sections=['摘要','1 绪论','2 文献综述','3 研究方法','4 实证分析','5 结论与建议','参考文献']
const current=ref(2)
const title=ref('城市低碳发展路径与政策评估研究')
const instructions=ref('用中文撰写本节草稿，归纳主要观点，并指出需要补充的文献或数据。')
const pending=ref<number|null>(null)
const drafts=ref<Record<number,string>>({})
async function generate(){
 if(pending.value!==null)return
 if(!title.value||!instructions.value.trim()){ElMessage.warning('请填写论文题目和写作要求');return}
 const index=current.value
 pending.value=index
 try{
  const response=await fetch('/api/writing/generate',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({title:title.value,section:sections[index],instructions:instructions.value.trim()})})
  if(response.status===401){ElMessage.info('请登录后生成章节草稿');await router.push({path:'/login',query:{next:'/workspace'}});return}
  if(!response.ok)throw new Error(response.status===429?'生成请求较多，请稍后重试':'模型服务暂时无法生成草稿，请稍后重试')
  const data=await response.json()
  drafts.value[index]=data.text
  if(current.value!==index)ElMessage.success(sections[index]+'草稿已生成')
 }catch(error){ElMessage.error(error instanceof Error?error.message:'生成失败，请稍后重试')}
 finally{pending.value=null}
}
function insertDraft(){
 const text=drafts.value[current.value]
 const article=document.querySelector('.editable[data-section="'+current.value+'"]')
 if(!text||!article)return
 for(const line of text.split(/\n+/).filter(Boolean)){const p=document.createElement('p');p.textContent=line;article.append(p)}
 delete drafts.value[current.value]
 ElMessage.success('草稿已插入本节末尾')
}
</script>
<style scoped>
.topic,.instructions{display:grid;gap:7px;margin:14px 0;color:#334e6d;font-size:14px}.topic input,.instructions textarea{width:100%;padding:9px;border:1px solid #b7c8dc;border-radius:6px;color:#183553;font:inherit}.instructions textarea{resize:vertical}.draft p{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.65;max-height:45vh;overflow:auto}
</style>
