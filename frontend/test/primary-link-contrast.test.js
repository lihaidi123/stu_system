import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import test from 'node:test'

const source = await readFile(new URL('../src/role-workspace.css', import.meta.url), 'utf8')

function relativeLuminance(hex) {
  const channels = hex.match(/[0-9a-f]{2}/gi).map(value => parseInt(value, 16) / 255)
    .map(value => value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4)
  return channels[0] * 0.2126 + channels[1] * 0.7152 + channels[2] * 0.0722
}

test('primary link buttons retain readable text on transparent backgrounds', () => {
  const filledRule = source.match(/\.new-shell \.el-button--primary:not\(\.is-link\)\s*\{([^}]*)\}/)
  const linkRule = source.match(/\.new-shell \.el-button--primary\.is-link\s*\{([^}]*)\}/)

  assert.ok(filledRule, 'white text styling must be limited to filled primary buttons')
  assert.match(filledRule[1], /(?:^|;)\s*color:\s*#fff(?:;|$)/i,
    'filled primary buttons must keep white text on their blue fill')
  assert.ok(linkRule, 'primary link buttons need their own transparent-background color')
  const color = linkRule[1].match(/(?:^|;)\s*color:\s*(#[0-9a-f]{6})\s*(?:;|$)/i)?.[1]
  assert.ok(color, 'link text color must be explicit so it cannot inherit white button text')
  const luminance = relativeLuminance(color)
  assert.ok((1.05 / (luminance + 0.05)) >= 4.5,
    'primary link text must retain at least 4.5:1 contrast against the white panel')
})
