// One short run against the disposable instance only.
import {performance} from 'node:perf_hooks'
import {readFileSync} from 'node:fs'
const no=readFileSync('.local/report.txt','utf8').trim()
const target='http://127.0.0.1:18081/api/public/verify/'+no
for (const n of [1,5,10]){
  const times=[]
  let failed=0
  const start=performance.now()
  await Promise.all(Array.from({length:n},async()=>{
    for(let i=0;i<10;i++){
      const t=performance.now()
      try {
        const r=await fetch(target,{signal:AbortSignal.timeout(8000)})
        if(!r.ok || !(await r.json()).data.valid)failed++
      }catch{failed++}
      times.push(performance.now()-t)
    }
  }))
  const duration=performance.now()-start
  times.sort((a,b)=>a-b)
  const percentile=q=>times[Math.ceil(times.length*q)-1].toFixed(1)
  console.log([n,times.length,failed,percentile(.5),percentile(.95),percentile(1),(times.length*1000/duration).toFixed(1)].join(','))
  if(failed)process.exitCode=1
}
