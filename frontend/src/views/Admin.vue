<template>
  <div class="admin-shell">
    <aside class="admin-nav" aria-label="后台管理">
      <h2>后台管理</h2>
      <a v-for="tab in tabs" :key="tab.id" :href="`?tab=${tab.id}`" :class="{active: section === tab.id}"
        :aria-current="section === tab.id ? 'page' : undefined" @click.prevent="selectTab(tab.id)">{{ tab.label }}</a>
      <router-link to="/admin/integrations">接入与设置</router-link>
    </aside>

    <section class="admin-main admin-console">
      <header class="admin-view-heading"><h1>{{ heading }}</h1><button type="button" @click="load" :disabled="loading">刷新</button></header>
      <p v-if="failure" role="alert" class="admin-feedback admin-error">{{ failure }}</p>
      <p v-else-if="loading" role="status">正在读取管理数据…</p>

      <template v-if="section === 'overview' && statistics">
        <section class="panel">
          <h2>累计统计</h2>
          <div class="admin-metrics"><div v-for="metric in totals" :key="metric.key"><span>{{ metric.label }}</span><strong>{{ statistics.allTime[metric.key] }}</strong></div></div>
        </section>
        <section class="panel">
          <h2>过去 7 天</h2>
          <div class="admin-metrics"><div v-for="metric in recent" :key="metric.key"><span>{{ metric.label }}</span><strong>{{ statistics.lastSevenDays[metric.key] }}</strong></div></div>
          <p class="muted">文字模型调用数从运行记录启用时起统计。读取时间 {{ date(statistics.measuredAt) }}</p>
        </section>
      </template>

      <template v-if="section !== 'overview'">
        <section class="panel admin-data-panel">
          <form class="admin-filters" @submit.prevent="search">
            <label>搜索<input v-model="searchText" type="search" maxlength="120" :placeholder="activeTab?.search"></label>
            <button type="submit" :disabled="loading">搜索</button>
          </form>
          <p v-if="section === 'users'" class="muted">此列表显示通过邮箱注册的普通账号。管理员账号由服务器单独配置。</p>
          <p v-if="section === 'jobs'" class="muted">查看开题、章节建议、润色、演示和讲稿的进度及耗时。</p>
          <p v-if="section === 'calls'" class="muted">记录文字模型调用的结果与耗时。图像模型配置可在“接入与设置”查看。</p>

          <template v-if="result">
            <div v-if="result.rows.length" class="admin-table-wrap">
              <table class="admin-table">
                <thead><tr><th v-for="column in columns" :key="column.key" scope="col">{{ column.label }}</th><th v-if="section === 'users'" scope="col">操作</th></tr></thead>
                <tbody><tr v-for="(row, index) in result.rows" :key="`${row.kind ?? section}:${row.id ?? row.owner ?? index}`">
                  <td v-for="column in columns" :key="column.key" :data-label="column.label">{{ column.format ? column.format(row[column.key], row) : cell(row[column.key]) }}</td>
                  <td v-if="section === 'users'" data-label="操作"><button type="button" @click="openGrant(row)">发放积分</button></td>
                </tr></tbody>
              </table>
            </div>
            <p v-else class="muted">{{ activeSearch ? '没有匹配的记录。' : '暂无记录。' }}</p>
            <div class="admin-pagination">
              <button type="button" @click="changePage(-1)" :disabled="loading || page <= 1">上一页</button>
              <span>第 {{ page }} 页</span>
              <button type="button" @click="changePage(1)" :disabled="loading || !result.hasMore">下一页</button>
            </div>
          </template>
        </section>
      </template>

      <p v-if="notice" role="status" class="admin-feedback">{{ notice }}</p>
      <dialog ref="grantDialog" class="admin-grant" @close="selectedUser = null" @cancel.prevent="closeGrant">
        <form v-if="selectedUser" @submit.prevent="grantCredits">
          <div class="admin-view-heading"><h2>发放积分</h2><button type="button" @click="closeGrant" :disabled="granting">关闭</button></div>
          <p>{{ selectedUser.email }} · 当前 {{ selectedUser.balance }} 积分</p>
          <label>增加积分<input v-model.number="amount" type="number" min="1" max="100000" step="1" required :disabled="granting"></label>
          <label>调整原因<textarea v-model.trim="reason" maxlength="300" rows="3" required :disabled="granting"></textarea></label>
          <p v-if="grantError" role="alert" class="admin-feedback admin-error">{{ grantError }}</p>
          <button type="submit" :disabled="granting">{{ granting ? '提交中…' : '确认发放' }}</button>
        </form>
      </dialog>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { request } from '../commerce'
import '../admin.css'

type Cell = string | number | boolean | null | undefined
type Row = Record<string, Cell>
type Column = { key: string; label: string; format?: (value: Cell, row: Row) => string }
type Page = { rows: Row[]; hasMore: boolean }
type Statistics = { allTime: Record<string, number>; lastSevenDays: Record<string, number>; measuredAt: string }

const tabs = [
  { id: 'overview', label: '系统总览', search: '' },
  { id: 'users', label: '用户管理', search: '邮箱或用户编号' },
  { id: 'projects', label: '写作与演示项目', search: '题名、项目编号或邮箱' },
  { id: 'orders', label: '支付订单', search: '订单编号、用户编号或邮箱' },
  { id: 'ledger', label: '积分流水', search: '流水编号、用户编号或邮箱' },
  { id: 'jobs', label: '生成任务', search: '任务编号或报告编号' },
  { id: 'calls', label: '模型调用', search: '模型、任务类型或状态' },
] as const
type Section = typeof tabs[number]['id']

const totals = [
  { key: 'users', label: '注册用户' }, { key: 'proposals', label: '开题报告' },
  { key: 'theses', label: '论文项目' }, { key: 'presentations', label: '演示项目' },
  { key: 'orders', label: '支付订单' }, { key: 'paid_orders', label: '已支付订单' },
  { key: 'generated_reports', label: '初稿生成记录' },
]
const recent = [
  { key: 'users', label: '新注册用户' }, { key: 'paid_orders', label: '已支付订单' },
  { key: 'model_calls', label: '文字模型调用' }, { key: 'failed_model_calls', label: '文字模型调用失败' },
]

function cell(value: Cell) { return value == null || value === '' ? '—' : String(value) }
function date(value: Cell) {
  if (!value) return '—'
  const parsed = new Date(String(value))
  return Number.isNaN(parsed.getTime()) ? cell(value) : parsed.toLocaleString('zh-CN', { hour12: false })
}
const labels: Record<string, string> = {
  PROPOSAL: '开题报告', THESIS: '论文', PRESENTATION: '演示', CREDITS: '积分充值', GENERATE: '初稿生成',
  REVISE: '全文修改', REVISE_SELECTION: '片段修改', PROPOSAL_DRAFT: '开题报告生成', PROPOSAL_REVISION: '开题报告修改',
  POLISH: '润色', DRAFT: '草稿', SPEECH: '答辩演讲稿', SLIDES: '演示生成', WRITING: '写作', PURCHASED: '已购买', GENERATED: '已生成',
  PAID: '已支付', PENDING: '待支付', QUEUED: '排队中', RUNNING: '处理中', SUCCEEDED: '成功', FAILED: '失败',
  RATE_LIMITED: '服务限流', UPSTREAM_FAILURE: '上游服务异常', NOT_CONFIGURED: '服务未配置', INTERNAL_ERROR: '内部错误',
  alipay: '支付宝', wxpay: '微信支付', admin: '管理员',
}
const describe = (value: Cell) => labels[String(value)] ?? cell(value)
const duration = (value: Cell) => value == null ? '—' : `${value} ms`
const accountName = (email: Cell, row: Row) => cell(email ?? row.owner)
const columnsFor: Record<Exclude<Section, 'overview'>, Column[]> = {
  users: [{ key: 'owner', label: '编号' }, { key: 'email', label: '邮箱' }, { key: 'account', label: '角色与状态', format: () => '普通用户 · 已注册' }, { key: 'balance', label: '积分' }, { key: 'created_at', label: '注册时间', format: date }],
  projects: [{ key: 'id', label: '编号' }, { key: 'title', label: '题名' }, { key: 'kind', label: '类型', format: describe }, { key: 'email', label: '账号', format: accountName }, { key: 'status', label: '状态', format: describe }, { key: 'updated_at', label: '更新时间', format: date }],
  orders: [{ key: 'id', label: '订单号' }, { key: 'email', label: '账号', format: accountName }, { key: 'kind', label: '用途', format: describe }, { key: 'amount_fen', label: '金额', format: value => `¥${(Number(value) / 100).toFixed(2)}` }, { key: 'status', label: '状态', format: describe }, { key: 'pay_type', label: '渠道', format: describe }, { key: 'created_at', label: '下单时间', format: date }, { key: 'paid_at', label: '支付时间', format: date }],
  ledger: [{ key: 'email', label: '账号', format: accountName }, { key: 'delta', label: '积分变化' }, { key: 'reason', label: '原因' }, { key: 'actor', label: '操作者', format: describe }, { key: 'created_at', label: '时间', format: date }, { key: 'id', label: '流水号' }],
  jobs: [{ key: 'id', label: '任务号' }, { key: 'proposal_id', label: '报告编号' }, { key: 'operation', label: '操作', format: describe }, { key: 'status', label: '状态', format: describe }, { key: 'error_message', label: '失败原因' }, { key: 'duration_ms', label: '耗时', format: duration }, { key: 'points', label: '所需积分' }, { key: 'retryable', label: '允许重试', format: (value, row) => row.status === 'FAILED' ? value === true || value === 1 ? '是' : '否' : '—' }, { key: 'created_at', label: '提交时间', format: date }],
  calls: [{ key: 'model', label: '模型' }, { key: 'operation', label: '操作', format: describe }, { key: 'status', label: '结果', format: describe }, { key: 'error_code', label: '失败类别', format: describe }, { key: 'duration_ms', label: '耗时', format: duration }, { key: 'created_at', label: '记录时间', format: date }],
}

const route = useRoute(), router = useRouter()
const activeTab = computed(() => tabs.find(tab => tab.id === route.query.tab))
const section = computed<Section>(() => activeTab.value?.id ?? 'overview')
const heading = computed(() => activeTab.value?.label ?? '系统总览')
const columns = computed(() => section.value === 'overview' ? [] : columnsFor[section.value])
const failure = ref(''), notice = ref(''), loading = ref(false)
const searchText = ref(''), activeSearch = ref(''), page = ref(1)
const statistics = ref<Statistics>(), result = ref<Page>()
let loadVersion = 0

function selectTab(tab: Section) { void router.replace({ path: '/admin', query: tab === 'overview' ? {} : { tab } }) }
async function load() {
  const version = ++loadVersion
  const current = section.value
  loading.value = true
  failure.value = ''
  result.value = undefined
  statistics.value = undefined
  try {
    if (current === 'overview') {
      const data = await request<Statistics>('admin/overview')
      if (version === loadVersion) statistics.value = data
    } else {
      const query = new URLSearchParams({ page: String(page.value), search: activeSearch.value })
      const data = await request<Page>(`admin/lists/${current}?${query}`)
      if (version === loadVersion) result.value = data
    }
  } catch (error) {
    if (version === loadVersion) failure.value = error instanceof Error ? error.message : '读取管理数据失败'
  } finally {
    if (version === loadVersion) loading.value = false
  }
}
function search() { activeSearch.value = searchText.value.trim(); page.value = 1; void load() }
function changePage(direction: number) { page.value += direction; void load() }
watch(section, () => { searchText.value = ''; activeSearch.value = ''; page.value = 1; void load() }, { immediate: true })

const grantDialog = ref<HTMLDialogElement>()
const selectedUser = ref<Row | null>(null), amount = ref<number | ''>(''), reason = ref(''), grantError = ref(''), granting = ref(false)
const grantRequest = ref<{ id: string; fingerprint: string } | null>(null)
async function openGrant(user: Row) {
  selectedUser.value = user; amount.value = ''; reason.value = ''; grantError.value = ''; grantRequest.value = null
  await nextTick()
  grantDialog.value?.showModal()
}
function closeGrant() { if (!granting.value) grantDialog.value?.close() }
async function grantCredits() {
  const user = selectedUser.value
  if (!user || granting.value || !reason.value || typeof amount.value !== 'number') return
  const work = { owner: String(user.owner), points: amount.value, reason: reason.value }
  const fingerprint = JSON.stringify(work)
  if (grantRequest.value?.fingerprint !== fingerprint) grantRequest.value = { id: crypto.randomUUID(), fingerprint }
  granting.value = true; grantError.value = ''
  try {
    await request('admin/credits/grant', { ...work, requestId: grantRequest.value.id })
    notice.value = `已为 ${user.email} 发放 ${work.points} 积分。`
    grantDialog.value?.close()
    await load()
  } catch (error) {
    grantError.value = error instanceof Error ? error.message : '发放失败，请使用相同信息重试'
  } finally { granting.value = false }
}
</script>
