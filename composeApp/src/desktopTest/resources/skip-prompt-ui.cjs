// Run with NODE_PATH containing Playwright and MORROW_EDGE pointing to Edge.
const assert = require('node:assert/strict');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
const { chromium } = require('playwright');

(async () => {
  const browser = await chromium.launch({ headless: true, executablePath: process.env.MORROW_EDGE });
  try {
    const page = await browser.newPage({ viewport: { width: 1280, height: 720 } });
    await page.addInitScript(() => {
      window.recordedPlayerActions = [];
      window.webkit = { messageHandlers: { player: { postMessage: message => window.recordedPlayerActions.push(message.type) } } };
    });
    await page.goto(pathToFileURL(path.resolve('composeApp/src/desktopMain/resources/player-ui/controls.html')).href);
    await page.evaluate(() => window.playerControls({
      skipPromptVisible: true, skipPromptDismissed: false, skipPromptLabel: 'Skip Intro',
      skipPromptStartMs: 1000, skipPromptEndMs: 90000, controlsVisible: false,
      durationMs: 24 * 60 * 1000, positionMs: 18 * 60 * 1000 + 46 * 1000,
    }));
    assert.equal(await page.locator('#timeLabel').textContent(), '18:46 / 24:00',
      'desktop timecode should show elapsed time and total duration');
    const prompt = page.locator('#skipPrompt');
    assert.equal(await prompt.getAttribute('aria-hidden'), 'false');
    await page.waitForTimeout(11000);
    assert.equal(await prompt.getAttribute('aria-hidden'), 'false', 'prompt disappeared before the intro ended');
    await page.keyboard.press('Enter');
    assert.equal(await page.evaluate(() => window.recordedPlayerActions.filter(action => action === 'skipInterval').length), 1);
    await page.evaluate(() => window.playerControls({ skipPromptDismissed: true }));
    assert.equal(await prompt.getAttribute('aria-hidden'), 'true');
    await page.keyboard.press('Enter');
    assert.equal(await page.evaluate(() => window.recordedPlayerActions.filter(action => action === 'skipInterval').length), 1,
      'Enter skipped a dismissed interval');
    await page.evaluate(() => window.playerControls({ skipPromptVisible: true, skipPromptDismissed: false }));
    assert.equal(await prompt.getAttribute('aria-hidden'), 'false');
    await page.evaluate(() => window.playerControls({ skipPromptVisible: false }));
    assert.equal(await prompt.getAttribute('aria-hidden'), 'true');
    console.log('Desktop skip prompt remains visible until skipped or the interval ends');
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
