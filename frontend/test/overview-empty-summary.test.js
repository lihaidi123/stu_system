import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')

test('dashboard no longer renders an AI summary panel or explanation controls', () => {
  assert.doesNotMatch(source, /class="overview-ai-summary"/)
  assert.doesNotMatch(source, /summaryExplanation/)
  assert.doesNotMatch(source, /summaryEnabled/)
  assert.doesNotMatch(source, /explainOverview/)
  assert.doesNotMatch(source, /让 AI 分析趋势/)
  assert.doesNotMatch(source, />AI 摘要</)
})

test('empty grade state remains visible without an AI summary section', () => {
  const overviewStart = source.indexOf('<template v-if="active === \'overview\'">')
  const overviewEnd = source.indexOf('<AssistantView', overviewStart)
  const overview = source.slice(overviewStart, overviewEnd)

  assert.notEqual(overviewStart, -1)
  assert.match(overview, /暂无可用成绩，平均分、GPA 和及格率不计算。/)
  assert.doesNotMatch(overview, /class="overview-ai-summary"/)
})
