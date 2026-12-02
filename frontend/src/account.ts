import { reactive, ref } from 'vue'
export const account = reactive({email: null as string|null, admin: false})
export const walletBalance = ref<number|null>(null)
export const walletStatus = ref<'idle'|'loading'|'ready'|'error'>('idle')
let accountRequest:Promise<typeof account>|undefined
export async function refreshAccount() {
  if(!accountRequest){
    accountRequest=(async()=>{
      const result=await fetch('/account/me',{cache:'no-store'})
      if(!result.ok)throw new Error('账户服务暂不可用')
      Object.assign(account,await result.json())
      return account
    })().finally(()=>{accountRequest=undefined})
  }
  return accountRequest
}
export async function refreshWallet() {
  const email = account.email
  if (!email) {
    walletBalance.value = null
    walletStatus.value = 'idle'
    return
  }
  walletStatus.value='loading'
  try{
    const response=await fetch('/api/proposals/wallet',{credentials:'same-origin',cache:'no-store'})
    if(!response.ok)throw new Error('积分余额暂不可用')
    const result=await response.json()
    if(!Number.isInteger(result.balance))throw new Error('积分余额暂不可用')
    if(account.email===email){walletBalance.value=result.balance;walletStatus.value='ready'}
  }catch(error){
    if(account.email===email&&walletStatus.value==='loading')walletStatus.value='error'
    throw error
  }
}
