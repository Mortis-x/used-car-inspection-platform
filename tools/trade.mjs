// Local, simulated offers only. Run once after flow.mjs.
import fs from 'node:fs'
import assert from 'node:assert/strict'
export const reportNo=fs.readFileSync('.local/report.txt','utf8').trim()
export async function post(path,data={},user=null,expected=0){
 const result=await fetch('http://127.0.0.1:18081/api/'+path,{method:'POST',
 headers:{'Content-Type':'application/json',...(user?{Authorization:'Bearer '+user.token}:{})},body:JSON.stringify(data)})
 const json=await result.json()
 console.log(path,json.code,json.data?.status||json.message)
 assert.equal(json.code,expected)
 return json.data
}
export const login=username=>post('auth/login',{username,password:'123456'})
if(process.argv[1].endsWith('trade.mjs')){
 const buyer=await login('buyer'), dealer=await login('dealer')
 const offer={reportNo,offerPrice:9800000}
 const x=await post('intentions',offer,buyer)
 assert.equal(x.status,'PENDING')
 const id='intentions/'+x.id
 assert.equal((await post(id+'/counter',{price:9950000},dealer)).status,'COUNTERED')
 assert.equal((await post(id+'/confirm',{},buyer)).status,'ACCEPTED')
 await post('intentions',offer,buyer,400)
 console.log('PASS',reportNo)
}
