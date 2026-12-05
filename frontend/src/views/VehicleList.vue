<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import {
  listVehicles, createVehicle, updateVehicle,
  listMaintenance, addMaintenance, updateMaintenance, importVehicles, setVehicleEnabled
} from '@/api/vehicle'
import { listInspections } from '@/api/inspection'

const auth = useAuthStore()

const loading = ref(false)
const rows = ref([])
const total = ref(0)
const query = reactive({ keyword: '', enabled: undefined, page: 1, size: 10 })
const importing = ref(false)
const importInput = ref()

const canEdit = computed(() => ['DEALER', 'INSPECTOR', 'OPERATOR', 'ADMIN'].includes(auth.role))
const canAddMaintenance = computed(() => ['INSPECTOR', 'OPERATOR', 'ADMIN'].includes(auth.role)
  || (auth.role === 'DEALER' && detail.value?.dealerId === auth.user?.userId))

const dialogVisible = ref(false)
const editingId = ref(null)
const formRef = ref()
const form = reactive({
  vin: '', plateNo: '', brand: '', model: '', color: '',
  firstRegDate: '', mileage: 0, transferCount: 0
})
const rules = {
  vin: [{ required: true, message: '请输入 VIN', trigger: 'blur' }],
  brand: [{ required: true, message: '请输入品牌', trigger: 'blur' }],
  model: [{ required: true, message: '请输入车型', trigger: 'blur' }],
  mileage: [{ required: true, message: '请输入表显里程', trigger: 'blur' }]
}

const detailVisible = ref(false)
const detail = ref(null)
const maintenance = ref([])
const orders = ref([])

const maintenanceVisible = ref(false)
const editingMaintenanceId = ref(null)
const savingMaintenance = ref(false)
const maintenanceForm = reactive({
  recordType: 'MAINTAIN', recordDate: '', mileage: null, provider: '', content: '', amount: null
})

async function load() {
  loading.value = true
  try {
    const data = await listVehicles({ ...query, enabled: query.enabled === 'sold' ? undefined : query.enabled,
      sold: query.enabled === 'sold' ? true : undefined })
    rows.value = data.records
    total.value = data.total
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    vin: '', plateNo: '', brand: '', model: '', color: '',
    firstRegDate: '', mileage: 0, transferCount: 0
  })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    vin: row.vin, plateNo: row.plateNo, brand: row.brand, model: row.model,
    color: row.color, firstRegDate: row.firstRegDate, mileage: row.mileage,
    transferCount: row.transferCount
  })
  dialogVisible.value = true
}

async function save() {
  await formRef.value.validate()
  if (editingId.value) {
    await updateVehicle(editingId.value, form)
  } else {
    await createVehicle(form)
  }
  ElMessage.success('保存成功')
  dialogVisible.value = false
  load()
}

async function openDetail(row) {
  detail.value = row
  detailVisible.value = true
  maintenance.value = await listMaintenance(row.id)
  const page = await listInspections({ vehicleId: row.id, page: 1, size: 20 })
  orders.value = page.records
}

function openMaintenance(record) {
  editingMaintenanceId.value = record?.id ?? null
  Object.assign(maintenanceForm, {
    recordType: record?.recordType ?? 'MAINTAIN', recordDate: record?.recordDate ?? '',
    mileage: record?.mileage ?? null, provider: record?.provider ?? '', content: record?.content ?? '',
    amount: record?.amount == null ? null : record.amount / 100
  })
  maintenanceVisible.value = true
}

async function saveMaintenance() {
  const payload = { ...maintenanceForm }
  if (payload.amount != null) {
    payload.amount = Math.round(Number(payload.amount) * 100)
  }
  if (savingMaintenance.value) return
  const vehicleId = detail.value.id
  savingMaintenance.value = true
  try {
    if (editingMaintenanceId.value == null) {
      await addMaintenance(vehicleId, payload)
    } else {
      await updateMaintenance(vehicleId, editingMaintenanceId.value, payload)
    }
    ElMessage.success('维保记录已保存')
    maintenanceVisible.value = false
    maintenance.value = await listMaintenance(vehicleId)
  } finally {
    savingMaintenance.value = false
  }
}

function canSetEnabled(row) {
  return !row.sold && (['OPERATOR', 'ADMIN'].includes(auth.role) ||
    (auth.role === 'DEALER' && row.dealerId === auth.user?.userId))
}

async function changeEnabled(row) {
  const enabled = !row.enabled
  const action = enabled ? '启用' : '停用'
  const { value } = await ElMessageBox.prompt('请输入' + action + '原因', action + '车辆', {
    inputPattern: /\S+/,
    inputErrorMessage: '原因不能为空'
  })
  await setVehicleEnabled(row.id, { enabled, reason: value.trim() })
  ElMessage.success('车辆已' + action)
  await load()
}

function downloadImportTemplate() {
  const example = [{
    vin: 'LSGKB54E0BA123457', plateNo: '沪A12346', brand: '大众', model: '帕萨特',
    color: '黑色', firstRegDate: '2020-06-15', mileage: 68000, transferCount: 1
  }]
  const url = URL.createObjectURL(new Blob([JSON.stringify(example, null, 2)], { type: 'application/json' }))
  const link = document.createElement('a')
  link.href = url
  link.download = '车辆批量导入模板.json'
  link.click()
  setTimeout(() => URL.revokeObjectURL(url), 0)
}

async function uploadImport(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return
  let entries
  try {
    entries = JSON.parse(await file.text())
    if (!Array.isArray(entries) || entries.length < 1 || entries.length > 100) {
      throw new Error('请输入包含 1 至 100 条车辆档案的 JSON 数组')
    }
  } catch (error) {
    ElMessage.error(error.message)
    return
  }
  importing.value = true
  try {
    const imported = await importVehicles(entries)
    ElMessage.success('已导入 ' + imported.length + ' 辆车辆')
    query.page = 1
    await load()
  } finally {
    importing.value = false
  }
}

const statusType = (status) => ({
  PENDING: 'info', INSPECTING: 'warning', PENDING_REPORT: 'primary',
  PENDING_APPROVAL: 'warning', ISSUED: 'success', WITHDRAWN: 'danger'
})[status] || 'info'

onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="VIN / 车牌 / 品牌 / 车型"
          clearable
          style="width: 260px"
          @keyup.enter="query.page = 1; load()"
          @clear="query.page = 1; load()"
        />
        <el-select v-model="query.enabled" placeholder="全部状态" clearable style="width: 118px"
          @change="query.page = 1; load()">
          <el-option label="已成交" value="sold" />
          <el-option label="已启用" :value="true" />
          <el-option label="已停用" :value="false" />
        </el-select>
        <el-button type="primary" plain @click="query.page = 1; load()">查询</el-button>
      </div>
      <div>
        <el-button v-if="canEdit" type="primary" @click="openCreate">新建车辆档案</el-button>
        <el-button v-if="canEdit" plain @click="downloadImportTemplate">下载导入模板</el-button>
        <el-button v-if="canEdit" plain :loading="importing" @click="importInput?.click()">批量导入</el-button>
        <input ref="importInput" type="file" accept=".json,application/json" hidden @change="uploadImport" />
      </div>
    </div>

    <el-table v-loading="loading" :data="rows" stripe height="520">
      <el-table-column prop="vin" label="VIN" width="190" />
      <el-table-column prop="plateNo" label="车牌" width="110" />
      <el-table-column label="品牌车型" min-width="200">
        <template #default="{ row }">{{ row.brand }} {{ row.model }}</template>
      </el-table-column>
      <el-table-column prop="mileage" label="表显里程(km)" width="130" />
      <el-table-column prop="transferCount" label="过户次数" width="100" />
      <el-table-column label="状态" width="95">
        <template #default="{ row }">
          <el-tag :type="row.sold || row.enabled ? 'success' : 'info'">{{ row.sold ? '已成交' : (row.enabled ? '已启用' : '已停用') }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="185" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">档案</el-button>
          <el-button v-if="canEdit" link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button v-if="canSetEnabled(row)" link :type="row.enabled ? 'danger' : 'success'"
            @click="changeEnabled(row)">{{ row.enabled ? '停用' : '启用' }}</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination">
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        layout="total, prev, pager, next"
        :total="total"
        @current-change="load"
      />
    </div>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑车辆档案' : '新建车辆档案'" width="560px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="VIN" prop="vin">
          <el-input v-model="form.vin" maxlength="17" show-word-limit placeholder="17 位车架号" />
        </el-form-item>
        <el-form-item label="车牌号">
          <el-input v-model="form.plateNo" placeholder="沪A12345" />
        </el-form-item>
        <el-form-item label="品牌" prop="brand">
          <el-input v-model="form.brand" />
        </el-form-item>
        <el-form-item label="车型" prop="model">
          <el-input v-model="form.model" />
        </el-form-item>
        <el-form-item label="颜色">
          <el-input v-model="form.color" />
        </el-form-item>
        <el-form-item label="初次登记">
          <el-date-picker v-model="form.firstRegDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="表显里程" prop="mileage">
          <el-input-number v-model="form.mileage" :min="0" :step="1000" style="width: 100%" />
        </el-form-item>
        <el-form-item label="过户次数">
          <el-input-number v-model="form.transferCount" :min="0" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" :title="detail ? `${detail.brand} ${detail.model}` : '车辆档案'" size="620px">
      <template v-if="detail">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="VIN">{{ detail.vin }}</el-descriptions-item>
          <el-descriptions-item label="车牌">{{ detail.plateNo || '-' }}</el-descriptions-item>
          <el-descriptions-item label="颜色">{{ detail.color || '-' }}</el-descriptions-item>
          <el-descriptions-item label="初次登记">{{ detail.firstRegDate || '-' }}</el-descriptions-item>
          <el-descriptions-item label="表显里程">{{ detail.mileage }} km</el-descriptions-item>
          <el-descriptions-item label="过户次数">{{ detail.transferCount }}</el-descriptions-item>
        </el-descriptions>

        <div class="section-head">
          <span>历史检测单</span>
        </div>
        <el-table :data="orders" size="small" empty-text="暂无检测单">
          <el-table-column prop="orderNo" label="检测单号" width="160" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="statusType(row.status)">{{ row.statusLabel }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="inspectorName" label="检测师" width="90" />
          <el-table-column prop="createdAt" label="创建时间" />
        </el-table>

        <div class="section-head">
          <span>维保记录</span>
          <el-button v-if="canAddMaintenance" size="small" type="primary" plain @click="openMaintenance()">
            添加维保记录
          </el-button>
        </div>
        <el-table :data="maintenance" size="small" empty-text="暂无维保记录">
          <el-table-column prop="recordDate" label="日期" width="110" />
          <el-table-column label="类型" width="90">
            <template #default="{ row }">
              {{ { MAINTAIN: '保养', REPAIR: '维修', ACCIDENT: '事故' }[row.recordType] || row.recordType }}
            </template>
          </el-table-column>
          <el-table-column prop="provider" label="机构" width="120" />
          <el-table-column prop="content" label="内容" />
          <el-table-column label="金额" width="100">
            <template #default="{ row }">
              {{ row.amount == null ? '-' : (row.amount / 100).toFixed(2) + ' 元' }}
            </template>
          </el-table-column>
          <el-table-column v-if="canAddMaintenance" label="操作" width="72">
            <template #default="{ row }">
              <el-button link type="primary" @click="openMaintenance(row)">编辑</el-button>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </el-drawer>

    <el-dialog v-model="maintenanceVisible" :title="editingMaintenanceId == null ? '添加维保记录' : '编辑维保记录'" width="520px">
      <el-form :model="maintenanceForm" label-width="80px">
        <el-form-item label="类型">
          <el-select v-model="maintenanceForm.recordType" style="width: 100%">
            <el-option label="保养" value="MAINTAIN" />
            <el-option label="维修" value="REPAIR" />
            <el-option label="事故" value="ACCIDENT" />
          </el-select>
        </el-form-item>
        <el-form-item label="日期">
          <el-date-picker v-model="maintenanceForm.recordDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="里程">
          <el-input-number v-model="maintenanceForm.mileage" :min="0" :step="1000" style="width: 100%" />
        </el-form-item>
        <el-form-item label="机构">
          <el-input v-model="maintenanceForm.provider" />
        </el-form-item>
        <el-form-item label="内容">
          <el-input v-model="maintenanceForm.content" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="金额(元)">
          <el-input-number v-model="maintenanceForm.amount" :min="0" :precision="2" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="maintenanceVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingMaintenance" @click="saveMaintenance">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.filters {
  display: flex;
  gap: 8px;
}

.pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}

.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 22px 0 10px;
  font-weight: 600;
  font-size: 14px;
}
</style>
