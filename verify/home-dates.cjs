const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require(require.resolve('playwright', {
  paths: [process.cwd(), path.join(require('node:os').homedir(), '.100x')]
}));

async function check(page, kind, capture) {
  await page.locator('[data-tab="' + kind + '"]').click();
  const form = page.locator('#' + kind + 'SearchPanel form');
  const departure = form.getByLabel('Ngày khởi hành', {exact: true});
  const inbound = form.getByLabel('Ngày về', {exact: true});
  const calendar = form.locator('[name="departureDate"]');
  const returnCalendar = form.locator('[name="returnDate"]');
  assert.equal(await departure.getAttribute('placeholder'), 'dd/mm/yyyy');
  assert(await departure.isVisible());
  assert(await returnCalendar.isDisabled());
  await form.getByLabel('Khứ hồi').check();
  assert.equal(await inbound.getAttribute('placeholder'), 'dd/mm/yyyy');
  for (const bad of ['31/04/2028', '29/02/2027', '2/3/2028']) {
    await departure.fill(bad);
    assert.equal(await calendar.inputValue(), '');
    assert.equal(await departure.evaluate(el => el.validity.valid), false);
  }
  await departure.fill('29/02/2028');
  assert.equal(await calendar.inputValue(), '2028-02-29');
  await inbound.fill('28/02/2028');
  assert.equal(await form.evaluate(el => el.checkValidity()), false);
  await calendar.fill('2028-04-03');
  assert.equal(await departure.inputValue(), '03/04/2028');
  await inbound.fill('14/04/2028');
  assert.equal(await form.evaluate(el => el.checkValidity()), true);
  await form.getByLabel('Một chiều').check();
  assert.equal(await form.evaluate(el => new FormData(el).has('returnDate')), false);
  await form.getByLabel('Khứ hồi').check();
  if (capture) {
    fs.mkdirSync(capture, {recursive: true});
    await page.evaluate(() => scrollTo(0, 0));
    await page.screenshot({path: path.join(capture, kind + '-' + page.viewportSize().width + '.png')});
  }
  await Promise.all([page.waitForURL(url => url.pathname === '/catalog'), form.locator('[type="submit"]').click()]);
  const query = new URL(page.url()).searchParams;
  assert.equal(query.get('departureDate'), '2028-04-03');
  assert.equal(query.get('returnDate'), '2028-04-14');
  assert.equal(query.get('type'), kind === 'flight' ? 'AIR' : 'TRAIN');
}

(async () => {
  const browser = await chromium.launch({args: ['--mute-audio']});
  try {
    for (const [width, height, locale] of [[1440, 900, 'en-US'], [390, 844, 'vi-VN']]) {
      const page = await browser.newPage({viewport: {width, height}, locale, isMobile: width === 390, hasTouch: width === 390});
      for (const kind of ['flight', 'train']) {
        await page.goto(process.env.APP_BASE_URL || 'http://localhost:8080');
        await page.evaluate(() => document.fonts.ready);
        await check(page, kind, process.env.DATE_SCREENSHOTS);
        console.log('PASS', kind, width + 'x' + height, locale);
      }
      await page.close();
    }
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
