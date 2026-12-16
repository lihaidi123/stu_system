<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init, use } from 'echarts/core'
import { LineChart, PieChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

use([LineChart, PieChart, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer])

const props = defineProps({
  kind: { type: String, required: true },
  distribution: { type: Array, default: () => [] },
  terms: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  ariaLabel: { type: String, default: '图表' },
  emptyText: { type: String, default: '暂无可绘制数据' },
})

const chartElement = ref(null)
const chartFailure = ref(false)
let chart
let observer

const hasData = computed(() => props.kind === 'distribution'
  ? props.distribution.some(item => Number(item.count) > 0)
  : props.terms.length > 0)

function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"']/g, character => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
  })[character])
}

function option() {
  if (props.kind === 'distribution') {
    const data = props.distribution
      .filter(item => Number(item.count) > 0)
      .map(item => ({ name: item.range, value: Number(item.count) }))
    return {
      animation: false,
      color: ['#317852', '#5f89ad', '#bc8150', '#7e72a7', '#4f968d', '#c1616b', '#8a9b48', '#73808b'],
      tooltip: { trigger: 'item', formatter: params => `${escapeHtml(params.name)}：${params.value} 条（${params.percent}%）` },
      legend: { bottom: 0, type: 'scroll', textStyle: { color: '#65736b', fontSize: 11 } },
      series: [{
        name: '成绩记录',
        type: 'pie',
        radius: ['42%', '68%'],
        center: ['50%', '44%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: '#fff', borderWidth: 2 },
        label: { formatter: params => `${params.name}\n${params.value} 条` },
        labelLine: { length: 8, length2: 8 },
        data,
      }],
    }
  }
  return {
    animation: false,
    color: ['#317852', '#bc8150', '#5f89ad'],
    tooltip: {
      trigger: 'axis',
      formatter: params => {
        const rows = Array.isArray(params) ? params : [params]
        const term = escapeHtml(rows[0]?.axisValueLabel || '')
        return [term, ...rows.map(item => {
          const suffix = item.seriesName === 'GPA' ? '' : item.seriesName === '及格率' ? '%' : ' 分'
          const value = item.value == null || item.value === '' ? '—' : `${item.value}${suffix}`
          return `${item.marker}${escapeHtml(item.seriesName)}：${value}`
        })].join('<br/>')
      },
    },
    legend: { top: 0, type: 'scroll', textStyle: { color: '#65736b', fontSize: 11 } },
    grid: { left: 56, right: 56, top: 42, bottom: 36, containLabel: true },
    xAxis: {
      type: 'category',
      data: props.terms.map(item => item.termName),
      axisLabel: { interval: 0, hideOverlap: true, color: '#65736b' },
      axisLine: { lineStyle: { color: '#dce4dd' } },
    },
    yAxis: [
      { type: 'value', name: '分 / %', min: 0, max: 100, nameTextStyle: { color: '#78867e', fontSize: 11 }, axisLabel: { color: '#78867e' }, splitLine: { lineStyle: { color: '#edf1ed' } } },
      { type: 'value', name: 'GPA', min: 0, max: 4, nameTextStyle: { color: '#78867e', fontSize: 11 }, axisLabel: { color: '#78867e' }, splitLine: { lineStyle: { color: '#edf1ed' } } },
    ],
    series: [
      { name: '平均分', type: 'line', yAxisIndex: 0, data: props.terms.map(item => item.averageScore), symbolSize: 6, connectNulls: false },
      { name: '及格率', type: 'line', yAxisIndex: 0, data: props.terms.map(item => item.passRate), symbolSize: 6, connectNulls: false },
      { name: 'GPA', type: 'line', yAxisIndex: 1, data: props.terms.map(item => item.gpa), symbolSize: 6, connectNulls: false },
    ],
  }
}

function renderChart() {
  if (!hasData.value || !chartElement.value) return
  if (!chartElement.value.clientWidth || !chartElement.value.clientHeight) return
  try {
    if (!chart) chart = init(chartElement.value)
    chart.setOption(option(), true)
    chartFailure.value = false
  } catch {
    observer?.disconnect()
    observer = undefined
    chart?.dispose()
    chart = undefined
    chartFailure.value = true
  }
}

function observe() {
  if (!chartElement.value || !('ResizeObserver' in window)) return
  observer = new ResizeObserver(() => {
    chart?.resize()
    renderChart()
  })
  observer.observe(chartElement.value)
}

onMounted(async () => {
  await nextTick()
  renderChart()
  observe()
})

watch(() => [props.kind, props.distribution, props.terms], async () => {
  if (hasData.value) {
    chartFailure.value = false
    await nextTick()
    renderChart()
    if (!observer) observe()
  } else {
    observer?.disconnect()
    observer = undefined
    chart?.dispose()
    chart = undefined
  }
}, { deep: true })

onBeforeUnmount(() => {
  observer?.disconnect()
  if (chart) {
    chart.dispose()
    chart = undefined
  }
})
</script>

<template>
  <div v-if="hasData && !chartFailure" ref="chartElement" class="overview-chart-canvas" role="img" :aria-label="ariaLabel"></div>
  <p v-else-if="loading" class="overview-chart-empty" role="status">正在读取图表数据…</p>
  <p v-else class="overview-chart-empty" role="status">{{ chartFailure ? '图表暂时无法显示，请稍后重试。' : emptyText }}</p>
</template>

<style scoped>
.overview-chart-canvas { width: 100%; height: 260px; }
.overview-chart-empty { display: grid; min-height: 220px; margin: 0; place-items: center; color: var(--nw-muted); font-size: 13px; }
</style>
