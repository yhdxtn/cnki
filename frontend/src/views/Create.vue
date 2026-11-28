<template><div class="page"><section class="page-banner"><h1>新建写作项目</h1><p>输入标题、选择类型并上传参考资料</p></section><div class="steps"><span class="on">1　选择类型</span><span>2　基本信息</span><span>3　上传资料</span><span>4　确认创建</span></div><div class="create-layout"><section class="panel"><h2>选择项目类型</h2><div class="type-grid"><div v-for="t in types" :key="t.value" @click="form.projectType=t.value" :class="['type-option', {chosen:form.projectType===t.value}]"><strong>{{t.icon}}</strong><b>{{t.label}}</b><small>{{t.desc}}</small></div></div><h2>填写项目信息</h2><el-form label-position="top"><el-form-item label="项目标题"><el-input v-model="form.title" placeholder="请输入论文或报告标题"/></el-form-item><div class="form-row"><el-form-item label="学科/专业"><el-input v-model="form.discipline" placeholder="例如：工商管理"/></el-form-item><el-form-item label="学位层次"><el-select v-model="form.degreeLevel"><el-option label="本科" value="本科"/><el-option label="硕士" value="硕士"/><el-option label="博士" value="博士"/></el-select></el-form-item></div><div class="form-row"><el-form-item label="预计字数"><el-input-number v-model="form.targetWords" :min="500" :step="500"/></el-form-item><el-form-item label="引用格式"><el-select v-model="form.citationStyle"><el-option label="APA（第7版）" value="APA 7th"/><el-option label="GB/T 7714（国标）" value="GB/T 7714"/><el-option label="MLA" value="MLA"/><el-option label="Chicago" value="Chicago"/></el-select></el-form-item></div></el-form></section><section class="panel"><h2>上传参考资料</h2><el-upload drag multiple :auto-upload="false" :on-change="onFile"><el-icon class="upload-icon"><UploadFilled/></el-icon><div>将文件拖拽到此处，或 <em>点击上传</em></div><template #tip><div class="el-upload__tip">支持 docx、pdf、txt、xlsx、pptx</div></template></el-upload><h3>已选择文件（{{files.length}}）</h3><div class="file-row" v-for="f in files" :key="f.uid">▤　{{f.name}} <span>待上传</span></div></section><aside class="panel hint"><h2>建议资料</h2><p>▤　模板文件<br><small>论文模板、格式规范、排版示例</small></p><p>▱　参考文献<br><small>与研究主题相关的文献资料</small></p><p>☷　研究提纲<br><small>研究思路、章节结构或大纲文件</small></p><p>▥　数据图表<br><small>实验数据、统计结果或图表文件</small></p></aside></div><section class="panel template-panel"><div class="template-heading"><div><h2>Word 模板与学校格式要求</h2><p class="muted">上传学校提供的 DOCX 模板，系统将提取可识别的字体、字号、段落样式和标题层级。</p></div><label class="template-upload"><input type="file" accept=".docx" @change="analyzeTemplate" :disabled="templateBusy"/><span>{{templateBusy?'正在解析…':'＋ 上传 Word 模板'}}</span></label></div><div v-if="templateAnalysis" class="template-result"><div class="template-summary"><b>{{templateAnalysis.fileName}}</b><span>{{templateAnalysis.paragraphCount}} 个有效段落样式</span></div><p>{{templateAnalysis.notice}}</p><div class="template-rules"><span v-for="(rule,i) in templateAnalysis.rules.slice(0,8)" :key="i"><b>{{rule.style||'正文'}}</b> {{rule.font||'字体未识别'}} {{rule.fontSize?rule.fontSize+'pt':'字号未识别'}} {{rule.bold?'加粗':''}}</span></div><details><summary>查看提取文本</summary><pre>{{templateAnalysis.extractedText}}</pre></details></div><p v-else class="template-empty">支持 .docx（可读取部分样式），最大 20MB。</p></section><div class="actions"><el-button @click="$router.push('/')">取消</el-button><el-button type="primary" @click="submit">创建项目</el-button></div></div></template>
<script setup lang="ts">
import {reactive,ref} from 'vue'
import {useRouter} from 'vue-router'
import {ElMessage,ElButton,ElForm,ElFormItem,ElIcon,ElInput,ElInputNumber,ElOption,ElSelect,ElUpload} from 'element-plus'
import {UploadFilled} from '@element-plus/icons-vue'
import 'element-plus/es/components/button/style/css.mjs'
import 'element-plus/es/components/form/style/css.mjs'
import 'element-plus/es/components/form-item/style/css.mjs'
import 'element-plus/es/components/icon/style/css.mjs'
import 'element-plus/es/components/input/style/css.mjs'
import 'element-plus/es/components/input-number/style/css.mjs'
import 'element-plus/es/components/option/style/css.mjs'
import 'element-plus/es/components/select/style/css.mjs'
import 'element-plus/es/components/upload/style/css.mjs'
import 'element-plus/es/components/message/style/css.mjs'
import {createProject} from '../api'
const router=useRouter()
const types=[{value:'PROPOSAL',label:'开题报告',desc:'明确研究问题，梳理研究方案',icon:'▤'},{value:'THESIS',label:'毕业论文',desc:'论文写作、结构优化与规范排版',icon:'▣'},{value:'PRESENTATION',label:'答辩演示',desc:'生成学术风格的答辩PPT',icon:'▥'}]
const form=reactive({title:'',projectType:'THESIS',discipline:'',degreeLevel:'本科',targetWords:10000,citationStyle:'GB/T 7714'})
const files=ref<any[]>([])
const onFile=(_:any,fileList:any[])=>files.value=fileList
const templateBusy=ref(false),templateAnalysis=ref<any>(null)
async function analyzeTemplate(e:Event){
 const file=(e.target as HTMLInputElement).files?.[0];if(!file)return
 templateBusy.value=true;templateAnalysis.value=null
 try{const data=new FormData();data.append('file',file);const r=await fetch('/api/templates/analyze',{method:'POST',credentials:'same-origin',body:data});const result=await r.json();if(!r.ok)throw new Error(result.message||'模板解析失败');templateAnalysis.value=result;ElMessage.success('Word 模板解析完成')}
 catch(err){ElMessage.error(err instanceof Error?err.message:'模板解析失败')}
 finally{templateBusy.value=false;(e.target as HTMLInputElement).value=''}
}
async function submit(){
 if(form.projectType==='PROPOSAL'){await router.push('/workspace');return}
 if(!form.title.trim()){ElMessage.warning('请先输入项目标题');return}
 try{const result=await createProject(form);ElMessage.success('项目已创建');await router.push({path:form.projectType==='THESIS'?'/thesis':'/slides',query:{id:String(result.data.id)}})}
 catch{ElMessage.error('项目保存失败，请确认登录状态后重试')}
}
</script>
