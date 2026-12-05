import assert from 'node:assert/strict'
import fs from 'node:fs'
const root='http://127.0.0.1:18081/api'
const no=fs.readFileSync('.local/report.txt','utf8').trim()
const r=await fetch(root+'/auth/login',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({username:'inspector',password:'123456'})})
const {data}=await r.json()
const pdf=await fetch(root+'/reports/'+no+'/pdf',{headers:{Authorization:'Bearer '+data.token}})
const buf=Buffer.from(await pdf.arrayBuffer())
console.log(no,pdf.status,pdf.headers.get('content-type'),buf.length,buf.subarray(0,5).toString())
assert.equal(pdf.status,200)
assert.equal(buf.subarray(0,5).toString(),'%PDF-')
assert.ok(buf.subarray(-50).includes('%%EOF'))
fs.writeFileSync('.local/report.pdf',buf)
