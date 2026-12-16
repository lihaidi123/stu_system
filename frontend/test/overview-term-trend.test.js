import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

test('overview renders semester trends as a line chart and score bands as a pie chart with ECharts', async () => {
  const workspace = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
  const chart = await readFile(new URL('../src/OverviewChart.vue', import.meta.url), 'utf8')

  assert.match(workspace, /<OverviewChart kind="distribution" :distribution="analytics\?\.scoreDistribution \|\| \[\]"/)
  assert.match(workspace, /<OverviewChart kind="trend" :terms="analytics\?\.terms \|\| \[\]"/)
  assert.match(chart, /import \{ LineChart, PieChart \} from 'echarts\/charts'/)
  assert.match(chart, /type: 'line'/)
  assert.match(chart, /type: 'pie'/)
  assert.match(workspace, /aria-label="成绩区间占比饼图"/)
  assert.match(workspace, /aria-label="学期趋势折线图"/)
})
