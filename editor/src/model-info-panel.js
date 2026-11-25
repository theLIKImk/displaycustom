import {INFO_FIELDS,ROLES,STATES} from './model-info.js';
import {ITEM_USE_STATES,isHurt,runsInParallel} from './animation.js';
const ROLE_NAMES={body:'身体',head:'头部（跟随视角）',arm:'手臂',leg:'腿',foot:'脚'};
const STATE_NAMES={stand:'站立',sit:'坐姿',walk:'行走',run:'跑步',sneak:'潜行静止',sneak_walk:'潜行移动',climb:'攀爬',jump:'跳跃',fall:'下落',swim:'游泳',fly:'飞行',sleep:'睡眠',hurt:'受伤'};
export function setupModelInfoPanel({getModel,getPart,getClip,getDocumentId,selectClip,edit,isPlaying}){
 const $=id=>document.getElementById(id);
 const details=document.createElement('details');details.className='model-info-panel';
 const summary=document.createElement('summary');summary.textContent='模型附加信息';details.append(summary);
 const fields=[];
 for(const [key,[title,max]] of Object.entries(INFO_FIELDS)){
  const label=document.createElement('label');label.textContent=title;
  const input=document.createElement(key==='description'||key==='copyright'?'textarea':'input');input.id='info-'+key;input.maxLength=max;input.setAttribute('aria-label','模型'+title);
  input.onchange=()=>edit(()=>{const m=getModel();m.info??={};if(input.value)m.info[key]=input.value;else delete m.info[key];if(!Object.keys(m.info).length)delete m.info;});
  label.append(input);details.append(label);fields.push([key,input]);
 }
 $('model-name').after(details);
 const roleLabel=document.createElement('label');roleLabel.textContent='部位标签';const role=document.createElement('select');role.id='node-role';role.setAttribute('aria-label','部位标签');role.add(new Option('无（继承父级朝向）',''));for(const name of ROLES)role.add(new Option(ROLE_NAMES[name],name));roleLabel.append(role);$('part-group').before(roleLabel);
 role.onchange=()=>edit(()=>{if(role.value)getPart().tags=[role.value];else delete getPart().tags;});
 const heldLabel=document.createElement('label');heldLabel.textContent='手持物品占位符';
 const held=document.createElement('select');
 held.add(new Option('普通部件',''));held.add(new Option('左手','left'));held.add(new Option('右手','right'));
 heldLabel.append(held);$('item-model').after(heldLabel);
 held.onchange=()=>edit(()=>{
  const part=getPart();
  if(!held.value){delete part.heldItem;return;}
  part.heldItem=held.value;delete part.itemModel;
 },true);
 const dialog=$('animation-triggers-dialog'),open=$('open-animation-triggers');
 const overview=$('trigger-clip'),fieldsRoot=$('animation-trigger-fields'),error=$('animation-trigger-error');
 const warnings=document.createElement('ul');
 warnings.className='trigger-warnings';
 warnings.setAttribute('role','status');
 fieldsRoot.before(warnings);
 const showError=message=>{error.textContent=message;error.hidden=!message;};
 const apply=change=>{showError('');return edit(change,false,cause=>showError(cause.message));};

 const states=document.createElement('fieldset'),legend=document.createElement('legend');
 states.className='state-tags';
 legend.textContent='玩家状态标签（/dc use）';
 states.append(legend);
 const boxes=STATES.map(name=>{
  const label=document.createElement('label'),input=document.createElement('input');
  input.type='checkbox';
  input.setAttribute('aria-label','动画状态：'+STATE_NAMES[name]);
  label.append(input,STATE_NAMES[name]);
  states.append(label);
  input.onchange=()=>apply(()=>{
   const clip=getClip(),tags=new Set(clip.tags??[]);
   if(input.checked){
    tags.add(name);
    if(name==='hurt'){clip.loop=false;clip.parallel=true;}
   }else tags.delete(name);
   if(tags.size)clip.tags=[...tags];else delete clip.tags;
  });
  return [name,input];
 });
 const parallelLabel=document.createElement('label'),parallel=document.createElement('input');
 parallelLabel.className='trigger-checkbox';
 parallel.type='checkbox';
 parallelLabel.append(parallel,'并行动画');
 parallel.onchange=()=>apply(()=>{getClip().parallel=parallel.checked;});
 const death=document.createElement('p');
 death.className='small muted';
 death.textContent='死亡事件按动画名称 death 自动触发。';

 const itemPanel=document.createElement('fieldset'),itemLegend=document.createElement('legend');
 itemPanel.className='trigger-item-rule';
 itemLegend.textContent='物品使用';
 const state=document.createElement('select');
 state.setAttribute('aria-label','物品动作状态');
 state.add(new Option('不绑定物品',''));
 for(const [value,label] of Object.entries(ITEM_USE_STATES))state.add(new Option(label,value));
 const items=document.createElement('input');
 items.setAttribute('aria-label','物品 ID');
 items.placeholder='minecraft:bow, my_pack:longbow 或 #bow';
 const kinetic=document.createElement('input');
 kinetic.type='checkbox';
 const kineticLabel=document.createElement('label');
 kineticLabel.className='trigger-checkbox';
 kineticLabel.append(kinetic,'按长矛三阶段计时');
 const updateKinetic=()=>{kineticLabel.hidden=state.value!=='charge';};
 state.onchange=()=>{showError('');updateKinetic();};
 items.oninput=kinetic.onchange=()=>showError('');
 const hint=document.createElement('p');
 hint.className='small muted';
 hint.textContent='逗号分隔多个 ID。使用 * 匹配任意非空物品。';
 const save=document.createElement('button');
 save.type='button';
 save.textContent='保存物品规则';
 itemPanel.append(itemLegend,state,items,kineticLabel,hint,save);
 fieldsRoot.append(states,death,parallelLabel,itemPanel);
 save.onclick=()=>apply(()=>{
  if(!state.value){delete getClip().itemUse;return;}
  getClip().itemUse={state:state.value,items:items.value.split(/[,，\s]+/).filter(Boolean),
   ...(state.value==='charge'&&kinetic.checked?{timing:'kinetic'}:{})};
 });

 let previousOptions,previousRule,previousWarnings;
 open.onclick=()=>{
  previousRule=undefined;
  showError('');
  renderTriggers();
  dialog.showModal();
 };
 overview.onchange=()=>{
  showError('');
  selectClip(overview.value);
 };
 $('add-hurt-clip').addEventListener('click',()=>showError(''),true);

 function renderTriggers(){
  const disabled=isPlaying(),clip=getClip();
  const animations=Object.entries(getModel().animations??{});
  const options=animations.map(([name,animation])=>{
   const label=animation.itemUse?name+' · '+ITEM_USE_STATES[animation.itemUse.state]+' · '+animation.itemUse.items.join(', '):name;
   return [name,label];
  });
  const signature=JSON.stringify(options);
  if(previousOptions!==signature){
   overview.replaceChildren(new Option(options.length?'选择动画':'暂无动画',''));
   for(const [name,label] of options)overview.add(new Option(label,name));
   previousOptions=signature;
  }
  const name=animations.find(([,animation])=>animation===clip)?.[0]??'';
  const duplicates=STATES.flatMap(tag=>{
   const names=animations.filter(([,animation])=>animation.tags?.includes(tag)).map(([id])=>id);
   return names.length>1?[[tag,names]]:[];
  });
  const warningSignature=JSON.stringify(duplicates);
  if(warningSignature!==previousWarnings){
   warnings.replaceChildren(...duplicates.map(([tag,names])=>{
    const warning=document.createElement('li');
    warning.textContent=`警告：「${STATE_NAMES[tag]}」重复绑定到 ${names.join('、')}。游戏优先播放 ${names[0]}。`;
    return warning;
   }));
   warnings.hidden=!duplicates.length;
   previousWarnings=warningSignature;
  }
  overview.value=name;
  overview.disabled=disabled||!options.length;
  fieldsRoot.hidden=!clip;
  for(const [tag,input] of boxes){
   input.checked=clip?.tags?.includes(tag)??false;
   input.disabled=disabled||!clip;
  }
  parallel.checked=runsInParallel(clip);
  parallel.disabled=disabled||!clip||isHurt(clip);
  death.hidden=name!=='death'||isHurt(clip);
  state.disabled=items.disabled=save.disabled=kinetic.disabled=disabled||!clip;
  const rule=JSON.stringify([getDocumentId(),name,clip?.itemUse]);
  if(rule!==previousRule){
   state.value=clip?.itemUse?.state??'';
   items.value=clip?.itemUse?.items.join(', ')??'';
   kinetic.checked=clip?.itemUse?.timing==='kinetic';
   previousRule=rule;
  }
  updateKinetic();
 }

 return ()=>{
  const disabled=isPlaying(),part=getPart(),model=getModel();
  for(const [key,input] of fields){input.value=model.info?.[key]??'';input.disabled=disabled;}
  role.value=part?.tags?.[0]??'';role.disabled=disabled||!part;
  heldLabel.hidden=!part||!(part.type==='item'||part.itemModel);held.disabled=disabled;held.value=part?.heldItem??'';
  $('item-model').disabled=disabled||!!part?.heldItem;
  open.disabled=disabled;
  if(dialog.open)renderTriggers();
 };
}
