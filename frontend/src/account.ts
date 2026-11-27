import { reactive } from 'vue'
export const account = reactive({email: null as string|null, admin: false})
export async function refreshAccount() {
  const result = await fetch('/account/me', {cache:'no-store'})
  if (!result.ok) throw new Error('账户服务暂不可用')
  Object.assign(account, await result.json())
  return account
}
