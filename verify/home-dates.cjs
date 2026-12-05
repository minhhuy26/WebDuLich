const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require(require.resolve('playwright', {
  paths: [process.cwd(), path.join(require('node:os').homedir(), '.100x')]
}));

async function check(page, kind, capture) {
  await page.locator('[data-tab="' + kind + '"]').click();
  const form = page.locator('#' + kind + 'SearchPanel form');
  assert.equal(await form.locator('[name="passengers"], [name="seatClass"]').count(), 0);
  const departure = form.getByLabel('Ngày khởi hành', {exact: true});
  const inbound = form.getByLabel('Ngày về', {exact: true});
  const calendar = form.locator('[name="departureDate"]');
  const returnCalendar = form.locator('[name="returnDate"]');
  assert.equal(await departure.getAttribute('placeholder'), 'dd/mm/yyyy');
  assert(await departure.isVisible());
  assert(await returnCalendar.isDisabled());
  await form.getByLabel('Khứ hồi').check();
  assert.equal(await inbound.getAttribute('placeholder'), 'dd/mm/yyyy');
  const minimum = await calendar.getAttribute('min');
  assert(minimum >= '2026-12-14');
  assert.equal(await returnCalendar.getAttribute('min'), minimum);
  const previous = new Date(minimum + 'T00:00:00Z');
  previous.setUTCDate(previous.getUTCDate() - 1);
  await departure.fill(previous.toISOString().slice(0, 10).split('-').reverse().join('/'));
  assert.equal(await departure.evaluate(el => el.validity.valid), false);
  await departure.fill(minimum.split('-').reverse().join('/'));
  assert.equal(await departure.evaluate(el => el.validity.valid), true);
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
  assert.equal(query.has('passengers') || query.has('seatClass'), false);
  await checkResults(page, kind, capture);
}

async function checkResults(page, kind, capture) {
  const form = page.locator('#catalogSearchForm');
  assert.equal(await form.locator('[name="passengers"], [name="seatClass"]').count(), 0);
  const departure = form.getByLabel('Ngày khởi hành', {exact: true});
  const inbound = form.getByLabel('Ngày về', {exact: true});
  assert(await form.isVisible(), 'Expected the results form after submitting the homepage');
  assert.equal(await departure.inputValue(), '03/04/2028', 'Results must show the departure day first');
  assert.equal(await inbound.inputValue(), '14/04/2028', 'Results must show the return day first');
  assert.equal(await form.locator('[name="type"]').inputValue(), kind === 'flight' ? 'AIR' : 'TRAIN');
  if (capture) {
    await form.scrollIntoViewIfNeeded();
    await form.screenshot({path: path.join(capture, kind + '-results-' + page.viewportSize().width + '.png')});
  }
  await departure.fill('');
  assert.equal(await departure.getAttribute('placeholder'), 'dd/mm/yyyy');
  await departure.fill('31/04/2028');
  assert.equal(await departure.evaluate(el => el.validity.valid), false);
  await departure.fill('05/06/2028');
  assert.equal(await inbound.evaluate(el => el.validity.valid), false);
  await form.locator('[name="returnDate"]').fill('2028-06-20');
  assert.equal(await inbound.inputValue(), '20/06/2028');
  await form.getByRole('button', {name: 'Lọc Chuyến'}).click();
  await page.waitForURL(url => url.searchParams.get('returnDate') === '2028-06-20');
  assert.equal(new URL(page.url()).searchParams.get('departureDate'), '2028-06-05');
  assert.equal(await departure.inputValue(), '05/06/2028');
  assert.equal(await inbound.inputValue(), '20/06/2028');
  await form.getByLabel('Hành trình').selectOption('false');
  assert(await inbound.isHidden());
  await form.getByRole('button', {name: 'Lọc Chuyến'}).click();
  await page.waitForURL(url => !url.searchParams.has('returnDate'));
  assert.equal(await departure.inputValue(), '05/06/2028');
  assert(await inbound.isHidden());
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
