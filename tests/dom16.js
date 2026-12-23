const fs=require('fs');
const js=fs.readFileSync(process.argv[2],'utf8').match(/<script>([\s\S]*)<\/script>/)[1];
function El(tag){return{tagName:tag,children:[],style:{},value:'',className:'',disabled:false,_ls:{},onclick:null,
 classList:{_s:new Set(),add(c){this._s.add(c)},remove(c){this._s.delete(c)},contains(c){return this._s.has(c)}},
 _text:'',_html:'',set textContent(v){this._text=String(v)},get textContent(){return this._text},
 set innerHTML(v){this._html=String(v); if(v==='')this.children=[]},get innerHTML(){return this._html},
 appendChild(c){this.children.push(c);c.parentNode=this;return c},addEventListener(t,f){(this._ls[t]=this._ls[t]||[]).push(f)},
 fire(t,e){(this._ls[t]||[]).forEach(f=>f(e||{target:this,preventDefault(){}})); if(t==='click'&&this.onclick)this.onclick(e||{})},
 focus(){},select(){},removeChild(c){this.children=this.children.filter(x=>x!==c)},
 insertBefore(c,ref){var i=this.children.indexOf(ref); if(i<0)i=this.children.length; this.children.splice(i,0,c); c.parentNode=this; return c;},
 getBoundingClientRect(){return{top:0,height:0}},scrollHeight:0,scrollTop:0,clientHeight:0};}
const els={};
global.document={getElementById(id){return els[id]||(els[id]=El(id));},createElement(t){return El(t)},addEventListener(){},body:El('body')};
global.window=global;
const calls=[]; let lastPayload=null, storeRaw=JSON.stringify({cur:'a',convs:[{id:'a',title:'旧会话',updated:Date.now(),msgs:[{role:'user',content:'字'.repeat(3000)},{role:'assistant',content:'字'.repeat(3000)},{role:'user',content:'字'.repeat(3000)},{role:'assistant',content:'字'.repeat(3000)},{role:'user',content:'字'.repeat(3000)},{role:'assistant',content:'字'.repeat(3000)},{role:'user',content:'字'.repeat(3000)},{role:'assistant',content:'字'.repeat(3000)},{role:'user',content:'字'.repeat(3000)},{role:'assistant',content:'字'.repeat(3000)},{role:'user',content:'字'.repeat(3000)},{role:'assistant',content:'字'.repeat(3000)},{role:'user',content:'字'.repeat(3000)},{role:'assistant',content:'字'.repeat(3000)},{role:'user',content:'字'.repeat(3000)},{role:'assistant',content:'字'.repeat(3000)},{role:'user',content:'字'.repeat(3000)},{role:'assistant',content:'字'.repeat(3000)},{role:'user',content:'字'.repeat(3000)},{role:'assistant',content:'字'.repeat(3000)}],usage:{hit:0,miss:0,out:0,req:0}}]});
const prefs={key:'k',effort:'low',speed:'0',fmt:'md',rh:'0.2',rm:'2',ro:'3'};
global.DS={getPref(k){return prefs[k]||''},setPref(){},saveText(){return'OK'},loadData(){return storeRaw},saveData(j){storeRaw=j},
 pickDir(){},resetDir(){},pick(){},copy(t){calls.push('copy');},summarize(p){lastPayload=JSON.parse(p);setTimeout(()=>{global.__onSummary('这是摘要');},5);},
 chat(p){lastPayload=JSON.parse(p);setTimeout(()=>{global.__onC('好');global.__onDone();},5);},
 saveImage(u){calls.push('saveImage');return 'h1.jpg';},
 readImage(f){calls.push('readImage:'+f);return 'data:image/jpeg;base64,QUJD';},
 fileSize(f){return 1234;},
 deleteFiles(j){calls.push('deleteFiles:'+j);}};
eval(js);
setTimeout(()=>{
  document.getElementById('inp').value='继续';
  document.getElementById('send').fire('click',{});
  setTimeout(()=>{
    const st=JSON.parse(storeRaw);
    console.log('cp:',JSON.stringify(st.convs[0].cp||null).slice(0,90));
    console.log('cpbar:',document.getElementById('log').children.filter(c=>c.className==='cpbar').length);
    document.getElementById('dq').value='旧';
    document.getElementById('menu').fire('click',{});
    console.log('drawer items:',document.getElementById('clist').children.length);
    console.log('summarize called:',calls.filter(c=>c.indexOf('summarize')>=0).length);
  },400);
},10);
