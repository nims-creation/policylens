import test from 'node:test'
import assert from 'node:assert/strict'
import http from 'node:http'
import { fileURLToPath } from 'node:url'
import { Client } from '@modelcontextprotocol/sdk/client/index.js'
import { StdioClientTransport } from '@modelcontextprotocol/sdk/client/stdio.js'

test('an MCP host can discover tools and read a policy page via stdio', async () => {
  const api = http.createServer((req, res) => {
    res.writeHead(req.url === '/api/policy-versions/3/pages/12' ? 200 : 404)
    res.end(JSON.stringify({ pageNumber: 12, text: 'Demo clause' }))
  })
  await new Promise(resolve => api.listen(0, '127.0.0.1', resolve))
  const client = new Client({ name: 'contract-test', version: '1' })
  try {
    await client.connect(new StdioClientTransport({
      command: process.execPath, args: [fileURLToPath(new URL('./server.mjs', import.meta.url))],
      env: { POLICYLENS_BASE_URL: 'http://127.0.0.1:' + api.address().port },
    }))
    const listed = await client.listTools()
    assert.equal(listed.tools.length, 3)
    const result = await client.callTool({ name: 'read_policy_page', arguments: { policyVersionId: 3, pageNumber: 12 } })
    assert.equal(JSON.parse(result.content[0].text).text, 'Demo clause')
  } finally {
    await client.close()
    api.close()
  }
})

test('assistant binds model-selected tools to the current claim and policy', async () => {
  const { review } = await import('./assistant.mjs')
  const called = []
  const client = { async callTool(input) {
    called.push(input)
    return { content: [{ text: JSON.stringify({ policyVersionId: 3, pageNumber: 12 }) }] }
  } }
  const reply = parts => ({ candidates: [{ content: { role: 'model', parts } }] })
  const answer = await review(client, 'CL-selected', 'Which page?', async request =>
    request.contents.length === 1 ? reply([{ functionCall: { name: 'read_policy_page', args: { pageNumber: 12, policyVersionId: 99 } } }]) :
      reply([{ text: 'See page 12.' }]))
  assert.equal(answer, 'See page 12.')
  assert.deepEqual(called[1].arguments, { pageNumber: 12, policyVersionId: 3 })
})
