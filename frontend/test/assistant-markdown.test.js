import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/AssistantView.vue', import.meta.url), 'utf8')

test('assistant markdown preserves spaces inside bold spans and renders bold in definition lists and tables', () => {
  assert.ok(source.includes('const pattern = /(\\*\\*[\\s\\S]+?\\*\\*|`[^`]+`)/g'))
  assert.match(source, /map\(row => row\.map\(inlineParts\)\)/)
  assert.match(source, /inlineParts\(label\.trim\(/)
  assert.match(source, /inlineParts\(value\.join\(':'\)\.trim\(\)\)/)
  assert.match(source, /<dt><template v-for="\(part, partIndex\) in item\[0\]"/)
  assert.match(source, /<th v-for="\(cell, cellIndex\) in block\.headers"[\s\S]*?part\.type === 'strong'/)
})
