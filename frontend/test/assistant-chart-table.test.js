import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const component = await readFile(new URL('../src/AssistantChart.vue', import.meta.url), 'utf8')
const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

test('AI chart data table tolerates missing arrays and duplicate categories', () => {
  assert.match(component, /series\.values\?\./)
  assert.match(component, /series\.recordCounts\?\./)
  assert.match(component, /series\.studentCounts\?\./)
  assert.match(component, /row\.category\}-\$\{rowIndex\}/)
})

test('AI chart table keeps long columns inside a keyboard-scrollable region', () => {
  assert.match(component, /class="assistant-chart-table-wrap" role="region"[^>]*tabindex="0"/)
  assert.match(css, /\.assistant-chart-table\s*\{[^}]*width:\s*max-content[^}]*min-width:\s*100%/s)
  assert.match(css, /\.assistant-chart-table th, \.assistant-chart-table td\s*\{[^}]*overflow-wrap:\s*anywhere/s)
})
