// Run only against the isolated Db10Tests database; never a real customer database.
const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {chromium}=require(require.resolve('playwright',{paths:[process.cwd(),path.join(require('node:os').homedir(),'.100x')]}));
const base=process.env.APP_BASE_URL||'http://localhost:8097';
assert.equal(process.env.DB10_ISOLATED_TESTS,'true','Explicit isolated test database required');
const out=path.resolve('target/db10/browser');fs.mkdirSync(out,{recursive:true});
const results=[],errors=[];const record=s=>{results.push(s);console.log(s)};
const day=n=>{const d=new Date();d.setDate(d.getDate()+n);return d.toLocaleDateString('en-CA',{timeZone:'Asia/Ho_Chi_Minh'})};
const fields=(p,s)=>p.locator(s).evaluate(f=>Object.fromEntries(new FormData(f)));
async function login(c,u,pw){const p=await c.newPage();await p.goto(base+'/login');const f=await fields(p,'form:has([name=username])');const r=await c.request.post(base+'/login',{form:{...f,username:u,password:pw}});assert(!r.url().includes('error'));await p.close()}
(async()=>{
 const b=await chromium.launch({headless:true,args:['--mute-audio']});
 try{
  async function context(){const c=await b.newContext();await c.route('**/*',r=>new URL(r.request().url()).origin===base?r.continue():r.abort());c.on('page',p=>p.on('pageerror',e=>errors.push(e.message)));return c}
  const c=await context(),p=await c.newPage();
  for(const width of [1440,390]){await p.setViewportSize({width,height:900});for(const [name,url] of [['home','/'],['air','/catalog?type=AIR'],['train','/catalog?type=TRAIN'],['appointment','/appointments/schedule'],['login','/login'],['register','/register'],['lookup','/my-bookings/lookup']]){
   assert.equal((await p.goto(base+url)).status(),200);assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth+2),false,name+' overflow');assert.equal(await p.locator('form[action*="newsletter"]').count(),0);await p.screenshot({path:path.join(out,`${name}-${width}.png`),fullPage:true});record(`PASS ${name} ${width}px`)
  }}
  assert.equal((await c.request.get(base+'/reservations/book?ticketId=1',{maxRedirects:0})).status(),302);record('PASS new booking requires login');
  const admin=await context();await login(admin,'admin','admin123');const ap=await admin.newPage();
  const suffix=Date.now().toString().slice(-5);
  for(const [type,route,code,seatClass] of [['AIR',['Hà Nội (HAN)','TP. Hồ Chí Minh (SGN)'],'DBA'+suffix,'ECONOMY'],['TRAIN',['Ga Hà Nội','Ga Đà Nẵng'],'DBT'+suffix,'SOFT_SEAT']]){
   await ap.goto(base+'/admin/tickets');let f=await fields(ap,'form[action="/admin/tickets/new"]');
   Object.assign(f,{transportType:type,vehicleCode:code,vehicleName:'DB10 test replacement',departurePlace:route[0],arrivalPlace:route[1],seatNumber:type==='AIR'?'12A':'Toa 2 - Ghế 1',seatClass,basePrice:'600000',extraFee:'45000',depDate:day(3),depHour:'10',depMinute:'0',durationHours:type==='AIR'?'2':'16'});
   const r=await admin.request.post(base+'/admin/tickets/new',{form:f,maxRedirects:0});assert.equal(r.status(),302);await ap.goto(base+'/admin/tickets');assert((await ap.locator('body').innerText()).includes(code));
  }record('PASS staff creates replacement trips using normalized inventory');
  await login(c,'traveler_an','traveler123');
  const orders=[];
  async function hold(type,automatic=true){const code=type==='AIR'?'VN320':'SE7',seatClass=type==='AIR'?'ECONOMY':'SOFT_SEAT';await p.goto(base+'/catalog?'+new URLSearchParams({type,departureDate:day(2),passengers:'1'}));const card=p.locator(`[data-code="${code}"]`);await card.locator('[data-fare-toggle]').click();await card.locator(`[data-fare-class="${seatClass}"] a`).click();if(type==='AIR')await p.waitForFunction(()=>document.querySelector('[name="quotedTotal"]')?.value);
   if(type==='TRAIN'){await p.locator('.checkout-seat-button').first().click();await p.locator('#seatDialog button[data-seat]:not([disabled])').first().click();await p.locator('[data-seat-confirm]').click()}
   const f=await fields(p,'#checkoutForm');Object.assign(f,{customerName:'DB10 browser test',customerPhone:'0900000000',customerEmail:'qa@example.invalid','passengers[0].fullName':'AUDIT PASSENGER','passengers[0].title':'MALE','passengers[0].birthDate':'1990-01-01','passengers[0].passengerType':'ADULT','passengers[0].idCard':'001200001234','passengers[0].baggageKg':'0'});if(type==='AIR')f['passengers[0].seatNumber']=automatic?'AUTO':'12A';
   const r=await c.request.post(base+'/reservations/book',{form:f,maxRedirects:0});if(r.status()!==303){fs.writeFileSync(path.join(out,'hold-error.html'),await r.body());console.log('Saved booking validation response')}assert.equal(r.status(),303);await p.goto(new URL(r.headers().location,base).href);assert.equal(await p.locator('form[action="/payments/process"]').count(),1);return f;
  }
  for(const type of ['AIR','TRAIN']){
   await hold(type);let pay=await fields(p,'form[action="/payments/process"]');pay.paymentMethod='VNPAY';let r=await c.request.post(base+'/payments/process',{form:pay,maxRedirects:0});assert.equal(r.status(),303);await p.goto(new URL(r.headers().location,base).href);assert((await p.locator('body').innerText()).includes('Mô phỏng thanh toán thành công'));assert(await p.locator('img[src^="data:image"]').count()>0);orders.push(pay.bookingCode);record(`PASS ${type} hold/pay 303 + QR`);
   await p.screenshot({path:path.join(out,type+'-issued.png'),fullPage:true});
   if(type==='AIR'){
    const f=await fields(p,'form[action$="/consultation"]');Object.assign(f,{consultationDate:day(4)+'T09:00',notes:'DB10 linked test'});r=await c.request.post(base+`/reservations/${pay.bookingCode}/consultation`,{form:f,maxRedirects:0});assert.equal(r.status(),303);await p.goto(new URL(r.headers().location,base).href);assert.equal(await p.locator('form[action$="/consultation"]').count(),0);record('PASS linked consultation persisted');
   }
   await p.goto(base+`/reservations/${pay.bookingCode}/exchange`);await p.getByRole('link',{name:'Xem phí đổi'}).last().click();const quotedFare=Number((await p.locator('dt').filter({hasText:'Giá chặng mới'}).locator('xpath=following-sibling::dd[1]').innerText()).replace(/\D/g,''));const f=await fields(p,'form[action$="/exchange"]');r=await c.request.post(base+`/reservations/${pay.bookingCode}/exchange`,{form:f,maxRedirects:0});assert.equal(r.status(),303);await p.goto(new URL(r.headers().location,base).href);assert.equal(Number((await p.locator('#reservation-ticket-value').innerText()).replace(/\D/g,'')),quotedFare);assert((await p.locator('body').innerText()).includes('Lịch sử vé của đơn'));assert(await p.locator('img[src^="data:image"]').count()>0);record(`PASS ${type} exchange quoted fare equals stored ticket value; history and QR preserved`);
   await p.getByRole('link',{name:'Hủy đơn vé',exact:true}).click();assert(await p.locator('[data-cancellation-price="refund"]').isVisible());const cancel=await fields(p,'form[action$="/cancel"]');r=await c.request.post(base+`/reservations/${pay.bookingCode}/cancel`,{form:cancel,maxRedirects:0});assert.equal(r.status(),303);await p.goto(new URL(r.headers().location,base).href);assert((await p.locator('body').innerText()).includes('Đơn đặt vé này đã được hủy thành công'));assert((await p.locator('body').innerText()).includes('Lịch sử vé của đơn'));record(`PASS ${type} cancellation quote, cancel 303 + retained history`);
   await hold(type);pay=await fields(p,'form[action="/payments/process"]');pay.simulateFailure='true';r=await c.request.post(base+'/payments/process',{form:pay,maxRedirects:0});assert.equal(r.status(),303);await p.goto(new URL(r.headers().location,base).href);assert((await p.locator('body').innerText()).includes('ghế đã được trả về kho'));record(`PASS ${type} failed payment cancels and releases`);
  }
  await hold('AIR',false);const manual=await fields(p,'form[action="/payments/process"]');let mr=await c.request.post(base+'/payments/process',{form:manual,maxRedirects:0});await p.goto(base+`/reservations/${manual.bookingCode}/exchange`);await p.getByRole('link',{name:'Xem phí đổi'}).last().click();const mf=await fields(p,'form[action$="/exchange"]');mr=await c.request.post(base+`/reservations/${manual.bookingCode}/exchange`,{form:mf,maxRedirects:0});assert.equal(mr.status(),303);await p.goto(new URL(mr.headers().location,base).href);assert.equal(Number((await p.locator('#reservation-ticket-value').innerText()).replace(/\D/g,'')),765000);record('PASS manual Air exchange retains 45,000 seat fee; stored ticket value is 765,000');
  await p.goto(base+'/appointments/schedule');let f=await fields(p,'#appointment-form');Object.assign(f,{customerName:'DB10 standalone',phone:'0900000001',email:'qa@example.invalid',transportType:'TRAIN',preferredDate:day(4)+'T10:00',notes:'DB10 independent test'});let r=await c.request.post(base+'/appointments/schedule',{form:f,maxRedirects:0});assert([302,303].includes(r.status()));await p.goto(new URL(r.headers().location,base).href);assert((await p.locator('body').innerText()).includes('APPT-'));record('PASS standalone consultation returns appointment code');
  for(const [role,u,pw]of [['TRAVELER','traveler_an','traveler123'],['AGENT','agent_saigontour','agent123'],['OPERATOR','operator_mai','operator123'],['ADMIN','admin','admin123']]){
   const cx=await context();await login(cx,u,pw);const px=await cx.newPage();for(const url of role==='ADMIN'?['/admin','/admin/reservations','/admin/tickets','/admin/tickets/rules','/admin/appointments','/admin/users']:role==='OPERATOR'?['/admin','/admin/reservations','/admin/tickets','/admin/appointments']:['/my-bookings']){
    assert.equal((await px.goto(base+url)).status(),200,role+url);await px.setViewportSize({width:390,height:844});assert.equal(await px.evaluate(()=>document.documentElement.scrollWidth>innerWidth+2),false,role+url+' overflow');if(role==='ADMIN')await px.screenshot({path:path.join(out,'admin-'+url.replaceAll('/','-')+'.png'),fullPage:true});
   }
   assert.equal((await cx.request.get(base+'/admin/users',{maxRedirects:0})).status(),role==='ADMIN'?200:403);assert.equal((await cx.request.post(base+'/admin/tickets/new',{form:{},maxRedirects:0})).status(),403);record(`PASS ${role} pages, RBAC, CSRF`);await cx.close();
  }
  await ap.goto(base+'/admin');assert(await ap.locator('#pending-appointment-notice').isVisible());
  for(const kind of ['revenue','operations']){r=await admin.request.get(base+`/admin/reports/${kind}.csv?from=${day(0)}&through=${day(20)}`);assert.equal(r.status(),200);assert(r.headers()['content-type'].includes('text/csv'));assert((await r.body()).length>30)}record('PASS staff notification and CSV reports');
  assert.equal(errors.length,0);record('PASS no browser JavaScript errors');await c.close();await admin.close();
 }finally{fs.writeFileSync(path.join(out,'results.json'),JSON.stringify({results,errors},null,2));await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
