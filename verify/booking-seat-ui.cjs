const assert = require('node:assert/strict');
const { mkdirSync } = require('node:fs');
const { homedir } = require('node:os');
const { join } = require('node:path');
const { chromium } = require(require.resolve('playwright', {
  paths: [process.cwd(), join(homedir(), '.100x')]
}));

const base = new URL(process.env.APP_BASE_URL || 'http://localhost:8096');
assert.equal(base.hostname, 'localhost');
assert.equal(process.env.DB10_ISOLATED_TESTS, 'true', 'Use the isolated demo database.');
const output = 'target/booking-seat-ui';
mkdirSync(output, { recursive: true });
const day = new Date(new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).format() + 'T00:00Z');
day.setUTCDate(day.getUTCDate() + 2);
const iso = date => date.toISOString().slice(0, 10);
const displayDate = date => iso(date).split('-').reverse().join('/');
const yearsBefore = years => {
  const date = new Date(day);
  date.setUTCFullYear(date.getUTCFullYear() - years);
  return displayDate(date);
};

async function checkout(page, type, passengers) {
  const code = type === 'AIR' ? 'VN320' : 'SE7';
  await page.goto(new URL('/catalog?' + new URLSearchParams({ type, passengers, departureDate: iso(day) }), base).href);
  const card = page.locator(`[data-code="${code}"]`);
  await card.locator('[data-fare-toggle]').click();
  await card.locator(`[data-fare-class="${type === 'AIR' ? 'ECONOMY' : 'SOFT_SEAT'}"] a`).click();
  await page.locator('#checkoutForm').waitFor();
}

async function main() {
  const browser = await chromium.launch({ args: ['--mute-audio'] });
  try {
    const page = await browser.newPage({ viewport: { width: 1440, height: 900 }, locale: 'en-US' });
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    await page.route('**/*', route => new URL(route.request().url()).origin === base.origin ? route.continue() : route.abort());
    await page.goto(new URL('/login', base).href);
    await page.locator('[name="username"]').fill('traveler_an');
    await page.locator('[name="password"]').fill('traveler123');
    await page.locator('form:has([name="username"]) button[type="submit"]').click();
    await page.waitForURL('**/my-bookings');

    await checkout(page, 'TRAIN', 2);
    const passenger = index => page.locator(`[data-passenger="${index}"]`);
    const birth = index => passenger(index).locator('.pax-birth-text');
    const type = index => passenger(index).locator('.pax-type');
    const seat = index => passenger(index).locator('.checkout-seat-button');
    const dialog = page.locator('#seatDialog');
    const confirm = dialog.getByRole('button', { name: 'Xác nhận', exact: true });
    const draft = dialog.locator('[data-seat-draft]');

    await page.locator('#customerName').fill('Nguyễn Minh Huy');
    await page.getByRole('checkbox', { name: /Tôi là hành khách/ }).check();
    assert.equal(await passenger(0).locator('.pax-name').inputValue(), 'NGUYEN MINH HUY');
    assert.equal(await birth(1).getAttribute('placeholder'), 'dd/mm/yyyy');
    await birth(1).fill('31/02/2020');
    await birth(1).blur();
    assert.equal(await birth(1).getAttribute('aria-invalid'), 'true');
    assert.equal(await passenger(1).locator('.pax-birth').inputValue(), '');
    await birth(0).fill(yearsBefore(69));
    assert.equal(await type(0).inputValue(), 'ADULT');
    assert.deepEqual(await type(0).locator('option').evaluateAll(options =>
      options.map(option => option.value).filter(Boolean)), ['ADULT', 'CHILD', 'INFANT']);
    await birth(1).fill(yearsBefore(4));
    assert.equal(await type(1).inputValue(), 'INFANT');
    assert.equal(await passenger(1).locator('.pax-paper').getAttribute('required'), null);
    assert.equal(await passenger(1).locator('.pax-paper').getAttribute('placeholder'), 'Mã định danh / Giấy khai sinh (không bắt buộc)');
    assert.equal(await seat(1).isDisabled(), true);
    await birth(1).fill(yearsBefore(6));
    assert.equal(await type(1).inputValue(), 'CHILD');
    assert.equal(await passenger(1).locator('.pax-birth').inputValue(), iso(new Date(day.getFullYear() - 6, day.getMonth(), day.getDate(), 12)));
    assert.equal(await seat(1).isEnabled(), true);
    assert.match(await page.locator('[data-price="base"]').innerText(), /1\.015\.000/);
    assert.equal(await page.locator('[data-price="baggage"]').count(), 0);
    assert.equal(await page.locator('.checkout-transport').innerText(), 'Tàu hỏa');
    assert.equal(await page.locator('.checkout-trip-times time').count(), 2);

    await seat(0).click();
    assert.equal(await confirm.isDisabled(), true);
    const carriages = dialog.getByRole('tab');
    assert.deepEqual(await carriages.allTextContents(), ['Toa 1', 'Toa 2']);
    await carriages.first().press('ArrowRight');
    assert.equal(await carriages.nth(1).getAttribute('aria-selected'), 'true');
    assert.deepEqual(await dialog.locator('[data-seat]').evaluateAll(positions => positions.map(p => p.dataset.seat)),
      Array.from({ length: 20 }, (_, i) => `Toa 2 - Ghế ${i + 1}`));
    assert.equal(await dialog.locator('.seat-train-row:not(.seat-train-guide)').count(), 5);
    await dialog.locator('[data-seat="Toa 2 - Ghế 2"]').click();
    assert.equal(await draft.innerText(), 'Toa 2 - Ghế 2 · 0 đ');
    await page.screenshot({ path: join(output, 'train-modal.png') });
    await page.keyboard.press('Escape');
    assert.equal(await passenger(0).locator('.pax-seat').inputValue(), '');
    await seat(0).click();
    await carriages.nth(1).click();
    await dialog.locator('[data-seat="Toa 2 - Ghế 2"]').click();
    await confirm.click();
    assert.match(await seat(0).innerText(), /Toa 2 - Ghế 2.*Đổi ghế/s);
    assert.match(await page.locator('[data-summary-seats]').innerText(), /HK1 · Toa 2 - Ghế 2/);
    await seat(1).click();
    await carriages.nth(1).click();
    const taken = dialog.locator('[data-seat="Toa 2 - Ghế 2"]');
    assert.equal(await taken.isDisabled(), true);
    assert.equal(await taken.locator('small').innerText(), 'HK1');
    await dialog.locator('[data-seat="Toa 2 - Ghế 3"]').click();
    await confirm.click();
    assert.match(await page.locator('#dynamicTotalAmount').innerText(), /1\.035\.000/);

    await checkout(page, 'AIR', 2);
    await seat(0).click();
    assert.equal(await dialog.locator('.seat-cabin-heading span').innerText(), '12 hàng · 72 ghế');
    assert.deepEqual(await dialog.locator('.seat-cabin .seat-plan-row:not(.seat-plan-guide)').evaluateAll(rows =>
      rows.map(row => row.children[3].textContent)), Array.from({ length: 12 }, (_, index) => String(12 + index)));
    assert(await dialog.locator('.seat-dialog-body').evaluate(body => body.scrollHeight <= body.clientHeight + 1));
    await page.screenshot({ path: join(output, 'air-full-cabin.png'), animations: 'disabled' });
    await page.keyboard.press('Escape');

    await page.setViewportSize({ width: 320, height: 650 });
    await checkout(page, 'AIR', 2);
    await birth(0).fill(yearsBefore(30));
    await birth(1).fill(yearsBefore(11));
    assert.equal(await type(1).inputValue(), 'CHILD');
    const before = await page.locator('[name="quotedTotal"]').inputValue();
    await birth(1).fill(yearsBefore(12));
    assert.equal(await type(1).inputValue(), 'ADULT');
    assert(Number(await page.locator('[name="quotedTotal"]').inputValue()) > Number(before));
    await birth(1).fill(yearsBefore(1));
    assert.equal(await type(1).inputValue(), 'INFANT');
    assert.equal(await seat(1).isDisabled(), true);
    assert.equal(await page.locator('[data-price="baggage"]').count(), 1);
    await seat(0).click();
    assert.equal(await dialog.getByRole('tab').count(), 0);
    const row = dialog.locator('.seat-plan-row:has([data-seat="12F"])');
    assert.equal(await row.locator('button').count(), 6);
    assert.equal(await row.locator(':scope > :nth-child(4)').innerText(), '12');
    assert(await dialog.locator('.seat-dialog-body').evaluate(node => node.scrollWidth <= node.clientWidth + 1));
    assert(await row.locator('button').first().evaluate(node => node.getBoundingClientRect().width >= 44));
    await dialog.locator('[data-seat="12C"]').click();
    assert.equal(await draft.innerText(), '12C · 45.000 đ');
    await page.screenshot({ path: join(output, 'air-modal-320.png') });
    await confirm.click();
    assert.match(await page.locator('[data-summary-seats]').innerText(), /HK1 · 12C/);
    assert.equal(await page.locator('[data-price="seat"]').innerText(), '45.000 đ');
    await seat(0).click();
    const lastRow = dialog.locator('.seat-plan-row:has([data-seat="23F"]) button[data-available="true"]').last();
    const lastSeat = await lastRow.getAttribute('data-seat');
    await lastRow.click();
    assert.equal(await draft.innerText(), lastSeat + ' · 0 đ');
    await confirm.click();
    assert.match(await page.locator('[data-summary-seats]').innerText(), new RegExp('HK1 · ' + lastSeat));
    await page.locator('#customerName').fill('Kiem Thu So Do');
    await page.locator('#customerPhone').fill('0900000000');
    await page.locator('#customerEmail').fill('cabin-test@example.invalid');
    await passenger(0).locator('.pax-name').fill('NGUYEN VAN A');
    await passenger(0).locator('select[name$=".title"]').selectOption('MALE');
    await passenger(0).locator('.pax-paper').fill('001200001234');
    await passenger(1).locator('.pax-name').fill('NGUYEN THI B');
    await passenger(1).locator('select[name$=".title"]').selectOption('FEMALE');
    await passenger(1).locator('.pax-companion').selectOption('0');
    const expectedTotal = await page.locator('#dynamicTotalAmount').innerText();
    await page.locator('.checkout-cta').click();
    await page.waitForURL('**/payment-step');
    assert.equal(await page.locator('#payment-outbound .payment-traveler').count(), 2);
    assert.match(await page.locator('#payment-outbound .payment-traveler').first().innerText(), new RegExp(lastSeat));
    assert.match(await page.locator('#payment-outbound .payment-traveler').last().innerText(), /Không chiếm chỗ riêng · Đi cùng NGUYEN VAN A/);
    assert.equal(await page.locator('#reservation-ticket-value').innerText(), expectedTotal);
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth + 1), true);
    await page.locator('#simulatePaymentFailure').click();
    await page.getByText('Ghế đã được trả về kho.', { exact: true }).waitFor();
    assert.deepEqual(errors, []);
    console.log('PASS complete 72-seat cabin visible on desktop and last row reachable on mobile; Train tabs, seat lock, fares and confirmation');
  } finally {
    await browser.close();
  }
}

main().catch(error => { console.error(error); process.exitCode = 1; });
