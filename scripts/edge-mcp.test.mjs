import test from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { EDGE_TOOLS, normalizeCdpEndpoint, validateNavigationUrl } from './edge-mcp.mjs';

const here = path.dirname(fileURLToPath(import.meta.url));
const serverPath = path.join(here, 'edge-mcp.mjs');

test('CDP endpoint is loopback-only', () => {
  assert.equal(normalizeCdpEndpoint('http://localhost:9222'), 'http://localhost:9222');
  assert.equal(normalizeCdpEndpoint('http://127.0.0.1:9333/path'), 'http://127.0.0.1:9333');
  assert.equal(normalizeCdpEndpoint('http://[::1]:9222'), 'http://[::1]:9222');
  assert.throws(() => normalizeCdpEndpoint('http://192.168.1.10:9222'), /loopback/);
  assert.throws(() => normalizeCdpEndpoint('https://localhost:9222'), /http:\/\//);
});

test('navigation accepts ordinary web URLs and rejects unsafe schemes or embedded credentials', () => {
  assert.equal(validateNavigationUrl('https://example.org/watch?id=1'), 'https://example.org/watch?id=1');
  assert.throws(() => validateNavigationUrl('javascript:alert(1)'), /Only HTTP and HTTPS/);
  assert.throws(() => validateNavigationUrl('file:///C:/Users/test.txt'), /Only HTTP and HTTPS/);
  assert.throws(() => validateNavigationUrl('https://user:password@example.org/'), /embedded credentials/);
});

test('MCP stdio handshake advertises browser tools and rejects unsafe navigation before connecting', () => {
  const input = [
    { jsonrpc: '2.0', id: 1, method: 'initialize', params: { protocolVersion: '2025-03-26' } },
    { jsonrpc: '2.0', method: 'notifications/initialized' },
    { jsonrpc: '2.0', id: 2, method: 'tools/list' },
    { jsonrpc: '2.0', id: 3, method: 'tools/call', params: { name: 'edge_navigate', arguments: { url: 'javascript:alert(1)' } } },
  ].map((message) => JSON.stringify(message)).join('\n');
  const result = spawnSync(process.execPath, [serverPath], { input, encoding: 'utf8', timeout: 5000 });
  assert.equal(result.status, 0, result.stderr);
  const replies = result.stdout.trim().split(/\r?\n/).map((line) => JSON.parse(line));
  assert.equal(replies.length, 3);
  assert.equal(replies[0].result.serverInfo.name, 'morrow-edge-control');
  assert.equal(replies[0].result.protocolVersion, '2025-03-26');
  const names = replies[1].result.tools.map((tool) => tool.name);
  assert.deepEqual(names, EDGE_TOOLS.map((tool) => tool.name));
  assert.ok(names.includes('edge_inspect'));
  assert.ok(names.includes('edge_fill'));
  assert.equal(replies[2].result.isError, true);
  assert.match(replies[2].result.content[0].text, /Only HTTP and HTTPS/);
});
