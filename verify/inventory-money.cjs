// All writes are restricted to the explicitly selected isolated test database.
const assert = require('node:assert/strict'), fs = require('node:fs'), path = require('node:path');
const {chromium} = require(require.resolve('playwright', {paths:[process.cwd(), path.join(require('node:os').homedir(), '.100x')]}));
assert.equal(process.env.DB10_ISOLATED_TESTS, 'true');
const base = process.env.APP_BASE_URL || 'http://localhost:8097';
const out = path.resolve('target/inventory-money-fixes');
fs.mkdirSync(out, {recursive:true});
const fields = (p, s) => p.locator(s).evaluate(f => Object.fromEntries(new FormData(f)));
const day = n => {const d=new Date(); d.setDate(d.getDate()+n); return d.toLocaleDateString('en-CA', {timeZone:'Asia/Ho_Chi_Minh'})};
(async () => {
  const browser=await chromium.launch({headless:true, args:['--mute-audio']});
  const errors=[], originals=new Map();
  async function context(user, password) {
    const c=await browser.newContext();
    await c.route('**/*', r => new URL(r.request().url()).origin===base ? r.continue() : r.abort());
    c.on('page', p => p.on('pageerror', e => errors.push(e.message)));
    const p=await c.newPage(); await p.goto(base+'/login');
    const f=await fields(p,'form:has([name=username])');
    const r=await c.request.post(base+'/login',{form:{...f,username:user,password}});
    assert(!r.url().includes('error')); return {c,p};
  }
  const admin=await context('admin','admin123'), traveler=await context('traveler_an','traveler123');
  async function rules(type, values) {
    await admin.p.goto(base+'/admin/tickets/rules?type='+type);
    const f=await fields(admin.p,'form[action="/admin/tickets/rules"]');
    const r=await admin.c.request.post(base+'/admin/tickets/rules',{form:{...f,...values},maxRedirects:0});
    assert.equal(r.status(),302);
  }
  try {
    for (const [type,code,fee,amount,display] of [
      ['AIR','VN320','120000.25','1620000.25','1.620.000,25'],
      ['TRAIN','SE7','10000.25','590000.25','590.000,25']
    ]) {
      await admin.p.goto(base+'/admin/tickets/rules?type='+type);
      originals.set(type,await fields(admin.p,'form[action="/admin/tickets/rules"]'));
      await rules(type,{serviceFee:fee});
      // A dedicated replacement keeps this check independent of earlier exchange tests.
      await admin.p.goto(base+'/admin/tickets');
      const replacement=await fields(admin.p,'form[action="/admin/tickets/new"]');
      Object.assign(replacement,{transportType:type,vehicleCode:'M'+type+Date.now().toString().slice(-7),vehicleName:'Money test replacement',
        departurePlace:type==='AIR'?'Hà Nội (HAN)':'Ga Hà Nội',arrivalPlace:type==='AIR'?'TP. Hồ Chí Minh (SGN)':'Ga Đà Nẵng',
        seatNumber:type==='AIR'?'12A':'Toa 2 - Ghế 1',seatClass:type==='AIR'?'ECONOMY':'SOFT_SEAT',basePrice:'600000',extraFee:'45000',
        depDate:day(3),depHour:'10',depMinute:'0',durationHours:type==='AIR'?'2':'16'});
      assert.equal((await admin.c.request.post(base+'/admin/tickets/new',{form:replacement,maxRedirects:0})).status(),302);
      const bookings=[];
      for (const payNow of [false,true]) {
        const p=traveler.p;
        await p.goto(base+'/catalog?'+new URLSearchParams({type,departureDate:day(2),passengers:'1'}));
        const card=p.locator(`[data-code="${code}"]`).first();
        assert.equal(await card.getAttribute('data-price'),amount);
        assert((await card.innerText()).includes(display));
        await card.locator('[data-fare-toggle]').click();
        await card.locator('a[href^="/reservations/book"]').first().click();
        if(type==='TRAIN') {
          await p.locator('.checkout-seat-button').first().click();
          await p.locator('#seatDialog button[data-seat]:not([disabled])').first().click();
          await p.locator('[data-seat-confirm]').click();
        }
        await p.waitForFunction(()=>document.querySelector('[name=quotedTotal]')?.value);
        const f=await fields(p,'#checkoutForm');
        assert.equal(f.quotedTotal,amount);
        Object.assign(f,{customerName:'Money regression',customerPhone:'0900000000',customerEmail:'qa@example.invalid',
          'passengers[0].fullName':'MONEY PASSENGER','passengers[0].title':'MALE','passengers[0].birthDate':'1990-01-01',
          'passengers[0].passengerType':'ADULT','passengers[0].idCard':'001200001234','passengers[0].baggageKg':'0'});
        if(type==='AIR')f['passengers[0].seatNumber']='AUTO';
        let r=await traveler.c.request.post(base+'/reservations/book',{form:f,maxRedirects:0});
        assert.equal(r.status(),303);
        await p.goto(new URL(r.headers().location,base).href);
        assert.equal((await p.locator('#payment-total-amount').innerText()).trim(),display);
        assert.equal((await p.locator('#reservation-ticket-value').innerText()).trim(),display+' đ');
        const payment=await fields(p,'form[action="/payments/process"]'); bookings.push(payment.bookingCode);
        if(payNow) {
          r=await traveler.c.request.post(base+'/payments/process',{form:payment,maxRedirects:0}); assert.equal(r.status(),303);
          await p.goto(new URL(r.headers().location,base).href);
          assert.equal((await p.locator('#reservation-ticket-value').innerText()).trim(),display+' đ');
          assert(await p.locator('img[src^="data:image"]').count()>0);
          for(const width of [1440,390]) {
            await p.setViewportSize({width,height:900});
            assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth+2),false);
            await p.screenshot({path:path.join(out,`${type}-money-${width}.png`),fullPage:true});
          }
          await p.goto(base+`/reservations/${payment.bookingCode}/exchange`);
          await p.getByRole('link',{name:'Xem phí đổi'}).last().click();
          assert.equal((await p.locator('dt').filter({hasText:'Giá chặng cũ'}).locator('xpath=following-sibling::dd[1]').innerText()).trim(),display+' đ');
          const newFare=(await p.locator('dt').filter({hasText:'Giá chặng mới'}).locator('xpath=following-sibling::dd[1]').innerText()).trim();
          assert(newFare.includes(',25 đ'));
          const exchange=await fields(p,'form[action$="/exchange"]');
          r=await traveler.c.request.post(base+`/reservations/${payment.bookingCode}/exchange`,{form:exchange,maxRedirects:0});
          assert.equal(r.status(),303); await p.goto(new URL(r.headers().location,base).href);
          assert.equal((await p.locator('#reservation-ticket-value').innerText()).trim(),newFare);
        }
      }
      await admin.p.goto(base+'/admin/tickets');
      const rows=await admin.p.locator('tbody tr').evaluateAll(rs=>rs.filter(r=>r.cells.length===11).map(r=>Array.from(r.cells,c=>c.innerText.trim())));
      const expected=rows.filter(r=>r[1]===(type==='AIR'?'Máy bay':'Tàu hỏa'));
      assert(expected.length>2);
      await admin.p.goto(base+'/admin/tickets?type='+type);
      const filtered=await admin.p.locator('tbody tr').evaluateAll(rs=>rs.filter(r=>r.cells.length===11).map(r=>Array.from(r.cells,c=>c.innerText.trim())));
      assert.deepEqual(filtered.map(r=>r[0]).sort(),expected.map(r=>r[0]).sort());
      const statuses=filtered.map(r=>r[9]).join('|');
      for(const status of ['Còn trống','Đang giữ chỗ','Đã xuất vé'])assert(statuses.includes(status),statuses);
      const tripRows=filtered.filter(r=>r[2]===code);
      // Seeded Air seat 12C has its own 45,000 fee; all other positions use the starting fare.
      for(const row of tripRows)assert.equal(row[8],type==='AIR'&&row[6]==='12C'?'1.665.000,25 đ':display+' đ');
      for(const [c,p,url] of [[traveler.c,traveler.p,'/my-bookings'],[admin.c,admin.p,'/admin/reservations'],[admin.c,admin.p,'/admin']]) {
        assert.equal((await p.goto(base+url)).status(),200);
        assert((await p.locator('body').innerText()).includes(display));
      }
      console.log(`PASS ${type}: exact fractional quote/payment/QR/exchange/my-bookings/admin; type filter retains AVAILABLE + HELD + ISSUED (${filtered.length} positions)`);
    }
    await traveler.p.goto(base+'/policies');
    const policies=await traveler.p.locator('body').innerText();
    assert(policies.includes('120.000,25 đ/khách'));assert(policies.includes('10.000,25 đ/vé'));
    assert.deepEqual(errors,[]);
    console.log('PASS fractional policy display; responsive booking pages 1440/390px; no JavaScript errors');
  } finally {
    for(const [type,values] of originals)await rules(type,values);
    await browser.close();
  }
})().catch(e=>{console.error(e);process.exitCode=1});
