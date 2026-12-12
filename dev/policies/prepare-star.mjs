import { createHash } from 'node:crypto'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { fileURLToPath } from 'node:url'

const source = 'https://d28c6jni2fmamz.cloudfront.net/Policy_Star_Comprehensive_Insurance_Policy_V_21_3a414ab104.pdf'
const digest = 'b1dbe8fb78646f75566d47c32b7ebfa27c4071941c8f548224c461ee35a8021f'
const folder = new URL('../../policies/star-health/comprehensive/SHAHLIP26044V092526/', import.meta.url)
const file = new URL('wording.pdf', folder)

async function download() {
  const response = await fetch(source, { signal: AbortSignal.timeout(60000), redirect: 'error' })
  if (!response.ok) throw Error('Star download failed, HTTP ' + response.status)
  return Buffer.from(await response.arrayBuffer())
}

function verify(bytes) {
  if (createHash('sha256').update(bytes).digest('hex') !== digest) {
    throw Error('Unexpected PDF. Verify the insurer, UIN and edition before adding a new source.')
  }
}

const bytes = process.argv[2] ? await readFile(process.argv[2]) : await download()
verify(bytes)
await mkdir(folder, { recursive: true })
try {
  await writeFile(file, bytes, { flag: 'wx' })
} catch (err) {
  if (err.code !== 'EEXIST') throw err
  verify(await readFile(file))
}
console.log('Verified Star Comprehensive SHAHLIP26044V092526 at', fileURLToPath(file))
