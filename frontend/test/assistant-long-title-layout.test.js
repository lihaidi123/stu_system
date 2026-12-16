import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

test('long AI session titles cannot displace the thread toolbar', () => {
  assert.match(css, /\.assistant-thread\s*\{[^}]*min-width:\s*0/s)
  assert.match(css, /\.assistant-thread-top\s*>\s*span\s*\{[^}]*min-width:\s*0[^}]*overflow:\s*hidden[^}]*text-overflow:\s*ellipsis[^}]*white-space:\s*nowrap/s)
  assert.match(css, /\.assistant-thread-tools\s*\{[^}]*justify-content:\s*flex-end[^}]*gap:\s*8px/s)
  assert.match(css, /\.assistant-chart-card\s*\{[^}]*grid-template-columns:\s*minmax\(0,\s*1fr\)[^}]*width:\s*100%/s)
  assert.match(css, /\.assistant-chart-heading h3\s*\{[^}]*overflow-wrap:\s*anywhere/s)
})
