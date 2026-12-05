// Run with Node 22+ inside a restored Git clone. Does not alter the repository.
import {execFileSync} from 'node:child_process'
const git=(...args)=>execFileSync('git',args,{encoding:'utf8'}).trim()
const filter=['--no-merges','--invert-grep','--grep=^snapshot:','--grep=^style:']
const paths=['--','backend/src/main/java','frontend/src']
const selected=git('log',...filter,'--format=%H','HEAD',...paths).split('\n')
const history=git('rev-list','--count','HEAD')
console.log('HEAD',git('rev-parse','HEAD'),'total',history)
console.log('ID | date | author | summary | files')
let count=0
for(const id of selected){
 const files=git('diff-tree','--root','--no-commit-id','--name-only','-r',id,...paths)
   .split('\n').filter(file=>/\.(java|js|vue)$/.test(file))
 if(!files.length)continue
 const text=git('show','-s','--format=%s',id)
 if(!text)throw Error('Missing log: '+id)
 console.log(git('show','-s','--format=%h | %as | %an | %s',id),'|',files.join('; '))
 count++
}
console.log('Source commits with messages:',count)
if(count<30)process.exitCode=1
