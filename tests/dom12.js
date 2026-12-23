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
  global.__onBusy('正在读取 a.pdf…');
  const busy=document.getElementById('busy');
  console.log('busy:',busy.textContent,'| on:',busy.classList.contains('on'));
  global.__onPick({k:'image',name:'a.pdf',doc:'a.pdf',idx:1,total:2,file:'p1.jpg'});
  global.__onPick({k:'image',name:'a.pdf',doc:'a.pdf',idx:2,total:2,file:'p2.jpg'});
  const chips=document.getElementById('chips').children;
  console.log('chip count:',chips.length,'| chip text:',chips[0].children.map(c=>c.textContent).join(' '));
  global.__onBusy('');
  console.log('busy cleared:',document.getElementById('busy').textContent==='');
  document.getElementById('inp').value='看看这个';
  document.getElementById('send').fire('click',{});
  const parts=lastPayload.messages[lastPayload.messages.length-1].content;
  console.log('parts:',parts.length,'| imgs:',parts.filter(p=>p.type==='image_url').length);
  const last=document.getElementById('log').children[document.getElementById('log').children.length-1];
  const userMsg=document.getElementById('log').children[document.getElementById('log').children.length-2];
  console.log('pdf card class:',userMsg.children[1].children[0].className,'| kids:',userMsg.children[1].children[0].children.map(c=>c.textContent).join('+'));
},10);
