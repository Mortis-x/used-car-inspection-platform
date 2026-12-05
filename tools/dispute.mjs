// Disposable database only; run after flow.mjs.
import {login,post,reportNo} from './trade.mjs'
import assert from 'node:assert/strict'
const buyer=await login('buyer'),arb=await login('arbitrator')
const ticket=await post('disputes',{reportNo,reason:'课程测试：核对出具时的检测明细'},buyer)
assert.equal(ticket.status,'OPEN')
const id='disputes/'+ticket.id
const material={type:'CHAIN',remark:'核对签发链记录'}
assert.equal((await post(id+'/evidence',material,buyer)).type,'CHAIN')
await post(id+'/claim',{},buyer,403)
assert.equal((await post(id+'/claim',{},arb)).status,'ARBITRATING')
assert.equal((await post(id+'/resolve',{result:'REJECTED',conclusion:'课程示例：核对结果一致'},arb)).status,'RESOLVED')
await post(id+'/evidence',material,buyer,400)
console.log('PASS',reportNo)
