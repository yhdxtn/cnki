<template>
 <div class="page library-page">
  <section class="page-banner"><div><span class="eyebrow">REFERENCE LIBRARY</span><h1>文献中心</h1><p>集中管理来源、校验元数据，并为写作项目生成规范引用。</p></div><div class="library-count"><b>{{filtered.length}}</b><span>条文献</span></div></section>
  <section class="library-workspace">
   <div class="cnki-source-panel"><div><strong>从知网查找参考文献</strong><p>在知网官方页面检索并核对题名、作者、年份与来源；导出 RIS、BibTeX 或 CSV 后，用下方“导入 / 导出”加入文献中心。知网访问和全文下载取决于你的账号或机构权限。</p></div><a href="https://kns.cnki.net/kns8s/AdvSearch" target="_blank" rel="noopener noreferrer">打开知网高级检索 ↗</a></div>
   <div class="library-main panel">
    <div class="library-toolbar">
     <el-input v-model="keyword" clearable placeholder="搜索题名、作者、关键词、DOI" @keyup.enter="load" />
     <el-button type="primary" @click="load">搜索</el-button><el-button @click="openNew">＋ 添加文献</el-button>
     <el-dropdown><el-button>导入 / 导出</el-button><template #dropdown><el-dropdown-menu><el-dropdown-item @click="triggerImport">导入 RIS / BibTeX / CSV</el-dropdown-item><el-dropdown-item @click="exportCsv">导出 CSV</el-dropdown-item><el-dropdown-item @click="exportBib">导出 BibTeX</el-dropdown-item></el-dropdown-menu></template></el-dropdown>
     <input ref="importInput" hidden type="file" accept=".ris,.bib,.bibtex,.csv,.txt" @change="importFile" />
    </div>
    <div class="library-filters"><span>全部文献</span><span>按最近更新排序</span><span v-if="loading">正在同步…</span><span v-else>{{filtered.length}} 条结果</span></div>
    <el-table :data="filtered" stripe empty-text="暂无文献，添加或导入你的第一条参考文献" @selection-change="selectedRows=$event">
     <el-table-column type="selection" width="42"/><el-table-column prop="title" label="题名" min-width="230" show-overflow-tooltip/>
     <el-table-column prop="authors" label="作者" min-width="140" show-overflow-tooltip/><el-table-column prop="year" label="年份" width="76"/>
     <el-table-column prop="source" label="来源" min-width="140" show-overflow-tooltip/><el-table-column prop="doi" label="DOI" min-width="120" show-overflow-tooltip/>
     <el-table-column label="操作" width="150" fixed="right"><template #default="scope"><el-button link type="primary" @click="edit(scope.row as RefItem)">编辑</el-button><el-button link type="danger" @click="remove(scope.row as RefItem)">删除</el-button></template></el-table-column>
    </el-table>
    <div class="library-mobile-list" aria-label="文献列表">
     <p v-if="!filtered.length" class="library-mobile-empty">{{loading?'正在加载文献…':'暂无文献，添加或导入你的第一条参考文献。'}}</p>
     <article v-for="item in filtered" :key="item.id" class="library-mobile-card">
      <strong>{{item.title}}</strong><p>{{item.authors||'作者待补充'}} <span v-if="item.year">· {{item.year}}</span></p><p v-if="item.source">{{item.source}}</p>
      <div class="mobile-card-actions"><button @click="copyOne(item)">复制引用</button><button @click="edit(item)">编辑</button><button @click="remove(item)">删除</button></div>
     </article>
    </div>
    <div class="library-bottom"><span>选中 {{selectedRows.length}} 条</span><div><el-button size="small" :disabled="!selectedRows.length" @click="exportSelected">导出选中</el-button><el-button size="small" :disabled="!selectedRows.length" @click="copyCitations">复制引用</el-button></div></div>
   </div>
   <aside class="panel citation-panel"><span class="eyebrow">CITATION STYLE</span><h2>引用格式</h2><el-select v-model="citationStyle" @change="saveStyle"><el-option label="APA（第7版）" value="APA 7th"/><el-option label="GB/T 7714—2015" value="GB/T 7714"/><el-option label="MLA（第9版）" value="MLA 9th"/><el-option label="Chicago" value="Chicago"/></el-select><p>引用预览</p><blockquote>{{previewCitation}}</blockquote><el-button type="primary" :disabled="!filtered.length" @click="copyCitations">复制参考文献表</el-button><small>引用信息由你提供或导入。正式提交前请核对原始出版物及 DOI。</small></aside>
  </section>
  <el-dialog v-model="dialog" :title="editing?'编辑文献':'添加文献'" width="min(680px, calc(100vw - 28px))" destroy-on-close>
   <el-form :model="form" label-position="top" class="reference-form"><el-form-item label="文献题名" required><el-input v-model="form.title" maxlength="600" placeholder="输入完整题名"/></el-form-item><div class="form-row"><el-form-item label="作者"><el-input v-model="form.authors" maxlength="800" placeholder="作者之间用逗号分隔"/></el-form-item><el-form-item label="出版年份"><el-input-number v-model="form.year" :min="1000" :max="2100" :controls="false"/></el-form-item></div><el-form-item label="期刊 / 出版物 / 出版社"><el-input v-model="form.source" maxlength="500"/></el-form-item><div class="form-row"><el-form-item label="DOI"><el-input v-model="form.doi" maxlength="200"/></el-form-item><el-form-item label="URL"><el-input v-model="form.url" maxlength="1000"/></el-form-item></div><el-form-item label="摘要或个人备注"><el-input v-model="form.notes" type="textarea" :rows="3" maxlength="10000"/></el-form-item></el-form>
   <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存文献</el-button></template>
  </el-dialog>
  <el-alert v-if="notice" :title="notice" type="success" show-icon closable @close="notice=''" class="library-notice"/>
 </div>
</template>
<style scoped>.cnki-source-panel{grid-column:1/-1;display:flex;align-items:center;justify-content:space-between;gap:18px;padding:17px 20px;background:#eaf4f6;border:2px solid var(--ink);border-radius:17px}.cnki-source-panel strong{font-size:17px}.cnki-source-panel p{margin:7px 0 0;line-height:1.65;color:var(--ink2);font-size:13px}.cnki-source-panel a{flex:none;padding:10px 14px;border:1.5px solid var(--ink);border-radius:10px;background:white;font-weight:900;color:var(--ink)}@media(max-width:760px){.cnki-source-panel{flex-direction:column;align-items:stretch}.cnki-source-panel a{text-align:center}}</style>
<script setup lang="ts">
import {computed,onMounted,reactive,ref} from 'vue'
import {ElMessage,ElMessageBox,ElAlert,ElButton,ElDialog,ElDropdown,ElDropdownItem,ElDropdownMenu,ElForm,ElFormItem,ElInput,ElInputNumber,ElOption,ElSelect,ElTable,ElTableColumn} from 'element-plus'
import 'element-plus/es/components/alert/style/css.mjs'
import 'element-plus/es/components/button/style/css.mjs'
import 'element-plus/es/components/dialog/style/css.mjs'
import 'element-plus/es/components/dropdown/style/css.mjs'
import 'element-plus/es/components/dropdown-item/style/css.mjs'
import 'element-plus/es/components/dropdown-menu/style/css.mjs'
import 'element-plus/es/components/form/style/css.mjs'
import 'element-plus/es/components/form-item/style/css.mjs'
import 'element-plus/es/components/input/style/css.mjs'
import 'element-plus/es/components/input-number/style/css.mjs'
import 'element-plus/es/components/message/style/css.mjs'
import 'element-plus/es/components/message-box/style/css.mjs'
import 'element-plus/es/components/option/style/css.mjs'
import 'element-plus/es/components/select/style/css.mjs'
import 'element-plus/es/components/table/style/css.mjs'
import 'element-plus/es/components/table-column/style/css.mjs'
import {request} from '../commerce'
type RefItem={id:string;title:string;authors:string;year:number|null;source:string;doi:string;url:string;notes:string;citationStyle:string}
const rows=ref<RefItem[]>([]),keyword=ref(''),loading=ref(false),saving=ref(false),dialog=ref(false),editing=ref(false),editId=ref(''),notice=ref(''),citationStyle=ref('APA 7th'),selectedRows=ref<RefItem[]>([]),importInput=ref<HTMLInputElement>()
const blank=()=>({title:'',authors:'',year:new Date().getFullYear(),source:'',doi:'',url:'',notes:'',citationStyle:citationStyle.value})
const form=reactive(blank())
const filtered=computed(()=>{const q=keyword.value.trim().toLocaleLowerCase();return rows.value.filter(x=>!q||[x.title,x.authors,x.source,x.doi,x.notes].join(' ').toLocaleLowerCase().includes(q))})
const previewCitation=computed(()=>formatCitation(rows.value[0]||{title:'文献题名',authors:'作者姓名',year:2024,source:'期刊名称'} as RefItem))
function formatCitation(x:RefItem){const a=x.authors||'作者待补充';const y=x.year||'n.d.';if(citationStyle.value==='GB/T 7714')return `${a}. ${x.title}[J]. ${x.source||'出版来源待补充'}, ${y}.`;if(citationStyle.value==='MLA 9th')return `${a}. “${x.title}.” ${x.source||'出版来源待补充'}, ${y}.`;if(citationStyle.value==='Chicago')return `${a}. “${x.title}.” ${x.source||'出版来源待补充'} (${y}).`;return `${a} (${y}). ${x.title}. ${x.source||'出版来源待补充'}.`}
async function load(){loading.value=true;try{rows.value=await request<RefItem[]>('library')}catch(e){ElMessage.error(e instanceof Error?e.message:'文献加载失败')}finally{loading.value=false}}
function openNew(){editing.value=false;editId.value='';Object.assign(form,blank());dialog.value=true}
function edit(x:RefItem){editing.value=true;editId.value=x.id;Object.assign(form,{...x});dialog.value=true}
async function save(){if(!form.title.trim()){ElMessage.warning('请填写文献题名');return} saving.value=true;try{const payload={...form,title:form.title.trim()};if(editing.value)await fetchJson(`/api/library/${editId.value}`,'PUT',payload);else await request('library',payload);dialog.value=false;await load();ElMessage.success('文献已保存')}catch(e){ElMessage.error(e instanceof Error?e.message:'保存失败')}finally{saving.value=false}}
async function fetchJson(url:string,method:string,body:unknown){const r=await fetch(url,{method,credentials:'same-origin',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});if(!r.ok){const d=await r.json().catch(()=>({}));throw new Error(d.message||'保存失败')}}
async function remove(x:RefItem){try{await ElMessageBox.confirm(`确定删除《${x.title}》？`,'删除文献',{type:'warning'});const r=await fetch(`/api/library/${x.id}`,{method:'DELETE',credentials:'same-origin'});if(!r.ok)throw new Error('删除失败');await load()}catch(e){if(e!=='cancel'&&e!=='close')ElMessage.error(e instanceof Error?e.message:'操作失败')}}
function triggerImport(){importInput.value?.click()}
async function importFile(e:Event){const file=(e.target as HTMLInputElement).files?.[0];if(!file)return;try{const text=await file.text();let items:Partial<RefItem>[]=[];if(/\.ris$/i.test(file.name)||/^TY  -/m.test(text)){const blocks=text.split(/(?=TY  -)/);items=blocks.filter(b=>b.trim()).map(b=>({title:(b.match(/^TI  - (.*)$/m)||b.match(/^T1  - (.*)$/m)||[])[1]||'',authors:[...b.matchAll(/^AU  - (.*)$/gm)].map(m=>m[1]).join('; '),year:Number((b.match(/^PY  - (\d{4})/m)||[])[1])||null,source:(b.match(/^JO  - (.*)$/m)||b.match(/^T2  - (.*)$/m)||[])[1]||'',doi:(b.match(/^DO  - (.*)$/m)||[])[1]||'',url:(b.match(/^UR  - (.*)$/m)||[])[1]||''}))}else if(/\.bib(tex)?$/i.test(file.name)){const blocks=text.split(/@\w+\s*\{/).slice(1);items=blocks.map(b=>({title:(b.match(/title\s*=\s*[{"]([^}"]+)/i)||[])[1]||'',authors:(b.match(/author\s*=\s*[{"]([^}"]+)/i)||[])[1]||'',year:Number((b.match(/year\s*=\s*[{"]?(\d{4})/i)||[])[1])||null,source:(b.match(/journal\s*=\s*[{"]([^}"]+)/i)||b.match(/booktitle\s*=\s*[{"]([^}"]+)/i)||[])[1]||'',doi:(b.match(/doi\s*=\s*[{"]([^}"]+)/i)||[])[1]||''}))}else{const lines=text.split(/\r?\n/),head=(lines.shift()||'').split(',');items=lines.filter(Boolean).map(line=>{const vals=line.split(',');return Object.fromEntries(head.map((h,i)=>[h.trim().toLowerCase(),vals[i]?.replace(/^"|"$/g,'')])) as any}).map(x=>({title:x.title||x.题名||'',authors:x.authors||x.作者||'',year:Number(x.year||x.年份)||null,source:x.source||x.来源||''}))}
let count=0;for(const x of items){if(!x.title?.trim())continue;await request('library',{...blank(),...x,title:x.title.trim()});count++}await load();notice.value=`导入完成：${count} 条文献；请检查导入字段是否完整`}catch(err){ElMessage.error(err instanceof Error?err.message:'导入文件解析失败')}finally{(e.target as HTMLInputElement).value=''}}
function download(name:string,content:string,type='text/plain'){const a=document.createElement('a'),url=URL.createObjectURL(new Blob([content],{type}));a.href=url;a.download=name;a.click();URL.revokeObjectURL(url)}
function exportCsv(){const data=filtered.value;const keys=['title','authors','year','source','doi','url'];const csv=[keys.join(','),...data.map(x=>keys.map(k=>`"${String((x as any)[k]??'').replace(/"/g,'""')}"`).join(','))].join('\r\n');download('references.csv','\ufeff'+csv,'text/csv;charset=utf-8')}
function exportBib(){download('references.bib',filtered.value.map((x,i)=>`@article{ref${i+1},\n  title={${x.title}},\n  author={${x.authors}},\n  year={${x.year||''}},\n  journal={${x.source||''}},\n  doi={${x.doi||''}}\n}`).join('\n\n'))}
function exportSelected(){download('selected-references.txt',selectedRows.value.map(formatCitation).join('\n\n'))}
async function copyCitations(){const list=(selectedRows.value.length?selectedRows.value:filtered.value).map(formatCitation).join('\n\n');try{await navigator.clipboard.writeText(list);ElMessage.success('引用已复制')}catch{download('references.txt',list)}}
async function copyOne(item:RefItem){const citation=formatCitation(item);try{await navigator.clipboard.writeText(citation);ElMessage.success('引用已复制')}catch{download('reference.txt',citation)}}
function saveStyle(){localStorage.setItem('cnki-citation-style',citationStyle.value);rows.value=rows.value.map(x=>({...x,citationStyle:citationStyle.value}))}
onMounted(()=>{citationStyle.value=localStorage.getItem('cnki-citation-style')||'APA 7th';load()})
</script>
