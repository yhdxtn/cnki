<template>
<div class="professional-writing">
 <nav class="writing-switch" aria-label="写作类型"><router-link to="/workspace" class="current">开题报告 · ¥9.90 / 篇</router-link><router-link to="/thesis">毕业论文写作 →</router-link></nav>
 <header class="writing-heading"><div><span class="eyebrow">RESEARCH WORKSPACE</span><h1>开题报告工作台</h1><p>从研究问题到可执行方案，让每一步写作都有依据。</p></div><div class="balance"><small>我的积分</small><strong>{{wallet.balance}}</strong><button @click="showRecharge=true">充值积分</button></div></header>
 <div v-if="message" class="writing-message" role="status">{{message}}<button @click="message=''" aria-label="关闭消息">×</button></div>
 <div v-if="!account.email" class="writing-notice">登录后保存研究项目、购买报告和管理历史版本。<router-link to="/login?next=/workspace">登录 / 注册</router-link></div>
 <div class="writing-layout">
  <aside class="writing-sidebar"><button class="action-primary" @click="newReport">＋ 新建开题报告</button><h2>我的报告 <span>{{reports.length}}</span></h2><p v-if="!reports.length" class="muted">研究从一个好问题开始。</p><button v-for="item in reports" :key="item.id" :class="['report-item',{chosen:selected?.id===item.id}]" @click="openReport(item.id)"><b>{{item.title}}</b><small>{{item.purchased?'已购买':'待购买'}} · {{item.discipline}}</small></button><div class="sidebar-help"><b>服务说明</b><p>每篇 ¥9.90，含一次全文生成与保存、导出。</p><p>AI 修改 10 积分 / 次；手动编辑免费。生成失败可重试，不重复收费。</p><p>研究资料和引文需核实后使用。</p></div><button @click="showOrders=!showOrders;loadOrders()">订单与充值记录</button></aside>
  <section class="writing-main">
   <template v-if="!selected">
    <div class="writing-card"><div class="card-top"><div><span class="step-badge">01 / RESEARCH BRIEF</span><h2>定义你的研究</h2></div><span class="price-tag">¥9.90 <small>/ 篇</small></span></div><p class="muted">先保存研究信息，确认后直接支付，无需先充值积分。</p>
     <form @submit.prevent="create" class="brief-form">
      <label class="full">研究题目<input required maxlength="300" v-model.trim="brief.title" placeholder="例：数字化转型对中小企业创新绩效的影响"></label>
      <label>学科 / 专业<input required maxlength="120" v-model.trim="brief.discipline" placeholder="例：工商管理"></label><label>学位层次<select v-model="brief.degree"><option>本科</option><option>硕士</option><option>博士</option></select></label>
      <label>目标字数<select v-model.number="brief.targetWords"><option :value="2000">约 2,000 字</option><option :value="3000">约 3,000 字</option><option :value="5000">约 5,000 字</option><option :value="8000">约 8,000 字</option></select></label><div class="field-note">实际篇幅随研究内容调整，可在生成后查看字数。</div>
      <label class="full">研究问题与学校要求<textarea required maxlength="8000" rows="6" v-model.trim="brief.brief" placeholder="说明研究对象、核心问题、可用数据、拟采用的方法，以及导师或学校的格式要求。"></textarea></label>
      <label class="full">参考文献与资料摘录 <small>选填</small><textarea maxlength="12000" rows="5" v-model="brief.sources" placeholder="粘贴真实文献信息或资料摘录；缺少的来源会标记为［待补充］。"></textarea></label>
      <div class="full form-bottom"><span>保存后可以确认研究信息再购买</span><button class="action-primary" :disabled="busy||!account.email">{{busy?'正在保存…':'保存研究信息 →'}}</button></div>
     </form>
    </div>
    <div class="outline-preview"><b>报告结构</b><span v-for="(heading,index) in outline" :key="heading">{{String(index+1).padStart(2,'0')}}　{{heading}}</span></div>
   </template>
   <template v-else>
    <div class="writing-card report-header"><div class="card-top"><div><span class="step-badge">{{selected.purchased?'已购买 · 云端保存':'研究信息已保存 · 待购买'}}</span><h2>{{selected.title}}</h2><p class="muted">{{selected.discipline}} · {{selected.degree}} · 目标 {{selected.target_words.toLocaleString()}} 字</p></div><button @click="newReport">新建</button></div><details><summary>研究信息与参考资料</summary><p class="preserve">{{selected.brief}}</p><p class="preserve">{{selected.sources||'暂无参考资料，生成内容中会标明需要补充的来源。'}}</p></details></div>
    <div v-if="!selected.purchased" class="writing-card purchase-panel"><span class="step-badge">02 / CHECKOUT</span><h2>购买本篇开题报告</h2><p>支付后解锁全文生成、云端保存、历史版本和导出。</p><strong class="large-price">¥9.90</strong><label class="payment-type">支付方式<select v-model="payType"><option v-for="channel in catalog.channels" :key="channel" :value="channel">{{channel==='alipay'?'支付宝':'微信支付'}}</option></select></label><button class="action-primary" :disabled="busy||!catalog.enabled" @click="purchase">{{catalog.enabled?'立即支付 ¥9.90':'支付暂未开通'}}</button><small>只购买当前题目的报告，不含额外修改积分。</small></div>
    <div v-else-if="selected.version===0" class="writing-card purchase-panel"><span class="step-badge">03 / FIRST DRAFT</span><h2>研究信息已就绪</h2><p>将根据研究问题生成完整开题报告，通常需要一到两分钟。</p><button class="action-primary" :disabled="busy" @click="write('GENERATE')">{{busy?'正在撰写，请稍候…':'生成完整开题报告'}}</button></div>
    <div v-else class="writing-card document-card"><div class="document-tools"><div><b>报告正文</b><small>版本 {{selected.version}} · {{wordCount}} 字 · {{dirty?'有未保存修改':'已保存'}}</small></div><div class="tool-buttons"><button @click="showHistory=!showHistory;loadHistory()">历史版本</button><button :disabled="busy" @click="downloadWord">导出 Word</button><button @click="download">TXT</button><button @click="printReport">打印 / PDF</button><button class="action-primary" :disabled="busy||!dirty" @click="write('SAVE')">保存修改</button></div></div>
     <textarea class="document-editor" aria-label="报告正文" v-model="draft" maxlength="100000" :disabled="busy" spellcheck="false"></textarea>
     <div class="revision-box"><div><h3>AI 修改</h3><p>每次 10 积分 · 当前可修改 {{Math.floor(wallet.balance/10)}} 次</p></div><textarea v-model.trim="instructions" maxlength="4000" rows="3" placeholder="例：细化研究方法，说明问卷抽样、变量测量和分析步骤。"></textarea><div class="form-bottom"><small>修改成功才计费，旧版本保留。手动内容请先保存。</small><button class="action-primary" :disabled="busy||dirty||!instructions||wallet.balance<10" @click="confirmRevision">{{busy?'正在处理…':'确认修改 · 10 积分'}}</button></div></div>
    </div>
   </template>
  </section>
 </div>
 <div v-if="showRecharge" class="writing-overlay" @click.self="showRecharge=false"><section role="dialog" aria-modal="true" aria-labelledby="recharge-title" class="writing-dialog"><button class="dialog-close" @click="showRecharge=false" aria-label="关闭">×</button><span class="step-badge">CREDITS</span><h2 id="recharge-title">充值写作积分</h2><p>¥1 = 10 积分，最低充值 ¥10。AI 修改一次使用 10 积分。</p><label>充值金额（元）<input type="number" min="10" max="1000" step="1" v-model.number="rechargeYuan"></label><p class="credits-total">到账 {{validRecharge?rechargeYuan*10:'—'}} 积分</p><label>支付方式<select v-model="payType"><option v-for="channel in catalog.channels" :key="channel" :value="channel">{{channel==='alipay'?'支付宝':'微信支付'}}</option></select></label><button class="action-primary" :disabled="busy||!validRecharge||!catalog.enabled||!account.email" @click="recharge">{{catalog.enabled?'前往支付':'支付暂未开通'}}</button><small>按本次订单金额入账，不以浏览器跳转作为到账依据。</small></section></div>
 <div v-if="showHistory" class="writing-overlay" @click.self="showHistory=false"><section role="dialog" aria-modal="true" aria-label="历史版本" class="writing-dialog wide-dialog"><button class="dialog-close" @click="showHistory=false" aria-label="关闭">×</button><h2>历史版本</h2><p>查看或载入旧稿，保存后形成新版本。载入本身不扣积分。</p><article v-for="v in versions" :key="v.version" class="version-entry"><b>版本 {{v.version}} · {{operationLabels[v.operation]||v.operation}}</b><small>{{date(v.created_at)}}</small><details><summary>查看全文</summary><pre>{{v.content}}</pre></details><button :disabled="busy" @click="restore(v.content)">载入编辑区</button></article></section></div>
 <div v-if="showOrders" class="writing-overlay" @click.self="showOrders=false"><section role="dialog" aria-modal="true" aria-label="订单记录" class="writing-dialog wide-dialog"><button class="dialog-close" @click="showOrders=false" aria-label="关闭">×</button><h2>订单与充值记录</h2><p v-if="!orders.length">暂无订单</p><article class="order-entry" v-for="o in orders" :key="o.id"><div><b>{{o.kind==='CREDITS'?'充值 '+o.points+' 积分':'开题报告'}}</b><p>¥{{(o.amount_fen/100).toFixed(2)}} · {{o.status==='PAID'?'已支付':'待支付'}} · {{date(o.created_at)}}</p><small>{{o.id}}</small></div><div v-if="o.status!=='PAID'" class="tool-buttons"><button :disabled="busy" @click="refreshOrder(o.id)">查询支付结果</button><button :disabled="busy" @click="continuePayment(o.id)">继续支付</button></div></article><h3>最近积分变动</h3><p v-for="(entry,i) in wallet.ledger" :key="i">{{entry.delta>0?'+':''}}{{entry.delta}} · {{entry.reason}} · {{date(entry.created_at)}}</p></section></div>
 <article class="print-document"><h1>{{selected?.title}}</h1><div>{{draft}}</div></article>
</div>
</template>
<script setup lang="ts">
import {computed,onMounted,onUnmounted,reactive,ref} from 'vue'
import {onBeforeRouteLeave,useRoute,useRouter} from 'vue-router'
import {account,refreshAccount} from '../account'
import {request,type Proposal} from '../commerce'
const route=useRoute(),router=useRouter()
const reports=ref<Proposal[]>([]),selected=ref<Proposal|null>(null),draft=ref(''),instructions=ref(''),message=ref(''),busy=ref(false)
const brief=reactive({title:'',discipline:'',degree:'本科',targetWords:3000,brief:'',sources:''})
const wallet=ref<{balance:number;ledger:any[]}>({balance:0,ledger:[]}),catalog=ref({enabled:false,channels:['alipay']})
const showRecharge=ref(false),showHistory=ref(false),showOrders=ref(false),versions=ref<any[]>([]),orders=ref<any[]>([])
const rechargeYuan=ref(10),payType=ref('alipay')
const outline=['选题背景与意义','文献综述与研究缺口','研究目标与问题','研究内容与方法','技术路线与可行性','创新点与预期成果','进度安排','参考文献']
const operationLabels:Record<string,string>={GENERATE:'全文生成',REVISE:'AI 修改',SAVE:'手动保存'}
const dirty=computed(()=>!!selected.value&&draft.value!==selected.value.content)
const wordCount=computed(()=>draft.value.replace(/\s/g,'').length)
const validRecharge=computed(()=>Number.isInteger(rechargeYuan.value)&&rechargeYuan.value>=10&&rechargeYuan.value<=1000)
const date=(value:string)=>new Date(value).toLocaleString('zh-CN')
async function attempt(action:()=>Promise<void>){if(busy.value)return;busy.value=true;message.value='';try{await action()}catch(e){message.value=e instanceof Error?e.message:'操作失败，请重试'}finally{busy.value=false}}
async function load(){[reports.value,wallet.value,catalog.value]=await Promise.all([request('proposals'),request('proposals/wallet'),request('payments/catalog')])}
let initializing=true
function canLeave(){return (initializing||!busy.value)&&(!dirty.value||window.confirm('正文尚未保存，确定离开？'))}
function newReport(){if(!canLeave())return;selected.value=null;draft.value='';router.replace({path:'/workspace'})}
async function openReport(id:string){if(!canLeave())return;await attempt(async()=>{selected.value=await request<Proposal>('proposals/'+id);draft.value=selected.value.content;instructions.value='';await router.replace({path:'/workspace',query:{id}})})}
async function create(){await attempt(async()=>{selected.value=await request<Proposal>('proposals',brief);draft.value=selected.value.content;await load();await router.replace({path:'/workspace',query:{id:selected.value.id}})})}
let redirecting=false
function submitCheckout(data:any){
 const action=new URL(data.action)
 if(action.protocol!=='https:')throw new Error('支付地址不安全')
 const form=document.createElement('form');form.method='POST';form.action=action.href
 for(const [name,value] of Object.entries(data.fields)){const input=document.createElement('input');input.type='hidden';input.name=name;input.value=String(value);form.append(input)}
 document.body.append(form);redirecting=true;form.submit()
}
async function purchase(){await attempt(async()=>submitCheckout(await request('payments/proposal',{proposalId:selected.value!.id,type:payType.value})))}
// Reuse the key after a network error to avoid creating duplicate recharge orders.
let rechargeRequest='',rechargeAmount=0
async function recharge(){if(!validRecharge.value)return;await attempt(async()=>{if(rechargeAmount!==rechargeYuan.value||!rechargeRequest){rechargeRequest=crypto.randomUUID();rechargeAmount=rechargeYuan.value}submitCheckout(await request('payments/recharge',{yuan:rechargeYuan.value,type:payType.value,requestId:rechargeRequest}))})}
async function continuePayment(id:string){await attempt(async()=>submitCheckout(await request('payments/orders/'+id+'/checkout',{})))}
async function refreshOrder(id:string){if(dirty.value&&!window.confirm('查询结果可能载入已购买报告，未保存的编辑将丢失，是否继续？'))return;await attempt(async()=>{const o=await request('payments/orders/'+id+'/refresh',{});await load();await loadOrders();if(o.proposal_id&&o.status==='PAID'){selected.value=await request('proposals/'+o.proposal_id);draft.value=selected.value!.content}message.value=o.status==='PAID'?'支付成功，权益已到账':'暂未收到支付成功结果，请勿重复付款。'})}
let lastWrite:{fingerprint:string;id:string}|null=null
async function write(operation:string){await attempt(async()=>{const p=selected.value!;const payload={operation,instructions:operation==='REVISE'?instructions.value:'',content:operation==='SAVE'?draft.value:'',version:p.version};const fingerprint=JSON.stringify([p.id,payload]);if(lastWrite?.fingerprint!==fingerprint)lastWrite={fingerprint,id:crypto.randomUUID()};selected.value=await request('proposals/'+p.id+'/write',{...payload,requestId:lastWrite!.id});draft.value=selected.value!.content;lastWrite=null;await load();message.value=operation==='REVISE'?'修改已保存，已扣除10积分，旧稿保留在历史版本中。':'内容已保存到云端。'})}
function confirmRevision(){if(window.confirm('本次 AI 修改成功后扣除 10 积分，确定继续？'))write('REVISE')}
async function loadHistory(){try{versions.value=await request('proposals/'+selected.value!.id+'/versions')}catch(e){message.value=String(e)}}
async function loadOrders(){if(!account.email)return;try{orders.value=await request('payments/orders')}catch(e){message.value=String(e)}}
function restore(content:string){if(dirty.value&&!window.confirm('载入历史版本会覆盖尚未保存的编辑，继续？'))return;draft.value=content;showHistory.value=false;message.value='旧稿已载入，点击“保存修改”创建新版本。'}
function download(){const url=URL.createObjectURL(new Blob([selected.value!.title+'\n\n'+draft.value],{type:'text/plain;charset=utf-8'}));const a=document.createElement('a');a.href=url;a.download=selected.value!.title.replace(/[\\/:*?"<>|]/g,'_').slice(0,80)+'.txt';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000)}
async function downloadWord(){await attempt(async()=>{const {exportDocx}=await import('../exportReport');await exportDocx(selected.value!.title,draft.value)})}
function printReport(){window.print()}
function unload(e:BeforeUnloadEvent){if(!redirecting&&(dirty.value||busy.value)){e.preventDefault();e.returnValue=''}}
onBeforeRouteLeave(()=>canLeave())
onMounted(async()=>{window.addEventListener('beforeunload',unload);try{await attempt(async()=>{await refreshAccount();if(!account.email)return;await load();if(typeof route.query.id==='string'){selected.value=await request('proposals/'+route.query.id);draft.value=selected.value!.content}});if(typeof route.query.order==='string'&&account.email){showOrders.value=true;await refreshOrder(route.query.order)}}finally{initializing=false}})
onUnmounted(()=>window.removeEventListener('beforeunload',unload))
</script>
<style src="../writing.css"></style>
