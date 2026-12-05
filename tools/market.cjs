// Client-side deterministic fixtures only, no database writes.
const {chromium}=require('playwright'),assert=require('node:assert/strict')
;(async()=>{
 const b=await chromium.launch({channel:'msedge'})
 try{
 const p=await b.newPage()
 p.setDefaultTimeout(5000)
 const root='http://127.0.0.1:18081'
 await p.goto(root+'/login')
 await p.locator('button.submit').click()
 await p.waitForURL('**/dashboard')
 let fail=true
 let unblock,started
 const blocked=new Promise(r=>{unblock=r})
 const ready=new Promise(r=>{started=r})
 await p.route('**/api/reports/market*',async route=>{
   if(fail){fail=false;return route.fulfill({status:503,json:{message:'test offline'}})}
   const key=new URL(route.request().url()).searchParams.get('keyword') || 'TEST'
   if(key==='old'){started();await blocked}
   const data=Array.from({length:12},(_,i)=>({reportNo:key+'-'+i,totalScore:90-i,grade:'A',brand:'测试',version:1,mileage:80000+i}))
   await route.fulfill({json:{code:0,data}})
 })
 await p.goto(root+'/report-center')
 await p.getByText('重新加载').click()
 const cells=p.locator('.el-table__body tbody tr')
 await cells.first().waitFor()
 assert.equal(await cells.count(),10)
 await p.getByText('综合得分',{exact:true}).click()
 assert.match(await cells.first().innerText(),/TEST-11/)
 await p.locator('.btn-next').click()
 assert.equal(await cells.count(),2)
 const input=p.getByPlaceholder('报告编号 / 品牌 / 车型 / 车牌')
 await input.fill('old');await input.press('Enter');await ready
 await input.fill('new');await input.press('Enter')
 await p.getByText('new-11',{exact:true}).waitFor()
 const finished=p.waitForResponse(r=>r.url().includes('keyword=old'))
 unblock();await (await finished).finished()
 await p.waitForLoadState('networkidle')
 assert.match(await cells.first().innerText(),/new-11/)
 assert.equal(await cells.count(),10)
 console.log('PASS simulated 503 retry, 12-row global sort, page 2, reset, stale-response guard')
 }finally{await b.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
