<template>
  <section class="account-panel panel">
    <h1>{{ registering ? '注册学术平台账号' : adminMode ? '管理员登录' : '用户登录' }}</h1>
    <p v-if="registering" class="intro">使用你的 QQ、163、Gmail 等已有邮箱接收验证码。</p>
    <form @submit.prevent="submit">
      <label for="account-name">{{ adminMode ? '管理员账号' : '邮箱地址' }}</label>
      <input id="account-name" v-model.trim="name" :type="adminMode ? 'text' : 'email'" required autocomplete="username" :placeholder="adminMode ? '请输入管理员账号' : '请输入你自己的邮箱地址'">
      <label for="account-password">{{registering ? '设置网站密码' : '密码'}}</label>
      <input id="account-password" v-model="password" type="password" required :minlength="registering ? 12 : 1" :placeholder="registering ? '至少 12 个字符' : ''" :autocomplete="registering ? 'new-password' : 'current-password'">
      <template v-if="registering">
        <label for="account-code">邮箱验证码</label>
        <div class="code-row">
          <input id="account-code" v-model.trim="code" type="text" inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]{6}" maxlength="6" placeholder="6 位数字" required>
          <button type="button" class="secondary" @click="sendCode" :disabled="busy || sending || countdown>0">{{ sending ? '发送中…' : countdown ? countdown+' 秒后重发' : sent ? '重新发送' : '发送验证码' }}</button>
        </div>
        <p v-if="sent" class="notice" role="status">请查看 {{ sent }} 的收件箱，验证码 10 分钟内有效。</p>
      </template>
      <p v-if="message" role="alert">{{message}}</p>
      <button class="primary" :disabled="busy || sending">{{busy ? '正在提交…' : registering ? '验证并完成注册' : '登录'}}</button>
    </form>
    <router-link v-if="!adminMode" :to="{path:registering?'/login':'/register',query:route.query}">{{ registering ? '已有账号，去登录' : '注册网站账号' }}</router-link>
  </section>
</template>
<script setup lang="ts">
import {computed,ref,watch,onUnmounted} from 'vue'
import {useRouter,useRoute} from 'vue-router'
import {account} from '../account'
const router=useRouter(),route=useRoute()
const registering=computed(()=>route.path==='/register')
const returnTo=computed(()=>{
 const value=route.query.next
 if(typeof value!=='string'||!value.startsWith('/')||value.startsWith('//')||value.includes('\\'))return '/'
 const target=router.resolve(value)
 return ['/workspace','/create','/thesis','/polish','/slides','/library','/tools/word','/tools/materials','/tools/access','/admin','/admin/integrations'].includes(target.path)?target.fullPath:'/'
})
const adminMode=computed(()=>returnTo.value.startsWith('/admin'))
const name=ref(''),password=ref(''),code=ref('')
const sent=ref(''),message=ref(''),busy=ref(false),sending=ref(false),countdown=ref(0)
let timer:ReturnType<typeof setInterval>|undefined
function stopTimer(){clearInterval(timer);countdown.value=0}
onUnmounted(stopTimer)
watch(()=>route.fullPath,()=>{message.value='';password.value='';code.value='';sent.value='';stopTimer()})
watch(name,()=>{sent.value='';code.value='';message.value=''})
async function request(action:string){
  const response=await fetch('/account/'+action,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({email:name.value,password:action==='code'?undefined:password.value,code:action==='register'?code.value:undefined})})
  const data=await response.json().catch(()=>({}))
  if(!response.ok)throw new Error(data.message || (response.status===429?'请求过于频繁，请稍后重试。':'请求失败，请重试。'))
  return data
}
async function sendCode(){
  const field=document.querySelector<HTMLInputElement>('#account-name')
  if(!field?.reportValidity())return
  sending.value=true;message.value=''
  try {
    const result=await request('code')
    sent.value=result.recipient
    code.value=''
    countdown.value=result.retryAfter
    clearInterval(timer)
    timer=setInterval(()=>{if(--countdown.value<=0)stopTimer()},1000)
  }catch(e){message.value=e instanceof Error?e.message:'验证码发送失败。'}finally{sending.value=false}
}
async function submit(){
 busy.value=true;message.value=''
 try {
  const data=await request(registering.value?'register':'login')
  Object.assign(account,data)
  if(adminMode.value&&!account.admin){message.value='此账号没有管理员权限';return}
  const next=returnTo.value
  await router.replace(account.admin&&next==='/'?'/admin':next)
 }catch(e){message.value=e instanceof Error?e.message:'连接失败'}finally{busy.value=false}
}
</script>
<style scoped>
.account-panel{box-sizing:border-box;width:min(460px,calc(100% - 28px));margin:clamp(20px,5vh,64px) auto;padding:clamp(20px,4vw,34px);color:var(--ink);background:var(--paper2);border:2px solid var(--ink);border-radius:22px;box-shadow:0 5px 0 var(--ink)}
h1{margin:0 0 8px;font-size:25px;line-height:1.35}.intro,.hint,.notice{font-size:14px;line-height:1.65;color:#4b627a;margin:0}
form>label,legend{display:block;font-weight:600;font-size:14px;margin:18px 0 7px}
input:not([type=radio]){box-sizing:border-box;width:100%;min-width:0;padding:11px 12px;color:#172c45;font:inherit;background:#fff;border:1.5px solid var(--line2);border-radius:7px}
input:focus-visible,button:focus-visible,a:focus-visible{outline:3px solid #84b6ff;outline-offset:2px}
.name-field,.code-row{display:flex;align-items:center;gap:8px}.name-field span{font-size:15px;color:#3d556e}.code-row input{flex:1;letter-spacing:2px}
fieldset{padding:0;border:0;margin:0 0 10px}fieldset label{display:inline-flex;align-items:center;gap:5px;font-size:14px;margin-right:16px}input[type=radio]{accent-color:#1e60ae}
button{border-radius:7px;font:inherit;font-weight:600;cursor:pointer}.secondary{background:#f2f7ff;color:#174f91;border:1px solid #b4cde9;min-height:43px;padding:0 13px;white-space:nowrap}.primary{display:block;width:100%;margin:22px 0 16px;background:var(--lake);color:white;border:0;padding:12px}
button:disabled{opacity:.65;cursor:default}.notice{margin-top:9px;color:#245d46;overflow-wrap:anywhere}a{color:#165cab}p[role=alert]{color:#a32230;font-size:14px;margin:12px 0 0}
</style>
