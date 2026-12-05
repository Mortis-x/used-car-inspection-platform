import assert from 'node:assert/strict'
const base='http://127.0.0.1:18081'
const home=await (await fetch(base+'/login')).text()
assert.match(home,/id="app"/)
for(const url of ['/dashboard','/vehicles','/inspections','/inspections/1/fill','/approvals','/reports/RP1','/statistics','/audit','/report-center','/intentions','/disputes','/verify']){
  const r=await fetch(base+url)
  assert.equal(await r.text(),home)
  console.log(url,r.status,'SPA')
}
const api=await fetch(base+'/api/auth/me')
assert.equal(api.status,401)
assert.match(api.headers.get('content-type'),/json/)
assert.equal((await fetch(base+'/assets/not-here.js')).status,404)
console.log('Protected API 401; missing asset 404')
