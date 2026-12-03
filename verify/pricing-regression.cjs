// Mutates fee rules only in the explicitly selected isolated test database.
const assert=require('node:assert/strict'),path=require('node:path');
const {chromium}=require(require.resolve('playwright',{paths:[process.cwd(),path.join(require('node:os').homedir(),'.100x')]}));
assert.equal(process.env.DB10_ISOLATED_TESTS,'true');
const base=process.env.APP_BASE_URL||'http://localhost:8097';
const fields=(p,s)=>p.locator(s).evaluate(f=>Object.fromEntries(new FormData(f)));
(async()=>{const b=await chromium.launch({headless:true,args:['--mute-audio']});const c=await b.newContext();let original;
 await c.route('**/*',r=>new URL(r.request().url()).origin===base?r.continue():r.abort());const p=await c.newPage();
 async function rules(values){await p.goto(base+'/admin/tickets/rules?type=AIR');const f=await fields(p,'form[action="/admin/tickets/rules"]');await c.request.post(base+'/admin/tickets/rules',{form:{...f,...values}})}
 try{
  for(const page of ['/login','/register']){await p.goto(base+page);const text=await p.locator('body').innerText();assert(!/tích điểm|dặm thưởng|SSL 256|kết nối trực tiếp/i.test(text))}
  await p.goto(base+'/login');await p.locator('[name=username]').fill('admin');await p.locator('[name=password]').fill('admin123');await Promise.all([p.waitForURL('**/admin'),p.locator('form:has([name=username]) button[type=submit]').click()]);
  await p.goto(base+'/admin/tickets/rules?type=AIR');original=await fields(p,'form[action="/admin/tickets/rules"]');await rules({serviceFee:'240000'});
  const d=new Date();d.setDate(d.getDate()+2);await p.goto(base+'/catalog?type=AIR&departureDate='+d.toLocaleDateString('en-CA',{timeZone:'Asia/Ho_Chi_Minh'}));assert(/1[.,]740[.,]000/.test(await p.locator('[data-code="VN320"]').innerText()));
  await p.goto(base+'/admin/tickets');const row=p.locator('tbody tr').filter({hasText:'VN320'}).filter({hasText:'12A'}).first();assert(/1[.,]740[.,]000/.test(await row.locator('td').nth(8).innerText()));
  console.log('PASS changing Air service fee updates both catalog and admin inventory to 1,740,000; unsupported claims removed');
 }finally{if(original)await rules(original);await c.close();await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
