<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { getApproval, listApprovals, approveTask, rejectTask, withdrawTask } from '@/api/approval'

const activeTab = ref('PENDING')
const loading = ref(false)
const rows = ref([])

const tabs = [
  { name: 'PENDING', label: '待审批' },
  { name: 'APPROVED', label: '已通过' },
  { name: 'REJECTED', label: '已驳回' },
  { name: 'CANCELLED', label: '已取消' }
]

let latestRequest = 0

async function load() {
  const requestId = ++latestRequest
  loading.value = true
  try {
    const data = await listApprovals(activeTab.value)
    if (requestId === latestRequest) rows.value = data
  } finally {
    if (requestId === latestRequest) loading.value = false
  }
}

function switchTab(name) {
  rows.value = []
  activeTab.value = name
  load()
}

const auth = useAuthStore()
const visible = ref(false)
const detail = ref(null)
const reading = ref(false)
const deciding = ref(false)
const opinion = ref('')
const selectedId = ref(null)
let detailRequest = 0
const task = computed(() => detail.value?.task)
const pending = computed(() => task.value?.status === 'PENDING')
const correction = computed(() => task.value?.bizType === 'CORRECTION')
const own = computed(() => task.value?.applyUserId === auth.user?.userId)
const byId = computed(() => new Map((detail.value?.items || []).map(item => [item.id, item])))

function amount(cents) {
  return cents == null ? '—' : (cents / 100).toLocaleString('zh-CN')
}
function level(value) {
  return ['无', '轻微', '一般', '严重'][value] ?? '—'
}

async function readDetail(id) {
  const requestId = ++detailRequest
  reading.value = true
  try {
    const data = await getApproval(id)
    if (requestId === detailRequest) detail.value = data
  } finally {
    if (requestId === detailRequest) reading.value = false
  }
}

function openReview(row) {
  selectedId.value = row.id
  detail.value = null
  opinion.value = ''
  visible.value = true
  readDetail(row.id)
}

async function decide(pass) {
  if (!pending.value || own.value || deciding.value) return
  const reason = opinion.value.trim()
  if (!pass && !reason) {
    ElMessage.warning('请填写具体原因，便于申请人补充或修改')
    return
  }
  const id = task.value.id
  const action = pass ? (correction.value ? '批准更正并生成新版本' : '通过并出具报告')
    : (correction.value ? '驳回更正申请' : '退回检测师补充')
  deciding.value = true
  try {
    try {
      await ElMessageBox.confirm(action + '？', task.value.reportNo, { confirmButtonText: '确认', cancelButtonText: '取消' })
    } catch {
      return
    }
    try {
      await (pass ? approveTask(id, reason) : rejectTask(id, reason))
      ElMessage.success(pass ? (correction.value ? '更正已通过，新版本已出具' : '报告已出具并存证')
        : (correction.value ? '更正已驳回，原报告继续生效' : '已退回，检测师可按意见补充'))
      visible.value = false
    } finally {
      await Promise.all([load(), ...(visible.value ? [readDetail(id)] : [])])
    }
  } finally {
    deciding.value = false
  }
}

async function withdraw() {
  if (!pending.value || !own.value || correction.value || deciding.value) return
  const id = task.value.id
  deciding.value = true
  try {
    try {
      await ElMessageBox.confirm('撤回后，检测师可用原检测结果重新提交报告。', '撤回报告申请',
        { confirmButtonText: '确认撤回', cancelButtonText: '取消' })
    } catch {
      return
    }
    await withdrawTask(id)
    visible.value = false
    ElMessage.success('已撤回，检测单回到待出报告')
    await load()
  } finally {
    deciding.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="tabs">
      <el-radio-group v-model="activeTab" @change="switchTab">
        <el-radio-button v-for="tab in tabs" :key="tab.name" :value="tab.name">{{ tab.label }}</el-radio-button>
      </el-radio-group>
      <el-button plain @click="load">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" stripe empty-text="暂无审批任务">
      <el-table-column prop="orderNo" label="检测单号" width="170" />
      <el-table-column label="类型" width="100">
        <template #default="{ row }">
          <el-tag size="small" :type="row.bizType === 'CORRECTION' ? 'warning' : 'primary'">
            {{ row.bizType === 'CORRECTION' ? '报告更正' : '报告复核' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="车辆" min-width="180">
        <template #default="{ row }">
          <div>{{ row.brand }} {{ row.model }}</div>
          <div class="sub-text">{{ row.plateNo || '-' }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="reportNo" label="报告编号" width="165" />
      <el-table-column label="评分" width="110">
        <template #default="{ row }">
          <span v-if="row.totalScore != null">{{ row.totalScore }} 分 / {{ row.grade }}</span>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column prop="applyName" label="申请人" width="100" />
      <el-table-column prop="applyTime" label="申请时间" width="170" />
      <el-table-column prop="statusLabel" label="状态" width="90" />
      <el-table-column v-if="activeTab !== 'PENDING'" prop="approveName" label="审批人" width="95" />
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openReview(row)">
            {{ row.status === 'PENDING' && row.applyUserId !== auth.user?.userId ? '查看并复核' : '查看详情' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-drawer v-model="visible" :title="correction ? '报告更正复核' : '报告复核'" size="min(860px, 100%)"
      :close-on-click-modal="!deciding" :close-on-press-escape="!deciding" :show-close="!deciding">
      <div v-loading="reading" class="review">
        <template v-if="detail">
          <h3>{{ task.reportNo }} <el-tag size="small">{{ task.statusLabel }}</el-tag></h3>
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="车辆">{{ task.brand }} {{ task.model }} {{ task.plateNo }}</el-descriptions-item>
            <el-descriptions-item label="检测单">{{ task.orderNo }}</el-descriptions-item>
            <el-descriptions-item label="申请人">{{ task.applyName }}</el-descriptions-item>
            <el-descriptions-item label="申请时间">{{ task.applyTime }}</el-descriptions-item>
            <el-descriptions-item label="申请原因" :span="2">{{ task.applyReason || '未填写' }}</el-descriptions-item>
          </el-descriptions>

          <h4>{{ correction ? '更正前后估价' : '评分与估价' }}</h4>
          <p>{{ correction ? '原报告' : '申请报告' }} · {{ task.totalScore }} 分（{{ task.grade }} 级），
            {{ amount(task.priceLow) }} ～ {{ amount(task.priceHigh) }} 元</p>
          <p v-if="detail.proposed">申请值 · {{ detail.proposed.totalScore }} 分（{{ detail.proposed.grade }} 级），
            {{ amount(detail.proposed.priceLow) }} ～ {{ amount(detail.proposed.priceHigh) }} 元</p>
          <p v-else-if="correction" class="sub-text">缺少原始检测明细，无法复算申请估价。</p>
          <p class="sub-text">基准价 120,000 元乘以综合得分率，上下浮动 8%，区间两端向下取整到 10 元。</p>

          <h4>{{ correction ? '申请更正的检测项' : '逐项检测记录' }}</h4>
          <el-table v-if="correction" :data="detail.changes" border size="small">
            <el-table-column label="检测项" min-width="130">
              <template #default="{ row }">{{ byId.get(row.itemId)?.itemName || '检测项 #' + row.itemId }}</template>
            </el-table-column>
            <el-table-column label="原记录" min-width="200">
              <template #default="{ row }">
                <template v-if="byId.has(row.itemId)">
                  {{ byId.get(row.itemId).score }} 分 · 缺陷{{ level(byId.get(row.itemId).defectLevel) }}
                  <div>{{ byId.get(row.itemId).remark || '无备注' }}</div>
                </template>
                <span v-else>历史申请未保存原始明细</span>
              </template>
            </el-table-column>
            <el-table-column label="申请值" min-width="200">
              <template #default="{ row }">
                {{ row.score ?? byId.get(row.itemId)?.score ?? '—' }} 分 · 缺陷{{ level(row.defectLevel ?? byId.get(row.itemId)?.defectLevel) }}
                <div>{{ (row.remark ?? byId.get(row.itemId)?.remark) || '无备注' }}</div>
              </template>
            </el-table-column>
          </el-table>
          <el-table v-else :data="detail.items" size="small" border empty-text="历史任务未保存逐项明细">
            <el-table-column prop="itemName" label="检测项" min-width="140" />
            <el-table-column prop="score" label="评分" width="70" />
            <el-table-column label="缺陷" width="80"><template #default="{ row }">{{ level(row.defectLevel) }}</template></el-table-column>
            <el-table-column prop="remark" label="检测备注" min-width="180" />
          </el-table>

          <h4>检测附件（{{ detail.attachments.length }}）</h4>
          <div v-if="detail.attachments.length" class="files">
            <div v-for="file in detail.attachments" :key="file.id" class="file">
              <el-image v-if="file.thumbUrl" :src="file.thumbUrl" fit="cover"
                :preview-src-list="[file.originUrl || file.thumbUrl]" preview-teleported />
              <el-link v-if="file.originUrl" :href="file.originUrl" target="_blank" rel="noopener">{{ file.fileName }}</el-link>
              <span v-else>{{ file.fileName }} · {{ file.status === 'FAILED' ? '处理失败' : '暂不可预览' }}</span>
              <small>{{ byId.get(file.itemId)?.itemName || (file.itemId ? '检测项 #' + file.itemId : '整车附件') }}</small>
            </div>
          </div>
          <p v-else class="sub-text">此次申请没有检测附件。</p>

          <h4>复核意见</h4>
          <el-alert v-if="pending && own" :title="correction ? '本人提交的更正申请，等待其他运营员或管理员复核。' : '可撤回本人提交的首次报告，由检测师重新提交。'" type="info" :closable="false" />
          <el-input v-else-if="pending" v-model="opinion" type="textarea" :rows="3" maxlength="500" show-word-limit
            :disabled="deciding" placeholder="退回或驳回时，请说明需要补充的检测项或材料。" />
          <template v-else>
            <p>{{ task.opinion || '未填写意见' }}</p>
            <p class="sub-text">{{ task.approveName || '—' }} · {{ task.approveTime || '—' }}</p>
          </template>
        </template>
        <el-button v-else-if="!reading" @click="readDetail(selectedId)">重新加载审批材料</el-button>
      </div>
      <template #footer>
        <el-button :disabled="deciding" @click="visible = false">关闭</el-button>
        <el-button v-if="pending && own && !correction" type="warning" plain :disabled="deciding || reading" @click="withdraw">撤回报告申请</el-button>
        <template v-if="pending && !own">
          <el-button type="danger" plain :disabled="deciding || reading" @click="decide(false)">{{ correction ? '驳回更正' : '退回补充' }}</el-button>
          <el-button type="primary" :disabled="deciding || reading" @click="decide(true)">{{ correction ? '批准更正' : '通过并出具报告' }}</el-button>
        </template>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.tabs {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.sub-text {
  color: #98a2b3;
  font-size: 12px;
}
.review { min-height: 160px; }
.review h3 { margin: 0 0 14px; }
.review h4 { margin: 24px 0 8px; }
.review p { margin: 6px 0; }
.files { display: flex; flex-wrap: wrap; gap: 12px; }
.file { width: 150px; display: grid; gap: 4px; overflow-wrap: anywhere; }
.file .el-image { width: 150px; height: 100px; }
.file small { color: #667085; }
</style>
