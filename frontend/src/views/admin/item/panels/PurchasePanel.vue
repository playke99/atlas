<template>
  <div class="purchase_panel">
    <div class="purchase_panel__toolbar">
      <el-select
        v-model="recommendationStatus"
        style="width: 150px"
        @change="loadRecommendations"
      >
        <el-option
          label="待处理推荐"
          value="PENDING"
        />
        <el-option
          label="已接受"
          value="ACCEPTED"
        />
        <el-option
          label="已拒绝"
          value="REJECTED"
        />
        <el-option
          label="已被替代"
          value="SUPERSEDED"
        />
        <el-option
          label="全部推荐"
          value=""
        />
      </el-select>
      <el-button
        type="primary"
        :loading="analyzing"
        @click="runAnalysis"
      >
        重新分析
      </el-button>
      <el-button
        v-if="currentList.id && currentList.status === 'OPEN'"
        @click="archiveList"
      >
        归档清单
      </el-button>
    </div>

    <el-card
      class="card purchase_panel__card"
      shadow="never"
    >
      <template #header>
        <div class="purchase_panel__header">
          <strong>系统推荐</strong>
          <span class="t-hint">{{ analysisSummary }}</span>
        </div>
      </template>
      <el-table
        v-loading="recommendationsLoading"
        :data="recommendations"
        row-key="id"
      >
        <el-table-column type="expand">
          <template #default="{ row }">
            <el-descriptions
              :column="4"
              border
              size="small"
              class="purchase_panel__metrics"
            >
              <el-descriptions-item label="实际实发">
                {{ row.issuedQuantity }}
              </el-descriptions-item>
              <el-descriptions-item label="实际回库">
                {{ row.returnedQuantity }}
              </el-descriptions-item>
              <el-descriptions-item label="教学消耗">
                {{ row.consumedQuantity }}
              </el-descriptions-item>
              <el-descriptions-item label="丢失 / 损坏">
                {{ row.lostQuantity }} / {{ row.damagedQuantity }}
              </el-descriptions-item>
              <el-descriptions-item label="未归还/未核销">
                {{ row.outstandingIssueQuantity }}
              </el-descriptions-item>
              <el-descriptions-item label="估算使用量">
                {{ row.estimatedUsageQuantity }}
              </el-descriptions-item>
              <el-descriptions-item label="有效使用天数">
                {{ row.usageDays }} 天
              </el-descriptions-item>
              <el-descriptions-item label="目标保有量">
                {{ row.targetStockQuantity }}
              </el-descriptions-item>
              <el-descriptions-item
                label="推荐理由"
                :span="4"
              >
                {{ row.reasonText }}
              </el-descriptions-item>
            </el-descriptions>
          </template>
        </el-table-column>
        <el-table-column
          label="物料"
          min-width="190"
        >
          <template #default="{ row }">
            <div class="purchase_panel__material">
              <strong>{{ row.materialName }}</strong>
              <span class="t-hint">{{ row.specification || '—' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column
          label="估算用量"
          width="125"
          align="right"
        >
          <template #default="{ row }">
            <ItemQuantityText
              :value="row.estimatedUsageQuantity"
              :unit="row.baseUnit"
            />
          </template>
        </el-table-column>
        <el-table-column
          label="可用 / 预占"
          width="140"
          align="right"
        >
          <template #default="{ row }">
            {{ row.availableQuantity }} / {{ row.reservedQuantity }}
          </template>
        </el-table-column>
        <el-table-column
          label="清单已计划"
          width="120"
          align="right"
        >
          <template #default="{ row }">
            <ItemQuantityText
              :value="row.cartQuantity"
              :unit="row.baseUnit"
            />
          </template>
        </el-table-column>
        <el-table-column
          label="推荐购入"
          width="130"
          align="right"
        >
          <template #default="{ row }">
            <strong class="purchase_panel__recommended">
              <ItemQuantityText
                :value="row.recommendedQuantity"
                :unit="row.baseUnit"
              />
            </strong>
          </template>
        </el-table-column>
        <el-table-column
          label="状态"
          width="105"
        >
          <template #default="{ row }">
            <el-tag
              :type="statusTagType(row.status)"
              effect="light"
              round
            >
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="180"
          fixed="right"
        >
          <template #default="{ row }">
            <template v-if="row.status === 'PENDING'">
              <el-button
                type="primary"
                link
                :loading="decidingId === row.id"
                @click="accept(row)"
              >
                接受
              </el-button>
              <el-button
                type="danger"
                link
                :disabled="decidingId === row.id"
                @click="reject(row)"
              >
                拒绝
              </el-button>
            </template>
            <span
              v-else
              class="t-hint"
            >{{ row.decisionReason || '—' }}</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="当前筛选条件下暂无推荐" />
        </template>
      </el-table>
    </el-card>

    <el-card
      class="card purchase_panel__card"
      shadow="never"
    >
      <template #header>
        <div class="purchase_panel__header">
          <strong>进货清单</strong>
          <span class="t-hint">
            {{ currentList.listNo ? `${currentList.listNo} · ${currentList.lines.length} 种物料` : '接受推荐或手工添加后自动创建' }}
          </span>
        </div>
      </template>

      <el-form
        class="purchase_panel__add"
        inline
        @submit.prevent
      >
        <el-form-item label="添加物料">
          <el-select
            v-model="addForm.materialId"
            filterable
            remote
            clearable
            :remote-method="searchMaterials"
            :loading="materialsLoading"
            placeholder="搜索耗材或固定资产"
            style="width: 300px"
            @focus="searchMaterials('')"
          >
            <el-option
              v-for="material in materialOptions"
              :key="material.id"
              :value="material.id"
              :label="material.materialName"
            >
              <span>{{ material.materialName }}</span>
              <span class="t-hint purchase_panel__option_detail">
                {{ material.materialType === 'FIXED_ASSET' ? '固定资产' : '耗材' }} · {{ material.specification || '无规格' }}
              </span>
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="数量">
          <el-input-number
            v-model="addForm.quantity"
            :min="1"
            :precision="0"
            :step="1"
            style="width: 140px"
          />
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            :loading="adding"
            @click="addMaterial"
          >
            加入清单
          </el-button>
          <el-button
            :disabled="!currentList.lines.length"
            :loading="exporting"
            @click="exportList"
          >
            导出 Excel
          </el-button>
        </el-form-item>
      </el-form>

      <el-table
        v-loading="listLoading"
        :data="currentList.lines"
        row-key="id"
      >
        <el-table-column
          label="物料"
          min-width="220"
        >
          <template #default="{ row }">
            <div class="purchase_panel__material">
              <strong>{{ row.materialName }}</strong>
              <span class="t-hint">{{ row.specification || '—' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column
          label="类型"
          width="110"
        >
          <template #default="{ row }">
            {{ row.materialType === 'FIXED_ASSET' ? '固定资产' : '耗材' }}
          </template>
        </el-table-column>
        <el-table-column
          label="来源"
          width="120"
        >
          <template #default="{ row }">
            {{ sourceLabel(row.sourceType) }}
          </template>
        </el-table-column>
        <el-table-column
          label="计划进货数量"
          width="190"
        >
          <template #default="{ row }">
            <el-input-number
              v-model="row.quantity"
              :min="1"
              :precision="0"
              :step="1"
              style="width: 140px"
            />
            <span class="purchase_panel__unit">{{ row.baseUnit }}</span>
          </template>
        </el-table-column>
        <el-table-column
          label="备注"
          min-width="150"
        >
          <template #default="{ row }">
            <el-input
              v-model="row.remark"
              maxlength="512"
              placeholder="可选"
            />
          </template>
        </el-table-column>
        <el-table-column
          label="操作"
          width="150"
          fixed="right"
        >
          <template #default="{ row }">
            <el-button
              type="primary"
              link
              :loading="savingLineId === row.id"
              @click="saveLine(row)"
            >
              保存
            </el-button>
            <el-button
              type="danger"
              link
              @click="removeLine(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="清单暂无物料，可接受上方推荐或手工添加" />
        </template>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import ItemQuantityText from '@/components/item/ItemQuantityText.vue'
import { formatInstant } from '@/utils/datetime'
import { saveBlobFile } from '@/utils/download'
import {
  acceptPurchaseRecommendation,
  addPurchaseLine,
  analyzePurchase,
  closePurchaseList,
  deletePurchaseLine,
  exportPurchaseList,
  getLatestPurchaseAnalysis,
  getPurchaseList,
  getPurchaseMaterials,
  getPurchaseRecommendations,
  rejectPurchaseRecommendation,
  updatePurchaseLine
} from '@/api/item/purchase'

const latestRun = ref(null)
const recommendations = ref([])
const recommendationStatus = ref('PENDING')
const recommendationsLoading = ref(false)
const analyzing = ref(false)
const decidingId = ref('')
const currentList = ref({ id: null, listNo: null, status: 'OPEN', version: 0, lines: [] })
const listLoading = ref(false)
const materialOptions = ref([])
const materialsLoading = ref(false)
const adding = ref(false)
const exporting = ref(false)
const savingLineId = ref('')
const addForm = reactive({ materialId: '', quantity: 1 })

const analysisSummary = computed(() => {
  if (!latestRun.value) return '尚未执行推荐分析'
  const run = latestRun.value
  if (run.status === 'FAILED') return `上次分析失败：${run.errorMessage || '未知原因'}`
  return `上次分析 ${formatInstant(run.finishedAt || run.startedAt)} · 评估 ${run.evaluatedCount} 种 · 推荐 ${run.recommendedCount} 种`
})

onMounted(loadAll)

async function loadAll() {
  await Promise.all([loadLatestRun(), loadRecommendations(), loadList()])
}

async function loadLatestRun() {
  latestRun.value = await getLatestPurchaseAnalysis()
}

async function loadRecommendations() {
  recommendationsLoading.value = true
  try {
    recommendations.value = await getPurchaseRecommendations({ status: recommendationStatus.value || undefined })
  } finally {
    recommendationsLoading.value = false
  }
}

async function loadList() {
  listLoading.value = true
  try {
    currentList.value = await getPurchaseList()
  } finally {
    listLoading.value = false
  }
}

async function runAnalysis() {
  analyzing.value = true
  try {
    latestRun.value = await analyzePurchase()
    recommendationStatus.value = 'PENDING'
    await Promise.all([loadRecommendations(), loadList()])
    ElMessage.success(`分析完成，新增 ${latestRun.value.recommendedCount} 条推荐`)
  } finally {
    analyzing.value = false
  }
}

async function accept(row) {
  await ElMessageBox.confirm(
    `将 ${row.materialName} 推荐数量 ${row.recommendedQuantity}${row.baseUnit} 加入进货清单？`,
    '接受推荐',
    { type: 'info', confirmButtonText: '接受', cancelButtonText: '取消' }
  )
  decidingId.value = row.id
  try {
    currentList.value = await acceptPurchaseRecommendation(row.id, {})
    await loadRecommendations()
    ElMessage.success('已加入进货清单')
  } finally {
    decidingId.value = ''
  }
}

async function reject(row) {
  const { value } = await ElMessageBox.prompt('可填写拒绝原因', `拒绝 ${row.materialName} 的推荐`, {
    confirmButtonText: '确认拒绝',
    cancelButtonText: '取消',
    inputPlaceholder: '可选'
  })
  decidingId.value = row.id
  try {
    await rejectPurchaseRecommendation(row.id, { reason: value || undefined })
    await loadRecommendations()
    ElMessage.success('推荐已拒绝')
  } finally {
    decidingId.value = ''
  }
}

async function searchMaterials(keyword) {
  materialsLoading.value = true
  try {
    materialOptions.value = await getPurchaseMaterials({ keyword: keyword || undefined })
  } finally {
    materialsLoading.value = false
  }
}

async function addMaterial() {
  if (!addForm.materialId) {
    ElMessage.warning('请选择要添加的物料')
    return
  }
  adding.value = true
  try {
    currentList.value = await addPurchaseLine({
      materialId: addForm.materialId,
      quantity: addForm.quantity
    })
    addForm.materialId = ''
    addForm.quantity = 1
    ElMessage.success('已加入进货清单')
  } finally {
    adding.value = false
  }
}

async function saveLine(row) {
  savingLineId.value = row.id
  try {
    currentList.value = await updatePurchaseLine(row.id, {
      materialId: row.materialId,
      quantity: row.quantity,
      remark: row.remark || undefined,
      version: row.version
    })
    ElMessage.success('清单行已保存')
  } finally {
    savingLineId.value = ''
  }
}

async function removeLine(row) {
  await ElMessageBox.confirm(`确定从清单删除 ${row.materialName}？`, '删除清单行', {
    type: 'warning',
    confirmButtonText: '删除',
    cancelButtonText: '取消'
  })
  currentList.value = await deletePurchaseLine(row.id, row.version)
  ElMessage.success('清单行已删除')
}

async function exportList() {
  exporting.value = true
  try {
    const file = await exportPurchaseList()
    saveBlobFile(file, `进货清单_${currentList.value.listNo || '当前清单'}.xlsx`)
    ElMessage.success('进货清单已导出')
  } finally {
    exporting.value = false
  }
}

async function archiveList() {
  await ElMessageBox.confirm('归档后清单内容保留为历史，新的推荐和手工添加将使用新清单。', '归档当前清单', {
    type: 'warning',
    confirmButtonText: '归档',
    cancelButtonText: '取消'
  })
  currentList.value = await closePurchaseList()
  ElMessage.success('清单已归档')
}

function statusLabel(status) {
  return { PENDING: '待处理', ACCEPTED: '已接受', REJECTED: '已拒绝', SUPERSEDED: '已被替代' }[status] || status
}

function statusTagType(status) {
  return { PENDING: 'warning', ACCEPTED: 'success', REJECTED: 'danger', SUPERSEDED: 'info' }[status] || 'info'
}

function sourceLabel(source) {
  return { MANUAL: '手工添加', RECOMMENDATION: '系统推荐', MIXED: '混合来源' }[source] || source
}
</script>

<style scoped>
.purchase_panel { display: flex; flex-direction: column; gap: 14px; }
.purchase_panel__toolbar { display: flex; justify-content: flex-end; gap: 10px; }
.purchase_panel__card { border-radius: var(--r-lg); }
.purchase_panel__header { display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.purchase_panel__material { display: flex; flex-direction: column; gap: 3px; }
.purchase_panel__recommended { color: var(--brand); }
.purchase_panel__metrics { margin: 6px 12px 12px; }
.purchase_panel__add { padding: 4px 0 14px; border-bottom: .5px solid var(--hair); margin-bottom: 12px; }
.purchase_panel__option_detail { float: right; margin-left: 18px; }
.purchase_panel__unit { margin-left: 8px; color: var(--g3); }
@media (max-width: 900px) {
  .purchase_panel__header { align-items: flex-start; flex-direction: column; }
}
</style>
