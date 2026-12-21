import {choose} from './picker.js';
import {validateActionMenu} from './action-menu.js';

export function setupMenuForm(json, error) {
  const panel = document.createElement('div');
  const toggle = document.createElement('button');
  const label = json.previousElementSibling;
  label.before(toggle, panel);
  let draft, nodes, clips, advanced;
  function element(parent, tag, text, style) {
    const el = document.createElement(tag);
    if (text) el.textContent = text;
    if (style) el.className = style;
    parent.append(el);
    return el;
  }
  const row = parent => element(parent, 'div', '', 'menu-row');
  function button(parent, title, click) {
    const b = element(parent, 'button', title);
    b.onclick = click;
    return b;
  }
  function field(parent, title, value, set, options) {
    const label = element(parent, 'label', title);
    const input = element(label, options ? 'select' : 'input');
    if (options) for (const [key, name] of Object.entries(options)) input.add(new Option(name,key));
    input.value = value ?? '';
    input[options?'onchange':'oninput'] = () => set(input.value);
    return input;
  }
  function number(parent, title, obj, key, min, max) {
    const input = field(parent,title,obj[key],v=>{if(v==='')delete obj[key];else obj[key]=Number(v);});
    Object.assign(input,{type:'number',min,max,step:key==='speed'?0.05:1});
  }
  function reference(parent, title, obj, key, items, empty) {
    button(parent,title+' · '+(obj[key]||empty||'请选择'),()=>choose(title,
      empty?[{id:'',label:empty},...items]:items,id=>{
        if(id)obj[key]=id;else delete obj[key];
        render();
      }));
  }
  function many(parent,title,obj,key) {
    const line = row(parent);
    element(line,'span',title);
    for(const id of obj[key]??[])button(line,id+' ×',()=>{
      obj[key]=obj[key].filter(v=>v!==id);render();
    });
    button(line,'＋ 选择部件',()=>choose(title,nodes.filter(n=>!obj[key]?.includes(n.id)),id=>{
      (obj[key]??=[]).push(id);render();
    }));
  }
  function actions(line,list,index) {
    for(const [name,delta] of [['↑',-1],['↓',1]]) {
      const to=index+delta;
      button(line,name,()=>{[list[index],list[to]]=[list[to],list[index]];render();}).disabled=to<0||to>=list.length;
    }
    button(line,'移除',()=>{list.splice(index,1);render();});
  }
  const types={play:'播放动画',stop:'停止动画',show:'显示',hide:'隐藏',toggle:'切换显隐',outfit:'换装'};
  function entries(parent,list,depth) {
    list.forEach((entry,i)=>{
      const box=element(parent,'div','','menu-box'), line=row(box);
      field(line,entry.entries?'子菜单':'按钮名称',entry.label.text,v=>entry.label.text=v);
      actions(line,list,i);
      const info=row(box);
      field(info,'图标材质（可选）',entry.icon?.material,v=>{
        if(v)(entry.icon??={}).material=v.trim().toUpperCase();else delete entry.icon;
      });
      field(info,'说明（首行）',entry.description?.[0]?.text,v=>{
        const lines=entry.description??=[];
        if(!lines.length)lines.push({text:''});
        lines[0].text=v;
      });
      if(entry.entries){entries(box,entry.entries,depth+1);return;}
      entry.events.forEach((event,j)=>{
        const line=row(box);
        field(line,'动作',event.type,type=>{entry.events[j]={type};render();},types);
        if(event.type==='play'){
          reference(line,'动画',event,'animation',clips);
          number(line,'倍速',event,'speed',.05,20);
        }else if(event.type==='outfit'){
          many(box,'显示',event,'show');many(box,'隐藏',event,'hide');
        }else if(event.type!=='stop')reference(line,'目标',event,'target',nodes,'整个模型');
        actions(line,entry.events,j);
      });
      button(row(box),'＋ 添加动作',()=>{entry.events.push({type:'play'});render();}).disabled=entry.events.length>=12;
    });
    const line=row(parent);
    button(line,'＋ 添加按钮',()=>{list.push({label:{text:'新按钮'},events:[{type:'play'}]});render();});
    if(depth<8)button(line,'＋ 添加子菜单',()=>{list.push({label:{text:'新子菜单'},entries:[]});render();});
  }
  function render() {
    panel.replaceChildren();
    panel.hidden=advanced;
    json.hidden=label.hidden=!advanced;
    toggle.textContent=advanced?'返回表单':'高级 JSON';
    if(advanced)return;
    if(!draft){
      button(row(panel),'创建模型菜单',()=>{draft={title:{text:'模型动作'},entries:[]};render();});
      return;
    }
    const top=row(panel);
    field(top,'菜单标题',draft.title.text,v=>draft.title.text=v);
    field(top,'显示方式',draft.mode??'chest',v=>draft.mode=v,{chest:'箱子',dialog:'对话框'});
    number(top,'每页数量',draft,'pageSize',1,45);
    many(panel,'初始隐藏',draft,'initiallyHidden');
    entries(panel,draft.entries,1);
    button(row(panel),'移除整个菜单',()=>{if(confirm('应用后将删除整个动作菜单，继续吗？')){draft=null;render();}});
  }
  toggle.onclick=()=>{
    error.hidden=true;
    if(advanced){
      try{
        const value=JSON.parse(json.value.trim()||'null');
        draft=validateActionMenu(value,nodes,Object.fromEntries(clips.map(c=>[c.id,true])))??null;
      }catch(e){error.textContent=e.message;error.hidden=false;return;}
    }else json.value=JSON.stringify(draft,null,2);
    advanced=!advanced;render();
  };
  return {
    open(model){
      nodes=[...(model.groups??[]),...model.parts];
      clips=Object.entries({...model.animations,...model.animationGroups}).map(([id,c])=>({id,comment:c.comment}));
      draft=structuredClone(model.actionMenu??null);advanced=false;render();
    },
    read:()=>advanced?JSON.parse(json.value.trim()||'null'):draft
  };
}
