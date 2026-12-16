import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

test('AI chart refresh button has a visible keyboard focus indicator', () => {
  assert.match(css, /\.assistant-chart-actions\s+\.el-button\.is-text:not\(\.is-disabled\):focus-visible\s*\{[^}]*outline:\s*2px solid/s)
})

test('AI chart long titles and table content stay inside the chart card width', () => {
  assert.match(css, /\.assistant-chart-card\s*\{[^}]*grid-template-columns:\s*minmax\(0,\s*1fr\)[^}]*min-width:\s*0/s)
  assert.match(css, /\.assistant-chart-heading\s*\{[^}]*width:\s*100%[^}]*min-width:\s*0/s)
  assert.match(css, /\.assistant-chart-heading h3\s*\{[^}]*overflow-wrap:\s*anywhere/s)
  assert.match(css, /\.assistant-chart-table-wrap\s*\{[^}]*width:\s*100%[^}]*min-width:\s*0[^}]*overflow-x:\s*auto/s)
})
