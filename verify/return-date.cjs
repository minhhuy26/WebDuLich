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
  const trip = page.locator('[data-code="' + outboundCode + '"]');
  const outboundClass = kind === 'flight' ? 'BUSINESS' : 'SLEEPER_4';
  const returnClass = kind === 'flight' ? 'ECONOMY' : 'SOFT_SEAT';
  const toggle = trip.locator('[data-fare-toggle]');
  const outboundFare = trip.locator(`[data-fare-class="${outboundClass}"]`);
  assert.equal(await trip.count(), 1);
  assert.match(await trip.innerText(), /Còn \d+ chỗ/);
  assert.equal(await outboundFare.isVisible(), false);
  await toggle.click();
  assert.equal(await toggle.getAttribute('aria-expanded'), 'true');
  assert.equal(await trip.locator('[data-fare-class]').count(), 2);
  assert.match(await outboundFare.innerText(), kind === 'flight' ? /20 kg ký gửi/ : /khoang 4 chỗ/);
  assert.equal(await outboundFare.evaluate(row => row.scrollWidth > row.clientWidth + 2), false);
  if (process.env.DATE_SCREENSHOTS) {
    fs.mkdirSync(process.env.DATE_SCREENSHOTS, {recursive: true});
    await trip.screenshot({path: path.join(process.env.DATE_SCREENSHOTS, `fares-${kind}-${page.viewportSize().width}.png`)});
  }
  await outboundFare.locator('a').click();
  await page.waitForURL(url => url.pathname === '/reservations/return');
  const original = new URL(page.url()).searchParams;
  const input = page.getByLabel('Ngày về', {exact: true});
  assert.equal(await input.inputValue(), day(5).text, 'Return step must display the same date in dd/mm/yyyy');
  const returnCard = page.locator('article').filter({hasText: returnCode});
  const returnToggle = returnCard.locator('[data-fare-toggle]');
  await returnToggle.click();
  const option = returnCard.locator(`[data-fare-class="${returnClass}"] a`);
  assert(await option.isVisible());
  const booking = new URL(await option.getAttribute('href'), base);
  assert.equal(booking.searchParams.get('tripId'), original.get('tripId'));
  assert.equal(booking.searchParams.get('seatClass'), outboundClass);
  assert.equal(booking.searchParams.get('returnSeatClass'), returnClass);
  assert.equal(booking.searchParams.get('returnDate'), day(5).iso);
  assert(booking.searchParams.get('returnTripId'));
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
  assert.equal(new URL(page.url()).searchParams.get('tripId'), original.get('tripId'));
  assert.equal(new URL(page.url()).searchParams.get('seatClass'), outboundClass);
  await input.fill(day(5).text);
  await form.getByRole('button', {name: 'Tìm chuyến về'}).click();
  await returnToggle.click();
  assert(await option.isVisible());
  await option.click();
  await page.waitForURL(url => url.pathname === '/reservations/book');
  assert.equal(await page.locator('#checkoutForm [name="seatClass"]').inputValue(), outboundClass);
  assert.equal(await page.locator('#checkoutForm [name="returnSeatClass"]').inputValue(), returnClass);
  const seats = page.locator('#seatDialog [data-seat]');
  const buttons = page.locator('.checkout-seat-button');
  await buttons.nth(0).click();
  assert.equal(await seats.count(), kind === 'flight' ? 8 : 16);
  assert.match(await seats.first().getAttribute('data-seat'), kind === 'flight' ? /^1[A-F]$/ : /^Toa 3 - Giường /);
  await page.keyboard.press('Escape');
  await buttons.nth(1).click();
  assert.equal(await seats.count(), kind === 'flight' ? 72 : 20);
  assert.match(await seats.first().getAttribute('data-seat'), kind === 'flight' ? /^12[A-F]$/ : /^Toa 1 - Ghế /);
}

async function checkCheckoutBackLink(page, kind, outboundCode, roundTrip) {
  const params = new URLSearchParams({
    type: kind === 'flight' ? 'AIR' : 'TRAIN',
    departureDate: day(2).iso,
    passengers: '2',
    roundTrip: String(roundTrip)
  });
  if (roundTrip) params.set('returnDate', day(5).iso);
  await page.goto(base + '/catalog?' + params);
  const trip = page.locator('[data-code="' + outboundCode + '"]');
  const fareClass = kind === 'flight' ? 'ECONOMY' : 'SOFT_SEAT';
  await trip.locator('[data-fare-toggle]').click();
  await trip.locator(`[data-fare-class="${fareClass}"] a`).click();
  if (roundTrip) {
    const returnCard = page.locator('article:has([data-fare-toggle])').first();
    await returnCard.locator('[data-fare-toggle]').click();
    await returnCard.locator(`[data-fare-class="${fareClass}"] a`).click();
  }
  await page.waitForURL(url => url.pathname === '/reservations/book');
  const checkout = page.locator('a.checkout-back');
  const back = new URL(await checkout.getAttribute('href'), base);
  for (const [key, value] of params) {
    assert.equal(back.searchParams.get(key), value, 'Checkout must preserve ' + key + ' when going back');
  }
  await checkout.click();
  await page.waitForURL(url => url.pathname === '/catalog');
  assert.equal(await page.locator('form#catalogSearchForm').locator('[name="passengers"], [name="seatClass"]').count(), 0);
  const fareLink = trip.locator(`[data-fare-class="${fareClass}"] a`);
  const nextBooking = new URL(await fareLink.getAttribute('href'), base);
  assert.equal(nextBooking.searchParams.get('passengers'), '2');
}

(async () => {
  const browser = await chromium.launch({args: ['--mute-audio']});
  try {
    for (const [width, height, locale] of [[1440, 900, 'en-US'], [390, 844, 'vi-VN']]) {
      const page = await browser.newPage({viewport: {width, height}, locale, isMobile: width === 390, hasTouch: width === 390});
      await signIn(page);
      for (const itinerary of [['flight', 'VN320', 'VN321'], ['train', 'SE7', 'SE8']]) {
        await check(page, ...itinerary);
        await checkCheckoutBackLink(page, itinerary[0], itinerary[1], false);
        await checkCheckoutBackLink(page, itinerary[0], itinerary[1], true);
        console.log('PASS', itinerary.join(' '), width + 'x' + height);
      }
      await page.close();
    }
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exitCode = 1; });
