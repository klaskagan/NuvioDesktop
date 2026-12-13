// NUVIO-BUG-4: production player controls, isolated local fixture. Requires Playwright on NODE_PATH.
const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const path = require('node:path');
const { pathToFileURL } = require('node:url');
(async () => {
  const browser = await chromium.launch({ headless: true, channel: 'chrome' });
  try {
    const page = await browser.newPage({ viewport: { width: 1360, height: 850 } });
    const errors = [];
    page.on('pageerror', e => errors.push(e.message));
    await page.addInitScript(() => {
      window.testEvents = [];
      window.webkit = { messageHandlers: { player: { postMessage: e => window.testEvents.push(e) } } };
    });
    await page.goto(pathToFileURL(path.resolve(__dirname, '../composeApp/src/desktopMain/resources/player-ui/controls.html')).href);
    const update = state => page.evaluate(state => window.playerControls(state), state);
    await update({ title: 'Quality fixture', isLoading: false, isPlaying: true, showOpeningOverlay: false,
      controlsVisible: true, showSources: true, durationMs: 600000, positionMs: 30000, qualityActualHeight: 1080,
      qualityItems: [{ height: 2160, enabled: true }, { height: 1080, enabled: true },
        { height: 720, enabled: false, reason: 'Requires download. Choose a release in Sources.' }] });
    await page.locator('#settingsButton').click();
    await page.locator('#settingsQualityRow').click();
    const blocked = page.locator('[data-option-key="q720"]');
    assert.equal(await blocked.isDisabled(), true);
    assert.match(await blocked.textContent(), /Requires download/);
    await blocked.evaluate(el => el.click());
    assert.equal(await page.evaluate(() => window.testEvents.some(e => e.type === 'selectQuality')), false);
    await page.locator('[data-option-key="q2160"]').click();
    await page.locator('#settingsModal').waitFor({ state: 'hidden' });
    assert.equal(await page.locator('#settingsModal').evaluate(el => el.dataset.modalState), 'closed', 'quality pick closes Settings');
    assert.equal(await page.evaluate(() => window.testEvents.filter(e => e.type === 'selectQuality').length), 1);
    await update({ qualityBusy: true, qualityRequestedHeight: 2160, controlsVisible: false });
    const gear = page.locator('#settingsButton');
    assert.equal(await gear.getAttribute('aria-busy'), 'true');
    assert.equal(await gear.locator('svg').evaluate(el => getComputedStyle(el).animationName), 'spin');
    const initialRotation = await gear.locator('svg').evaluate(el => getComputedStyle(el).transform);
    // Wait for a real frame of the spin rather than a fixed time: the animation may start a frame late.
    const rotated = await page.waitForFunction(initial =>
      getComputedStyle(document.querySelector('#settingsButton > svg')).transform !== initial,
      initialRotation, { timeout: 2000 }).then(() => true, () => false);
    assert.ok(rotated, 'gear really rotates');
    assert.equal(await page.locator('#playerRoot').evaluate(el => el.classList.contains('chrome-hidden')), false, 'busy gear stays visible');
    assert.equal(await page.locator('#settingsModal').evaluate(el => el.hidden || el.inert), true, 'busy updates do not reopen Settings');
    if (process.env.NUVIO_QUALITY_SCREENSHOT) await page.screenshot({ path: process.env.NUVIO_QUALITY_SCREENSHOT });
    // Success, failure and cancellation all settle the same busy flag.
    for (const qualityStatus of ['', 'Quality switch failed. Previous source restored.', 'Cancelled']) {
      await update({ qualityBusy: true, controlsVisible: true });
      await update({ qualityBusy: false, qualityStatus });
      assert.equal(await gear.getAttribute('aria-busy'), 'false');
      assert.equal(await gear.locator('svg').evaluate(el => getComputedStyle(el).animationName), 'none');
    }
    assert.deepEqual(errors, []);
    console.log('PASS quality closes popup, download entries stay disabled, gear spins through loading and stops on settlement');
  } finally { await browser.close(); }
})().catch(e => { console.error(e); process.exitCode = 1; });
