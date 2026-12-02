<template>
  <div class="admin-shell">
    <aside class="admin-nav" aria-label="后台管理">
      <h2>后台管理</h2>
      <router-link to="/admin">系统总览</router-link>
      <router-link class="active" to="/admin/integrations" aria-current="page">接入与设置</router-link>
    </aside>
    <section class="admin-main admin-console">
      <header class="admin-view-heading"><h1>接入与设置</h1><button type="button" @click="load" :disabled="busy || saving">刷新</button></header>
      <p v-if="failure" class="admin-feedback admin-error" role="alert">{{ failure }}</p>
      <p v-else-if="busy" role="status">正在读取服务配置和后台设置…</p>
      <template v-if="data">
        <section class="panel">
          <h2>外部服务配置</h2>
          <div class="admin-metrics"><div v-for="item in services" :key="item.label"><span>{{ item.label }}</span><strong>{{ item.configured ? '已配置' : '待配置' }}</strong><small v-if="item.detail">{{ item.detail }}</small></div></div>
          <p class="muted">配置状态来自服务器。调用结果与耗时可在模型调用记录中查看。</p>
          <router-link to="/admin?tab=calls">查看模型调用记录</router-link>
        </section>
        <section class="panel">
          <h2>后台列表</h2>
          <form class="admin-filters" @submit.prevent="save">
            <label>每页显示条数<select v-model.number="pageSize" :disabled="saving"><option :value="10">10</option><option :value="25">25</option><option :value="50">50</option></select></label>
            <button type="submit" :disabled="saving || pageSize === data.settings.page_size">{{ saving ? '保存中…' : '保存设置' }}</button>
          </form>
          <p v-if="notice" class="admin-feedback" role="status">{{ notice }}</p>
        </section>
        <section class="panel">
          <h2>最近 25 条设置修改</h2>
          <div v-if="data.changes.length" class="admin-table-wrap">
            <table class="admin-table">
              <thead><tr><th scope="col">操作者</th><th scope="col">每页条数</th><th scope="col">时间</th></tr></thead>
              <tbody><tr v-for="(change, index) in data.changes" :key="index"><td data-label="操作者">{{ change.actor === 'admin' ? '管理员' : change.actor }}</td><td data-label="每页条数">{{ change.old_page_size }} → {{ change.new_page_size }}</td><td data-label="时间">{{ new Date(change.created_at).toLocaleString('zh-CN', { hour12: false }) }}</td></tr></tbody>
            </table>
          </div>
          <p v-else class="muted">暂无修改记录。</p>
        </section>
      </template>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { request } from '../commerce'
import '../admin.css'

type ModelConfiguration = { configured: boolean; model: string }
type Settings = { page_size: number; version: number }
type Configuration = {
  textModel: ModelConfiguration
  imageModel: ModelConfiguration
  paymentConfigured: boolean
  paymentChannels: string[]
  settings: Settings
  changes: { actor: string; old_page_size: number; new_page_size: number; created_at: string }[]
}

const data = ref<Configuration>(), pageSize = ref(25), busy = ref(false), saving = ref(false), failure = ref(''), notice = ref('')
const services = computed(() => data.value ? [
  { label: '文字模型', configured: data.value.textModel.configured, detail: data.value.textModel.model },
  { label: '图像模型', configured: data.value.imageModel.configured, detail: data.value.imageModel.model },
  { label: '支付网关', configured: data.value.paymentConfigured, detail: data.value.paymentConfigured
    ? data.value.paymentChannels.map(channel => channel === 'alipay' ? '支付宝' : channel === 'wxpay' ? '微信支付' : channel).join('、') : '' },
] : [])

async function load() {
  busy.value = true; failure.value = ''
  try { data.value = await request<Configuration>('admin/configuration'); pageSize.value = data.value.settings.page_size }
  catch (error) { data.value = undefined; failure.value = error instanceof Error ? error.message : '无法读取服务配置' }
  finally { busy.value = false }
}

async function save() {
  if (busy.value || saving.value || !data.value || pageSize.value === data.value.settings.page_size) return
  saving.value = true; failure.value = ''; notice.value = ''
  try {
    const saved = await request<Settings>('admin/settings', { pageSize: pageSize.value, version: data.value.settings.version })
    data.value.settings = saved
    notice.value = '列表设置已保存。'
    await load()
  } catch (error) { failure.value = error instanceof Error ? error.message : '无法保存设置' }
  finally { saving.value = false }
}

onMounted(load)
</script>
