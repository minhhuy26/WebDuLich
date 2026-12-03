// Read-only UI smoke against the migrated original database; no purchase or edit requests.
const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {chromium}=require(require.resolve('playwright',{paths:[process.cwd(),path.join(require('node:os').homedir(),'.100x')]}));
const base=process.env.APP_BASE_URL||'http://localhost:8097';
const before=JSON.parse(fs.readFileSync('target/db10/before.json','utf8').replace(/^\uFEFF/,''));
(async()=>{
 const browser=await chromium.launch({headless:true,args:['--mute-audio']});const failures=[];
 try{
  const c=await browser.newContext();await c.route('**/*',r=>new URL(r.request().url()).origin===base?r.continue():r.abort());const p=await c.newPage();p.on('pageerror',e=>failures.push(e.message));
  await p.goto(base+'/login');await p.locator('[name=username]').fill(process.env.QA_ADMIN_USERNAME||'admin');await p.locator('[name=password]').fill(process.env.QA_ADMIN_PASSWORD||'admin123');
  await Promise.all([p.waitForURL(u=>u.pathname==='/admin'),p.locator('form:has([name=username]) button[type=submit]').click()]);
  for(const url of ['/admin','/admin/reservations','/admin/tickets','/admin/appointments','/admin/tickets/rules','/admin/users'])assert.equal((await p.goto(base+url)).status(),200,url);
  let totalQr=0;
  for(const order of before.DonDatCho){
   assert.equal((await p.goto(base+'/reservations/'+encodeURIComponent(order.ma_dat_cho))).status(),200);const text=await p.locator('body').innerText();assert(text.includes(order.ma_dat_cho));
   const tickets=before.Ve.filter(t=>t.don_dat_cho_id===order.id);
   for(const ticket of tickets){if(ticket.ten_hanh_khach)assert(text.includes(ticket.ten_hanh_khach));if(ticket.ma_ve_dien_tu)assert(text.includes(ticket.ma_ve_dien_tu))}
   if(order.trang_thai==='CONFIRMED'){const count=await p.locator('img[src^="data:image"]').count();assert.equal(count,tickets.length);totalQr+=count}
   if(order.trang_thai==='CANCELLED')assert(text.includes('Thông tin tóm tắt của đơn vẫn được giữ nguyên')||text.includes('Lịch sử vé của đơn'));
  }
  const guest=await browser.newContext();await guest.route('**/*',r=>new URL(r.request().url()).origin===base?r.continue():r.abort());const gp=await guest.newPage();
  for(const order of before.DonDatCho.filter(o=>o.nguoi_dung_id==null)){assert.equal((await gp.goto(base+'/reservations/'+encodeURIComponent(order.ma_dat_cho)+'?'+new URLSearchParams({phone:order.so_dien_thoai}))).status(),200);assert((await gp.locator('body').innerText()).includes(order.ma_dat_cho))}
  assert.equal(failures.length,0);console.log(`PASS migrated original database: ${before.DonDatCho.length} original orders rendered, ${totalQr} ticket QR images, original guest access, admin pages; no write requests`);
  await guest.close();await c.close();
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
