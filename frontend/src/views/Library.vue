<template><div class="page"><section class="page-banner"><h1>文献中心</h1><p>统一管理参考文献，支持多种引用格式</p></section><div class="library-layout"><section class="panel"><div class="library-toolbar"><el-input placeholder="搜索题名、作者、关键词"/><el-button type="primary">搜索</el-button><el-button>＋ 添加文献</el-button><el-button>导入</el-button><el-button>导出</el-button></div><el-table :data="rows" stripe><el-table-column type="selection"/><el-table-column prop="title" label="题名" min-width="260"/><el-table-column prop="authors" label="作者"/><el-table-column prop="year" label="年份" width="90"/><el-table-column prop="source" label="来源"/><el-table-column label="状态"><template #default="s"><el-tag type="success">{{s.row.status}}</el-tag></template></el-table-column></el-table></section><aside class="panel"><h2>引用格式</h2><el-select model-value="APA（第7版）"><el-option label="APA（第7版）" value="APA（第7版）"/><el-option label="GB/T 7714" value="GB/T 7714"/></el-select><p>☑ 文内引用<br>☑ 参考文献表<br>☑ 自动去重</p><el-button type="primary">导出参考文献</el-button></aside></div><section class="panel open-source"><h2>开放接入 / 开源融合</h2><div class="feature-grid"><article v-for="x in integrations" :key="x"><b>{{x}}</b><p>用于文献管理、流程编排或在线文档协作</p></article></div></section></div></template>
<script setup lang="ts">
import { ElButton, ElInput, ElOption, ElSelect, ElTable, ElTableColumn, ElTag } from 'element-plus'
import 'element-plus/es/components/button/style/css.mjs'
import 'element-plus/es/components/input/style/css.mjs'
import 'element-plus/es/components/option/style/css.mjs'
import 'element-plus/es/components/select/style/css.mjs'
import 'element-plus/es/components/table/style/css.mjs'
import 'element-plus/es/components/table-column/style/css.mjs'
import 'element-plus/es/components/tag/style/css.mjs'
const rows=[{title:'城市低碳发展路径与政策评估研究',authors:'张晓明 等',year:2024,source:'中国环境科学',status:'已整理'},{title:'面向教育场景的学习分析方法研究',authors:'李思远、王丽',year:2023,source:'电化教育研究',status:'可引用'},{title:'基于图像特征的医学影像分类研究',authors:'陈浩 等',year:2022,source:'计算机应用研究',status:'可引用'},{title:'学术写作中参考文献管理的实践与思考',authors:'刘畅',year:2023,source:'图书情报工作',status:'已引用'}];const integrations=['Zotero','Dify','n8n','Flowise','Langflow','OnlyOffice'];</script>
