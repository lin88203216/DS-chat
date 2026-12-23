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
const calls=[]; let lastPayload=null, storeRaw=JSON.stringify({cur:'a',convs:[
 {id:'a',title:'旧会话',updated:Date.now(),msgs:[{role:'user',content:'看图',att:[{k:'image',name:'x.png',url:'data:image/png;base64,QUJD'}]}],usage:{hit:0,miss:0,out:0,req:0}}
]});
const prefs={key:'k',effort:'low',speed:'0',fmt:'md',rh:'0.2',rm:'2',ro:'3'};
global.DS={getPref(k){return prefs[k]||''},setPref(){},saveText(){return'OK'},loadData(){return storeRaw},saveData(j){storeRaw=j},
 pickDir(){},resetDir(){},pick(){},
 chat(p){lastPayload=JSON.parse(p);setTimeout(()=>{global.__onC('好');global.__onDone();},5);},
 saveImage(u){calls.push('saveImage');return 'h1.jpg';},
 readImage(f){calls.push('readImage:'+f);return 'data:image/jpeg;base64,QUJD';},
 fileSize(f){return 1234;},
 deleteFiles(j){calls.push('deleteFiles:'+j);}};
eval(js);
setTimeout(()=>{
  global.__onUsage({prompt_cache_hit_tokens:100,prompt_cache_miss_tokens:50,completion_tokens:20});
  const store=JSON.parse(storeRaw);
  console.log('days:',JSON.stringify(store.days));
  document.getElementById('menu').fire('click',{});
  console.log('dusage:',document.getElementById('dusage').textContent);
  global.__onBalance('{"balance_infos":[{"currency":"CNY","total_balance":"110.00"}]}');
  console.log('balance:',document.getElementById('dusage').textContent);
  const c=document.getElementById('clist').children[0];
  const cm=c.children[2];
  console.log('cm:',cm.textContent,'| sheet before:',document.getElementById('sheet').classList.contains('on'));
  cm.fire('click',{stopPropagation(){}});
  console.log('sheet on:',document.getElementById('sheet').classList.contains('on'),'| title:',document.getElementById('stitle').textContent);
  document.getElementById('srename').fire('click',{});
  document.getElementById('minput').value='新名字';
  document.getElementById('mOk').fire('click',{});
  const st2=JSON.parse(storeRaw);
  console.log('renamed:',st2.convs[0].title);
},10);
