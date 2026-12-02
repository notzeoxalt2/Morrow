# Edge CLI MCP

This local MCP server controls Microsoft Edge through the browser's DevTools Protocol. It uses stdio for MCP messages and only connects to a loopback DevTools endpoint; it does not open a network server.

## Start a debuggable Edge

Use a separate Edge profile so the normal browser profile is left alone:

```powershell
node scripts/edge-mcp.mjs launch
```

That opens Edge with DevTools on `127.0.0.1:9222` and a profile under `%LOCALAPPDATA%\MorrowEdgeMcp\EdgeProfile`. Sign in inside that Edge window if the site needs an account. Keep it open while using the MCP server.

To use another Edge installation or port:

```powershell
$env:EDGE_PATH = 'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
$env:EDGE_CDP_PORT = '9223'
$env:EDGE_MCP_PROFILE = "$env:LOCALAPPDATA\MorrowEdgeMcp\EdgeProfile-9223"
node scripts/edge-mcp.mjs launch
```

## Register with Codex

Add a server entry to `config.toml` in the active `CODEX_HOME` (commonly `%USERPROFILE%\.codex\config.toml`):

```toml
[mcp_servers.morrow_edge]
command = "node"
args = ["E:/AntiGravity/MorrowDesktop/scripts/edge-mcp.mjs"]
startup_timeout_sec = 10
```

Restart or reload Codex's MCP connections after changing the configuration. If `node` is not on Codex's PATH, use the full path to `node.exe` for `command`.

## Tools

- `edge_list_tabs`, `edge_select_tab`, and `edge_inspect` for finding the right page and reading its visible text and labeled controls.
- `edge_navigate`, `edge_new_tab`, `edge_click`, `edge_fill`, `edge_press_key`, `edge_scroll`, and `edge_back` for page interaction.
- `edge_screenshot` returns the selected tab's current image to the MCP client.

Page inspection omits input values. Navigation is restricted to HTTP and HTTPS; the DevTools endpoint must be loopback. No page script can be submitted as an MCP argument.

## Local checks

```powershell
node --check scripts/edge-mcp.mjs
node --test scripts/edge-mcp.test.mjs
```
