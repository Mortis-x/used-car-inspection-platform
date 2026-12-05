// Run only against a fresh local demo database. Creates a real inspection.
import assert from 'node:assert/strict'
import fs from 'node:fs'
const base='http://127.0.0.1:18081/api'
async function call(path,user,body,method,negative=false){
  const res=await fetch(base+path,{method:method||(body===undefined?'GET':'POST'),
    headers:{'Content-Type':'application/json',...(user?{Authorization:'Bearer '+user.token}:{})},
    body:body===undefined?undefined:JSON.stringify(body)})
  const data=await res.json()
  if(negative){assert.ok(data.code>0);console.log(path,data.code,data.message);return data.code}
  assert.equal(data.code,0,path+' '+data.message)
  return data.data
}
const login=username=>call('/auth/login',null,{username,password:'123456'})
assert.equal(await call('/auth/me',null,undefined,'GET',true),401)
const a=await login('dealer'), b=await login('inspector'), c=await login('operator')
assert.equal((await call('/auth/me',b)).role,'INSPECTOR')
console.log('authenticated',a.role,b.role,c.role)
const order=await call('/inspections',a,{vehicleId:1,templateId:1,inspectorId:b.userId})
const q='/inspections/'+order.id
console.log(q,order.status)
assert.equal(order.status,'PENDING')
assert.equal(await call(q+'/start',a,{},'POST',true),403)
assert.equal((await call(q+'/start',b,{})).status,'INSPECTING')
const {items}=await call(q,b)
assert.ok(items.length>0)
await call(q+'/submit',b,{},'POST',true)
await call(q+'/items/'+items[0].id,b,{score:101,defectLevel:0},'PUT',true)
for(const it of items)await call(q+'/items/'+it.id,b,{score:88,defectLevel:1,remark:'轻微磨损，建议复查'},'PUT')
await call(q+'/submit',b,{})
console.log('items',items.length,(await call(q,b)).order.status)
const bundle=await call('/reports/orders/'+order.id+'/generate',b,undefined,'POST')
console.log(bundle)
assert.equal(bundle.totalScore,88)
assert.equal(bundle.grade,'A')
const verify=()=>call('/public/verify/'+bundle.reportNo)
assert.equal((await verify()).valid,false)
console.log('before approval: invalid')
const task='/approvals/'+bundle.taskId+'/approve'
await call(task,c,{opinion:'核对检测项目及评级一致'})
const out=await verify()
console.log(out.message,out.grade,out.totalScore,out.plateMasked,out.chainSeq)
assert.equal(out.valid,true)
assert.match(out.plateMasked,/\*{3}/)
await call(task,c,{opinion:'重复复核'},'POST',true)
assert.equal((await call('/public/verify/RP20000101111111')).valid,false)
fs.mkdirSync('.local',{recursive:true})
fs.writeFileSync('.local/report.txt',bundle.reportNo)
console.log('PASS',bundle.reportNo)
