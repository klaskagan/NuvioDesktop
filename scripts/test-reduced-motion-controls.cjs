// Reduce motion drops the animation, never the time a prompt stays readable.
// Requires Playwright on NODE_PATH; isolated browser and local player files.
const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const path = require('node:path');
const { pathToFileURL } = require('node:url');

(async () => {
  const browser = await chromium.launch({ headless: true, channel: process.env.PLAYWRIGHT_CHANNEL || 'chrome' });
  try {
    for (const reducedMotion of ['no-preference', 'reduce']) {
      const page = await browser.newPage({ viewport: { width: 1360, height: 850 }, reducedMotion });
      const errors = [];
      page.on('pageerror', error => errors.push(error.message));
      await page.addInitScript(() => {
        window.webkit = { messageHandlers: { player: { postMessage: () => {} } } };
      });
      await page.clock.install();
      await page.goto(pathToFileURL(path.resolve(__dirname, '../composeApp/src/desktopMain/resources/player-ui/controls.html')).href);
      const update = state => page.evaluate(state => window.playerControls(state), state);
      const visible = selector => page.locator(selector).evaluate(el => el.classList.contains('visible'));

      // Skip intro stays for its 8 seconds.
      await page.evaluate(() => window.playerUpdate({ duration: 600, position: 30, paused: false }));
      await update({ title: 'Reduced motion fixture', isLoading: false, showOpeningOverlay: false, controlsVisible: false,
        skipPromptVisible: true, skipPromptLabel: 'Skip intro', skipPromptStartMs: 20000, skipPromptEndMs: 90000 });
      assert.equal(await visible('#skipPrompt'), true, `${reducedMotion}: Skip intro shows`);
      await page.clock.runFor(7500);
      assert.equal(await visible('#skipPrompt'), true, `${reducedMotion}: Skip intro is still there after 7.5 s`);
      await page.clock.runFor(1000);
      assert.equal(await visible('#skipPrompt'), false, `${reducedMotion}: Skip intro leaves after 8 s`);

      // The paused details wait their 5 seconds.
      await update({ skipPromptVisible: false, pauseOverlayEnabled: true, pauseOverlayDescription: 'A description to read.' });
      await page.evaluate(() => window.playerUpdate({ duration: 600, position: 30, paused: true }));
      await page.clock.runFor(4500);
      assert.equal(await visible('#pauseMetadataOverlay'), false, `${reducedMotion}: paused details wait`);
      await page.clock.runFor(1000);
      assert.equal(await visible('#pauseMetadataOverlay'), true, `${reducedMotion}: paused details show after 5 s`);

      // The content warning stays its 5 seconds. Its steps before and after may take up to 2 s each.
      await page.evaluate(() => window.playerUpdate({ duration: 600, position: 30, paused: false }));
      await update({ pauseOverlayEnabled: false, showParentalGuide: true, parentalWarnings: [{ label: 'Violence', severity: 'Moderate' }] });
      const warning = () => page.locator('#playerRoot').evaluate(el => el.classList.contains('parental-visible') &&
        !!el.querySelector('.parental-guide-row.visible'));
      await page.clock.runFor(4900);
      assert.equal(await warning(), true, `${reducedMotion}: the content warning is still there after 4.9 s`);
      await page.clock.runFor(4100);
      assert.equal(await warning(), false, `${reducedMotion}: the content warning leaves`);
      assert.deepEqual(errors, []);
      await page.close();
    }
    console.log('PASS Skip intro, the paused details and the content warning keep their time, with and without Reduce motion');
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
