<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { use } from 'echarts/core'
import { init, type EChartsType } from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { SVGRenderer } from 'echarts/renderers'
import { ElSkeleton } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import AssetThumb from '@/components/AssetThumb.vue'
import { getConsumptionTrend, getRecipePreference, getWasteAnalysis } from '@/api/analytics'
import { useAssetsStore } from '@/stores/assets'
import { useFamilyStore } from '@/stores/family'
import type { ConsumptionTrendVO, RecipePreferenceVO, WasteAnalysisVO } from '@/types/domain'
import { formatShortDate } from '@/utils/date'

use([BarChart, GridComponent, TooltipComponent, LegendComponent, SVGRenderer])

withDefaults(
  defineProps<{
    embedded?: boolean
  }>(),
  {
    embedded: false,
  },
)

const familyStore = useFamilyStore()
const assetsStore = useAssetsStore()

const days = ref<7 | 30>(7)
const loading = ref(false)
const loadError = ref('')

const trendData = ref<ConsumptionTrendVO | null>(null)
const wasteData = ref<WasteAnalysisVO | null>(null)
const prefData = ref<RecipePreferenceVO | null>(null)

const chartElRef = ref<HTMLElement | null>(null)
let chartInstance: EChartsType | null = null
let resizeObserver: ResizeObserver | null = null

const topFiveRecipes = computed(() => (prefData.value?.topRecipes ?? []).slice(0, 5))

const maxTopCookCount = computed(() => {
  if (topFiveRecipes.value.length === 0) return 1
  return Math.max(1, ...topFiveRecipes.value.map((item) => item.cookCount))
})

function formatPercent(val?: number | null): string {
  const num = Number(val ?? 0)
  if (!Number.isFinite(num) || num <= 0) return '0%'
  return `${num.toFixed(1).replace(/\.0$/, '')}%`
}

function formatAvgRating(val: number | null): string {
  if (val === null || val === undefined || Number(val) <= 0) return '暂无评分'
  return `${Number(val).toFixed(1)} 分`
}

function recipeBarWidth(cookCount: number): string {
  const pct = Math.max(8, Math.round((cookCount / maxTopCookCount.value) * 100))
  return `${pct}%`
}

function renderChart() {
  const el = chartElRef.value
  const trend = trendData.value
  if (!el || !trend) return

  if (!chartInstance) {
    chartInstance = init(el, undefined, { renderer: 'svg' })
    if (typeof ResizeObserver !== 'undefined') {
      resizeObserver?.disconnect()
      resizeObserver = new ResizeObserver(() => {
        chartInstance?.resize()
      })
      resizeObserver.observe(el)
    }
  }

  const xDates = trend.dates
  chartInstance.setOption(
    {
      animationDuration: 260,
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        backgroundColor: '#ffffff',
        borderColor: '#c9d9e6',
        borderWidth: 1,
        textStyle: { color: '#0f2233', fontSize: 12 },
      },
      legend: {
        top: 0,
        right: 4,
        itemWidth: 12,
        itemHeight: 8,
        textStyle: { color: '#475a6c', fontSize: 12 },
      },
      grid: {
        left: 8,
        right: 8,
        top: 34,
        bottom: 4,
        containLabel: true,
      },
      xAxis: {
        type: 'category',
        data: xDates,
        axisLine: { lineStyle: { color: '#e1ebf2' } },
        axisTick: { show: false },
        axisLabel: {
          color: '#5e7083',
          fontSize: 11,
          hideOverlap: true,
          formatter: (val: string) => formatShortDate(val),
        },
      },
      yAxis: {
        type: 'value',
        minInterval: 1,
        splitLine: { lineStyle: { color: '#e1ebf2' } },
        axisLabel: { color: '#5e7083', fontSize: 11 },
      },
      series: [
        {
          name: '入库',
          type: 'bar',
          barMaxWidth: 14,
          itemStyle: { color: '#1F82C4', borderRadius: [3, 3, 0, 0] },
          data: trend.inboundCounts,
        },
        {
          name: '用掉',
          type: 'bar',
          barMaxWidth: 14,
          itemStyle: { color: '#0B7563', borderRadius: [3, 3, 0, 0] },
          data: trend.consumeCounts,
        },
        {
          name: '扔掉',
          type: 'bar',
          barMaxWidth: 14,
          itemStyle: { color: '#B83A32', borderRadius: [3, 3, 0, 0] },
          data: trend.discardCounts,
        },
      ],
    },
    true,
  )
}

async function loadAnalytics() {
  const spaceId = familyStore.spaceId
  if (!spaceId) return

  loading.value = true
  loadError.value = ''
  try {
    const [trendRes, wasteRes, prefRes] = await Promise.all([
      getConsumptionTrend(spaceId, days.value),
      getWasteAnalysis(spaceId, days.value),
      getRecipePreference(spaceId, days.value),
    ])
    trendData.value = trendRes
    wasteData.value = wasteRes
    prefData.value = prefRes
    await nextTick()
    renderChart()
  } catch (err) {
    loadError.value = err instanceof Error ? err.message : '统计数据加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function selectPeriod(nextDays: 7 | 30) {
  if (days.value === nextDays) return
  days.value = nextDays
  void loadAnalytics()
}

watch(chartElRef, (el) => {
  if (el && trendData.value) {
    renderChart()
  }
})

onMounted(() => {
  void assetsStore.ensureLoaded()
  void loadAnalytics()
})

onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  resizeObserver = null
  chartInstance?.dispose()
  chartInstance = null
})
</script>

<template>
  <div class="summary-page">
    <div class="summary-head">
      <h2 v-if="!embedded" class="h-20">本周小结</h2>
      <span v-else class="field-label">统计时间范围</span>

      <div class="seg" role="tablist" aria-label="统计时间范围">
        <button
          type="button"
          class="seg-btn"
          :class="{ active: days === 7 }"
          role="tab"
          :aria-selected="days === 7"
          @click="selectPeriod(7)"
        >
          近 7 天
        </button>
        <button
          type="button"
          class="seg-btn"
          :class="{ active: days === 30 }"
          role="tab"
          :aria-selected="days === 30"
          @click="selectPeriod(30)"
        >
          近 30 天
        </button>
      </div>
    </div>

    <div v-if="loadError" class="card card-pad err-card">
      <span class="t-13">{{ loadError }}</span>
      <button type="button" class="btn btn-primary btn-sm" @click="loadAnalytics">重试</button>
    </div>

    <div v-if="loading && !trendData" class="card card-pad">
      <ElSkeleton :rows="6" animated />
    </div>

    <template v-else>
      <!-- 3 个核心指标卡 -->
      <section class="kpi-grid" aria-label="核心消费与节省指标">
        <article class="card kpi-card">
          <div class="t-12 kpi-label">做饭次数</div>
          <div class="kpi-val num">
            {{ prefData?.totalCookCount ?? 0 }}<span class="kpi-unit">次</span>
          </div>
          <div class="t-12 kpi-sub">近 {{ days }} 天下厨记录</div>
        </article>

        <article class="card kpi-card">
          <div class="t-12 kpi-label">用掉临期食材</div>
          <div class="kpi-val num kpi-rescue">
            {{ wasteData?.expiringRescueCount ?? 0 }}<span class="kpi-unit">批</span>
          </div>
          <div class="t-12 kpi-sub num">
            抢救率 {{ formatPercent(wasteData?.expiringRescueRate) }}
          </div>
        </article>

        <article class="card kpi-card">
          <div class="t-12 kpi-label">扔掉的食材</div>
          <div class="kpi-val num kpi-discard">
            {{ wasteData?.discardedBatchCount ?? 0 }}<span class="kpi-unit">批</span>
          </div>
          <div class="t-12 kpi-sub num">浪费率 {{ formatPercent(wasteData?.wasteRate) }}</div>
        </article>
      </section>

      <!-- 每日入库/用掉/扔掉分组柱状图 -->
      <section class="card card-pad chart-card">
        <div class="chart-head">
          <div>
            <h3 class="h-16">每日食材流向</h3>
            <p v-if="trendData" class="t-12 num">
              累计入库 {{ trendData.totalInboundCount }} 次 · 用掉
              {{ trendData.totalConsumeCount }} 次 · 扔掉 {{ trendData.totalDiscardCount }} 次
            </p>
          </div>
        </div>
        <div
          ref="chartElRef"
          class="chart-box"
          role="img"
          :aria-label="`近 ${days} 天每日食材入库、用掉与扔掉趋势图`"
        />
      </section>

      <!-- 拿手菜 TOP 5 -->
      <section class="card card-pad top-card">
        <div class="top-head">
          <h3 class="h-16">拿手菜 TOP 5</h3>
          <RouterLink v-if="topFiveRecipes.length > 0" to="/records" class="t-12 link-more">
            查看全部做菜记录
          </RouterLink>
        </div>

        <div v-if="topFiveRecipes.length === 0" class="empty-state compact-empty">
          <AppIcon name="chef" :size="26" />
          <div class="h-16">这段时间还没有做过菜</div>
          <div class="t-13">从今天的一道菜开始，常做的菜会自动排到拿手榜里</div>
          <RouterLink to="/plan" class="btn btn-primary btn-sm">去看看今天吃什么</RouterLink>
        </div>

        <ul v-else class="top-list">
          <li v-for="(dish, idx) in topFiveRecipes" :key="dish.dishName" class="top-row">
            <span class="rank-num num">{{ idx + 1 }}</span>
            <AssetThumb
              kind="recipe"
              :name="dish.dishName"
              size="44"
              :alt="dish.dishName"
            />
            <div class="top-mid">
              <div class="top-title-line">
                <strong class="truncate">{{ dish.dishName }}</strong>
                <span class="t-12 num">
                  做过 {{ dish.cookCount }} 次 · {{ formatAvgRating(dish.avgRating) }}
                </span>
              </div>
              <div class="top-bar-track" aria-hidden="true">
                <div class="top-bar-fill" :style="{ width: recipeBarWidth(dish.cookCount) }" />
              </div>
            </div>
          </li>
        </ul>
      </section>
    </template>
  </div>
</template>

<style scoped>
.summary-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.summary-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.err-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border-color: var(--exp-expired);
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.kpi-card {
  padding: 16px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.kpi-val {
  font-size: 28px;
  font-weight: 700;
  line-height: 1.2;
  color: var(--text-1);
}

.kpi-unit {
  font-size: 13px;
  font-weight: 500;
  margin-left: 4px;
  color: var(--text-2);
}

.kpi-rescue {
  color: var(--exp-fresh);
}

.kpi-discard {
  color: var(--exp-expired);
}

.kpi-sub {
  line-height: 1.35;
}

.chart-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.chart-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.chart-box {
  width: 100%;
  height: 290px;
}

.top-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.top-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.link-more {
  color: var(--brand);
  text-decoration: none;
  font-weight: 600;
}

.compact-empty {
  padding: 24px 12px;
}

.top-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.top-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.rank-num {
  width: 20px;
  font-size: 14px;
  font-weight: 700;
  color: var(--brand);
  text-align: center;
  flex-shrink: 0;
}

.top-mid {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.top-title-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.top-bar-track {
  width: 100%;
  height: 8px;
  border-radius: 999px;
  background: var(--ice-cell);
  overflow: hidden;
}

.top-bar-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--ice-600);
}

@media (max-width: 767px) {
  .kpi-grid {
    gap: 8px;
  }

  .kpi-card {
    padding: 12px 10px;
  }

  .kpi-val {
    font-size: 22px;
  }

  .kpi-sub {
    font-size: 11px;
  }

  .chart-box {
    height: 240px;
  }

  .top-title-line {
    flex-direction: column;
    align-items: flex-start;
    gap: 2px;
  }
}
</style>
