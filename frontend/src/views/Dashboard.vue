<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { getDashboardSummary } from '@/api/dashboard'
import {
  Document, Camera, Files, Checked, Warning, Van, TrendCharts,
  Search, DataAnalysis, ArrowRight, Plus, Clock
} from '@element-plus/icons-vue'

const auth = useAuthStore()
const router = useRouter()
const summary = ref(null)

const today = new Date().toLocaleDateString('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long'
})

const metrics = computed(() => {
  const s = summary.value
  if (!s) return []
  const config = {
    INSPECTOR: [
      { label: '待检测', value: s.inspecting, path: '/inspections', icon: Camera, tone: 'blue' },
      { label: '待出报告', value: s.pendingReport, path: '/inspections', icon: Files, tone: 'amber' },
      { label: '已生效报告', value: s.activeReports, path: '/report-center', icon: Checked, tone: 'green' },
      { label: '今日验真', value: s.todayVerifies, path: '/report-center', icon: Search, tone: 'violet' }
    ],
    DEALER: [
      { label: '在库车辆', value: s.myVehicles, path: '/vehicles', icon: Van, tone: 'blue' },
      { label: '待检测单', value: s.pendingOrders, path: '/inspections', icon: Camera, tone: 'amber' },
      { label: '待响应意向', value: s.dealerIntentions, path: '/intentions', icon: TrendCharts, tone: 'violet' },
      { label: '已生效报告', value: s.activeReports, path: '/report-center', icon: Checked, tone: 'green' }
    ],
    BUYER: [
      { label: '可购报告', value: s.availableReports, path: '/report-center', icon: Files, tone: 'blue' },
      { label: '进行中意向', value: s.myIntentions, path: '/intentions', icon: TrendCharts, tone: 'violet' },
      { label: '我的纠纷', value: s.myDisputes, path: '/disputes', icon: Warning, tone: 'amber' },
      { label: '今日验真', value: s.todayVerifies, path: '/report-center', icon: Search, tone: 'green' }
    ],
    OPERATOR: [
      { label: '待审批', value: s.pendingApprovals, path: '/approvals', icon: Clock, tone: 'amber' },
      { label: '待受理纠纷', value: s.openDisputes, path: '/disputes', icon: Warning, tone: 'red' },
      { label: '已生效报告', value: s.activeReports, path: '/report-center', icon: Checked, tone: 'green' },
      { label: '今日验真', value: s.todayVerifies, path: '/audit', icon: Search, tone: 'blue' }
    ],
    ARBITRATOR: [
      { label: '待受理', value: s.openDisputes, path: '/disputes', icon: Warning, tone: 'red' },
      { label: '仲裁中', value: s.arbitratingDisputes, path: '/disputes', icon: Clock, tone: 'amber' },
      { label: '已生效报告', value: s.activeReports, path: '/report-center', icon: Checked, tone: 'green' },
      { label: '今日验真', value: s.todayVerifies, path: '/audit', icon: Search, tone: 'blue' }
    ],
    ADMIN: [
      { label: '已生效报告', value: s.activeReports, path: '/report-center', icon: Checked, tone: 'green' },
      { label: '待审批', value: s.pendingApprovals, path: '/approvals', icon: Clock, tone: 'amber' },
      { label: '待受理纠纷', value: s.openDisputes, path: '/disputes', icon: Warning, tone: 'red' },
      { label: '今日验真', value: s.todayVerifies, path: '/audit', icon: Search, tone: 'blue' }
    ]
  }
  return config[auth.role] || []
})

const todos = computed(() => {
  const s = summary.value
  if (!s) return []
  const list = []
  const push = (count, label, sub, path, level) => {
    if (count > 0) list.push({ count, label, sub, path, level })
  }
  push(s.overdueApprovals, '复核已超时', '请处理待复核报告', '/approvals', 'red')
  push(s.overdueDisputes, '纠纷处理已超时', '请核对材料并处理案件', '/disputes', 'red')
  if (['INSPECTOR', 'ADMIN'].includes(auth.role)) {
    push(s.inspecting, '有检测单待录入', '检测师现场录入检测项并上传照片', '/inspections', 'blue')
    push(s.pendingReport, '有检测单待出报告', '必填项已完成，可生成报告并写入存证链', '/inspections', 'amber')
  }
  if (['OPERATOR', 'ADMIN'].includes(auth.role)) {
    push(s.pendingApprovals, '报告更正待复核', '运营员审批后生成新版本报告', '/approvals', 'amber')
  }
  if (['OPERATOR', 'ARBITRATOR', 'ADMIN'].includes(auth.role)) {
    push(s.openDisputes, '纠纷待受理', '受理后系统自动打包报告与存证材料', '/disputes', 'red')
  }
  if (auth.role === 'ARBITRATOR') {
    push(s.arbitratingDisputes, '仲裁进行中', '核对材料包并给出裁决结论', '/disputes', 'violet')
  }
  if (auth.role === 'DEALER') {
    push(s.dealerIntentions, '买家意向待响应', '接受或还价，形成交易线索', '/intentions', 'violet')
    push(s.pendingOrders, '检测单待推进', '及时安排检测师上门检测', '/inspections', 'blue')
  }
  if (auth.role === 'BUYER') {
    push(s.myIntentions, '出价等待回复', '车商接受或还价后会通知你', '/intentions', 'violet')
    push(s.myDisputes, '纠纷处理中', '可在纠纷页查看材料与进展', '/disputes', 'amber')
  }
  return list
})

const actions = computed(() => {
  const config = {
    INSPECTOR: [
      { label: '去检测', path: '/inspections', type: 'primary' },
      { label: '报告中心', path: '/report-center' },
      { label: '纠纷举证', path: '/disputes' }
    ],
    DEALER: [
      { label: '录入车辆', path: '/vehicles', type: 'primary' },
      { label: '创建检测单', path: '/inspections' },
      { label: '交易意向', path: '/intentions' }
    ],
    BUYER: [
      { label: '浏览报告', path: '/report-center', type: 'primary' },
      { label: '我的意向', path: '/intentions' },
      { label: '纠纷举证', path: '/disputes' }
    ],
    OPERATOR: [
      { label: '审批待办', path: '/approvals', type: 'primary' },
      { label: '统计看板', path: '/statistics' },
      { label: '审计日志', path: '/audit' }
    ],
    ARBITRATOR: [
      { label: '纠纷举证', path: '/disputes', type: 'primary' },
      { label: '统计看板', path: '/statistics' },
      { label: '审计日志', path: '/audit' }
    ],
    ADMIN: [
      { label: '报告中心', path: '/report-center', type: 'primary' },
      { label: '审批待办', path: '/approvals' },
      { label: '统计看板', path: '/statistics' }
    ]
  }
  return config[auth.role] || []
})

const roleHint = computed(() => ({
  INSPECTOR: '今天的工作从检测单开始',
  DEALER: '车辆入库后即可发起检测委托',
  BUYER: '每份报告都能扫码验真，内容改动一验就知道',
  OPERATOR: '复核报告更正、处理纠纷与数据统计',
  ARBITRATOR: '依据存证材料对争议做出裁决',
  ADMIN: '系统总览与管理'
}[auth.role] || ''))

function go(path) {
  if (path) router.push(path)
}

async function load() {
  summary.value = await getDashboardSummary()
}

onMounted(load)
</script>

<template>
  <div class="dashboard">
    <section class="hero">
      <div class="hero-main">
        <div class="hero-greet">{{ auth.displayName }}，欢迎回来</div>
        <div class="hero-sub">{{ today }} · {{ auth.user?.roleLabel }} · {{ roleHint }}</div>
      </div>
      <div class="hero-actions">
        <el-button
          v-for="action in actions"
          :key="action.path"
          :type="action.type || 'default'"
          :plain="action.type !== 'primary'"
          @click="go(action.path)"
        >{{ action.label }}</el-button>
      </div>
    </section>

    <section class="kpi-row" v-if="metrics.length">
      <div
        v-for="item in metrics"
        :key="item.label"
        class="kpi"
        :class="'tone-' + item.tone"
        @click="go(item.path)"
      >
        <div class="kpi-icon">
          <el-icon :size="20"><component :is="item.icon" /></el-icon>
        </div>
        <div class="kpi-body">
          <div class="kpi-value">{{ item.value ?? '—' }}</div>
          <div class="kpi-label">{{ item.label }}</div>
        </div>
        <el-icon class="kpi-arrow" :size="14"><ArrowRight /></el-icon>
      </div>
    </section>

    <section class="grid">
      <div class="panel">
        <div class="panel-head">
          <span class="panel-title">待办事项</span>
          <span class="panel-sub" v-if="todos.length">{{ todos.length }} 项待处理</span>
        </div>
        <div v-if="todos.length" class="todo-list">
          <div v-for="todo in todos" :key="todo.label" class="todo-item" @click="go(todo.path)">
            <span class="todo-dot" :class="'dot-' + todo.level"></span>
            <div class="todo-main">
              <div class="todo-title">{{ todo.label }}</div>
              <div class="todo-sub">{{ todo.sub }}</div>
            </div>
            <span class="todo-count">{{ todo.count }}</span>
            <el-icon class="todo-arrow" :size="13"><ArrowRight /></el-icon>
          </div>
        </div>
        <el-empty v-else description="暂无待办，今天可以歇口气" :image-size="72" />
      </div>

      <div class="panel">
        <div class="panel-head">
          <span class="panel-title">工作台概览</span>
        </div>
        <div class="overview">
          <div class="ov-item">
            <span class="ov-label">系统内车辆</span>
            <span class="ov-value">{{ summary?.myVehicles ?? '-' }}</span>
          </div>
          <div class="ov-item">
            <span class="ov-label">已生效报告</span>
            <span class="ov-value">{{ summary?.activeReports ?? '-' }}</span>
          </div>
          <div class="ov-item">
            <span class="ov-label">今日验真次数</span>
            <span class="ov-value">{{ summary?.todayVerifies ?? '-' }}</span>
          </div>
          <div class="ov-item">
            <span class="ov-label">进行中纠纷</span>
            <span class="ov-value">{{ summary?.openDisputes ?? '-' }}</span>
          </div>
        </div>
        <div class="panel-note">
          <el-icon :size="14"><Document /></el-icon>
          <span>报告出具后即写入哈希链，任何字段改动都会在验真时暴露。</span>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-width: 1180px;
  margin: 0 auto;
}

/* ---------- 顶部 ---------- */
.hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 24px 28px;
  border-radius: 14px;
  background: linear-gradient(135deg, #12203a 0%, #1d3b6e 55%, #23508f 100%);
  color: #fff;
  box-shadow: 0 8px 24px rgba(18, 32, 58, 0.18);
}

.hero-greet {
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 0.5px;
}

.hero-sub {
  margin-top: 8px;
  font-size: 13px;
  color: rgba(255, 255, 255, 0.72);
}

.hero-actions {
  display: flex;
  gap: 10px;
  flex-shrink: 0;
}

.hero-actions :deep(.el-button) {
  border-color: rgba(255, 255, 255, 0.35);
  color: #fff;
  background: rgba(255, 255, 255, 0.08);
}

.hero-actions :deep(.el-button:hover) {
  background: rgba(255, 255, 255, 0.18);
  border-color: rgba(255, 255, 255, 0.6);
  color: #fff;
}

.hero-actions :deep(.el-button--primary) {
  background: #22c3a6;
  border-color: #22c3a6;
  color: #08211c;
  font-weight: 600;
}

.hero-actions :deep(.el-button--primary:hover) {
  background: #2ad4b5;
  border-color: #2ad4b5;
  color: #08211c;
}

/* ---------- 指标卡 ---------- */
.kpi-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}

.kpi {
  position: relative;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 18px 18px;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 1px 4px rgba(15, 35, 95, 0.06);
  cursor: pointer;
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}

.kpi:hover {
  transform: translateY(-2px);
  box-shadow: 0 10px 22px rgba(15, 35, 95, 0.1);
}

.kpi-icon {
  width: 42px;
  height: 42px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.kpi-value {
  font-size: 26px;
  font-weight: 700;
  line-height: 1.1;
  color: #16233a;
}

.kpi-label {
  margin-top: 4px;
  font-size: 12px;
  color: #8a94a6;
}

.kpi-arrow {
  margin-left: auto;
  color: #c3ccdb;
}

.tone-blue .kpi-icon { background: #e8f0ff; color: #2f6bff; }
.tone-green .kpi-icon { background: #e4f8f2; color: #12a37f; }
.tone-amber .kpi-icon { background: #fff3e0; color: #d9820b; }
.tone-red .kpi-icon { background: #ffeaea; color: #e04a4a; }
.tone-violet .kpi-icon { background: #f0ebff; color: #7250d8; }

/* ---------- 面板 ---------- */
.grid {
  display: grid;
  grid-template-columns: 1.35fr 1fr;
  gap: 16px;
}

.panel {
  background: #fff;
  border-radius: 12px;
  padding: 18px 20px 20px;
  box-shadow: 0 1px 4px rgba(15, 35, 95, 0.06);
}

.panel-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 14px;
}

.panel-title {
  font-size: 15px;
  font-weight: 600;
  color: #16233a;
}

.panel-sub {
  font-size: 12px;
  color: #98a2b3;
}

.todo-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.todo-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border-radius: 10px;
  background: #f8fafd;
  cursor: pointer;
  transition: background 0.16s ease;
}

.todo-item:hover {
  background: #eef3fc;
}

.todo-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.dot-blue { background: #2f6bff; }
.dot-green { background: #12a37f; }
.dot-amber { background: #d9820b; }
.dot-red { background: #e04a4a; }
.dot-violet { background: #7250d8; }

.todo-main {
  min-width: 0;
}

.todo-title {
  font-size: 13.5px;
  font-weight: 600;
  color: #16233a;
}

.todo-sub {
  margin-top: 3px;
  font-size: 12px;
  color: #8a94a6;
}

.todo-count {
  margin-left: auto;
  font-size: 18px;
  font-weight: 700;
  color: #2f6bff;
}

.todo-arrow {
  color: #c3ccdb;
}

.overview {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.ov-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 14px;
  border-radius: 10px;
  background: #f8fafd;
}

.ov-label {
  font-size: 12px;
  color: #8a94a6;
}

.ov-value {
  font-size: 20px;
  font-weight: 700;
  color: #16233a;
}

.panel-note {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 14px;
  padding: 10px 12px;
  border-radius: 8px;
  background: #f2f7ff;
  color: #5b6b85;
  font-size: 12px;
  line-height: 1.6;
}

@media (max-width: 1100px) {
  .kpi-row {
    grid-template-columns: repeat(2, 1fr);
  }

  .grid {
    grid-template-columns: 1fr;
  }

  .hero {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
