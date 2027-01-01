import { readdir, readFile } from 'node:fs/promises'
import { join } from 'node:path'

const tokens = JSON.parse(await readFile('tokens.json', 'utf8'))
const names = new Set([...Object.keys(tokens.light), ...Object.keys(tokens.shared), 'rail', 'heading'])
const literal = /#[a-f\d]{3,8}\b|\b(?:rgb|hsl|oklch|lab)a?\(|\d(?:px|rem|em|pt)\b/i
for (const file of await readdir('src', { recursive: true })) {
  if (!/\.(css|tsx)$/.test(file) || file.endsWith('.generated.css')) continue
  const source = await readFile(join('src', file), 'utf8')
  source.split('\n').forEach((line, i) => {
    // Custom properties are not valid in media query conditions.
    if (literal.test(line.replace('@media (max-width: 767px)', ''))) {
      throw new Error(`${file}:${i + 1} Move the literal color or dimension to tokens.json`)
    }
    for (const [, name] of line.matchAll(/var\(--([\w-]+)/g)) {
      if (!names.has(name)) throw new Error(`${file}:${i + 1} Unknown token ${name}`)
    }
  })
}
