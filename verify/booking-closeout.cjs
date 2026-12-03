const assert = require('node:assert/strict');
const { homedir } = require('node:os');
const { join } = require('node:path');
const { chromium } = require(require.resolve('playwright', {
  paths: [process.cwd(), join(homedir(), '.100x')]
}));

const base = new URL(process.env.APP_BASE_URL || 'http://localhost:8080');
const today = process.env.DEMO_BASE_DATE || new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit'
}).format();
const departure = new Date(today + 'T00:00:00Z');
departure.setUTCDate(departure.getUTCDate() + 2);

async function openCheckout(browser, type, width) {
  const page = await browser.newPage({ viewport: { width, height: width === 320 ? 650 : 900 } });
  await page.route('**/*', route => new URL(route.request().url()).origin === base.origin
    ? route.continue() : route.abort());
  const catalog = new URL('/catalog', base);
  catalog.search = new URLSearchParams({
    type, departureDate: departure.toISOString().slice(0, 10), passengers: '2'
  });
  await page.goto(catalog.href);
  const code = type === 'AIR' ? 'VN320' : 'SE7';
  const card = page.locator(`[data-code="${code}"]`);
  await card.locator('[data-fare-toggle]').click();
  await card.locator('a[href^="/reservations/book"]').first().click();
  return page;
}

async function checkErrors(browser, type, width) {
  const page = await openCheckout(browser, type, width);
  try {
    await page.getByRole('button', { name: /Tiếp tục thanh toán/ }).click();
    assert.equal(await page.evaluate(() => document.activeElement.id), 'customerName');
    const errors = await page.locator('#checkoutForm [aria-invalid="true"]').evaluateAll(fields =>
      fields.map(field => {
        const group = field.closest('.checkout-field');
        const error = group.querySelector('[data-field-error], [data-seat-error]');
        const ids = (field.getAttribute('aria-describedby') || '').split(/\s+/);
        const unique = id => [...document.querySelectorAll('[id]')].filter(node => node.id === id).length === 1;
        return {
          id: field.id,
          described: Boolean(error?.id && error.textContent.trim() && ids.includes(error.id) && unique(error.id)),
          helpPreserved: [...group.querySelectorAll('.field-help')].every(help => ids.includes(help.id))
        };
      }));
    assert(errors.length >= 11, 'Expected errors for the contact and both passengers');
    for (const field of errors) {
      assert(field.described, `Missing error description on ${field.id}`);
      assert(field.helpPreserved, `Missing existing help on ${field.id}`);
    }
    console.log(`PASS ${type} at ${width}px: ${errors.length} invalid controls reference their own error`);
    if (type === 'TRAIN') {
      await page.locator('#customerName').fill('Demo Booker');
      await page.locator('#customerPhone').fill('0912345678');
      await page.locator('#customerEmail').fill('booker@example.invalid');
      const passenger = page.locator('[data-passenger="0"]');
      await passenger.locator('.pax-name').fill('Demo Passenger');
      await passenger.locator('select[name$=".title"]').selectOption('MALE');
      await passenger.locator('.pax-birth-text').fill('12/02/1990');
      await passenger.locator('.pax-paper').fill('001200001234');
      await page.locator('.checkout-cta').click();
      assert(await passenger.locator('.checkout-seat-button').evaluate(seat => seat === document.activeElement),
        'Focus must stop at the first invalid seat before the second passenger');

      await Promise.all([
        page.waitForNavigation(),
        page.locator('#checkoutForm').evaluate(form => HTMLFormElement.prototype.submit.call(form))
      ]);
      await page.locator('.checkout-errors').waitFor();
      assert(await page.locator('[data-passenger="1"] .pax-name').evaluate(name => name === document.activeElement),
        'The first invalid field must receive focus after server validation');
      console.log('PASS TRAIN: focus follows field order and reaches the first server-validated error');
    }
  } finally {
    await page.close();
  }
}

async function checkCabin(browser) {
  const page = await openCheckout(browser, 'AIR', 320);
  try {
    const picker = page.locator('.checkout-seat-button').first();
    await picker.click();
    const dialog = page.locator('#seatDialog');
    const inventory = dialog.locator('button[data-seat^="12"]');
    assert.deepEqual(await inventory.evaluateAll(nodes => nodes.map(node => node.dataset.seat).sort()),
      ['12A', '12B', '12C', '12D', '12E', '12F']);
    assert(await dialog.evaluate(node => node.scrollWidth === node.clientWidth),
      'Air seat dialog scrolls horizontally at 320px');
    assert(await dialog.locator('.seat-plan-row:has([data-seat="12F"])').evaluate(row => {
      const aisle = row.children[3];
      if (getComputedStyle(aisle).visibility === 'hidden') return true;
      const text = document.createRange();
      text.selectNodeContents(aisle);
      const label = text.getBoundingClientRect();
      return label.left >= row.children[2].getBoundingClientRect().right
        && label.right <= row.children[4].getBoundingClientRect().left;
    }), 'The aisle marker must not overlap an adjacent seat');
    const sixth = inventory.filter({ hasText: '12F' });
    await sixth.scrollIntoViewIfNeeded();
    assert(await sixth.evaluate(button => {
      const seat = button.getBoundingClientRect();
      const dialog = button.closest('dialog').getBoundingClientRect();
      return seat.left >= dialog.left && seat.right <= dialog.right && seat.width >= 44 && seat.height >= 44;
    }), 'Seat 12F must be fully visible with a 44px target');
    await sixth.click();
    await dialog.getByRole('button', { name: 'Xác nhận', exact: true }).click();
    assert.match(await picker.innerText(), /12F/);
    console.log('PASS AIR at 320px: all six seats fit and 12F can be selected');
  } finally {
    await page.close();
  }
}

(async () => {
  const browser = await chromium.launch({ args: ['--mute-audio'] });
  try {
    if (process.argv[2] === 'cabin') {
      await checkCabin(browser);
    } else {
      for (const [type, width] of [['AIR', 320], ['TRAIN', 1440]]) await checkErrors(browser, type, width);
    }
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
