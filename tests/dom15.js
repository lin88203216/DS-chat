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
const calls=[]; let lastPayload=null, storeRaw=JSON.stringify({cur:'a',convs:[{id:'a',title:'旧会话',updated:Date.now(),msgs:[{role:'user',content:'图0',att:[{k:'image',name:'a0.png',file:'f0.jpg'}]},{role:'user',content:'图1',att:[{k:'image',name:'a1.png',file:'f1.jpg'}]},{role:'user',content:'图2',att:[{k:'image',name:'a2.png',file:'f2.jpg'}]},{role:'user',content:'图3',att:[{k:'image',name:'a3.png',file:'f3.jpg'}]},{role:'user',content:'图4',att:[{k:'image',name:'a4.png',file:'f4.jpg'}]},{role:'user',content:'图5',att:[{k:'image',name:'a5.png',file:'f5.jpg'}]}],usage:{hit:0,miss:0,out:0,req:0}}]});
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
  // 1) 复制按钮
  document.getElementById('inp').value='你好';
  document.getElementById('send').fire('click',{});
  setTimeout(()=>{
    const last=document.getElementById('log').children[document.getElementById('log').children.length-1];
    const row=last.children[2];
    console.log('AI buttons:',row.children.map(b=>b.textContent).join(','));
    // 2) 图片裁剪：造 6 张图的历史
    const st=JSON.parse(storeRaw);
    st.convs[0].msgs=[];
    for(let i=0;i<6;i++) st.convs[0].msgs.push({role:'user',content:'图'+i,att:[{k:'image',name:'a'+i+'.png',file:'f'+i+'.jpg'}]});
    storeRaw=JSON.stringify(st);
    global.__onBusy(''); // no-op
    // 模拟重新加载：直接调用 send 前的 apiMessages 不可访问，只能看 payload
    document.getElementById('inp').value='看';
    document.getElementById('send').fire('click',{});
    const ms=lastPayload.messages;
    let imgs=0, ph=0;
    ms.forEach(m=>{ if(Array.isArray(m.content)) m.content.forEach(p=>{ if(p.type==='image_url')imgs++; if(p.type==='text'&&p.text==='[图片]')ph++; }); });
    console.log('images sent:',imgs,'| placeholders:',ph);
  },150);
},10);
