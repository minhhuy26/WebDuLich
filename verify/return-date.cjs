// Uses the VN320/VN321 and SE7/SE8 inventory from demo_round_trip.sql.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require(require.resolve('playwright', {
  paths: [process.cwd(), path.join(require('node:os').homedir(), '.100x')]
}));

const base = process.env.APP_BASE_URL || 'http://localhost:8080';
const serviceDay = process.env.DEMO_BASE_DATE ||
  new Intl.DateTimeFormat('en-CA', {timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit'}).format(new Date());
function day(offset) {
  const date = new Date(serviceDay + 'T00:00:00Z');
  date.setUTCDate(date.getUTCDate() + offset);
  const iso = date.toISOString().slice(0, 10);
  return {iso, text: iso.split('-').reverse().join('/')};
}

async function signIn(page) {
  const documented = fs.readFileSync(path.join(__dirname, '..', 'README.md'), 'utf8')
    .match(/\x60traveler_an\x60\*\*\s*\|\s*\x60([^\x60]+)\x60/);
  const password = process.env.QA_TRAVELER_PASSWORD || documented?.[1];
  assert(password, 'Provide QA_TRAVELER_PASSWORD or use the documented demo database.');
  await page.goto(base + '/login');
  await page.locator('input[name="username"]').fill(process.env.QA_TRAVELER_USERNAME || 'traveler_an');
  await page.locator('input[name="password"]').fill(password);
  await Promise.all([
    page.waitForURL(url => url.pathname === '/my-bookings'),
    page.locator('form:has(input[name="username"]) button[type="submit"]').click()
  ]);
}

async function check(page, kind, outboundCode, returnCode) {
  await page.goto(base);
  await page.locator('[data-tab="' + kind + '"]').click();
  const search = page.locator('#' + kind + 'SearchPanel form');
  await search.getByLabel('Khứ hồi').check();
  await search.getByLabel('Ngày khởi hành', {exact: true}).fill(day(2).text);
  await search.getByLabel('Ngày về', {exact: true}).fill(day(5).text);
  await search.locator('button[type=submit]').click();
  await page.waitForURL(url => url.pathname === '/catalog');
  assert.equal(await page.locator('#catalogSearchForm').getByLabel('Ngày về', {exact: true}).inputValue(), day(5).text);
  const trip = page.locator('[data-code="' + outboundCode + '"]').getByRole('link', {name: /Chọn chiều đi/});
  await trip.click();
  await page.waitForURL(url => url.pathname === '/reservations/return');
  const original = new URL(page.url()).searchParams;
  const input = page.getByLabel('Ngày về', {exact: true});
  assert.equal(await input.inputValue(), day(5).text, 'Return step must display the same date in dd/mm/yyyy');
  const option = page.locator('article').filter({hasText: returnCode}).getByRole('link', {name: 'Chọn chuyến về'});
  assert(await option.isVisible());
  const booking = new URL(await option.getAttribute('href'), base);
  assert.equal(booking.searchParams.get('ticketId'), original.get('ticketId'));
  assert.equal(booking.searchParams.get('returnDate'), day(5).iso);
  assert(booking.searchParams.get('returnTicketId'));
  if (process.env.DATE_SCREENSHOTS) {
    fs.mkdirSync(process.env.DATE_SCREENSHOTS, {recursive: true});
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({path: path.join(process.env.DATE_SCREENSHOTS, kind + '-' + page.viewportSize().width + '.png')});
  }
  const form = page.locator('main form');
  const native = form.locator('input[type=date]');
  const arrival = kind === 'train' ? 3 : 2;
  assert.equal(await native.getAttribute('min'), day(arrival).iso);
  for (const invalid of ['', '31/02/2028', day(arrival - 1).text]) {
    await input.fill(invalid);
    assert.equal(await input.evaluate(el => el.validity.valid), false);
  }
  await native.fill(day(arrival).iso);
  assert.equal(await input.inputValue(), day(arrival).text);
  assert(await form.evaluate(el => el.checkValidity()));
  await form.getByRole('button', {name: 'Tìm chuyến về'}).click();
  await page.waitForURL(url => url.searchParams.get('returnDate') === day(arrival).iso);
  assert.equal(await input.inputValue(), day(arrival).text);
  assert.equal(new URL(page.url()).searchParams.get('ticketId'), original.get('ticketId'));
  await input.fill(day(5).text);
  await form.getByRole('button', {name: 'Tìm chuyến về'}).click();
  assert(await option.isVisible());
}

(async () => {
  const browser = await chromium.launch({args: ['--mute-audio']});
  try {
    for (const [width, height, locale] of [[1440, 900, 'en-US'], [390, 844, 'vi-VN']]) {
      const page = await browser.newPage({viewport: {width, height}, locale, isMobile: width === 390, hasTouch: width === 390});
      await signIn(page);
      for (const itinerary of [['flight', 'VN320', 'VN321'], ['train', 'SE7', 'SE8']]) {
        await check(page, ...itinerary);
        console.log('PASS', itinerary.join(' '), width + 'x' + height);
      }
      await page.close();
    }
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
