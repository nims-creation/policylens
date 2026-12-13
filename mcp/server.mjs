import { apiFetch } from '../dev/private-api.mjs'
import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js'
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js'
import { z } from 'zod'

const server = new McpServer({ name: 'policylens', version: '1.0.0' })
const origin = process.env.POLICYLENS_BASE_URL || 'http://127.0.0.1:8081'
const claimReference = z.string().uuid().or(z.string().regex(/^CL-[\da-f-]{36}$/i))
const id = z.number().int().positive()

function lookup(name, description, inputSchema, pathFor) {
  server.registerTool(name, { description, inputSchema, annotations: { readOnlyHint: true } }, async input => {
    const response = await apiFetch(new URL(pathFor(input), origin), { signal: AbortSignal.timeout(30000) })
    if (!response.ok) return { isError: true, content: [{ type: 'text', text: `PolicyLens HTTP ${response.status}` }] }
    return { content: [{ type: 'text', text: JSON.stringify(await response.json()) }] }
  })
}
lookup('lookup_claim', 'Read a claim and its current reviewer status.', { claimReference },
  input => '/api/claims/' + encodeURIComponent(input.claimReference))
lookup('compare_claim_amounts', 'Compare a bill and claim form and return source pages and amounts.',
  { claimReference, billDocumentId: id, formDocumentId: id }, input =>
    `/api/claims/${encodeURIComponent(input.claimReference)}/review/amount-comparison?` +
    new URLSearchParams({ billDocumentId: input.billDocumentId, formDocumentId: input.formDocumentId }))
lookup('read_policy_page', 'Read a source page from the registered policy wording.',
  { policyVersionId: id, pageNumber: id }, input => `/api/policy-versions/${input.policyVersionId}/pages/${input.pageNumber}`)

await server.connect(new StdioServerTransport())
