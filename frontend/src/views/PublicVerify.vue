<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { verifyPublicReport } from '@/api/publicVerify'

import { parseNumber } from '@/utils/reportNumber'
const error = ref('')
const route = useRoute()
const router = useRouter()
const reportNo = ref('')
let requestId = 0
const loading = ref(false)
const result = ref(null)
const searched = ref(false)

function resetSearch() {
  ++requestId
  loading.value = false
  if (route.query.reportNo != null) {
    const { reportNo: previous, ...query } = route.query
    router.replace({ path: route.path, query })
  }
  reportNo.value = ''
  error.value = ''
  result.value = null
  searched.value = false
  document.querySelector('.search input')?.focus()
}

const levelText = ['无', '轻微', '一般', '严重']

async function doVerify() {
  if (loading.value) return
  error.value = ''
  const number = parseNumber(reportNo.value)
  if (!number) {
    error.value = '请输入 RP 和 14 位数字，例如 RP20261126350665'
    return
  }
  const request = ++requestId
  result.value = null
  loading.value = true
  searched.value = true
  try {
    const response = await verifyPublicReport(number)
    if (request === requestId) result.value = response
  } catch {
    if (request !== requestId) return
    error.value = '暂时无法完成查询，请检查网络后重试。这不代表报告无效。'
  } finally {
    if (request === requestId) loading.value = false
  }
}

watch(() => route.query.reportNo, value => {
  ++requestId
  loading.value = false
  result.value = null
  searched.value = false
  error.value = ''
  reportNo.value = typeof value === 'string' ? value : ''
  if (Array.isArray(value)) error.value = '链接包含多个报告编号，请只保留一个'
  else if (reportNo.value) doVerify()
}, { immediate: true })
const severity = ref(0)
const defectRows = computed(() => (result.value?.defects || [])
  .filter(item => item.defectLevel >= severity.value)
  .sort((a, b) => b.defectLevel - a.defectLevel || b.deduct - a.deduct))
watch(result, () => { severity.value = 0 })
const fingerprint = ref('')
watch(result, () => { fingerprint.value = '' })
const comparison = computed(() => {
  const text = fingerprint.value.trim().toLowerCase()
  if (!text) return ''
  if (!/^[a-f0-9]{64}$/.test(text)) return '请输入完整的 64 位十六进制指纹'
  return text === result.value?.recordHash?.toLowerCase()
    ? '与本次查询的存证指纹一致' : '指纹不一致，请核对报告编号与版本'
})
const copyStatus = ref('')
watch(result, () => { copyStatus.value = '' })
async function copyLink() {
  const current = result.value
  const url = new URL('/verify', window.location.origin)
  url.searchParams.set('reportNo', current.reportNo)
  try {
    await navigator.clipboard.writeText(url.href)
    if (current === result.value) copyStatus.value = '已复制验真链接'
  } catch {
    if (current === result.value) copyStatus.value = '请手动复制：' + url.href
  }
}
function printVerification() {
  window.print()
}
</script>

<template>
  <div class="verify-page">
    <header class="brand">
      <div class="logo">车况可信存证</div>
      <div class="slogan">二手车检测报告 · 公开验真</div>
    </header>

    <main class="card">
      <h1>报告真伪查询</h1>
      <p class="hint">输入编号或粘贴验真链接，也可扫描报告二维码。链接仅用于提取编号。</p>
      <div class="search" :aria-busy="loading">
        <el-input
          v-model="reportNo"
          size="large"
          placeholder="例如 RP20261126350665"
          :disabled="loading"
          aria-label="报告编号"
          @input="result = null; error = ''"
          clearable
          @keyup.enter="doVerify"
        />
        <el-button type="primary" size="large" :loading="loading" @click="doVerify">立即验真</el-button>
      </div>

      <p v-if="error" role="alert" style="color:#a52c19">{{ error }}</p>
      <template v-if="searched && result">
        <div :class="['result', result.valid ? 'pass' : 'fail']">
          <div class="result-head">
            <span class="badge">{{ result.valid ? '验真通过' : '验真未通过' }}</span>
            <span class="report-no">{{ result.reportNo }}</span>
          </div>
          <p class="message" role="status">{{ result.message }}</p>
          <el-button plain size="small" @click="resetSearch">查询另一份报告</el-button>

          <el-button v-if="result.valid" plain size="small" @click="copyLink">复制验真链接</el-button>
          <p v-if="copyStatus" class="copy-hint" role="status">{{ copyStatus }}</p>

          <p v-if="result.valid" class="print-action">
            <el-button link type="primary" @click="printVerification">打印验真摘要</el-button>
          </p>
          <p class="print-note">核验摘要，仅反映查询时的存证一致性。正式报告请另行下载。</p>
          <div class="summary" v-if="result.totalScore != null">
            <div class="item">
              <span class="label">车况等级</span>
              <span class="value grade">{{ result.grade }}</span>
            </div>
            <div class="item">
              <span class="label">综合得分</span>
              <span class="value">{{ result.totalScore }} 分</span>
            </div>
            <div class="item">
              <span class="label">报告版本</span>
              <span class="value">v{{ result.version }}</span>
            </div>
            <div class="item">
              <span class="label">出具时间</span>
              <span class="value">{{ result.issuedAt }}</span>
            </div>
            <div class="item" v-if="result.brand">
              <span class="label">车辆</span>
              <span class="value">{{ result.brand }} {{ result.model }}</span>
            </div>
            <div class="item" v-if="result.mileage != null">
              <span class="label">表显里程</span>
              <span class="value">{{ result.mileage }} km</span>
            </div>
            <div class="item" v-if="result.plateMasked">
              <span class="label">车牌</span>
              <span class="value">{{ result.plateMasked }}</span>
            </div>
            <div class="item" v-if="result.chainSeq">
              <span class="label">链上序号</span>
              <span class="value">#{{ result.chainSeq }}</span>
            </div>
          </div>

          <div class="hash" v-if="result.recordHash">
            <span class="label">存证指纹</span>
            <code>{{ result.recordHash }}</code>
          </div>

          <details v-if="result.valid && result.recordHash" class="compare">
            <summary>比对已有存证指纹</summary>
            <el-input v-model="fingerprint" aria-label="待比对指纹" placeholder="仅在本页比较，不上传" clearable />
            <p role="status">{{ comparison }}</p>
          </details>

          <div class="diff" v-if="result.diffs && result.diffs.length">
            <div class="diff-title">不一致字段（存储值 → 当前值）</div>
            <el-table :data="result.diffs" size="small">
              <el-table-column prop="field" label="字段" width="110" />
              <el-table-column prop="stored" label="存证时的值" />
              <el-table-column prop="current" label="当前库中的值" />
            </el-table>
          </div>

          <div class="defects" v-if="result.defects && result.defects.length">
            <div class="diff-title">缺陷摘要（{{ defectRows.length }} / {{ result.defects.length }}）</div>
            <label>最低等级
              <select v-model.number="severity" aria-label="最低等级">
                <option :value="0">全部</option><option :value="2">一般及以上</option>
                <option :value="3">严重</option>
              </select>
            </label>
            <el-table :data="defectRows" size="small" empty-text="无符合条件的缺陷">
              <el-table-column prop="itemCode" label="检测项" min-width="88" />
              <el-table-column label="缺陷等级" width="84">
                <template #default="{ row }">{{ levelText[row.defectLevel] }}</template>
              </el-table-column>
              <el-table-column prop="deduct" label="扣分" width="58" />
            </el-table>
          </div>
        </div>
      </template>

      <div class="chain-tip">
        本平台采用中心化哈希链存证：每份报告生成 SHA-256 指纹并与前序记录串联，
        新版核对报告字段、逐项检测记录和附件清单。历史报告按出具时保存的摘要核验。
      </div>
    </main>
  </div>
</template>

<style scoped>
.copy-hint { overflow-wrap: anywhere; font-size: 13px; }
.compare { margin: 12px 0; }
.compare summary { cursor: pointer; padding: 8px 0; }
.defects select { padding: 6px; margin: 4px 0 10px; border: 1px solid #acb9c7; border-radius: 6px; }
.verify-page {
  min-height: 100vh;
  background: radial-gradient(circle at 20% 20%, #1c3d6e 0%, #0d1a2f 55%, #070e1a 100%);
  color: #fff;
  padding: 40px 20px 60px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.brand {
  text-align: center;
  margin-bottom: 28px;
}

.logo {
  font-size: 26px;
  font-weight: 700;
  letter-spacing: 2px;
}

.slogan {
  margin-top: 6px;
  font-size: 13px;
  color: #8fa4c4;
  letter-spacing: 1px;
}

.card {
  width: 100%;
  max-width: 860px;
  background: rgba(255, 255, 255, 0.98);
  color: #1c2740;
  border-radius: 16px;
  padding: 36px 40px;
  box-shadow: 0 24px 60px rgba(0, 0, 0, 0.35);
}

.card h1 {
  margin: 0 0 8px;
  font-size: 22px;
}

.hint {
  margin: 0 0 22px;
  color: #6b7688;
  font-size: 13px;
}

.search {
  display: flex;
  gap: 12px;
}

.result {
  margin-top: 26px;
  border-radius: 12px;
  padding: 20px 22px;
  border: 1px solid #e6ebf3;
  background: #fbfcfe;
}

.result.pass {
  border-color: #b7e7d8;
  background: linear-gradient(180deg, #f2fcf8, #ffffff);
}

.result.fail {
  border-color: #f3c3c3;
  background: linear-gradient(180deg, #fff5f5, #ffffff);
}

.result-head {
  display: flex;
  align-items: center;
  gap: 12px;
}

.badge {
  font-weight: 700;
  font-size: 15px;
}

.pass .badge {
  color: #0f9d76;
}

.fail .badge {
  color: #d64545;
}

.report-no {
  font-family: Consolas, monospace;
  color: #6b7688;
  font-size: 13px;
}

.message {
  margin: 10px 0 16px;
  font-size: 13px;
  color: #47536b;
}

.summary {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 12px 20px;
  margin-bottom: 16px;
}

.summary .item {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.summary .label {
  font-size: 12px;
  color: #98a2b3;
}

.summary .value {
  font-size: 15px;
  font-weight: 600;
}

.grade {
  color: #2f6bff;
  font-size: 22px !important;
}

.hash {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  font-size: 12px;
  color: #6b7688;
  margin-bottom: 16px;
}

.hash code {
  font-family: Consolas, monospace;
  word-break: break-all;
  color: #33405a;
}

.diff,
.defects {
  margin-top: 8px;
}

.diff-title {
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
}

.chain-tip {
  margin-top: 26px;
  font-size: 12px;
  color: #98a2b3;
  line-height: 1.8;
  border-top: 1px dashed #e6ebf3;
  padding-top: 16px;
}

@media (max-width: 640px) {
  .verify-page { padding: 22px 12px; }
  .result { padding: 14px; }
  .result-head, .hash { flex-direction: column; gap: 8px; align-items: flex-start; }
  .report-no, .summary .value { overflow-wrap: anywhere; }
  .summary { grid-template-columns: minmax(0, 1fr); }
  .card { min-width: 0; box-sizing: border-box; }
  .search :deep(.el-button) { min-height: 44px; }

  .card {
    padding: 24px 18px;
  }

  .search {
    flex-direction: column;
  }
}
.print-note { display: none; }
@media print {
  .verify-page, .card, .result { display: block; background: white; color: black; padding: 0; border: 0; box-shadow: none; }
  .search, .hint, .compare, .copy-hint, .print-action, .el-button, .defects, .slogan, .card h1 { display: none !important; }
  .print-note { display: block; }
  .brand { margin-bottom: 8px; }
  .summary { grid-template-columns: 1fr 1fr; }
  .summary .item, .hash { break-inside: avoid; }
}
</style>
