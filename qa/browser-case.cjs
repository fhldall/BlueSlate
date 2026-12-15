'use strict';
// Only an isolated, offline test browser. No system keyboard, Bluetooth or clipboard reads.
const {chromium}=require(process.env.BLUESLATE_LOCAL_PLAYWRIGHT||'playwright');
const path=require('node:path'),fs=require('node:fs'),assert=require('node:assert/strict');
const {pathToFileURL}=require('node:url');
(async()=>{
 const browser=await chromium.launch({channel:'chrome',headless:true, args:['--disable-background-networking','--disable-component-update','--no-first-run']});
 try{
  const ctx=await browser.newContext({viewport:{width:1340,height:900},offline:true});
  const p=await ctx.newPage(),errors=[],urls=[];
  p.on('pageerror',e=>errors.push('page:'+e.message));
  p.on('console',e=>{if(e.type()==='error')errors.push('console:'+e.text())});
  p.on('request',r=>urls.push(r.url()));
  const file='蓝触板-电脑收字测试.html';
  await p.goto(pathToFileURL(path.resolve(__dirname,'..',file)).href);
  const get=id=>p.locator('#'+id);
  const getText=id=>get(id).textContent();
  const ref=await getText('ref');
  assert.equal(ref.length,38);
  assert.ok(fs.readFileSync(path.join(__dirname,'../src/io/github/fhldall/blueslate/Main.java'),'utf8').includes('String sample="'+ref+'"'));
  console.log('Chrome',browser.version(),'; loaded standalone HTML / file://, offline. Sample matches Android Main.java.');
  async function reset(){
   await get('again').click();
   assert.equal(await getText('count'),'0 / 38');
   assert.equal(await p.evaluate(()=>document.activeElement.id),'field');
   assert.equal(await get('field').inputValue(),'');
  }
  async function done(){await p.waitForFunction(()=>['done','bad'].includes(stage),undefined,{timeout:4500});}
  async function expect(label,needle){
   const s=await getText('state');
   assert.ok(s.includes(needle),label+': '+s+' / expected '+needle);
   console.log('PASS:',label,'=>',s);
  }
  const images=path.resolve(__dirname,'../build/browser');
  fs.mkdirSync(images,{recursive:true});
  async function shot(name){await p.screenshot({path:path.join(images,name+'.png'),fullPage:true})}
  const type=async text=>{await get('field').focus();await p.keyboard.type(text)};
  await shot('initial');
  await type(ref);await done();await expect('38 individual browser key events','38 个字符全部匹配');
  assert.equal(await getText('count'),'38 / 38');
  assert.notEqual(await getText('span'),'—');
  assert.equal(await p.locator('#rows tr').count(),1);
  await shot('matched');
  await type('a');await done();await expect('late extra a replaces result','多 1');
  assert.equal(await p.locator('#rows tr').count(),1);
  await reset();
  await get('pace').selectOption({label:'稳妥'});
  await type(ref.slice(0,-1));await done();await expect('pause / missing repeated a','缺 1');
  assert.match(await getText('note'),/无法确定/);
  await type('a');await done();await expect('late final a updates result','38 个字符全部匹配');
  assert.equal(await p.locator('#rows tr').count(),2);
  assert.match(await getText('compare'),/稳妥：文字匹配 1\/1/);
  await reset();
  await type(ref.slice(0,7)+ref.slice(8));await done();await expect('one middle deletion','缺 1');
  await reset();await type(ref.slice(0,4)+ref[5]+ref[4]+ref.slice(6));await done();await expect('adjacent transposition','相邻调换 1');
  await reset();await type('z'+ref.slice(1));await done();await expect('replacement','错 1');
  await reset();await get('field').evaluate(n=>n.dispatchEvent(new ClipboardEvent('paste',{cancelable:true,bubbles:true})));await expect('paste event','粘贴文字');
  assert.equal(await get('field').inputValue(),'');
  await reset();await p.keyboard.insertText(ref);await expect('all 38 characters in one insert, no keystrokes','一次输入多字');
  await reset();await get('field').evaluate(n=>n.dispatchEvent(new CompositionEvent('compositionstart',{bubbles:true})));await expect('IME','输入法组词');
  await reset();await type('ab');await p.keyboard.press('Backspace');await expect('edit','本轮无效');
  await reset();await type('ab');await get('field').blur();await expect('loss of focus','途中失焦');
  await reset();await get('zero').click();await expect('manual zero reception','手动记录');
  await reset();await type('a');await done();await expect('one character / no interval','缺 37');
  assert.equal(await getText('span'),'—');
  await reset();await type(ref);await done();await expect('new input after bad round','38 个字符全部匹配');
  assert.equal(await p.locator('#rows tr').count(),12);
  assert.deepEqual(await p.evaluate(()=>stats([0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,100])),{span:100,p95:1,long:81});
  await p.setViewportSize({width:375,height:740});
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true);
  await shot('phone-narrow');
  assert.deepEqual(errors,[]);
  assert.equal(urls.every(u=>u.startsWith('file:')),true);
  console.log('PASS: rolling 12 sessions, P95, 375px layout, zero browser JS errors and no external requests.');
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
