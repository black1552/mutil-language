// Uploads the built plugin zip to JetBrains Marketplace.
//
// Usage (PowerShell):
//   $env:MARKETPLACE_TOKEN = "<JetBrains Marketplace permanent token>"
//   node scripts/upload-to-marketplace.mjs
//   node scripts/upload-to-marketplace.mjs build/distributions/multi-language-0.1.0.zip
//
// The token is a *permanent token* from https://plugins.jetbrains.com/author/me/tokens
// (it is tied to the JetBrains account that owns the plugin). Never commit it.
// This script never writes the token anywhere.
import fs from 'node:fs'
import path from 'node:path'

const token = process.env.MARKETPLACE_TOKEN
if (!token) {
    console.error('MARKETPLACE_TOKEN is not set. Create one at https://plugins.jetbrains.com/author/me/tokens')
    process.exit(1)
}

const file = process.argv[2] ?? 'build/distributions/multi-language-0.1.0.zip'
const absolute = path.resolve(file)
if (!fs.existsSync(absolute)) {
    console.error(`Plugin archive not found: ${absolute}`)
    console.error('Run `gradlew.bat buildPlugin` first.')
    process.exit(1)
}

const body = new FormData()
body.append('xmlId', process.env.MARKETPLACE_XML_ID ?? 'io.github.black1552.multilanguage')
body.append(
    'pluginFile',
    new Blob([fs.readFileSync(absolute)], { type: 'application/zip' }),
    path.basename(absolute),
)

const response = await fetch('https://plugins.jetbrains.com/plugin/uploadPlugin', {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body,
})

const text = await response.text()
console.log(`HTTP ${response.status}`)
console.log(text)
if (!response.ok) process.exit(1)
