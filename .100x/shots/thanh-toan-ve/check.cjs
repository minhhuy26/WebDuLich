const {chromium} = require(require('path').join(require('os').homedir(), '.100x/node_modules/playwright'));
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const evidence = __dirname;
const host = 'http://127.0.0.1:60314';
async function run(browser, width, kind) {
  const desktop = width === 1440;
  const flight = kind === 'flight';
  const outCode = flight ? 'VN320' : 'SE7';
  const backCode = flight ? 'VN321' : 'SE8';
  const outSeat = flight ? (desktop ? '12A' : '12C') : 'Toa 2 - Ghế ' + (desktop ? '1' : '3');
  const backSeat = flight ? (desktop ? '12B' : '12D') : 'Toa 2 - Ghế ' + (desktop ? '2' : '4');
  const name = kind + '-' + width;
  const page = await browser.newPage({viewport:{width,height:desktop?900:844}, locale:desktop?'en-US':'vi-VN', isMobile:!desktop,hasTouch:!desktop});
  page.setDefaultTimeout(9000);
  try {
    await page.goto(host);
    await page.locator('[data-tab="'+kind+'"]').click();
    const search = page.locator('#'+kind+'SearchPanel form');
    await search.getByLabel('Khứ hồi').check();
    await search.getByLabel('Ngày khởi hành',{exact:true}).fill('01/12/2026');
    await search.getByLabel('Ngày về',{exact:true}).fill('04/12/2026');
    await search.locator('[type=submit]').click();
    await page.locator('[data-code="'+outCode+'"]').getByRole('link',{name:/Chọn chiều đi/}).click();
    await page.locator('article').filter({hasText:backCode}).getByRole('link',{name:'Chọn chuyến về'}).click();
    await page.waitForURL(url=>url.pathname==='/reservations/book');
    const form = page.locator('form[action="/reservations/book"]');
    await form.locator('[name=customerName]').fill('Khách Kiểm Thử');
    await form.locator('[name=customerPhone]').fill('0900000000');
    await form.locator('[name=customerEmail]').fill(name+'@example.invalid');
    await form.locator('[name$=".fullName"]').fill('KHACH KIEM THU');
    await form.locator('[name$=".idCard"]').fill('000000000001');
    for(const [leg,seat] of [[0,outSeat],[1,backSeat]]) {
      await form.locator('.inventory-seat[data-leg="'+leg+'"][data-seat="'+seat+'"]').click();
      assert.equal(await form.locator('.leg-seat[data-leg="'+leg+'"]').inputValue(),seat);
    }
    await form.locator('section').filter({has:page.locator('.seat-grid')}).last().scrollIntoViewIfNeeded();
    await page.screenshot({path:path.join(evidence,name+'-seats.png')});
    const submit = page.waitForResponse(r=>r.request().method()==='POST' && new URL(r.url()).pathname==='/reservations/book');
    await form.getByRole('button',{name:/Xác Nhận Giữ Chỗ/i}).click();
    const response = await submit;
    assert([302,303].includes(response.status()),'Hold POST returned '+response.status());
    await page.waitForURL(url=>url.pathname.startsWith('/reservations/RES-'));
    await page.reload();
    assert(await page.getByText(/Đang giữ chỗ \(Chờ thanh toán\)/i).isVisible());
    const ref=await page.locator('h1').innerText();
    assert.equal(await page.locator('.ticket-card img').count(), 0);
    const paymentResponse = page.waitForResponse(r => r.request().method() === 'POST' && new URL(r.url()).pathname === '/payments/process');
    await page.getByRole('button',{name:'Mô phỏng thanh toán'}).click();
    assert([302,303].includes((await paymentResponse).status()));
    await page.getByText('Đã thanh toán & Xuất vé điện tử',{exact:false}).waitFor();
    await page.reload();
    assert(await page.getByText('Đã thanh toán & Xuất vé điện tử',{exact:false}).isVisible());
    assert.equal(await page.locator('h1').innerText(),ref);
    assert(await page.getByText('Thành công',{exact:true}).isVisible());
    const cards = page.locator('.ticket-card');
    assert.equal(await cards.count(),2);
    await page.evaluate(()=>document.fonts.ready);
    await page.screenshot({path:path.join(evidence,name+'-etickets.png'),fullPage:true});
    const manifest=[];
    for(const [code,leg,direction,seat,date,route] of [
      [outCode,'out','Chiều đi',outSeat,'01/12/2026 '+(flight?'09:00':'08:00'),flight?'Hà Nội (HAN) ➔ TP. Hồ Chí Minh (SGN)':'Ga Hà Nội ➔ Ga Đà Nẵng'],
      [backCode,'back','Chiều về',backSeat,'04/12/2026 '+(flight?'16:00':'14:00'),flight?'TP. Hồ Chí Minh (SGN) ➔ Hà Nội (HAN)':'Ga Đà Nẵng ➔ Ga Hà Nội']
    ]) {
      const card=cards.filter({has:page.getByText(code,{exact:true})});
      assert.equal(await card.locator(':scope > strong').innerText(),direction);
      assert.equal(await card.locator('div').filter({hasText:/^Khởi hành:/}).locator('strong').last().innerText(),date);
      assert.equal(await card.getByText(seat,{exact:true}).innerText(),seat);
      assert(await card.getByText(route,{exact:true}).isVisible());
      const ticket=await card.getByText(/^ETK-/).innerText();
      assert(ticket.startsWith('ETK-'+(flight?'AIR':'TRAIN')+'-'+ref+'-'));
      const img=card.getByRole('img',{name:'Mã QR Code Vé Điện Tử'});
      assert(await img.isVisible());
      const filename=name+'-'+leg;
      await img.screenshot({path:path.join(evidence,filename+'-display.png')});
      const source=await img.getAttribute('src');
      assert(source.startsWith('data:image/png;base64,'));
      fs.writeFileSync(path.join(evidence,filename+'-original.png'),Buffer.from(source.split(',')[1],'base64'));
      manifest.push({filename,ref,ticket,code,leg,date,seat,route,expected:'ETICKET:'+ticket+'|BOOKING:'+ref+'|PASSENGER:KHACH KIEM THU|SEAT:'+seat+'|ROUTE:'+route});
    }
    assert.notEqual(manifest[0].ticket,manifest[1].ticket);
    fs.writeFileSync(path.join(evidence,name+'.json'),JSON.stringify(manifest,null,2));
    console.log('PAID',name,ref,manifest.map(m=>[m.ticket,m.seat,m.date]));
  } catch(error) {
    console.error(name,page.url(),(await page.locator('body').innerText()).slice(0,1400)); throw error;
  } finally { await page.close(); }
}
(async()=>{const browser=await chromium.launch({args:['--mute-audio']});try{for(const width of [1440,390])for(const kind of ['flight','train']) await run(browser,width,kind);}finally{await browser.close();}})().catch(e=>{console.error(e);process.exitCode=1;});


