import { reactive, ref } from 'vue'
export const account = reactive({email: null as string|null, admin: false})
export const walletBalance = ref<number|null>(null)
export async function refreshAccount() {
  const result = await fetch('/account/me', {cache:'no-store'})
  if (!result.ok) throw new Error('账户服务暂不可用')
  Object.assign(account, await result.json())
  return account
}
export async function refreshWallet() {
  const email = account.email
  if (!email) {
    walletBalance.value = null
    return
  }
  const response = await fetch('/api/proposals/wallet', {credentials:'same-origin', cache:'no-store'})
  if (!response.ok) throw new Error('积分余额暂不可用')
  const result = await response.json()
  if (account.email === email) walletBalance.value = Number(result.balance)
}
