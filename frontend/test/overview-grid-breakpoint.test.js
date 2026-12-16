import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

test('overview tables stack below the desktop two-column breakpoint', async () => {
  const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')
  const media = css.match(/@media \(max-width: 900px\)\s*\{([\s\S]*?)\n\}/)

  assert.ok(media, 'the workbench must keep its desktop compression breakpoint')
  assert.match(media[1], /\.overview-grid\s*\{[^}]*grid-template-columns:\s*minmax\(0,\s*1fr\)/,
    'score and course tables need a full-width row when side-by-side columns clip their data')
})

test('summary heading and actions stack at narrow dashboard widths', async () => {
  const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')
  const start = css.indexOf('@media (max-width: 900px)')
  const end = css.indexOf('\n@media', start + 1)
  const media = css.slice(start, end === -1 ? css.length : end)

  assert.notEqual(start, -1)
  assert.match(media, /\.overview-ai-summary-heading\s*\{[^}]*flex-direction:\s*column/,
    'heading content must not share a compressed row with the controls')
  assert.match(media, /\.overview-ai-actions\s*\{[^}]*width:\s*100%/,
    'summary actions should get a full-width row on narrow layouts')
})
