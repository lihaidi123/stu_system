import { readdir, readFile } from 'node:fs/promises'
import { resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const projectRoot = resolve(fileURLToPath(new URL('../..', import.meta.url)))
const evidenceDirectory = resolve(projectRoot, 'docs/evidence/stage5/role-state')
const documents = [
  resolve(evidenceDirectory, 'QA22-STATE-MATRIX.md'),
  resolve(evidenceDirectory, 'README.md'),
]
const evidenceFiles = new Set(await readdir(evidenceDirectory))
const references = []
const matchedImageFiles = new Set()

for (const document of documents) {
  const source = await readFile(document, 'utf8')
  for (const match of source.matchAll(/`([^`]+\.png)`|\]\(([^)]+\.png)\)/g)) {
    references.push({ document, reference: match[1] || match[2] })
  }
}

function expandAlternatives(pattern) {
  if (pattern.startsWith('...')) return null
  const group = pattern.match(/\{([^{}]+)\}/)
  if (!group) return [pattern]
  if (group[1].includes('|') || !group[1].includes(',')) return null
  return group[1].split(',').flatMap(value => expandAlternatives(pattern.replace(group[0], value)))
}

function expandDateRange(pattern) {
  const range = pattern.match(/(\d{4}-\d{2}-)(\d{2})\.\.(\d{2})/)
  if (!range) return [pattern]
  const start = Number(range[2])
  const end = Number(range[3])
  if (end < start || end - start > 31) throw new Error(`Invalid screenshot date range: ${pattern}`)
  return Array.from({ length: end - start + 1 }, (_, index) =>
    pattern.replace(range[0], `${range[1]}${String(start + index).padStart(2, '0')}`),
  ).flatMap(expandDateRange)
}

function globExpression(pattern) {
  return new RegExp(`^${[...pattern].map(character => {
    if (character === '*') return '.*'
    if (character === '?') return '.'
    return /[.+^${}()|[\]\\]/.test(character) ? `\\${character}` : character
  }).join('')}$`)
}

function matches(pattern) {
  const alternatives = expandAlternatives(pattern)
  if (alternatives === null) return { template: true, matches: [] }
  const expandedDates = alternatives.flatMap(expandDateRange)
  const found = new Set()
  const unmatchedPatterns = []
  for (const candidate of expandedDates) {
    if (candidate.includes('*') || candidate.includes('?')) {
      const expression = globExpression(candidate)
      const candidates = [...evidenceFiles].filter(filename => expression.test(filename))
      if (candidates.length === 0) unmatchedPatterns.push(candidate)
      for (const filename of candidates) found.add(filename)
    } else if (evidenceFiles.has(candidate)) {
      found.add(candidate)
    } else {
      found.add(`!missing:${candidate}`)
    }
  }
  return {
    template: false,
    matches: [...found].filter(name => !name.startsWith('!missing:')),
    missing: [...found].filter(name => name.startsWith('!missing:')).map(name => name.slice('!missing:'.length)),
    unmatchedPatterns,
  }
}

const templates = []
const unresolved = []
const absent = []
for (const item of references) {
  const result = matches(item.reference)
  if (result.template) {
    templates.push(item.reference)
  } else if (result.matches.length === 0) {
    unresolved.push(item)
  } else if (result.missing.length > 0 || result.unmatchedPatterns.length > 0) {
    absent.push({ ...item, missing: result.missing, unmatchedPatterns: result.unmatchedPatterns })
  }
  for (const filename of result.matches) matchedImageFiles.add(filename)
}

const pngSignature = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10])
const invalidPngFiles = []
for (const filename of matchedImageFiles) {
  const content = await readFile(resolve(evidenceDirectory, filename))
  const hasHeader = content.length >= 24 &&
    content.subarray(0, 8).equals(pngSignature) &&
    content.readUInt32BE(8) === 13 &&
    content.toString('ascii', 12, 16) === 'IHDR'
  const width = hasHeader ? content.readUInt32BE(16) : 0
  const height = hasHeader ? content.readUInt32BE(20) : 0
  if (!hasHeader || width < 1 || height < 1) invalidPngFiles.push({ filename, width, height, bytes: content.length })
}

const report = {
  documents: documents.map(path => path.slice(projectRoot.length + 1)),
  referenceCount: references.length,
  matchedReferenceCount: references.length - templates.length - unresolved.length - absent.length,
  uniqueReferencedImageCount: matchedImageFiles.size,
  schematicTemplates: [...new Set(templates)],
  unresolvedPatterns: unresolved,
  incompleteReferences: absent,
  invalidPngFiles,
}
console.log(JSON.stringify(report, null, 2))
if (unresolved.length || absent.length || invalidPngFiles.length) process.exitCode = 1
