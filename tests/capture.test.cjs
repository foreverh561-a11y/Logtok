const {test}=require('node:test'); const assert=require('node:assert/strict');const vm=require('node:vm');const fs=require('node:fs');const code=fs.readFileSync('app/src/main/assets/capture.js','utf8');
const element=(attrs={},opts={})=>({getAttribute:k=>attrs[k]??null,getClientRects:()=>opts.hidden?[]:[{}],closest:s=>s.includes('data-ephemeral')&&opts.ephemeral?{}:null,querySelector:()=>opts.body||null,querySelectorAll:()=>opts.rows||[],innerText:opts.text||''});
const body=t=>element({}, {text:t}); const row=(id,t,opts={})=>element({'data-message-id':id,'data-message-status':opts.state},{body:body(t),...opts});
function run(rows=[],o={}){let root=element({'data-conversation-id':'c1'},{rows});return JSON.parse(JSON.stringify(vm.runInNewContext(code,{location:{protocol:'https:',hostname:o.host||'www.tiktok.com',pathname:o.path||'/messages'},document:{querySelectorAll:()=>o.noRoot?[]:o.multi?[root,root]:[root]},getComputedStyle:()=>({visibility:'visible',display:'block'})})));}
test('captures stable visible message ids',()=>assert.deepEqual(run([row('m1','hello')]),{status:'ready',conversation:'c1',messages:[{id:'m1',kind:'text',text:'hello'}]}));
test('deduplicates same id in a snapshot',()=>assert.equal(run([row('1','a'),row('1','a')]).messages.length,1));
test('reads explicit recall only',()=>assert.deepEqual(run([row('1','irrelevant',{state:'recalled'})]).messages,[{id:'1',kind:'recalled',text:''}]));
test('missing rows do not imply recall',()=>assert.equal(run([]).status,'no-supported-messages'));
test('rejects unknown or ambiguous root',()=>{assert.equal(run([],{noRoot:true}).status,'unsupported');assert.equal(run([],{multi:true}).status,'unsupported');});
test('rejects other origins and paths',()=>{assert.equal(run([],{host:'www.tiktok.com.evil.test'}).status,'not-messages');assert.equal(run([],{path:'/login'}).status,'not-messages');});
test('skips hidden and explicitly ephemeral rows',()=>assert.equal(run([row('1','secret',{hidden:true}),row('2','ephemeral',{ephemeral:true})]).messages.length,0));
