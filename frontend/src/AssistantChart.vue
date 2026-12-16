<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init, use } from 'echarts/core'
import { BarChart, LineChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { Refresh } from '@element-plus/icons-vue'
import { ElButton } from 'element-plus'

use([BarChart, LineChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer])

const props = defineProps({
  spec: { type: Object, required: true },
  refreshing: { type: Boolean, default: false },
  errorMessage: { type: String, default: '' },
})
const emit = defineEmits(['refresh'])
const chartElement = ref(null)
const chartFailure = ref(false)
const tableRows = computed(() => (props.spec.categories || []).map((category, index) => ({
  category,
  values: (props.spec.series || []).map(series => series.values?.[index] ?? null),
  records: (props.spec.series || []).map(series => series.recordCounts?.[index] ?? null),
  students: (props.spec.series || []).map(series => series.studentCounts?.[index] ?? null),
})))
let chart
let observer

function renderChart() {
  if (!chartElement.value || !props.spec) return
  if (!chartElement.value.clientWidth || !chartElement.value.clientHeight) return
  try {
    if (!chart) chart = init(chartElement.value)
    const visualType = props.spec.chartType === 'LINE' ? 'line' : 'bar'
    const hasMultipleSeries = props.spec.series.length > 1
    const metric = props.spec.metric
    const compact = chartElement.value.clientWidth < 360
    const labelRotation = compact ? 38 : props.spec.categories.length > 6 ? 25 : 0
    const max = ['ARITHMETIC_AVERAGE', 'PASS_RATE'].includes(metric) ? 100 : metric === 'TERM_GPA' ? 4 : undefined
    chart.setOption({
      animation: false,
      aria: { enabled: true, label: { enabled: true, description: `${props.spec.title}，单位${props.spec.unit}` } },
      color: ['#317852', '#5f89ad', '#bc8150', '#7e72a7', '#4f968d', '#c1616b', '#8a9b48', '#73808b'],
      grid: { left: 52, right: 20, top: hasMultipleSeries ? 42 : 24, bottom: compact ? 88 : 58, containLabel: true },
      legend: hasMultipleSeries ? { top: 4, type: 'scroll', textStyle: { color: '#65736b', fontSize: 11 } } : { show: false },
      tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, valueFormatter: value => value == null ? '暂无数据' : `${value} ${props.spec.unit}` },
      xAxis: { type: 'category', data: props.spec.categories, axisLabel: { interval: 0, hideOverlap: true, margin: 12, rotate: labelRotation, color: '#65736b' }, axisLine: { lineStyle: { color: '#dce4dd' } } },
      yAxis: { type: 'value', name: props.spec.unit, min: 0, max, nameTextStyle: { color: '#78867e', fontSize: 11 }, axisLabel: { color: '#78867e' }, splitLine: { lineStyle: { color: '#edf1ed' } } },
      series: props.spec.series.map(series => ({
        name: series.name,
        type: visualType,
        data: series.values,
        connectNulls: false,
        smooth: false,
        showSymbol: props.spec.chartType === 'LINE',
        symbolSize: 6,
        barMaxWidth: 38,
        emphasis: { focus: 'series' },
      })),
    }, true)
    chartFailure.value = false
  } catch {
    observer?.disconnect()
    observer = undefined
    chart?.dispose()
    chart = undefined
    chartFailure.value = true
  }
}

onMounted(async () => {
  await nextTick()
  renderChart()
  if (chartElement.value && 'ResizeObserver' in window) {
    observer = new ResizeObserver(() => {
      chart?.resize()
      renderChart()
    })
    observer.observe(chartElement.value)
  }
})
watch(() => props.spec, () => nextTick(renderChart), { deep: true })
onBeforeUnmount(() => {
  observer?.disconnect()
  if (chart) {
    chart.dispose()
    chart = undefined
  }
})
</script>

<template>
  <section class="assistant-chart-card" :aria-label="spec.title">
    <header class="assistant-chart-heading">
      <div><h3>{{ spec.title }}</h3><span>{{ spec.scopeLabel }} · {{ spec.unit }}</span></div>
      <div class="assistant-chart-actions">
        <span class="assistant-chart-type">{{ spec.chartType === 'LINE' ? '趋势' : spec.chartType === 'DISTRIBUTION' ? '分布' : '对比' }}</span>
        <el-button text :icon="Refresh" :loading="refreshing" :disabled="refreshing" aria-label="刷新图表数据" @click="emit('refresh')">刷新数据</el-button>
      </div>
    </header>
    <p v-if="errorMessage" class="assistant-chart-refresh-error" role="alert">{{ errorMessage }}</p>
    <div v-if="spec.categories.length && spec.series.length && !chartFailure" ref="chartElement" class="assistant-chart-canvas" role="img" :aria-label="`${spec.title}，单位${spec.unit}`" />
    <p v-else class="assistant-chart-unavailable" role="status">{{ chartFailure ? '图表暂时无法显示，数据表仍可查看。' : '当前没有可绘制的数据。' }}</p>
    <div class="assistant-chart-table-wrap" role="region" :aria-label="`${spec.title}数据表`" tabindex="0">
      <table class="assistant-chart-table">
        <thead><tr><th>分类</th><th v-for="(series, index) in spec.series" :key="`v-${index}`">{{ series.name }}（{{ spec.unit }}）</th><th v-for="(series, index) in spec.series" :key="`r-${index}`">{{ series.name }}记录数</th><th v-for="(series, index) in spec.series" :key="`s-${index}`">{{ series.name }}学生数</th></tr></thead>
        <tbody><tr v-for="(row, rowIndex) in tableRows" :key="`${row.category}-${rowIndex}`"><th scope="row">{{ row.category }}</th><td v-for="(value, index) in row.values" :key="`v-${rowIndex}-${index}`">{{ value ?? '—' }}</td><td v-for="(count, index) in row.records" :key="`r-${rowIndex}-${index}`">{{ count ?? '—' }}</td><td v-for="(count, index) in row.students" :key="`s-${rowIndex}-${index}`">{{ count ?? '—' }}</td></tr></tbody>
      </table>
    </div>
    <ul v-if="spec.warnings?.length" class="assistant-chart-warnings"><li v-for="warning in spec.warnings" :key="warning">{{ warning }}</li></ul>
  </section>
</template>
