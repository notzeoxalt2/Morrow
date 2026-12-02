#!/usr/bin/env node

/**
 * Local stdio MCP server for Microsoft Edge's DevTools Protocol.
 *
 * Run with `node scripts/edge-mcp.mjs` after starting Edge with remote debugging enabled.
 * `node scripts/edge-mcp.mjs launch` starts a separate Edge profile for the MCP connection.
 * The server only accepts a loopback CDP endpoint; it never exposes a network listener.
 */

import { spawn } from 'node:child_process';
import { createInterface } from 'node:readline';
import { existsSync, mkdirSync } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

const SERVER_INFO = { name: 'morrow-edge-control', version: '0.1.0' };
const SUPPORTED_PROTOCOLS = new Set(['2024-11-05', '2025-03-26', '2025-06-18', '2025-11-25']);
const DEFAULT_PROTOCOL = '2025-03-26';
const MAX_INSPECT_TEXT = 12_000;
const MAX_ACTION_TEXT = 10_000;

export const EDGE_TOOLS = [
  {
    name: 'edge_list_tabs',
    description: 'List open Edge tabs and their IDs, titles, and URLs.',
    inputSchema: { type: 'object', properties: {}, additionalProperties: false },
  },
  {
    name: 'edge_select_tab',
    description: 'Choose the Edge tab that later actions should use by default.',
    inputSchema: {
      type: 'object',
      properties: { tabId: { type: 'string', description: 'ID returned by edge_list_tabs.' } },
      required: ['tabId'], additionalProperties: false,
    },
  },
  {
    name: 'edge_inspect',
    description: 'Read a tab title, URL, visible page text, and labeled controls. Form values are omitted.',
    inputSchema: {
      type: 'object',
      properties: { tabId: { type: 'string' } }, additionalProperties: false,
    },
  },
  {
    name: 'edge_navigate',
    description: 'Navigate the selected Edge tab to an HTTP or HTTPS URL.',
    inputSchema: {
      type: 'object',
      properties: { url: { type: 'string' }, tabId: { type: 'string' } },
      required: ['url'], additionalProperties: false,
    },
  },
  {
    name: 'edge_new_tab',
    description: 'Open a new Edge tab, select it, and optionally navigate to an HTTP or HTTPS URL.',
    inputSchema: {
      type: 'object', properties: { url: { type: 'string' } }, additionalProperties: false,
    },
  },
  {
    name: 'edge_click',
    description: 'Click a visible element using a CSS selector or a button/link label.',
    inputSchema: {
      type: 'object',
      properties: {
        tabId: { type: 'string' },
        selector: { type: 'string', description: 'CSS selector for the element.' },
        text: { type: 'string', description: 'Visible button/link text; exact match is preferred.' },
      },
      additionalProperties: false,
    },
  },
  {
    name: 'edge_fill',
    description: 'Fill a visible input, textarea, or contenteditable element selected by CSS.',
    inputSchema: {
      type: 'object',
      properties: { tabId: { type: 'string' }, selector: { type: 'string' }, text: { type: 'string' } },
      required: ['selector', 'text'], additionalProperties: false,
    },
  },
  {
    name: 'edge_press_key',
    description: 'Press a common navigation key in the selected tab (Enter, Escape, Tab, arrows, etc.).',
    inputSchema: {
      type: 'object', properties: { tabId: { type: 'string' }, key: { type: 'string' } },
      required: ['key'], additionalProperties: false,
    },
  },
  {
    name: 'edge_scroll',
    description: 'Scroll the selected page up or down.',
    inputSchema: {
      type: 'object',
      properties: {
        tabId: { type: 'string' },
        direction: { type: 'string', enum: ['up', 'down'] },
        amount: { type: 'integer', minimum: 100, maximum: 2000 },
      },
      required: ['direction'], additionalProperties: false,
    },
  },
  {
    name: 'edge_back',
    description: 'Go back one page in the selected tab.',
    inputSchema: { type: 'object', properties: { tabId: { type: 'string' } }, additionalProperties: false },
  },
  {
    name: 'edge_screenshot',
    description: 'Capture the selected tab and return its image to the MCP client.',
    inputSchema: { type: 'object', properties: { tabId: { type: 'string' } }, additionalProperties: false },
  },
];

const KEY_CODES = {
  Enter: ['Enter', 'Enter', 13], Escape: ['Escape', 'Escape', 27], Tab: ['Tab', 'Tab', 9],
  Backspace: ['Backspace', 'Backspace', 8], Delete: ['Delete', 'Delete', 46],
  ArrowUp: ['ArrowUp', 'ArrowUp', 38], ArrowDown: ['ArrowDown', 'ArrowDown', 40],
  ArrowLeft: ['ArrowLeft', 'ArrowLeft', 37], ArrowRight: ['ArrowRight', 'ArrowRight', 39],
  Home: ['Home', 'Home', 36], End: ['End', 'End', 35], PageUp: ['PageUp', 'PageUp', 33],
  PageDown: ['PageDown', 'PageDown', 34], Space: [' ', 'Space', 32],
};

let selectedTabId = null;

export function normalizeCdpEndpoint(endpoint = process.env.EDGE_CDP_ENDPOINT) {
  const port = Number(process.env.EDGE_CDP_PORT || 9222);
  if (!endpoint && (!Number.isInteger(port) || port < 1024 || port > 65535)) {
    throw new Error('EDGE_CDP_PORT must be between 1024 and 65535.');
  }
  const raw = endpoint || `http://127.0.0.1:${port}`;
  let url;
  try { url = new URL(raw); } catch { throw new Error('EDGE_CDP_ENDPOINT must be a valid loopback URL.'); }
  const host = url.hostname.toLowerCase();
  if (!['127.0.0.1', 'localhost', '[::1]', '::1'].includes(host)) {
    throw new Error('For safety, Edge MCP only connects to a loopback DevTools endpoint.');
  }
  if (url.protocol !== 'http:') throw new Error('EDGE_CDP_ENDPOINT must use http:// on loopback.');
  return url.origin;
}

export function validateNavigationUrl(value) {
  let url;
  try { url = new URL(value); } catch { throw new Error('Enter a valid HTTP or HTTPS URL.'); }
  if (!['http:', 'https:'].includes(url.protocol)) throw new Error('Only HTTP and HTTPS navigation is allowed.');
  if (url.username || url.password) throw new Error('URLs containing embedded credentials are not allowed.');
  return url.href;
}

function validateSelector(selector) {
  if (typeof selector !== 'string' || !selector.trim() || selector.length > 500) {
    throw new Error('A CSS selector of 1–500 characters is required.');
  }
  return selector;
}

async function fetchJson(url) {
  const response = await fetch(url, { signal: AbortSignal.timeout(4000), headers: { Accept: 'application/json' } });
  if (!response.ok) throw new Error(`Edge DevTools returned HTTP ${response.status} at ${url}.`);
  return response.json();
}

async function listPageTargets() {
  const endpoint = normalizeCdpEndpoint();
  const targets = await fetchJson(`${endpoint}/json/list`);
  return targets.filter((target) => target.type === 'page' && target.webSocketDebuggerUrl);
}

function chooseTarget(targets, requestedId) {
  const wanted = requestedId || selectedTabId;
  const target = wanted ? targets.find((item) => item.id === wanted) : targets[0];
  if (!target) {
    if (wanted) throw new Error(`Edge tab ${wanted} is no longer available. Call edge_list_tabs and select a current tab.`);
    throw new Error('No debuggable Edge page is connected. Start Edge with remote debugging; see scripts/EDGE_MCP.md.');
  }
  return target;
}

class CdpConnection {
  static async connect(url) {
    if (typeof WebSocket !== 'function') throw new Error('This Node.js version lacks built-in WebSocket; use Node.js 22 or newer.');
    const socket = new WebSocket(url);
    await new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error('Timed out connecting to Edge DevTools.')), 5000);
      socket.addEventListener('open', () => { clearTimeout(timer); resolve(); }, { once: true });
      socket.addEventListener('error', () => { clearTimeout(timer); reject(new Error('Could not connect to Edge DevTools WebSocket.')); }, { once: true });
    });
    return new CdpConnection(socket);
  }

  constructor(socket) {
    this.socket = socket;
    this.nextId = 1;
    this.pending = new Map();
    socket.addEventListener('message', (event) => this.onMessage(event.data));
    socket.addEventListener('close', () => this.failAll(new Error('Edge DevTools connection closed.')));
    socket.addEventListener('error', () => this.failAll(new Error('Edge DevTools connection failed.')));
  }

  async onMessage(data) {
    let raw = data;
    if (typeof raw !== 'string') raw = await raw.text();
    let message;
    try { message = JSON.parse(raw); } catch { return; }
    if (!message.id || !this.pending.has(message.id)) return;
    const pending = this.pending.get(message.id);
    this.pending.delete(message.id);
    clearTimeout(pending.timer);
    if (message.error) pending.reject(new Error(message.error.message || 'Edge DevTools request failed.'));
    else pending.resolve(message.result || {});
  }

  send(method, params = {}) {
    const id = this.nextId++;
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pending.delete(id);
        reject(new Error(`Edge DevTools timed out on ${method}.`));
      }, 10_000);
      this.pending.set(id, { resolve, reject, timer });
      this.socket.send(JSON.stringify({ id, method, params }));
    });
  }

  async evaluate(expression) {
    const response = await this.send('Runtime.evaluate', {
      expression, returnByValue: true, awaitPromise: true, userGesture: true,
    });
    if (response.exceptionDetails) {
      throw new Error(response.exceptionDetails.exception?.description || response.exceptionDetails.text || 'Page action failed.');
    }
    return response.result?.value;
  }

  failAll(error) {
    for (const pending of this.pending.values()) {
      clearTimeout(pending.timer);
      pending.reject(error);
    }
    this.pending.clear();
  }

  close() { try { this.socket.close(); } catch { /* already closed */ } }
}

async function withPage(args, operation) {
  const target = chooseTarget(await listPageTargets(), args.tabId);
  const connection = await CdpConnection.connect(target.webSocketDebuggerUrl);
  try {
    await connection.send('Page.enable');
    await connection.send('Runtime.enable');
    return await operation(connection, target);
  } finally { connection.close(); }
}

function textToolResult(text, structuredContent) {
  return { content: [{ type: 'text', text }], ...(structuredContent ? { structuredContent } : {}) };
}

function errorToolResult(error) {
  return { isError: true, content: [{ type: 'text', text: error?.message || String(error) }] };
}

async function callTool(name, args = {}) {
  try {
    switch (name) {
      case 'edge_list_tabs': {
        const tabs = (await listPageTargets()).map(({ id, title, url }) => ({ id, title, url }));
        return textToolResult(JSON.stringify(tabs, null, 2), { tabs });
      }
      case 'edge_select_tab': {
        const tabs = await listPageTargets();
        const tab = tabs.find((item) => item.id === args.tabId);
        if (!tab) throw new Error('That tab ID was not found. Call edge_list_tabs to refresh the list.');
        selectedTabId = tab.id;
        return textToolResult(`Selected Edge tab: ${tab.title || '(untitled)'} — ${tab.url}`, { tabId: tab.id, title: tab.title, url: tab.url });
      }
      case 'edge_inspect':
        return await withPage(args, async (cdp, tab) => {
          const page = await cdp.evaluate(`(() => {
            const clean = value => (value || '').replace(/\\s+/g, ' ').trim();
            const controls = [...document.querySelectorAll('button,a,[role="button"],input,textarea,select,[contenteditable="true"]')]
              .filter(el => { const r = el.getBoundingClientRect(); const s = getComputedStyle(el); return r.width > 0 && r.height > 0 && s.visibility !== 'hidden' && s.display !== 'none'; })
              .slice(0, 100).map(el => ({ tag: el.tagName.toLowerCase(), role: el.getAttribute('role'),
                label: clean(el.getAttribute('aria-label') || el.innerText || el.textContent || el.getAttribute('title') || el.getAttribute('placeholder')),
                placeholder: el.getAttribute('placeholder') || undefined, href: el.tagName === 'A' ? el.href : undefined,
                disabled: Boolean(el.disabled) }));
            const bodyText = clean(document.body?.innerText || '').slice(0, ${MAX_INSPECT_TEXT});
            return { title: document.title, url: location.href, readyState: document.readyState, bodyText, controls };
          })()`);
          const result = { tabId: tab.id, ...page };
          return textToolResult(JSON.stringify(result, null, 2), result);
        });
      case 'edge_navigate': {
        const url = validateNavigationUrl(args.url);
        return await withPage(args, async (cdp) => {
          await cdp.send('Page.navigate', { url });
          return textToolResult(`Navigating Edge to ${url}`, { url });
        });
      }
      case 'edge_new_tab': {
        const url = args.url ? validateNavigationUrl(args.url) : 'about:blank';
        const version = await fetchJson(`${normalizeCdpEndpoint()}/json/version`);
        const browser = await CdpConnection.connect(version.webSocketDebuggerUrl);
        let targetId;
        try { ({ targetId } = await browser.send('Target.createTarget', { url })); }
        finally { browser.close(); }
        selectedTabId = targetId;
        return textToolResult(`Opened and selected Edge tab ${targetId} (${url}).`, { tabId: targetId, url });
      }
      case 'edge_click': {
        if (!args.selector && !args.text) throw new Error('Provide a CSS selector or visible text to click.');
        const selector = args.selector ? validateSelector(args.selector) : null;
        const text = args.text == null ? null : String(args.text).trim().slice(0, 500);
        return await withPage(args, async (cdp) => {
          const result = await cdp.evaluate(`(() => {
            const selector = ${JSON.stringify(selector)};
            const label = ${JSON.stringify(text)};
            let el = selector ? document.querySelector(selector) : null;
            if (!el && label) {
              const candidates = [...document.querySelectorAll('button,a,[role="button"],[tabindex],input[type="button"],input[type="submit"]')];
              const norm = s => (s || '').replace(/\\s+/g, ' ').trim().toLocaleLowerCase();
              el = candidates.find(node => norm(node.innerText || node.value || node.getAttribute('aria-label') || node.title) === norm(label));
              if (!el) el = candidates.find(node => norm(node.innerText || node.value || node.getAttribute('aria-label') || node.title).includes(norm(label)));
            }
            if (!el) return { ok: false, error: 'No matching element was found.' };
            const rect = el.getBoundingClientRect(); const style = getComputedStyle(el);
            if (!rect.width || !rect.height || style.display === 'none' || style.visibility === 'hidden') return { ok: false, error: 'The matching element is not visible.' };
            const description = (el.innerText || el.value || el.getAttribute('aria-label') || el.title || el.tagName).replace(/\\s+/g, ' ').trim().slice(0, 300);
            el.click();
            return { ok: true, clicked: description };
          })()`);
          if (!result?.ok) throw new Error(result?.error || 'Click did not complete.');
          return textToolResult(`Clicked: ${result.clicked}`, result);
        });
      }
      case 'edge_fill': {
        const selector = validateSelector(args.selector);
        if (typeof args.text !== 'string' || args.text.length > MAX_ACTION_TEXT) throw new Error(`Text must be at most ${MAX_ACTION_TEXT} characters.`);
        return await withPage(args, async (cdp) => {
          const result = await cdp.evaluate(`(() => {
            const el = document.querySelector(${JSON.stringify(selector)});
            if (!el) return { ok: false, error: 'No matching field was found.' };
            const r = el.getBoundingClientRect(); const s = getComputedStyle(el);
            if (!r.width || !r.height || s.display === 'none' || s.visibility === 'hidden') return { ok: false, error: 'The matching field is not visible.' };
            el.focus();
            const value = ${JSON.stringify(args.text)};
            if (el.isContentEditable) el.textContent = value;
            else {
              const proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
              const setter = Object.getOwnPropertyDescriptor(proto, 'value')?.set;
              if (!setter || !('value' in el)) return { ok: false, error: 'The selected element is not an editable input.' };
              setter.call(el, value);
            }
            el.dispatchEvent(new Event('input', { bubbles: true }));
            el.dispatchEvent(new Event('change', { bubbles: true }));
            return { ok: true, field: el.getAttribute('aria-label') || el.getAttribute('placeholder') || el.name || el.tagName.toLowerCase(), length: value.length };
          })()`);
          if (!result?.ok) throw new Error(result?.error || 'Could not fill the field.');
          return textToolResult(`Filled ${result.field} (${result.length} characters).`, result);
        });
      }
      case 'edge_press_key': {
        const keyParts = KEY_CODES[args.key];
        if (!keyParts) throw new Error(`Unsupported key. Use one of: ${Object.keys(KEY_CODES).join(', ')}.`);
        return await withPage(args, async (cdp) => {
          const [key, code, keyCode] = keyParts;
          const event = { key, code, windowsVirtualKeyCode: keyCode, nativeVirtualKeyCode: keyCode };
          await cdp.send('Input.dispatchKeyEvent', { type: 'keyDown', ...event });
          await cdp.send('Input.dispatchKeyEvent', { type: 'keyUp', ...event });
          return textToolResult(`Pressed ${args.key}.`, { key: args.key });
        });
      }
      case 'edge_scroll': {
        if (!['up', 'down'].includes(args.direction)) throw new Error('direction must be up or down.');
        const amount = Number.isInteger(args.amount) ? Math.max(100, Math.min(args.amount, 2000)) : 700;
        return await withPage(args, async (cdp) => {
          const viewport = await cdp.evaluate('({ width: innerWidth, height: innerHeight })');
          await cdp.send('Input.dispatchMouseEvent', {
            type: 'mouseWheel', x: Math.floor(viewport.width / 2), y: Math.floor(viewport.height / 2),
            deltaY: args.direction === 'down' ? amount : -amount, deltaX: 0,
          });
          return textToolResult(`Scrolled ${args.direction} ${amount}px.`, { direction: args.direction, amount });
        });
      }
      case 'edge_back':
        return await withPage(args, async (cdp) => {
          await cdp.evaluate('history.back()');
          return textToolResult('Went back one page.');
        });
      case 'edge_screenshot':
        return await withPage(args, async (cdp) => {
          const image = await cdp.send('Page.captureScreenshot', { format: 'png', fromSurface: true, captureBeyondViewport: false });
          return { content: [{ type: 'image', data: image.data, mimeType: 'image/png' }] };
        });
      default:
        throw new Error(`Unknown Edge tool: ${name}`);
    }
  } catch (error) { return errorToolResult(error); }
}

function writeRpc(message) {
  process.stdout.write(`${JSON.stringify(message)}\n`);
}

async function handleRpc(message) {
  if (!message || message.jsonrpc !== '2.0') return;
  if (message.method === 'notifications/initialized' || message.method === 'notifications/cancelled') return;
  if (message.method === 'initialize') {
    const requested = message.params?.protocolVersion;
    return writeRpc({ jsonrpc: '2.0', id: message.id, result: {
      protocolVersion: SUPPORTED_PROTOCOLS.has(requested) ? requested : DEFAULT_PROTOCOL,
      capabilities: { tools: {} }, serverInfo: SERVER_INFO,
      instructions: 'Controls Microsoft Edge via a loopback-only DevTools endpoint. Inspect tabs before taking page actions.',
    } });
  }
  if (message.method === 'ping') return writeRpc({ jsonrpc: '2.0', id: message.id, result: {} });
  if (message.method === 'tools/list') {
    return writeRpc({ jsonrpc: '2.0', id: message.id, result: { tools: EDGE_TOOLS } });
  }
  if (message.method === 'tools/call') {
    const result = await callTool(message.params?.name, message.params?.arguments || {});
    return writeRpc({ jsonrpc: '2.0', id: message.id, result });
  }
  if (message.id !== undefined) {
    writeRpc({ jsonrpc: '2.0', id: message.id, error: { code: -32601, message: `Method not found: ${message.method}` } });
  }
}

export function startMcpServer(input = process.stdin) {
  const lines = createInterface({ input, crlfDelay: Infinity });
  lines.on('line', (line) => {
    if (!line.trim()) return;
    let message;
    try { message = JSON.parse(line); }
    catch {
      writeRpc({ jsonrpc: '2.0', id: null, error: { code: -32700, message: 'Parse error' } });
      return;
    }
    void handleRpc(message).catch((error) => {
      if (message.id !== undefined) writeRpc({ jsonrpc: '2.0', id: message.id, error: { code: -32603, message: error.message } });
    });
  });
  return lines;
}

function findEdgeExecutable() {
  const candidates = [
    process.env.EDGE_PATH,
    process.env['ProgramFiles(x86)'] && path.join(process.env['ProgramFiles(x86)'], 'Microsoft', 'Edge', 'Application', 'msedge.exe'),
    process.env.ProgramFiles && path.join(process.env.ProgramFiles, 'Microsoft', 'Edge', 'Application', 'msedge.exe'),
    process.env.LOCALAPPDATA && path.join(process.env.LOCALAPPDATA, 'Microsoft', 'Edge', 'Application', 'msedge.exe'),
    '/usr/bin/microsoft-edge', '/usr/bin/microsoft-edge-stable', '/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge',
  ].filter(Boolean);
  const executable = candidates.find(existsSync);
  if (!executable) throw new Error('Edge executable not found. Set EDGE_PATH to msedge.exe and retry.');
  return executable;
}

export function launchIsolatedEdge() {
  const executable = findEdgeExecutable();
  const port = Number(process.env.EDGE_CDP_PORT || 9222);
  if (!Number.isInteger(port) || port < 1024 || port > 65535) throw new Error('EDGE_CDP_PORT must be between 1024 and 65535.');
  const profile = process.env.EDGE_MCP_PROFILE || path.join(process.env.LOCALAPPDATA || os.homedir(), 'MorrowEdgeMcp', 'EdgeProfile');
  mkdirSync(profile, { recursive: true });
  const startUrl = process.env.EDGE_MCP_START_URL ? validateNavigationUrl(process.env.EDGE_MCP_START_URL) : 'about:blank';
  const child = spawn(executable, [
    `--remote-debugging-port=${port}`,
    `--user-data-dir=${profile}`,
    '--no-first-run', '--no-default-browser-check', startUrl,
  ], { detached: true, stdio: 'ignore', windowsHide: false });
  child.once('error', (error) => process.stderr.write(`Edge launch failed: ${error.message}\n`));
  child.unref();
  process.stdout.write(`Started isolated Edge for MCP on 127.0.0.1:${port}. Profile: ${profile}\n`);
  process.stdout.write('Sign in in that Edge window if needed; your normal Edge profile is untouched.\n');
}

async function main() {
  if (process.argv[2] === '--help' || process.argv[2] === 'help') {
    process.stdout.write('Edge MCP\n  node scripts/edge-mcp.mjs          Start the stdio MCP server\n  node scripts/edge-mcp.mjs launch    Start isolated Edge with remote debugging\n');
    return;
  }
  if (process.argv[2] === 'launch') return launchIsolatedEdge();
  startMcpServer();
}

if (process.argv[1] && import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href) {
  try { await main(); }
  catch (error) { process.stderr.write(`Edge MCP: ${error.message}\n`); process.exitCode = 1; }
}
