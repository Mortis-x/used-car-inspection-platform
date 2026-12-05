<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { getMarketReports } from '@/api/report'

const router = useRouter()
const loading = ref(false)
const rows = ref([])
const keyword = ref('')
const grade = ref('')

const gradeType = { S: 'success', A: 'primary', B: 'warning', C: 'danger', D: 'info' }

let requestId = 0
const failed = ref(false)
async function load() {
  const ticket = ++requestId
  failed.value = false
  loading.value = true
  try {
    const data = await getMarketReports({ keyword: keyword.value.trim(), grade: grade.value })
    if (ticket === requestId) rows.value = data
  } catch {
    if (ticket === requestId) {
      failed.value = true
      rows.value = []
    }
  } finally {
    if (ticket === requestId) loading.value = false
  }
}

function reset() {
  maxMileage.value = null
  keyword.value = ''
  grade.value = ''
  load()
}

function wan(cents) {
  if (cents == null) return '-'
  return (cents / 100 / 10000).toFixed(1) + ' 万'
}

function openReport(row) {
  router.push(`/reports/${row.reportNo}`)
}

function openVerify(row) {
  window.open(`/verify?reportNo=${row.reportNo}`, '_blank')
}

onMounted(load)
const maxMileage = ref(null)
const filtered = computed(() => rows.value.filter(row =>
  maxMileage.value == null || (row.mileage != null && row.mileage <= maxMileage.value)))
const page = ref(1)
const pageSize = ref(10)
const sort = ref({})
const pageRows = computed(() => {
  const sorted = [...filtered.value]
  const { prop, order } = sort.value
  if (order) sorted.sort((a,b) => {
    if (a[prop] == null || b[prop] == null) return Number(a[prop] == null) - Number(b[prop] == null)
    const diff = a[prop] < b[prop] ? -1 : a[prop] > b[prop] ? 1 : 0
    return (order === 'ascending' ? diff : -diff) || a.reportNo.localeCompare(b.reportNo)
  })
  const start = (page.value - 1) * pageSize.value
  return sorted.slice(start, start + pageSize.value)
})
watch([filtered, pageSize, sort], () => { page.value = 1 })
</script>

<template>
  <div class="page-card">
    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="keyword"
          placeholder="报告编号 / 品牌 / 车型 / 车牌"
          clearable
          style="width: 220px"
          @keyup.enter="load"
        />
        <el-select v-model="grade" placeholder="全部等级" clearable style="width: 130px" @change="load">
          <el-option v-for="item in ['S', 'A', 'B', 'C', 'D']" :key="item" :label="item + ' 级'" :value="item" />
        </el-select>
        <el-input-number v-model="maxMileage" :min="0" :precision="0" :controls="false"
          placeholder="里程上限 (km)" aria-label="里程上限" style="width:145px" />
        <el-button type="primary" @click="load">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>
      <div class="hint">符合条件 {{ filtered.length }} / {{ rows.length }} 份</div>
    </div>

    <el-alert v-if="failed" type="warning" :closable="false">
      报告暂时无法加载。<el-button link @click="load">重新加载</el-button>
    </el-alert>
    <el-table v-else v-loading="loading" :data="pageRows" @sort-change="sort = $event" stripe empty-text="暂无已生效报告">
      <el-table-column label="车辆" min-width="190">
        <template #default="{ row }">
          <div class="vehicle">{{ row.brand }} {{ row.model }}</div>
          <div class="sub-text">{{ row.plateNo || '未上牌' }} · {{ row.mileage == null ? "里程未知" : row.mileage + " km" }}</div>
        </template>
      </el-table-column>
      <el-table-column label="车况等级" width="110">
        <template #default="{ row }">
          <el-tag :type="gradeType[row.grade] || 'info'" effect="dark" size="small">{{ row.grade }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="totalScore" label="综合得分" width="120" sortable="custom" />
      <el-table-column label="估价区间" width="170">
        <template #default="{ row }">{{ wan(row.priceLow) }} ~ {{ wan(row.priceHigh) }}</template>
      </el-table-column>
      <el-table-column prop="reportNo" label="报告编号" width="180" />
      <el-table-column prop="version" label="版本" width="70">
        <template #default="{ row }">v{{ row.version }}</template>
      </el-table-column>
      <el-table-column prop="issuedAt" sortable="custom" label="出具时间" width="170" />
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openReport(row)">查看报告</el-button>
          <el-button link @click="openVerify(row)">公开验真</el-button>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination v-if="filtered.length > 10" v-model:current-page="page"
      v-model:page-size="pageSize" :page-sizes="[10,20,50]" :total="filtered.length"
      layout="total, sizes, prev, pager, next" />
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
  flex-wrap: wrap;
  gap: 10px;
}

.filters {
  flex-wrap: wrap;
  display: flex;
  gap: 10px;
  align-items: center;
}

.hint {
  font-size: 12px;
  color: #98a2b3;
}

.vehicle {
  font-weight: 600;
}

.sub-text {
  color: #98a2b3;
  font-size: 12px;
  margin-top: 2px;
}
</style>
