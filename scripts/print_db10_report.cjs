const path=require('node:path');
const {pathToFileURL}=require('node:url');
const {chromium}=require(require.resolve('playwright',{paths:[process.cwd(),path.join(require('node:os').homedir(),'.100x')]}));
(async()=>{const root=path.resolve(__dirname,'..');const b=await chromium.launch({headless:true,args:['--mute-audio']});try{
 const p=await b.newPage();await p.goto(pathToFileURL(path.join(root,'docs/reports/DB10_Report.html')).href);await p.emulateMedia({media:'print'});await p.evaluate(()=>document.fonts.ready);
 await p.pdf({path:path.join(root,'docs/reports/DB10_Report.pdf'),printBackground:true,preferCSSPageSize:true});console.log('Generated docs/reports/DB10_Report.pdf');
}finally{await b.close()}})().catch(e=>{console.error(e);process.exitCode=1});
