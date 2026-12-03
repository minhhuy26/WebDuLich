const assert = require('node:assert/strict');
const { homedir } = require('node:os');
const { join } = require('node:path');
const { chromium } = require(require.resolve('playwright', {
  paths: [process.cwd(), join(homedir(), '.100x')]
}));

// The demo fixture has a 45,000 VND surcharge on flight VN320 seat 12C.
const base = new URL(process.env.APP_BASE_URL || 'http://localhost:8080');
const today = process.env.DEMO_BASE_DATE || new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit'
}).format();
const departure = new Date(today + 'T00:00:00Z');
departure.setUTCDate(departure.getUTCDate() + 2);
const catalog = new URL('/catalog', base);
catalog.search = new URLSearchParams({
  type: 'AIR', departureDate: departure.toISOString().slice(0, 10), passengers: '2'
});

async function check(browser, width, height) {
  const page = await browser.newPage({ viewport: { width, height } });
  try {
    await page.route('**/*', route => new URL(route.request().url()).origin === base.origin
      ? route.continue() : route.abort());
    await page.goto(catalog.href);
    const card = page.locator('[data-code="VN320"]');
    await card.locator('[data-fare-toggle]').click();
    await card.locator('[data-fare-class="ECONOMY"] a').click();
    await page.waitForFunction(() => {
      const total = document.querySelector('#dynamicTotalAmount');
      return total && total.textContent !== '—';
    });
    const amount = async () => Number((await page.locator('#dynamicTotalAmount').innerText()).replace(/\D/g, ''));
    const before = await amount();
    const picker = page.locator('.checkout-seat-button').first();
    await picker.click();
    const seat = page.locator('#seatDialog [data-seat="12C"]');
    const price = seat.locator('small');
    assert.equal(await price.innerText(), '+45.000 đ');
    const fits = await price.evaluate(element => {
      const number = document.createRange();
      number.setStart(element.firstChild, 0);
      number.setEnd(element.firstChild, element.textContent.lastIndexOf(' '));
      const lines = number.getClientRects();
      const seat = element.closest('button').getBoundingClientRect();
      return lines.length === 1 && lines[0].left >= seat.left && lines[0].right <= seat.right;
    });
    assert(fits, `${width}px: the full surcharge must fit on one line inside the seat`);
    const auto = page.locator('#seatDialog [data-auto-seat]');
    assert.equal(await auto.getAttribute('aria-pressed'), 'true');
    const selectedColor = await auto.evaluate(element => getComputedStyle(element).backgroundColor);
    await seat.click();
    await page.locator('[data-seat-confirm]').click();
    assert.match(await picker.innerText(), /12C · \+45\.000 đ/);
    assert.equal(await amount() - before, 45000);
    await picker.click();
    assert.equal(await auto.getAttribute('aria-pressed'), 'false');
    assert.notEqual(await auto.evaluate(element => getComputedStyle(element).backgroundColor), selectedColor);
    console.log(`PASS paid seat label, visible choice and exact fare change at ${width}x${height}`);
  } finally {
    await page.close();
  }
}

(async () => {
  const browser = await chromium.launch({ args: ['--mute-audio'] });
  try {
    for (const [width, height] of [[320, 650], [390, 844], [844, 390], [1440, 960]]) {
      await check(browser, width, height);
    }
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
