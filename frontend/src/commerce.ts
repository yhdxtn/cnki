export type Proposal={id:string;title:string;language:'ZH'|'EN';discipline:string;degree:string;target_words:number;brief:string;sources:string;content:string;purchased:boolean;version:number;price_fen:number;updated_at:string}
export async function request<T=any>(path:string,body?:unknown):Promise<T>{
 const r=await fetch('/api/'+path,{credentials:'same-origin',cache:'no-store',method:body===undefined?'GET':'POST',headers:body===undefined?{}:{'Content-Type':'application/json'},body:body===undefined?undefined:JSON.stringify(body)})
 const data=await r.json().catch(()=>({}))
 if(!r.ok)throw new Error(r.status===401?'请登录后继续':data.message||'操作未完成，请稍后重试')
 return data
}
