import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/RoleWorkspace.vue', import.meta.url), 'utf8')
const css = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

test('file import errors stay inline, accessible, and retryable for grade and account uploads', () => {
  assert.match(source, /ElAlert, ElButton/)
  assert.match(source, /const fileState = reactive\(\{[^}]*error: ''[^}]*\}\)/)
  assert.match(source, /function onFileChange\(file\)\s*\{[^}]*fileState\.error = ''/s)
  assert.match(source, /fileState\.uploading = true\s+fileState\.report = null\s+fileState\.error = ''/)
  assert.match(source, /else fileState\.error = err\.response\?\.data\?\.message \|\| '导入失败，请检查文件并重试'/)
  assert.equal((source.match(/<el-alert v-if="fileState\.error" class="import-error"[^>]*role="alert"/g) || []).length, 2)
  assert.match(css, /\.import-error\s*\{\s*margin-top:\s*10px;\s*\}/)
})
