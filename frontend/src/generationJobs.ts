import {computed,onScopeDispose,ref,shallowRef,watch,type Ref} from 'vue'
import {account} from './account'
import {ApiRequestError,request} from './commerce'

export type GenerationKind='slides'|'speech'|'polish'|'thesis'
type JobStatus='QUEUED'|'RUNNING'|'SUCCEEDED'|'FAILED'
export type GenerationJob<Result>={id:string;kind:GenerationKind;context:string;status:JobStatus;retryable:boolean;error?:string;result?:Result}

export function useGenerationJob<Input,Result>(kind:GenerationKind,context:Ref<string>){
  const job=shallowRef<GenerationJob<Result>|null>(null)
  const error=ref(''),sending=ref(false)
  const pending=computed(()=>sending.value||job.value?.status==='QUEUED'||job.value?.status==='RUNNING')
  let timer:ReturnType<typeof setTimeout>|undefined
  let sequence=0,reading=false
  let previous:{fingerprint:string;id:string}|undefined

  function report(cause:unknown){
    error.value=cause instanceof Error?cause.message:'暂时无法读取任务，请重试'
  }
  function poll(){
    clearTimeout(timer)
    if(!account.email||!job.value||!['QUEUED','RUNNING'].includes(job.value.status))return
    timer=setTimeout(check,2000)
  }
  async function check(){
    const current=job.value
    if(!current||reading)return
    const generation=sequence
    reading=true
    try{
      const next=await request<GenerationJob<Result>>('generation-jobs/'+current.id)
      if(sequence===generation&&job.value?.id===current.id){job.value=next;error.value=''}
    }catch(cause){
      if(sequence===generation){
        report(cause)
        if(cause instanceof ApiRequestError&&cause.status===401)job.value=null
      }
    }finally{reading=false;poll()}
  }
  async function restore(){
    if(!account.email||!context.value)return
    const generation=sequence
    try{
      const query=new URLSearchParams({kind,context:context.value})
      const latest=await request<GenerationJob<Result>>('generation-jobs/latest?'+query)
      if(sequence===generation&&latest?.id){job.value=latest;poll()}
    }catch(cause){if(sequence===generation)report(cause)}
  }
  async function start(input:Input){
    if(!account.email||pending.value)return
    const generation=++sequence
    clearTimeout(timer);error.value='';sending.value=true
    const payload={context:context.value,input}
    const fingerprint=JSON.stringify(payload)
    if(previous?.fingerprint!==fingerprint)previous={fingerprint,id:crypto.randomUUID()}
    try{
      const next=await request<GenerationJob<Result>>('generation-jobs/'+kind,{id:previous.id,...payload})
      if(sequence===generation){job.value=next;previous=undefined;poll()}
    }catch(cause){
      if(sequence===generation){
        report(cause)
        if(cause instanceof ApiRequestError&&cause.status===409)await restore()
      }
    }finally{if(sequence===generation)sending.value=false}
  }
  async function retry(){
    if(!job.value?.retryable||pending.value)return
    const generation=++sequence
    sending.value=true;error.value=''
    try{
      const next=await request<GenerationJob<Result>>('generation-jobs/'+job.value.id+'/retry',{})
      if(sequence===generation){job.value=next;poll()}
    }catch(cause){if(sequence===generation)report(cause)}
    finally{if(sequence===generation)sending.value=false}
  }
  watch([context,()=>account.email],()=>{
    sequence++;clearTimeout(timer);job.value=null;error.value='';sending.value=false;previous=undefined
    void restore()
  },{immediate:true})
  onScopeDispose(()=>{sequence++;clearTimeout(timer)})
  return {job,pending,error,start,retry,check}
}
