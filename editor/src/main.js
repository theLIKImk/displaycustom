import {frameQueue} from './frame-queue.js';
import {choose} from './picker.js';
import {setupMenuForm} from './menu-form.js';
import {solveIK} from './ik.js';
import {setupModelInfoPanel} from './model-info-panel.js';
import {countLimitedAnimations,isHurt,runsInParallel} from './animation.js';
import './model-info.css';
import {ResourcePreview} from './resource-preview.js';
import {setupPanels} from './panels.js';
import {displayTime,secondsTime,timeLabel} from './time-units.js';
import * as THREE from 'three';
import {createCombinedGizmo} from './combined-gizmo.js';
import {hierarchyNodes} from './hierarchy.js';
import {bindHierarchyDrag} from './hierarchy-drag.js';
import {editPose,setCoordinate,resizeClip,applyCubeColor,translateSelection,scaleSelection,rotateSelection,selectIds} from './editing.js';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
import {MATERIALS,validateModel,pose,displayType,MAX_PARTS,GROUP_PHYSICS_FIELDS,BLOCK_TRANSFORM_LIMIT} from './model.js';
import {NAMED_COLORS,colorKey,keyColor} from './palette.js';
import {resourceTestKit} from './resource-pack.js';
import {trs,samplePart,putFrame,newClip,clipTime} from './animation.js';
import pelicanBicycle from '../../src/main/resources/models/pelican_bicycle.json';
import testdoll from '../../src/main/resources/models/testdoll.json';
import whaleGirl from '../../src/main/resources/models/whale_girl.json';
import creeperGirl from '../../src/main/resources/models/creeper_girl.json';
import {sampleLayers,sampleText,soundEventsBetween,sampleFrameState} from './animation.js';
import {partMatrix,nodeMatrix,nodeVisible,ancestors,groupParts,dissolveGroup,moveToGroup} from './groups.js';
import {PhysicsPreview,PHYSICS_TEST_DURATION,testBody} from './physics-preview.js';
import {makeDocument,isDirty,encodeWorkspace,decodeWorkspace} from './documents.js';
import {createTimeline} from './timeline.js';
import {SoundBank} from './sound-bank.js';
import './mobile.css';
import './resource-pack.css';
import './animation.css';
import './display-types.css';
import './studio.css';
import {createPartMesh,partColor,BASIC_ITEMS} from './part-preview.js';
import {textStyle,opacityPercent,opacityByte} from './text-style.js';
import {bindNumericScrub} from './numeric-scrub.js';
const $=id=>document.getElementById(id),clone=v=>structuredClone(v),STORAGE='display-custom-model-v1';
let model=clone(pelicanBicycle),selected=model.parts[0].id,clipName='',time=0,playing=false,started=0,playFrom=0;
let history=[],future=[],meshes=[],renderer,controls,selectionBox;
let editMode='base',multiSelect=false,selectionAnchor=selected,moveSnapshot=null,moveStart=null,skipViewportPick=false;
const enabledTransforms=new Set(['translate','rotate','scale']);let timeUnit='ticks';let gizmo,collapsedIds=new Set(),boneDrag=null;const resourcePreview=new ResourcePreview();
let viewDirty=true;
let documents=[makeDocument(model)],activeDocument=documents[0].id,selectedIds=new Set([selected]),previousSoundTime=-.000001,previewLayered=false;
const WORKSPACE='display-custom-workspace-v1',soundBank=new SoundBank();
const targets=()=>[...(model.groups??[]),...model.parts];
const isGroup=()=>!!model.groups?.some(g=>g.id===selected);
let previewBaseName='';
const playbackClips=()=>{
  const clip=activeClip(),base=model.animations?.[previewBaseName];
  return !clip?[]:runsInParallel(clip)&&base&&base!==clip?[base,clip]:[clip];
};
const playbackDuration=()=>Math.max(.1,...playbackClips().map(c=>c.duration));
const scene=new THREE.Scene();scene.background=new THREE.Color('#151c24');
const camera=new THREE.PerspectiveCamera(38,1,.05,250),modelGroup=new THREE.Group();scene.add(modelGroup);const boneHandles=new THREE.Group();scene.add(boneHandles);
const geometry=new THREE.BoxGeometry(1,1,1),grid=new THREE.GridHelper(16,32,'#3a525c','#23333e');grid.position.y=-.005;scene.add(grid);
scene.add(new THREE.HemisphereLight('#eefaff','#3d4858',2.1));
const light=new THREE.DirectionalLight('#ffffff',2.3);light.position.set(3,7,5);scene.add(light);
const fill=new THREE.DirectionalLight('#96d6ec',1);fill.position.set(-4,3,-4);scene.add(fill);
const activeClip=()=>model.animations?.[clipName];
const part=()=>targets().find(p=>p.id===selected);
const creeperPreset = document.createElement('button');
creeperPreset.type = 'button';
creeperPreset.textContent = '苦力怕娘';
creeperPreset.onclick = () => loadModel(creeperGirl, 'stand');
$('load-whale-girl').after(creeperPreset);
const emissiveToggle = document.createElement('input');
emissiveToggle.type = 'checkbox';
const emissiveLabel = document.createElement('label');
emissiveLabel.append(emissiveToggle, ' 自发光');
$('part-type').after(emissiveLabel);
emissiveToggle.onchange = () => edit(() => {
  if (emissiveToggle.checked) part().emissive = true;
  else delete part().emissive;
}, true);
const groupPhysicsPanel = document.createElement('fieldset');
const physicsLegend = document.createElement('legend');
physicsLegend.textContent = '摆动物理';
const physicsToggle = document.createElement('input');
physicsToggle.type = 'checkbox';
const physicsLabel = document.createElement('label');
physicsLabel.append(physicsToggle, ' 启用摆动');
const physicsSettings = document.createElement('div');
const physicsInputs = Object.fromEntries(Object.entries(GROUP_PHYSICS_FIELDS).map(([key, spec]) => {
  const label = document.createElement('label');
  const field = document.createElement('input');
  Object.assign(field, {type: 'number', min: spec.min, max: spec.max, step: spec.step});
  field.onchange = () => edit(() => { part().physics[key] = field.valueAsNumber; });
  label.append(spec.label, field);
  physicsSettings.append(label);
  return [key, field];
}));
const physicsHint = document.createElement('p');
physicsHint.className = 'small muted';
physicsHint.textContent = '播放动画时预览骨骼摆动。也可测试移动、转身和停步。';
const physicsTest = document.createElement('button');
physicsTest.type = 'button';
physicsTest.textContent = '测试摆动';
physicsSettings.append(physicsTest);
const physicsPreview = new PhysicsPreview();
let physicsTestStart = null;
let physicsSettle = null;
function resetPhysicsPreview() {
  physicsPreview.reset();
  physicsTestStart = null;
  physicsSettle = null;
  physicsTest.textContent = '测试摆动';
}
physicsTest.onclick = () => {
  const wasTesting = physicsTestStart !== null;
  resetPhysicsPreview();
  if(wasTesting)updatePose(time);
  if (!wasTesting) {
    physicsTestStart = performance.now();
    physicsTest.textContent = '停止摆动测试';
  }
};
groupPhysicsPanel.append(physicsLegend, physicsLabel, physicsSettings, physicsHint);
$('bone-options').append(groupPhysicsPanel);
physicsToggle.onchange = () => edit(() => {
  if (physicsToggle.checked) {
    part().physics = Object.fromEntries(Object.entries(GROUP_PHYSICS_FIELDS).map(([key, spec]) => [key, spec.initial]));
  } else {
    delete part().physics;
  }
});
const renderModelInfo=setupModelInfoPanel({getModel:()=>model,getPart:part,getClip:activeClip,getDocumentId:()=>activeDocument,selectClip,edit,isPlaying:()=>playing});
const actionMenuButton = document.createElement('button');
actionMenuButton.type = 'button';
actionMenuButton.textContent = '动作菜单';
actionMenuButton.setAttribute('aria-haspopup', 'dialog');
$('model-name').after(actionMenuButton);
const blockSettingsButton = document.createElement('button');
blockSettingsButton.type = 'button';
blockSettingsButton.textContent = '自定义方块';
blockSettingsButton.setAttribute('aria-haspopup', 'dialog');
actionMenuButton.after(blockSettingsButton);
const blockSettings = document.createElement('dialog');
blockSettings.id = 'block-settings-dialog';
blockSettings.setAttribute('aria-labelledby', 'block-settings-title');
blockSettings.innerHTML = `
  <div class="trigger-dialog-header">
    <h2 id="block-settings-title">自定义方块</h2>
    <form method="dialog"><button>取消</button></form>
  </div>
  <label><input id="custom-block-enabled" type="checkbox"> 可以作为方块放置</label>
  <fieldset id="custom-block-options">
    <label><input id="custom-block-collision" type="checkbox"> 放置屏障碰撞</label>
    <label>挖掘时间（tick）<input id="custom-block-mining" type="number" min="0" max="12000" step="1"></label>
    <label>爆炸抗性<input id="custom-block-resistance" type="number" min="0" step="any"></label>
    <label>物品材质<input id="custom-block-carrier" spellcheck="false" placeholder="PAPER"></label>
    <label>物品模型<input id="custom-block-icon" spellcheck="false" placeholder="display_custom:block_items/default"></label>
    <label>右键动画<select id="custom-block-animation"></select></label>
  </fieldset>
  <p id="custom-block-error" role="alert" hidden></p>
  <button id="custom-block-save" type="button">应用</button>`;
document.body.append(blockSettings);
$('custom-block-enabled').onchange = () => { $('custom-block-options').disabled = !$('custom-block-enabled').checked; };
blockSettingsButton.onclick = () => {
  const value = model.block;
  $('custom-block-enabled').checked = !!value;
  $('custom-block-options').disabled = !value;
  $('custom-block-collision').checked = value?.collision ?? true;
  $('custom-block-mining').value = value?.breakTicks ?? 20;
  $('custom-block-resistance').value = value?.blastResistance ?? 6;
  $('custom-block-carrier').value = value?.itemMaterial ?? 'PAPER';
  $('custom-block-icon').value = value?.itemModel ?? '';
  const select = $('custom-block-animation');
  select.replaceChildren(new Option('无', ''), ...Object.keys({...model.animations,...model.animationGroups}).map(name => new Option(name, name)));
  select.value = value?.interactAnimation ?? '';
  $('custom-block-error').hidden = true;
  blockSettings.showModal();
};
$('custom-block-save').onclick = () => {
  if (edit(() => {
    if (!$('custom-block-enabled').checked) { delete model.block; return; }
    const itemModel = $('custom-block-icon').value.trim();
    const interactAnimation = $('custom-block-animation').value;
    model.block = {
      collision: $('custom-block-collision').checked,
      breakTicks: $('custom-block-mining').valueAsNumber,
      blastResistance: $('custom-block-resistance').valueAsNumber,
      itemMaterial: $('custom-block-carrier').value.trim().toUpperCase() || 'PAPER',
      ...(itemModel ? {itemModel} : {}),
      ...(interactAnimation ? {interactAnimation} : {}),
    };
  }, false, error => {
    $('custom-block-error').textContent = error.message;
    $('custom-block-error').hidden = false;
  })) blockSettings.close();
};
const actionMenuDialog = document.createElement('dialog');
actionMenuDialog.id = 'action-menu-dialog';
actionMenuDialog.setAttribute('aria-labelledby', 'action-menu-title');
actionMenuDialog.innerHTML = `
  <div class="trigger-dialog-header">
    <h2 id="action-menu-title">动作菜单</h2>
    <form method="dialog"><button>取消</button></form>
  </div>
  <label for="action-menu-json">菜单 JSON</label>
  <textarea id="action-menu-json" rows="18" spellcheck="false"></textarea>
  <p id="action-menu-error" role="alert" hidden></p>
  <button type="button" id="action-menu-save">应用</button>`;
document.body.append(actionMenuDialog);
const menuForm=setupMenuForm($('action-menu-json'),$('action-menu-error'));
actionMenuButton.onclick = () => {
  menuForm.open(model);
  $('action-menu-error').hidden = true;
  actionMenuDialog.showModal();
};
$('action-menu-save').onclick = () => {
  const showError = error => {
    $('action-menu-error').textContent = error.message;
    $('action-menu-error').hidden = false;
  };
  if (edit(() => {
    const menu = menuForm.read();
    if (menu === null) delete model.actionMenu;
    else model.actionMenu = menu;
  }, false, showError)) actionMenuDialog.close();
};
const appearanceButton = document.createElement('button');
appearanceButton.type = 'button';
appearanceButton.textContent = '装备外观与动画组';
appearanceButton.setAttribute('aria-haspopup', 'dialog');
blockSettingsButton.after(appearanceButton);
const appearanceDialog = document.createElement('dialog');
appearanceDialog.id = 'appearance-dialog';
appearanceDialog.setAttribute('aria-labelledby', 'appearance-title');
appearanceDialog.innerHTML = `
  <div class="trigger-dialog-header">
    <h2 id="appearance-title">装备外观与动画组</h2>
    <form method="dialog"><button>取消</button></form>
  </div>
  <label>装备外观 JSON
    <textarea id="equipment-appearance-json" rows="8" spellcheck="false" placeholder='[{"slot":"chest","items":["minecraft:elytra"],"show":["jetpack"]}]'></textarea>
  </label>
  <label>动画组 JSON
    <textarea id="animation-groups-json" rows="8" spellcheck="false" placeholder='{"attack":{"trigger":"atk1","mode":"sequence","animations":["atk1","atk2","atk3"]}}'></textarea>
  </label>
  <p id="appearance-error" role="alert" hidden></p>
  <button id="appearance-save" type="button">应用</button>`;
document.body.append(appearanceDialog);
const appearanceFields = {equipmentAppearance:'equipment-appearance-json',animationGroups:'animation-groups-json'};
appearanceButton.onclick = () => {
  for (const [field, id] of Object.entries(appearanceFields))
    $(id).value = model[field] == null ? '' : JSON.stringify(model[field], null, 2);
  $('appearance-error').hidden = true;
  appearanceDialog.showModal();
};
$('appearance-save').onclick = () => {
  if (edit(() => {
    for (const [field, id] of Object.entries(appearanceFields)) {
      const input = $(id).value.trim();
      const value = input ? JSON.parse(input) : null;
      if (value == null) delete model[field];
      else model[field] = value;
    }
  }, false, error => {
    $('appearance-error').textContent = error.message;
    $('appearance-error').hidden = false;
  })) appearanceDialog.close();
};
const visualColor=partColor;
function toast(text,error=false){$('toast').textContent=text;$('toast').className='visible'+(error?' error':'');clearTimeout(toast.timer);toast.timer=setTimeout(()=>$('toast').className='',4500);}
function captureDocument(){const d=documents.find(d=>d.id===activeDocument);Object.assign(d,{model,selected,selectedIds:[...selectedIds],editMode,clipName,time,history,future,collapsed:[...collapsedIds]});return d;}
function renderTabs(){
  captureDocument();const root=$('document-tabs'),existing=new Map([...root.querySelectorAll('.document-tab')].map(n=>[n.dataset.id,n]));
  for(const [i,d] of documents.entries()){
    let tab=existing.get(d.id);
    if(!tab){tab=document.createElement('div');tab.dataset.id=d.id;tab.append(document.createElement('button'),document.createElement('button'));}
    tab.className='document-tab'+(d.id===activeDocument?' active':'');
    const [title,close]=tab.children;title.className='tab-title';title.textContent=d.model.name+(isDirty(d)?' ●':'');title.setAttribute('aria-label','切换模型 '+d.model.name);title.onclick=()=>switchDocument(d.id);
    close.className='tab-close';close.textContent='×';close.setAttribute('aria-label','关闭模型 '+d.model.name);close.onclick=()=>closeDocument(d.id);
    if(root.children[i]!==tab)root.insertBefore(tab,root.children[i]??null);
  }
  for(const [id,node] of existing)if(!documents.some(d=>d.id===id))node.remove();
  let add=$('new-document');if(!add){add=document.createElement('button');add.id='new-document';add.textContent='＋ 新模型';add.onclick=()=>openDocument({version:3,name:'untitled_'+(documents.length+1),parts:[{id:'part_1',material:'CYAN_CONCRETE',position:[0,.5,0],rotation:[0,0,0],scale:[1,1,1]}]},true);root.append(add);}
}

function persist(){try{captureDocument();localStorage.setItem(WORKSPACE,encodeWorkspace(documents,activeDocument));$('status').textContent='所有标签已自动保存在本机';}catch{$('status').textContent='自动保存失败，请导出 JSON';}renderTabs();}
function switchDocument(id){stop();captureDocument();partSearch.value='';activeDocument=id;const d=documents.find(d=>d.id===id);({model,selected,clipName,time,history,future}=d);selectedIds=new Set(d.selectedIds??[selected]);editMode=d.editMode??'base';collapsedIds=new Set(d.collapsed??[]);selectionAnchor=selected;timeline.reset();rebuildScene();renderUI();fit();persist();}
function openDocument(value,dirty=false,animation=''){
  if(documents.length>=20){toast('最多 20 个模型标签，请先关闭部分标签',true);return;}
  stop();captureDocument();const d=makeDocument(validateModel(value));d.clipName=animation;if(dirty)d.exported='';documents.push(d);switchDocument(d.id);
}
async function closeDocument(id){captureDocument();const d=documents.find(d=>d.id===id);if(isDirty(d)&&!await askCloseDocument(d))return;const active=id===activeDocument;documents=documents.filter(d=>d.id!==id);if(!documents.length){const next=makeDocument(clone(pelicanBicycle));documents.push(next);}if(active){partSearch.value='';activeDocument=documents[0].id;const next=documents[0];stop();({model,selected,clipName,time,history,future}=next);selectedIds=new Set(next.selectedIds??[selected]);editMode=next.editMode??'base';collapsedIds=new Set(next.collapsed??[]);selectionAnchor=selected;timeline.reset();rebuildScene();renderUI();fit();}persist();}
function askCloseDocument(doc){
  const dialog=$('close-document-dialog');$('close-document-name').textContent=doc.model.name;
  return new Promise(resolve=>{dialog.returnValue='cancel';dialog.onclose=()=>resolve(dialog.returnValue==='discard');dialog.showModal();});
}
window.addEventListener('beforeunload',e=>{document.activeElement?.blur();captureDocument();if(documents.some(isDirty)){e.preventDefault();e.returnValue='';}});
function addTrack(){
  const clip=activeClip();
  if(!clip||playing)return;
  const available=targets().filter(n=>!Object.hasOwn(clip.tracks,n.id));
  if(!available.length)return toast('所有部件和组都已有轨道');
  choose('新增轨道 · 在当前时间记录第一帧',available,id=>{
    if(edit(()=>{
      selected=id;selectedIds=new Set([id]);editMode='keyframe';
      putFrame(clip,id,time,displayPose(part()));
    })){
      selectionAnchor=id;
      document.querySelector('.element-track.active')?.scrollIntoView({block:'nearest'});
    }
  });
}
const timeline=createTimeline({addTrack,root:$('element-timeline'),getState:()=>({model,selected,clipName,time:activeClip()&&(playing||previewLayered)?clipTime(activeClip(),time,true):time,playing,unit:timeUnit}),edit:(fn)=>edit(fn),seek,select,enterKeyframe:()=>{editMode='keyframe';},notify:toast});
function checkpoint(){history.push(clone(model));if(history.length>80)history.shift();future=[];}
function edit(fn,rebuild=false,onError=error=>toast(error.message,true)){
  resetPhysicsPreview();
  if(previewLayered&&activeClip())time=clipTime(activeClip(),time,true);previewLayered=false;const previous=clone(model),previousState={selected,selectedIds:[...selectedIds],clipName,time,editMode};
  try{fn();model=validateModel(model);}catch(e){model=previous;selected=previousState.selected;selectedIds=new Set(previousState.selectedIds);clipName=previousState.clipName;time=previousState.time;editMode=previousState.editMode;renderUI();onError(e);return false;}
  if(JSON.stringify(previous)===JSON.stringify(model)){if(rebuild)rebuildScene();renderUI();return true;}
  history.push(previous);if(history.length>80)history.shift();future=[];persist();if(rebuild)rebuildScene();renderUI();return true;
}
function setPlaying(value){playing=value;if(!value)soundBank.stop();renderUI();}
function stop(){if(previewLayered&&activeClip())time=clipTime(activeClip(),time,true);playing=false;previewLayered=false;soundBank.stop();resetPhysicsPreview();}
function rebuildScene(){
  if(selectionBox){scene.remove(selectionBox);selectionBox.dispose();selectionBox=null;}
  for(const mesh of meshes){disposeVisual(mesh);modelGroup.remove(mesh);}
  meshes=model.parts.map(p=>{
    const mesh=makeVisual(p);
    mesh.userData.id=p.id;modelGroup.add(mesh);return mesh;
  });updatePose(time);updateSelection();
}
function disposeVisual(root){root.traverse(o=>{if(o.geometry&&o.geometry!==geometry)o.geometry.dispose();for(const m of o.material?Array.isArray(o.material)?o.material:[o.material]:[]){m.map?.dispose();m.dispose();}});}
function makeVisual(p){const mesh=p.itemModel&&!keyColor(p.itemModel)?resourcePreview.mesh(p.itemModel)??createPartMesh(p,geometry):createPartMesh(p,geometry);mesh.userData.textSignature=JSON.stringify({text:p.text,textStyle:p.textStyle});return mesh;}
function selectedMeshIds(){return new Set(model.parts.filter(p=>selectedIds.has(p.id)||ancestors(model,p).some(g=>selectedIds.has(g.id))).map(p=>p.id));}
function selectionBounds(){const box=new THREE.Box3(),ids=selectedMeshIds();for(const mesh of meshes)if(ids.has(mesh.userData.id))box.union(new THREE.Box3().setFromObject(mesh));for(const g of model.groups??[])if(selectedIds.has(g.id)){const clips=editMode==='keyframe'&&activeClip()?[activeClip()]:[],matrix=nodeMatrix(model,g,clips,time,false);box.expandByPoint(new THREE.Vector3(...(g.pivot??[0,0,0])).applyMatrix4(matrix));if(g.kind==='bone')box.expandByPoint(new THREE.Vector3(...(g.pivot??[0,0,0])).add(new THREE.Vector3(0,g.length??1,0)).applyMatrix4(matrix));}return box;}
function appearance(p){return editMode==='keyframe'&&activeClip()&&displayType(p)==='text'?sampleText(p,activeClip(),time,false):{text:p.text,textStyle:textStyle(p)};}
function updateSelection(){
  if(!selectionBox){selectionBox=new THREE.Box3Helper(new THREE.Box3(),'#78ead4');scene.add(selectionBox);}
  const box=selectionBounds();selectionBox.visible=!box.isEmpty();selectionBox.box.copy(box);syncMoveHandle();
}
function displayPose(p){return {...editPose(model,p.id,clipName,time,editMode),...(displayType(p)==='text'&&!isNode(p)?appearance(p):{})};}
const isNode=p=>model.groups?.some(g=>g.id===p.id);
function updatePose(seconds, now){
  viewDirty=true;
  const clips=playing||previewLayered?playbackClips():editMode==='keyframe'&&activeClip()?[activeClip()]:[];
  if(clips.length>1&&!clips[1].loop&&seconds>=clips[1].duration)clips.pop();
  const wrap = playing || previewLayered;
  let matrixFor = node => partMatrix(model, node, clips, seconds, wrap);
  if (model.groups?.some(group => group.physics)) {
    const testElapsed = physicsTestStart !== null && now != null ? Math.max(0, (now - physicsTestStart) / 1000) : null;
    if (testElapsed != null && testElapsed > PHYSICS_TEST_DURATION && !physicsPreview.moving) resetPhysicsPreview();
    if (physicsTestStart !== null) {
      matrixFor = physicsPreview.frame(model, clips, seconds, wrap, testElapsed, 0, testBody);
    } else if (wrap) {
      const speed = Number($('preview-speed').value || 1);
      const settlingFor = physicsSettle && now != null ? (now - physicsSettle.start) / 1000 : null;
      if (settlingFor != null && settlingFor > PHYSICS_TEST_DURATION && !physicsPreview.moving) resetPhysicsPreview();
      const clock = playing ? seconds / speed : physicsSettle && settlingFor != null ? physicsSettle.clock + settlingFor : null;
      matrixFor = physicsPreview.frame(model, clips, seconds, wrap, clock, physicsSettle ? 0 : speed);
    }
  }
  model.parts.forEach((p,i)=>{
    let mesh=meshes[i];if(!mesh)return;
    if(displayType(p)==='text'){
      const textClip=clips.findLast(clip=>clip.tracks[p.id])??clips[0];
      const state=textClip?sampleText(p,textClip,playing?Math.floor(seconds*20)/20:seconds,playing||previewLayered):{text:p.text,textStyle:textStyle(p)},signature=JSON.stringify(state);
      if(mesh.userData.textSignature!==signature){disposeVisual(mesh);modelGroup.remove(mesh);mesh=createPartMesh({...p,...state},geometry);mesh.userData={id:p.id,textSignature:signature};modelGroup.add(mesh);meshes[i]=mesh;}
    }
    mesh.visible=nodeVisible(model,p,clips,seconds,playing||previewLayered);
    if(clips.length||model.groups?.length){mesh.matrixAutoUpdate=false;mesh.matrix.copy(matrixFor(p));}
    else{mesh.matrixAutoUpdate=true;const v=pose(p,seconds,playing);mesh.position.fromArray(v.position);mesh.rotation.set(...v.rotation,'XYZ');mesh.scale.fromArray(v.scale);}
  });modelGroup.updateMatrixWorld(true);
  boneHandles.visible=$('show-bones').getAttribute('aria-pressed')==='true';
  if(boneHandles.visible)updateBoneHandles(clips,seconds,wrap,matrixFor);
  if(selectionBox){const box=selectionBounds();selectionBox.visible=!box.isEmpty();selectionBox.box.copy(box);}
}
const partSearch=$('part-search');
function hierarchyRows(){return hierarchyNodes(model,collapsedIds,partSearch.value);}
function hierarchyOrder(){return hierarchyRows().map(r=>r.node);}
function renderHierarchy(){
  const rows=hierarchyRows(),searching=!!partSearch.value.trim();
  const groups=new Set(model.groups??[]);
  $('part-results').textContent=searching?(rows.length?'匹配 '+rows.length+' 项':'没有匹配项'):'';
  $('select-all').textContent=searching?'全选结果':'全选';
  $('select-all').disabled=playing||!rows.length;
  $('collapse-all').disabled=$('expand-all').disabled=searching||playing;
  const list=$('parts'),existing=new Map([...list.children].map(node=>[node.dataset.partId,node])),wanted=new Set(rows.map(r=>r.node.id));
  rows.forEach(({node:p,depth,branch},i)=>{
    let row=existing.get(p.id);
    if(!row){
      row=document.createElement('div');row.dataset.partId=p.id;row.setAttribute('role','option');
      const check=document.createElement('input');check.type='checkbox';check.className='part-check';
      const handle=document.createElement('button');handle.className='drag-handle';handle.textContent='≡';
      const icon=document.createElement('span');icon.className='cube-icon';
      const label=document.createElement('button');label.className='part-name';
      const fold=document.createElement('button');fold.className='tree-fold';row.append(check,handle,icon,label,fold);
      bindHierarchyDrag(handle,{disabled:()=>playing,start:()=>{if(!selectedIds.has(p.id))select(p.id);return [...selectedIds];},drop:dropElements});
    }
    row.className='part-row'+(p.id===selected&&selectedIds.has(p.id)?' selected':'')+(selectedIds.has(p.id)?' multi-selected':'')+(groups.has(p)?' group-row':'')+(p.group?' child-row':'');row.setAttribute('aria-selected',String(selectedIds.has(p.id)));row.style.paddingLeft=(5+(searching?0:depth*12))+'px';
    const [check,handle,icon,label,fold]=row.children;fold.hidden=searching||!branch;fold.disabled=playing;fold.textContent=collapsedIds.has(p.id)?'▸':'▾';fold.setAttribute('aria-label',(collapsedIds.has(p.id)?'展开 ':'折叠 ')+p.id);fold.setAttribute('aria-expanded',String(!collapsedIds.has(p.id)));fold.onclick=()=>{if(collapsedIds.has(p.id))collapsedIds.delete(p.id);else collapsedIds.add(p.id);persist();renderUI();};
    check.checked=selectedIds.has(p.id);check.disabled=playing;check.setAttribute('aria-label','选择元素 '+p.id);check.onchange=()=>select(p.id,{toggle:true});
    handle.disabled=playing;handle.setAttribute('aria-label','拖动组合元素 '+p.id);
    icon.style.background=p.material?visualColor(p):'#eacb85';label.textContent=(groups.has(p)?p.kind==='bone'?'🦴 ':'▣ ':'')+p.id;label.title=p.comment||p.id;label.disabled=playing;label.onclick=e=>select(p.id,{toggle:multiSelect||e.ctrlKey||e.metaKey,range:e.shiftKey});
    if(list.children[i]!==row)list.insertBefore(row,list.children[i]||null);
  });
  for(const node of [...list.children])if(!wanted.has(node.dataset.partId))node.remove();
}
partSearch.oninput=()=>{renderHierarchy();$('parts').scrollTop=0;};
partSearch.onkeydown=e=>{
  if(e.isComposing)return;
  if(e.key==='Escape'){e.preventDefault();partSearch.value='';renderHierarchy();}
  if(e.key==='Enter'&&!playing){
    const first=hierarchyOrder()[0];
    if(first){select(first.id);$('parts').querySelector('.selected .part-name')?.focus();}
  }
};
function select(id,options={}){
  if(typeof options==='boolean')options={toggle:options};
  selectedIds=selectIds(selectedIds,id,hierarchyOrder().map(p=>p.id),{...options,anchor:selectionAnchor});
  if(!options.range)selectionAnchor=id;
  selected=selectedIds.has(id)?id:[...selectedIds].at(-1)??id;for(const parent of ancestors(model,part()))collapsedIds.delete(parent.id);renderUI();
}
function syncMoveHandle(){
 if(!gizmo||moveSnapshot||boneDrag)return;const box=selectionBox?.box??selectionBounds();
 for(const {mode,control,proxy} of gizmo.tools){
  if(!enabledTransforms.has(mode)||playing||box.isEmpty()){control.detach();continue;}
  proxy.scale.set(1,1,1);proxy.quaternion.identity();const single=selectedIds.size===1,target=part(),clips=editMode==='keyframe'&&activeClip()?[activeClip()]:[];
  if(single){const matrix=nodeMatrix(model,target,clips,time,false);proxy.position.copy(new THREE.Vector3(...(target.pivot??[0,0,0])).applyMatrix4(matrix));if(mode==='scale')proxy.quaternion.setFromRotationMatrix(new THREE.Matrix4().extractRotation(matrix));}else box.getCenter(proxy.position);
  proxy.updateMatrixWorld();control.attach(proxy);
 }
}
function dropElements(ids,target){
  if(ids.includes(target))return;
  const destination=model.groups?.find(g=>g.id===target),targetPart=model.parts.find(p=>p.id===target);
  if(target===''||destination||targetPart?.group){
    const group=destination?.id??targetPart?.group??'';
    if(edit(()=>moveToGroup(model,ids,group),true))toast(group?'已移入 '+group+'；元素坐标以该组为参照':'已移出组，保留局部坐标');
  }else if(targetPart){
    const id=nextId('group');edit(()=>{groupParts(model,[...new Set([...ids,target])],id);selected=id;selectedIds=new Set([id]);},true);toast('已创建元素组 '+id);
  }
}
function syncTime(){
  const clip=activeClip(),local=clip&&(playing||previewLayered)?clipTime(clip,time,true):time;
  $('time').textContent=timeLabel(local,timeUnit);$('scrub').value=displayTime(local,timeUnit);$('cursor-time').value=displayTime(local,timeUnit);
  $('progress').style.width=(clip?Math.min(100,local/clip.duration*100):(local%1.25)/1.25*100)+'%';timeline.sync(local,clip?.duration??2);
}

function renderAnimation(){
  if(clipName&&!activeClip())clipName='';if(!activeClip())editMode='base';
  $('find-clip').disabled=playing;
  $('clip-comment').disabled=playing||!activeClip();
  $('clip-comment').value=activeClip()?.comment??'';
  const selector=$('animation-select');selector.replaceChildren(new Option('基础姿态（未选择动画）',''));
  for(const name of Object.keys(model.animations??{}))selector.add(new Option(name,name));
  selector.value=clipName;
  const clip=activeClip();if(clip&&!playing&&!previewLayered)time=Math.min(time,clip.duration);
  $('clip-name').value=clipName;$('clip-duration').value=displayTime(clip?.duration||2,timeUnit);$('clip-duration').min=displayTime(.1,timeUnit);$('clip-duration').max=displayTime(120,timeUnit);$('clip-duration').step=timeUnit==='ticks'?1:.1;$('duration-unit').textContent=timeUnit==='ticks'?'tick':'秒';$('cursor-unit').textContent=timeUnit==='ticks'?'tick':'秒';$('clip-loop').checked=clip?.loop??true;
  for(const id of ['clip-name','clip-duration','clip-loop','scrub','cursor-time','record-frame','delete-frame','delete-clip'])$(id).disabled=!clip||playing;
  const atAnimationLimit=countLimitedAnimations(model.animations)>=32;
  $('animation-select').disabled=playing;$('add-clip').disabled=playing||atAnimationLimit;
  $('add-hurt-clip').disabled=playing||(atAnimationLimit&&Object.values(model.animations??{}).some(isHurt));
  if(isHurt(clip))$('clip-loop').disabled=true;
  $('scrub').max=displayTime(clip?.duration||2,timeUnit);$('cursor-time').max=displayTime(clip?.duration||2,timeUnit);$('scrub').step=$('cursor-time').step=timeUnit==='ticks'?1:.05;$('play').disabled=!clip;
  $('play').textContent=playing?'Ⅱ 暂停预览':'▶ 播放预览';$('play').setAttribute('aria-pressed',String(playing));
  $('edit-base').setAttribute('aria-pressed',String(editMode==='base'));$('edit-keyframe').setAttribute('aria-pressed',String(editMode==='keyframe'));$('edit-base').disabled=playing;$('edit-keyframe').disabled=playing||!clip;
  $('pose-mode').textContent=editMode==='keyframe'&&clip?'关键帧编辑：修改姿态会记录当前时间的帧。':'基础姿态：修改默认位置、旋转、尺寸，不录制关键帧，也不改写已有帧。';
  const frames=clip?.tracks?.[selected]||[];$('keyframes').replaceChildren();
  if(!frames.length){const hint=document.createElement('span');hint.textContent=clip?'此部件暂无关键帧':'新建动画，选择元素或组后记录关键帧';$('keyframes').append(hint);}
  for(const f of frames){const b=document.createElement('button');b.textContent='◆ '+f.time.toFixed(2)+'s';b.className=Math.abs(f.time-time)<.0001?'current':'';b.disabled=playing;b.onclick=()=>seek(f.time);$('keyframes').append(b);}
  $('delete-frame').disabled=!clip||playing||!frames.some(f=>Math.abs(f.time-time)<.0001);renderPlayback();renderSounds();timeline.render();syncTime();
}
function renderUI(){
  const validIds=new Set(targets().map(p=>p.id));
  selectedIds=new Set([...selectedIds].filter(id=>validIds.has(id)));
  if(!validIds.has(selected)){
    selected=[...selectedIds].at(-1)??model.parts[0].id;
    selectedIds.add(selected);
    selectionAnchor=selected;
  }
  renderAnimation();renderTabs();
  $('part-comment').disabled=playing;
  $('part-comment').value=part().comment??'';
  $('schema-version').textContent='JSON v'+model.version;
  renderModelInfo();
  actionMenuButton.disabled = playing;
  blockSettingsButton.disabled = playing;
  appearanceButton.disabled = playing;
  creeperPreset.disabled = playing;
  $('model-name').value=model.name;$('part-count').textContent=model.parts.length+' 个部件';$('spawn-command').textContent='/dc spawn '+model.name;
  $('undo').disabled=!history.length||playing;$('redo').disabled=!future.length||playing;
  $('add').disabled=model.parts.length>=MAX_PARTS||playing;$('duplicate').disabled=model.parts.length>=MAX_PARTS||playing||isGroup()||!selectedIds.has(selected);
  $('delete').disabled=playing||isGroup()||!selectedIds.has(selected)||model.parts.length<=1;
  $('make-group').disabled=playing||!selectedIds.size||(model.groups?.length??0)>=32;
  $('dissolve-group').disabled=playing||!isGroup()||!selectedIds.has(selected);
  $('inspector-fields').hidden=!selectedIds.size;$('no-selection').hidden=!!selectedIds.size;
  $('selection-count').textContent='已选 '+selectedIds.size+' 项';$('multi-select').setAttribute('aria-pressed',String(multiSelect));
  for(const id of ['select-all','clear-selection','multi-select','move-selection','rotate-selection','scale-selection','add-bone'])$(id).disabled=playing;
  for(const [mode,id] of [['translate','move-selection'],['rotate','rotate-selection'],['scale','scale-selection']])$(id).setAttribute('aria-pressed',String(enabledTransforms.has(mode)));
  renderHierarchy();
  const p=part(),v=displayPose(p);$('part-id').value=p.id;$('material').value=p.material||'IRON_BLOCK';$('phase').value=p.phase??0;
  physicsToggle.checked = !!p.physics;
  physicsSettings.hidden = !p.physics;
  for (const [key, field] of Object.entries(physicsInputs)) field.value = p.physics?.[key] ?? GROUP_PHYSICS_FIELDS[key].initial;
  const motionFrame=activeClip()?.tracks[p.id]?.find(f=>Math.abs(f.time-time)<.0001);$('frame-visible').checked=sampleFrameState(p,activeClip(),time,false).visible;$('frame-interpolation').value=motionFrame?.interpolation??'inherit';for(const control of $('motion-frame-options').querySelectorAll('input,select'))control.disabled=playing||editMode!=='keyframe'||!activeClip();$('clip-interpolation').value=activeClip()?.interpolation??'linear';$('clip-interpolation').disabled=playing||!activeClip();
  $('appearance-fields').hidden=isGroup();$('bone-options').hidden=!isGroup();for(const control of $('bone-options').querySelectorAll('input,select,button'))control.disabled=playing;if(isGroup()){$('node-kind').value=p.kind??'group';$('bone-length').value=p.length??1;['x','y','z'].forEach((axis,i)=>$('pivot-'+axis).value=(p.pivot??[0,0,0])[i]);} $('part-group').replaceChildren(new Option('无组',''));for(const g of model.groups??[])if(g.id!==p.id&&!ancestors(model,g).some(a=>a.id===p.id))$('part-group').add(new Option(g.id,g.id));$('part-group').value=p.group??'';$('part-group').disabled=playing;
  const type=displayType(p);$('part-type').value=type;$('item-material').value=p.itemMaterial||'PAPER';$('text-content').value=appearance(p).text||'';renderTextStyle(p);
  emissiveToggle.checked = !!p.emissive;
  emissiveToggle.disabled = playing;
  $('block-options').hidden=type!=='block';$('item-options').hidden=type!=='item';$('text-options').hidden=type!=='text';$('color-options').hidden=type==='text';$('restore-block').hidden=type==='block';
  $('preview-note').textContent=type==='text'?'文字为浏览器字体近似预览，实际字形、换行和锚点以 Minecraft 为准。':type==='item'&&!p.itemModel?'原版物品在此使用轮廓示意；客户端显示物品的真实模型。':type==='item'&&!keyColor(p.itemModel)?(resourcePreview.messages.get(p.itemModel)??'请载入对应资源包以预览；未找到时使用线框示意。'):'方块为近似色预览；公共颜色立方体使用共享资源定义。';
  $('material-preview').style.setProperty('--material',p.material?visualColor(p):'#eacb85');$('material-preview').textContent=p.material;
  $('library-color').value=p.material?visualColor(p):'#eacb85';$('color-value').textContent=keyColor(p.itemModel)||'选择颜色将引用公共资源';
  $('item-model').value=p.itemModel||'';$('model-reference').textContent=p.itemModel||'原版物品：'+(p.itemMaterial||'PAPER');
  $('display-type').textContent=[...new Set(model.parts.map(displayType))].join(' · ').toUpperCase();
  $('resource-note').textContent='支持方块、原版物品、资源模型和纯文字。公共颜色模型需客户端启用颜色包。';
  for(const key of ['position','rotation','scale','swing']){
    (key==='swing'?(p[key]??[0,0,0]):v[key]).forEach((n,i)=>{$(`${key}-${i}`).value=+n.toFixed(4);$(`${key}-${i}`).disabled=playing||((editMode==='keyframe'||isGroup())&&key==='swing');});
  }
  for (let axis = 0; axis < 3; axis++) {
    $(`position-${axis}`).min = model.block ? -BLOCK_TRANSFORM_LIMIT : -32;
    $(`position-${axis}`).max = model.block ? BLOCK_TRANSFORM_LIMIT : 32;
    $(`scale-${axis}`).max = model.block ? BLOCK_TRANSFORM_LIMIT : 16;
  }
  for(const id of ['part-id','part-type','material','item-material','text-content','phase','restore-block','load-model-pack','import-image','library-color','item-model','use-block','load-pelican-bicycle','load-testdoll','load-whale-girl'])$(id).disabled=playing;
  if(p.heldItem)for(const id of ['item-material','item-model','import-image','library-color','use-block','restore-block'])$(id).disabled=true;
  $('phase').disabled=playing||editMode==='keyframe'||isGroup();updatePose(time);updateSelection();
}
function nextId(base='part'){let n=1;while(targets().some(p=>p.id===`${base}_${n}`))n++;return `${base}_${n}`;}
function seek(value){stop();time=Math.max(0,Math.min(activeClip()?.duration||2,Number(value)||0));renderUI();}
function loadModel(value,animation=''){openDocument(value,false,animation);}
function fit(view = 'perspective') {
  if (!controls) return;
  updatePose(time);
  const box = new THREE.Box3().setFromObject(modelGroup), center = box.getCenter(new THREE.Vector3());
  const radius = Math.max(box.getSize(new THREE.Vector3()).length()/2, .6);
  const halfFov = Math.atan(Math.tan(THREE.MathUtils.degToRad(camera.fov/2)) * Math.min(1,camera.aspect));
  const distance = radius / Math.sin(halfFov) * 1.25;
  const direction = new THREE.Vector3(...(view === 'front' ? [0,.06,1] : view === 'side' ? [1,.06,0] : [1,.65,1.4])).normalize();
  camera.position.copy(center).addScaledVector(direction,distance); controls.target.copy(center); controls.update();
}
function initializeMoveControl(){
 let moveIds=[],lastPosition=new THREE.Vector3(),failed=false;
 gizmo=createCombinedGizmo(camera,renderer.domElement,scene,{
  start(t){skipViewportPick=true;stop();controls.enabled=false;moveSnapshot=clone(model);moveIds=[...selectedIds];moveStart=t.proxy.position.clone();lastPosition.copy(moveStart);failed=false;},
  change(t){if(!moveSnapshot)return;const previous=model;try{
   model=clone(moveSnapshot);const options={clipName,time,mode:editMode,referenceModel:previous};
   if(t.mode==='scale')scaleSelection(model,moveIds,t.proxy.scale.toArray(),options);
   else if(t.mode==='rotate')rotateSelection(model,moveIds,t.proxy.quaternion,moveStart,options);
   else translateSelection(model,moveIds,t.proxy.position.clone().sub(moveStart).toArray(),options);
   model=validateModel(model);lastPosition.copy(t.proxy.position);updatePose(time);
  }catch(error){model=previous;if(!failed)toast(error.message,true);failed=true;}},
  end(){if(!moveSnapshot)return;if(JSON.stringify(moveSnapshot)!==JSON.stringify(model)){history.push(moveSnapshot);if(history.length>80)history.shift();future=[];persist();}moveSnapshot=null;controls.enabled=true;renderUI();},
  cancel(){if(!moveSnapshot)return;model=moveSnapshot;moveSnapshot=null;controls.enabled=true;skipViewportPick=false;updatePose(time);renderUI();}
 });
 initializeBoneDragging();
}
const boneGeometry=new THREE.LatheGeometry([
  new THREE.Vector2(0,-.5),new THREE.Vector2(.115,-.28),new THREE.Vector2(0,.5)
],4),jointGeometry=new THREE.SphereGeometry(.055,12,8);
function updateBoneHandles(clips,seconds,wrap,matrixFor){
 const bones=(model.groups??[]).filter(g=>g.kind==='bone');
 if(boneHandles.children.map(n=>n.userData.id).join('|')!==bones.map(g=>g.id).join('|')){
  for(const n of [...boneHandles.children]){n.traverse(o=>o.material?.dispose());boneHandles.remove(n);}
  for(const g of bones){
    const root=new THREE.Group();
    const material=opacity=>new THREE.MeshBasicMaterial({transparent:true,opacity,depthTest:false,depthWrite:false});
    const shaft=new THREE.Mesh(boneGeometry,material(.55));
    const tip=new THREE.Mesh(jointGeometry,material(1)),base=new THREE.Mesh(jointGeometry,material(1));
    root.userData.id=g.id;root.add(shaft,tip,base);root.renderOrder=10;boneHandles.add(root);
  }
 }
 boneHandles.children.forEach((root,i)=>{
  const g=bones[i],matrix=matrixFor(g),pivot=new THREE.Vector3(...(g.pivot??[0,0,0]));
  const [shaft,tip,base]=root.children;
  base.position.copy(pivot).applyMatrix4(matrix);
  tip.position.copy(pivot).add(new THREE.Vector3(0,g.length??1,0)).applyMatrix4(matrix);
  const direction=tip.position.clone().sub(base.position),length=direction.length();
  const radius=Math.min(1.4,length);
  shaft.position.copy(base.position).lerp(tip.position,.5);
  shaft.scale.set(radius,length,radius);
  shaft.quaternion.setFromUnitVectors(new THREE.Vector3(0,1,0),direction.normalize());
  base.scale.setScalar(radius);tip.scale.setScalar(radius*.75);
  root.visible=nodeVisible(model,g,clips,seconds,wrap);
  for(const mesh of root.children)mesh.material.color.set(selectedIds.has(g.id)?'#7effdf':'#ffd078');
 });
 boneHandles.updateMatrixWorld(true);
}
function initializeBoneDragging(){
 const canvas=renderer.domElement,ray=new THREE.Raycaster(),point=new THREE.Vector3();
 const cast=e=>{const r=canvas.getBoundingClientRect();ray.setFromCamera(new THREE.Vector2((e.clientX-r.left)/r.width*2-1,1-(e.clientY-r.top)/r.height*2),camera);};
 canvas.addEventListener('pointerdown',e=>{
  if(e.button!==0||playing||!boneHandles.visible||gizmo.dragging)return;cast(e);const hit=ray.intersectObjects(boneHandles.children,true).find(h=>h.object.parent.visible);if(!hit)return;
  e.preventDefault();e.stopImmediatePropagation();document.activeElement?.blur();const id=hit.object.parent.userData.id;select(id);controls.enabled=false;
  const tip=hit.object.parent.children[1].position.clone(),plane=new THREE.Plane().setFromNormalAndCoplanarPoint(camera.getWorldDirection(new THREE.Vector3()),hit.point);ray.ray.intersectPlane(plane,point);
  boneDrag={id,snapshot:clone(model),plane,start:point.clone(),tip,mode:$('bone-drag-mode').value,moved:false,at:[e.clientX,e.clientY]};canvas.setPointerCapture(e.pointerId);
 },true);
 const motion=frameQueue(e=>{
  if(!boneDrag)return;
  if(Math.hypot(e.clientX-boneDrag.at[0],e.clientY-boneDrag.at[1])<3&&!boneDrag.moved)return;cast(e);if(!ray.ray.intersectPlane(boneDrag.plane,point))return;const previous=model;try{model=clone(boneDrag.snapshot);const delta=point.clone().sub(boneDrag.start),options={clipName,time,mode:editMode};if(boneDrag.mode==='ik')solveIK(model,boneDrag.id,boneDrag.tip.clone().add(delta).toArray(),Number($('ik-chain').value)||2,options);else translateSelection(model,[boneDrag.id],delta.toArray(),options);model=validateModel(model);boneDrag.moved=true;updatePose(time);}catch(error){model=previous;toast(error.message,true);}
 });
 canvas.addEventListener('pointermove',e=>{
   if(!boneDrag)return;
   e.preventDefault();e.stopImmediatePropagation();motion.push(e);
 },true);
 canvas.addEventListener('pointerup',e=>{if(!boneDrag)return;e.stopImmediatePropagation();motion.flush();const original=boneDrag.snapshot;boneDrag=null;controls.enabled=true;skipViewportPick=false;if(JSON.stringify(original)!==JSON.stringify(model)){history.push(original);if(history.length>80)history.shift();future=[];persist();}renderUI();},true);
 const cancel=()=>{if(!boneDrag)return;motion.cancel();model=boneDrag.snapshot;boneDrag=null;controls.enabled=true;updatePose(time);renderUI();};canvas.addEventListener('pointercancel',cancel,true);document.addEventListener('keydown',e=>{if(e.key==='Escape'&&boneDrag){e.preventDefault();cancel();}});
}
function initializeViewport() {
  try {
    renderer = new THREE.WebGLRenderer({antialias:true}); renderer.setPixelRatio(Math.min(devicePixelRatio,2));
    renderer.outputColorSpace = THREE.SRGBColorSpace; renderer.toneMapping = THREE.ACESFilmicToneMapping; renderer.toneMappingExposure = 1.1;
    renderer.domElement.setAttribute('aria-label','模型三维预览'); $('viewport').prepend(renderer.domElement);
    controls = new OrbitControls(camera,renderer.domElement); controls.enableDamping = true; controls.minDistance = .3; controls.maxDistance = 150;
    controls.addEventListener("change",()=>{viewDirty=true;});
    const resize = () => { viewDirty=true; const el = $('viewport'); renderer.setSize(el.clientWidth,el.clientHeight); camera.aspect = el.clientWidth/el.clientHeight; camera.updateProjectionMatrix(); };
    new ResizeObserver(resize).observe($('viewport')); resize();
    initializeMoveControl();
    for(const {control} of gizmo.tools)control.addEventListener('change',()=>{viewDirty=true;});
    let down;
    renderer.domElement.addEventListener('pointerdown', e => { down = [e.clientX,e.clientY]; });
    renderer.domElement.addEventListener('pointerup', e => {
      if(skipViewportPick){skipViewportPick=false;return;}
      if (e.button !== 0 || !down || Math.hypot(e.clientX-down[0],e.clientY-down[1]) > 4) return;
      const rect = renderer.domElement.getBoundingClientRect();
      const ray = new THREE.Raycaster(); ray.setFromCamera(new THREE.Vector2((e.clientX-rect.left)/rect.width*2-1,-(e.clientY-rect.top)/rect.height*2+1),camera);
      const hit = ray.intersectObjects(meshes,true)[0]; if(hit){while(hit.object&&!hit.object.userData.id)hit.object=hit.object.parent;}if (hit?.object) select(hit.object.userData.id,{toggle:multiSelect||e.ctrlKey||e.metaKey,range:e.shiftKey});
    });
    renderer.setAnimationLoop(now => {
      const clip=activeClip();
      if(playing){
        const elapsed=playFrom+(now-started)/1000*Number($('preview-speed').value||1),clips=playbackClips();time=elapsed;
        for(const clip of clips)for(const event of soundEventsBetween(clip,previousSoundTime,elapsed))soundBank.play(event);
        previousSoundTime=elapsed;
        if(clips.length&&!clips.some(c=>c.loop)&&elapsed>=playbackDuration()){
          time=playbackDuration();
          if (model.groups?.some(group => group.physics)) {
            physicsSettle = {start: now, clock: time / Number($('preview-speed').value || 1)};
          }
          setPlaying(false);
        }
        syncTime();
      }
      if(playing||physicsTestStart!==null||physicsSettle)updatePose(time,now);
      controls.update();
      if(viewDirty){viewDirty=false;renderer.render(scene,camera);}
    });
  } catch (e) { $('webgl-error').hidden = false; toast('WebGL 预览启动失败：' + e.message,true); }
}


for(const [value,[label]] of Object.entries(MATERIALS))$('material').add(new Option(label,value));
for(const name of BASIC_ITEMS){const option=document.createElement('option');option.value=name;$('item-catalog').append(option);}
let scrubSnapshot=null;
function mutateCoordinate(key,index,value){setCoordinate(model,selected,key,index,value,{clipName,time,mode:editMode});}

const fields=[['position','位置','方块',-32,32,.05],['rotation','旋转','°',-360,360,5],['scale','尺寸','方块',.01,16,.05],['swing','旧版摆动幅度','°',-180,180,5]];
for(const [key,label,unit,min,max,step] of fields){
  const section=document.createElement('div');section.className='vector-section';
  const title=document.createElement('div');title.className='vector-title';title.textContent=label;const u=document.createElement('span');u.textContent=unit;title.append(u);section.append(title);
  const row=document.createElement('div');row.className='vector-row';
  ['X','Y','Z'].forEach((axis,i)=>{
    const wrapper=document.createElement('label');wrapper.className='axis-input '+axis.toLowerCase();
    const grip=document.createElement('span');grip.className='axis-grip';grip.textContent=axis;grip.tabIndex=0;grip.setAttribute('role','button');grip.setAttribute('aria-label',`拖动调整 ${label} ${axis}`);grip.title='左右拖动调整；Shift 精细，Ctrl 粗调；Esc 取消';
    const input=document.createElement('input');input.id=`${key}-${i}`;input.type='number';input.min=min;input.max=max;input.step=step;input.setAttribute('aria-label',`${label} ${axis}`);
    input.onchange=()=>edit(()=>{
      if(input.value==='')throw Error('请输入数字');
      mutateCoordinate(key,i,Number(input.value));
    });
    grip.onkeydown=e=>{if(e.key==='Enter'||e.key===' '){e.preventDefault();input.focus();}};
    bindNumericScrub({grip,input,
      onStart:()=>{if(previewLayered&&activeClip())time=clipTime(activeClip(),time,true);previewLayered=false;resetPhysicsPreview();scrubSnapshot=clone(model);},
      onPreview:value=>{try{mutateCoordinate(key,i,value);model=validateModel(model);updatePose(time);return true;}catch(error){toast(error.message,true);return false;}},
      onCommit:()=>{if(scrubSnapshot&&JSON.stringify(scrubSnapshot)!==JSON.stringify(model)){history.push(scrubSnapshot);if(history.length>80)history.shift();future=[];persist();}scrubSnapshot=null;renderUI();},
      onCancel:()=>{if(scrubSnapshot)model=scrubSnapshot;scrubSnapshot=null;renderUI();updatePose(time);}
    });wrapper.append(grip,input);row.append(wrapper);
  });section.append(row);$('vectors').append(section);
}
$('part-id').onchange=e=>{
  const next=e.target.value.trim(),old=selected;
  if(next===old)return;
  edit(()=>{const wasGroup=isGroup();part().id=next;if(wasGroup)for(const p of targets())if(p.group===old)p.group=next;for(const clip of Object.values(model.animations||{})){if(Object.hasOwn(clip.tracks,old)){clip.tracks[next]=clip.tracks[old];delete clip.tracks[old];}}selected=next;selectedIds=new Set([...selectedIds].map(id=>id===old?next:id));},true);
};
$('model-name').onchange=e=>edit(()=>{model.name=e.target.value.trim();});
$('material').onchange=e=>edit(()=>{part().material=e.target.value;},true);
$('part-type').onchange=e=>edit(()=>{
  const p=part();p.type=e.target.value;
  if(p.type!=='item')delete p.heldItem;
  if(p.type==='block'){delete p.itemModel;delete p.itemMaterial;delete p.text;delete p.textStyle;}
  if(p.type==='item'){delete p.text;delete p.textStyle;p.itemMaterial??='PAPER';}
  if(p.type==='text'){delete p.itemModel;delete p.itemMaterial;p.text??='Display Custom';}
},true);
$('item-material').onchange=e=>edit(()=>{part().itemMaterial=e.target.value.trim().toUpperCase();},true);
function renderTextStyle(p){
  const style=appearance(p).textStyle;
  for(const [key,id] of [['color','text-color'],['backgroundColor','text-background-color']]){$(id).value=style[key];$(id+'-hex').value=style[key];}
  for(const [key,id] of [['opacity','text-opacity'],['backgroundOpacity','text-background-opacity']]){$(id).value=opacityPercent(style[key]);$(id+'-value').value=opacityPercent(style[key]);}
  for(const [key,id] of [['shadow','text-shadow'],['seeThrough','text-see-through'],['bold','text-bold'],['italic','text-italic']])$(id).checked=style[key];
  $('text-alignment').value=style.alignment;$('text-line-width').value=style.lineWidth;
  for(const input of $('text-options').querySelectorAll('input,select,button'))input.disabled=playing;
}
function changeTextStyle(key,value){return edit(()=>{const state={...appearance(part()),textStyle:{...appearance(part()).textStyle,[key]:value}};if(editMode==='keyframe'&&activeClip())putFrame(activeClip(),selected,time,{...displayPose(part()),...state});else part().textStyle=state.textStyle;},true);}
for(const [key,id] of [['color','text-color'],['backgroundColor','text-background-color']]){
  $(id).onchange=e=>changeTextStyle(key,e.target.value);
  const input=$(id+'-hex'),commit=()=>{const value=input.value.trim();if(value.toLowerCase()!==appearance(part()).textStyle[key])changeTextStyle(key,value);};
  input.onchange=commit;input.onblur=commit;input.onkeydown=e=>{if(e.key==='Enter'){e.preventDefault();commit();}};
}
for(const [key,id] of [['shadow','text-shadow'],['seeThrough','text-see-through'],['bold','text-bold'],['italic','text-italic']])$(id).onchange=e=>changeTextStyle(key,e.target.checked);
$('text-alignment').onchange=e=>changeTextStyle('alignment',e.target.value);
$('text-line-width').onchange=e=>changeTextStyle('lineWidth',Number(e.target.value));
$('text-clear-background').onclick=()=>changeTextStyle('backgroundOpacity',0);
$('text-reset-style').onclick=()=>edit(()=>{if(editMode==='keyframe'&&activeClip())putFrame(activeClip(),selected,time,{...displayPose(part()),textStyle:textStyle({})});else delete part().textStyle;},true);
for(const [key,id] of [['opacity','text-opacity'],['backgroundOpacity','text-background-opacity']]){
  let snapshot=null;
  const cancel=()=>{if(!snapshot)return;model=snapshot;snapshot=null;rebuildScene();renderUI();};
  $(id).oninput=e=>{if(!snapshot)snapshot=clone(model);try{const style={...appearance(part()).textStyle,[key]:opacityByte(Number(e.target.value))};if(editMode==='keyframe'&&activeClip())putFrame(activeClip(),selected,time,{...displayPose(part()),textStyle:style});else part().textStyle=style;model=validateModel(model);$(id+'-value').value=e.target.value;rebuildScene();}catch(error){cancel();toast(error.message,true);}};
  $(id).onchange=()=>{if(!snapshot)return;if(JSON.stringify(snapshot)!==JSON.stringify(model)){history.push(snapshot);if(history.length>80)history.shift();future=[];persist();}snapshot=null;renderUI();};
  $(id).onpointercancel=cancel;$(id).onkeydown=e=>{if(e.key==='Escape'&&snapshot){e.preventDefault();cancel();}};
  $(id+'-value').onchange=e=>{try{if(e.target.value==='')throw Error('请输入不透明度百分比');changeTextStyle(key,opacityByte(Number(e.target.value)));}catch(error){renderTextStyle(part());toast(error.message,true);}};
}
function commitText(){const text=$('text-content').value;if(text===appearance(part()).text)return;edit(()=>{if(editMode==='keyframe'&&activeClip())putFrame(activeClip(),selected,time,{...displayPose(part()),text});else part().text=text;},true);}
$('text-content').onchange=$('text-content').onblur=commitText;$('text-content').onkeydown=e=>{if((e.ctrlKey||e.metaKey)&&e.key==='Enter'){e.preventDefault();commitText();}};
$('library-color').onchange=e=>{if(edit(()=>applyCubeColor(part(),e.target.value),true))toast('已引用公共颜色立方体；客户端需启用 4096 色资源包');};
$('restore-block').onclick=()=>edit(()=>{part().type='block';delete part().itemModel;delete part().itemMaterial;},true);
const commitItemModel=()=>{const ref=$('item-model').value.trim();if(ref===(part().itemModel??''))return;edit(()=>{if(ref)part().itemModel=ref;else delete part().itemModel;},true);};$('item-model').onchange=$('item-model').onblur=commitItemModel;$('item-model').onkeydown=e=>{if(e.key==='Enter'){e.preventDefault();commitItemModel();}};
$('use-block').onclick=()=>edit(()=>{part().type='item';delete part().itemModel;},true);
for(const [name,hex] of Object.entries(NAMED_COLORS)){
  const b=document.createElement('button');b.style.background=hex;b.title=name+' '+hex;b.setAttribute('aria-label','颜色资源 '+name);
  b.onclick=()=>{if(!playing)edit(()=>{applyCubeColor(part(),hex);part().itemModel='display_custom:colors/'+name;},true);};$('color-swatches').append(b);
}
$('phase').onchange=e=>edit(()=>{if(e.target.value==='')throw Error('请输入相位');part().phase=Number(e.target.value);});
$('add').onclick=()=>{if(model.parts.length>=MAX_PARTS||playing)return;const id=nextId();edit(()=>{model.parts.push({id,type:'block',material:'CYAN_CONCRETE',position:[0,1,0],rotation:[0,0,0],scale:[.5,.5,.5],swing:[0,0,0],phase:0});selected=id;selectedIds=new Set([id]);},true);};
$('duplicate').onclick=()=>{
  if(model.parts.length>=MAX_PARTS||playing)return;
  const source=selected,copy=clone(part());delete copy.heldItem;copy.id=nextId('copy');copy.position[0]=Math.min(32,copy.position[0]+.2);
  edit(()=>{model.parts.push(copy);for(const clip of Object.values(model.animations||{})){if(clip.tracks[source]){clip.tracks[copy.id]=clone(clip.tracks[source]);for(const f of clip.tracks[copy.id])f.position[0]=Math.min(32,f.position[0]+.2);}}selected=copy.id;selectedIds=new Set([selected]);},true);
};
$('delete').onclick=()=>{if(model.parts.length<=1||playing)return;edit(()=>{model.parts=model.parts.filter(p=>p.id!==selected);for(const clip of Object.values(model.animations||{}))delete clip.tracks[selected];selected=model.parts[0].id;selectedIds=new Set([selected]);},true);};
$('load-pelican-bicycle').onclick=()=>loadModel(pelicanBicycle,'ride');
$('load-testdoll').onclick=()=>loadModel(testdoll,'animation_1');
$('load-whale-girl').onclick=()=>loadModel(whaleGirl,'stand');
$('undo').onclick=()=>{if(!history.length||playing)return;future.push(clone(model));model=history.pop();persist();rebuildScene();renderUI();};
$('redo').onclick=()=>{if(!future.length||playing)return;history.push(clone(model));model=future.pop();persist();rebuildScene();renderUI();};
function selectClip(name){stop();clipName=name;time=0;renderUI();persist();}
$('find-clip').onclick=()=>choose('选择动画',[
  {id:'',label:'基础姿态'},
  ...Object.entries(model.animations??{}).map(([id,c])=>({id,comment:c.comment}))
],selectClip);
$('part-comment').onchange=e=>edit(()=>{part().comment=e.target.value;});
$('clip-comment').onchange=e=>edit(()=>{activeClip().comment=e.target.value;});
$('animation-select').onchange=e=>selectClip(e.target.value);
$('add-clip').onclick=()=>{
  let i=1;while(model.animations?.['animation_'+i])i++;const name='animation_'+i;
  edit(()=>{model.animations??={};model.animations[name]=newClip();clipName=name;editMode='keyframe';time=0;});
};
$('add-hurt-clip').onclick=()=>edit(()=>{
  model.animations??={};
  let name='hurt',suffix=1;
  while(Object.hasOwn(model.animations,name))name='hurt_'+suffix++;
  model.animations[name]={duration:.35,loop:false,parallel:true,tags:['hurt'],tracks:{}};
  clipName=name;editMode='keyframe';time=0;
});
$('clip-name').onchange=e=>{
  const next=e.target.value.trim(),old=clipName;if(next===old)return;
  edit(()=>{if(Object.hasOwn(model.animations,next))throw Error('动画名称已存在');model.animations=Object.fromEntries(Object.entries(model.animations).map(([name,clip])=>[name===old?next:name,clip]));if(model.playback)model.playback.animations=model.playback.animations.map(n=>n===old?next:n);clipName=next;});
};
$('clip-duration').onchange=e=>{const value=secondsTime(e.target.value,timeUnit);edit(()=>{resizeClip(activeClip(),value);time=Math.min(time,value);});};
$('clip-loop').onchange=e=>edit(()=>{activeClip().loop=e.target.checked;});
$('delete-clip').onclick=()=>edit(()=>{delete model.animations[clipName];if(model.playback)model.playback.animations=model.playback.animations.filter(n=>n!==clipName);clipName='';time=0;});
$('scrub').oninput=e=>{
  if(playing||previewLayered)stop();
  time=secondsTime(e.target.value,timeUnit);
  updatePose(time);syncTime();
};
$('scrub').onchange=()=>seek(time);
$('cursor-time').onchange=e=>seek(secondsTime(e.target.value,timeUnit));$('cursor-time').oninput=e=>{if(e.target.value!==''&&e.target.validity.valid){stop();time=secondsTime(e.target.value,timeUnit);$('time').textContent=timeLabel(time,timeUnit);$('scrub').value=displayTime(time,timeUnit);timeline.sync(time,activeClip()?.duration??2);updatePose(time);}};
$('record-frame').onclick=()=>{if(activeClip())edit(()=>{const value=displayPose(part());putFrame(activeClip(),selected,time,value);editMode='keyframe';});};
$('delete-frame').onclick=()=>edit(()=>{const frames=activeClip().tracks[selected].filter(f=>Math.abs(f.time-time)>.0001);if(frames.length)activeClip().tracks[selected]=frames;else delete activeClip().tracks[selected];});
$('play').onclick=()=>{if(playing){setPlaying(false);return;}const clips=playbackClips();let resuming=previewLayered;if(clips.length&&!clips.some(c=>c.loop)&&time>=playbackDuration()){time=0;resuming=false;}if(!resuming||physicsTestStart!==null)resetPhysicsPreview();previewLayered=true;playFrom=time;previousSoundTime=resuming?time:time-.000001;started=performance.now();setPlaying(true);};
$('rewind').onclick=()=>seek(0);
$('grid').onclick=()=>{viewDirty=true;grid.visible=!grid.visible;$('grid').setAttribute('aria-pressed',String(grid.visible));};
document.querySelectorAll('[data-view]').forEach(b=>b.onclick=()=>fit(b.dataset.view));
$('import').onclick=()=>$('file').click();
$('file').onchange=async e=>{const file=e.target.files[0];if(!file)return;try{if(file.size>2*1024*1024)throw Error('模型文件不能超过 2 MB');loadModel(validateModel(JSON.parse(await file.text())));toast('模型与动画已导入');}catch(error){toast('导入失败：'+error.message,true);}e.target.value='';};
function download(data,name,type){const url=URL.createObjectURL(new Blob([data],{type})),a=document.createElement('a');a.href=url;a.download=name;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);}
$('export').onclick=()=>{try{const value=validateModel(model);download(JSON.stringify(value,null,2)+'\n',value.name+'.json','application/json');captureDocument().exported=JSON.stringify(model);persist();toast('已导出模型与动画 JSON；安装完整版颜色包后无需更新资源包');}catch(e){toast(e.message,true);}};
$('export-pack').onclick=()=>{try{const value=validateModel(model);download(resourceTestKit(value,resourcePreview.filesForModel(value)),value.name+'-resource-test.zip','application/zip');captureDocument().exported=JSON.stringify(model);persist();toast('已导出当前模型用到的颜色子集和动画 JSON');}catch(e){toast(e.message,true);}};
document.addEventListener('keydown',e=>{if(e.target instanceof HTMLInputElement||e.target instanceof HTMLTextAreaElement||e.target instanceof HTMLSelectElement)return;if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='z'){e.preventDefault();$(e.shiftKey?'redo':'undo').click();}});
$('make-group').onclick=()=>{const id=nextId('group');edit(()=>{groupParts(model,[...selectedIds],id);selected=id;selectedIds=new Set([id]);},true);};
$('dissolve-group').onclick=()=>edit(()=>{dissolveGroup(model,selected);selected=model.parts[0].id;selectedIds=new Set([selected]);},true);
$('part-group').onchange=e=>{const group=e.target.value;edit(()=>moveToGroup(model,[selected],group),true);};
const playbackOptions=$('playback-clips');
const basePreview=document.createElement('select');basePreview.setAttribute('aria-label','并行预览基础动画');
playbackOptions.append(basePreview);
function attachSearch(select,title,lookup){
  const button=document.createElement('button');
  button.type='button';button.textContent=title;
  select.after(button);
  button.onclick=()=>{
    if(select.disabled)return;
    const entries=Array.from(select.options,o=>({id:o.value,label:o.text,comment:lookup(o.value)?.comment}));
    choose(title,entries,id=>{
      select.value=id;
      select.dispatchEvent(new Event('change',{bubbles:true}));
    });
  };
  return button;
}
const findGroup=attachSearch($('part-group'),'搜索父级',id=>model.groups?.find(g=>g.id===id));
const findBase=attachSearch(basePreview,'搜索基础动画',id=>model.animations?.[id]);
attachSearch($('trigger-clip'),'搜索动画',id=>model.animations?.[id]);

basePreview.onchange=()=>{stop();previewBaseName=basePreview.value;renderUI();};
function renderPlayback(){
  const clip=activeClip();
  playbackOptions.hidden=!clip||!runsInParallel(clip);
  findBase.disabled=findGroup.disabled=basePreview.disabled=playing;
  basePreview.replaceChildren(new Option('选择基础动画一起预览',''));
  for(const name of Object.keys(model.animations??{}))if(name!==clipName)basePreview.add(new Option(name,name));
  basePreview.value=previewBaseName===clipName?'':previewBaseName;
}
function renderSounds(){
  const clip=activeClip(),root=$('sound-events');$('add-sound').disabled=!clip||playing;
  while(root.children.length>(clip?.sounds?.length??0))root.lastElementChild.remove();
  for(const [index,event] of (clip?.sounds??[]).entries()){
    let row=root.children[index];
    if(!row){row=document.createElement('div');row.className='sound-event';for(let i=0;i<4;i++){const label=document.createElement('label');label.append(document.createElement('span'),document.createElement('input'));row.append(label);}row.append(document.createElement('button'),document.createElement('button'));root.append(row);}
    for(const [i,[key,title,min,max,step]] of [['time',timeUnit==='ticks'?'时间（tick）':'时间（秒）',0,displayTime(clip.duration,timeUnit),timeUnit==='ticks'?1:.05],['sound','资源声音名'],['volume','音量',0,4,.1],['pitch','音高',.5,2,.1]].entries()){
      const label=row.children[i],input=label.querySelector('input');label.querySelector('span').textContent=title;input.value=key==='time'?displayTime(event[key],timeUnit):event[key];input.setAttribute('aria-label','声音 '+(index+1)+' '+title);input.disabled=playing;
      if(key!=='sound'){input.type='number';input.min=min;input.max=max;input.step=step;}else{input.setAttribute('list','sound-catalog');input.placeholder='namespace:event';}
      if(key==='time')input.className='sound-time';input.onchange=()=>{const value=key==='sound'?input.value.trim():key==='time'?secondsTime(input.value,timeUnit):Number(input.value);edit(()=>{activeClip().sounds[index][key]=value;});};
    }
    const [preview,remove]=[row.children[4],row.children[5]];preview.textContent='试听';preview.onclick=()=>{if(!soundBank.play(activeClip().sounds[index]))toast('请先载入包含此声音的资源包 ZIP。事件仍可导出并在游戏播放。');};
    remove.textContent='删除';remove.disabled=playing;remove.onclick=()=>edit(()=>{activeClip().sounds.splice(index,1);});
  }
}

$('add-sound').onclick=()=>edit(()=>{const clip=activeClip();clip.sounds??=[];clip.sounds.push({time:Math.min(time,clip.duration),sound:soundBank.events.keys().next().value??'minecraft:block.note_block.pling',volume:1,pitch:1});});
$('load-sound-pack').onclick=()=>$('sound-pack-file').click();
$('sound-pack-file').onchange=async e=>{const file=e.target.files[0];if(!file)return;try{if(file.size>32*1024*1024)throw Error('试听资源包最多 32 MB');const count=soundBank.load(new Uint8Array(await file.arrayBuffer()));$('sound-bank-status').textContent='已载入 '+count+' 个可试听声音';$('sound-catalog').replaceChildren(...[...soundBank.events.keys()].map(name=>new Option(name,name)));toast('资源包声音已载入；每个事件试听首个直接 OGG，刷新后需重新载入');}catch(error){toast(error.message,true);}e.target.value='';};
let loadError;try{
  const workspace=localStorage.getItem(WORKSPACE);
  if(workspace){const restored=decodeWorkspace(workspace,validateModel);documents=restored.documents;activeDocument=restored.active;({model,selected,clipName,time,history,future}=documents.find(d=>d.id===activeDocument));}
  else{const saved=localStorage.getItem(STORAGE);if(saved)model=validateModel(JSON.parse(saved));documents=[makeDocument(model)];activeDocument=documents[0].id;selected=model.parts[0].id;}
}catch{loadError='自动保存无法恢复，已载入默认示例';}
setupPanels();const activeState=documents.find(d=>d.id===activeDocument);selectedIds=new Set(activeState.selectedIds??[selected]);editMode=activeState.editMode??'base';collapsedIds=new Set(activeState.collapsed??[]);initializeViewport();rebuildScene();renderUI();fit();if(loadError)toast(loadError,true);

$('multi-select').onclick=()=>{multiSelect=!multiSelect;renderUI();};
$('select-all').onclick=()=>{const nodes=partSearch.value.trim()?hierarchyOrder():targets();
  if(!nodes.length)return;
  selectedIds=new Set(nodes.map(p=>p.id));
  if(!selectedIds.has(selected))selected=nodes[0].id;
  selectionAnchor=selected;
  renderUI();};
$('clear-selection').onclick=()=>{selectedIds.clear();renderUI();};
$('parts').onkeydown=e=>{if((e.ctrlKey||e.metaKey)&&e.key.toLowerCase()==='a'){e.preventDefault();$('select-all').click();}};
$('edit-base').onclick=()=>{stop();editMode='base';updatePose(time);renderUI();persist();};
$('edit-keyframe').onclick=()=>{if(!activeClip())return;stop();editMode='keyframe';updatePose(time);renderUI();persist();};
$('timeline-zoom').onchange=()=>timeline.render();
for(const [mode,id] of [['translate','move-selection'],['rotate','rotate-selection'],['scale','scale-selection']])$(id).onclick=()=>{if(enabledTransforms.has(mode))enabledTransforms.delete(mode);else enabledTransforms.add(mode);stop();renderUI();};
$('show-bones').onclick=()=>{const b=$('show-bones');b.setAttribute('aria-pressed',String(b.getAttribute('aria-pressed')!=='true'));updatePose(time);};
$('collapse-all').onclick=()=>{collapsedIds=new Set((model.groups??[]).map(g=>g.id));persist();renderUI();};
$('expand-all').onclick=()=>{collapsedIds.clear();persist();renderUI();};
$('time-unit').onchange=e=>{timeUnit=e.target.value;renderUI();};
$('preview-speed').onchange=e=>{const speed=Number(e.target.value);if(!Number.isFinite(speed)||speed<.05||speed>20){e.target.value=1;toast('倍速需为 0.05–20',true);}stop();renderUI();};
$('add-bone').onclick=()=>{const id=nextId('bone'),parent=isGroup()?selected:part().group;edit(()=>{model.groups??=[];const parentNode=model.groups.find(g=>g.id===parent),origin=parentNode?.kind==='bone'?[(parentNode.pivot?.[0]??0),(parentNode.pivot?.[1]??0)+(parentNode.length??1),(parentNode.pivot?.[2]??0)]:[0,0,0];model.groups.push({id,kind:'bone',length:1,pivot:[0,0,0],position:origin,rotation:[0,0,0],scale:[1,1,1],...(parent?{group:parent}:{})});selected=id;selectedIds=new Set([id]);},true);};
$('node-kind').onchange=e=>edit(()=>{part().kind=e.target.value;if(part().kind==='bone')part().length??=1;},true);
$('bone-length').onchange=e=>edit(()=>{part().length=Number(e.target.value);},true);
for(const [i,axis] of ['x','y','z'].entries())$('pivot-'+axis).onchange=e=>{const value=Number(e.target.value);edit(()=>{part().pivot??=[0,0,0];part().pivot[i]=value;},true);};
$('solve-ik').onclick=()=>{let result;if(edit(()=>{result=solveIK(model,selected,['x','y','z'].map(a=>Number($('ik-'+a).value)),Number($('ik-chain').value),{clipName,time,mode:editMode});},true))toast('IK 已写入'+(editMode==='keyframe'?'当前关键帧':'基础姿态')+'，末端误差 '+result.error.toFixed(4));};
$('load-model-pack').onclick=()=>$('model-pack-file').click();
$('model-pack-file').onchange=async e=>{const file=e.target.files[0];if(!file)return;try{if(file.size>32*1024*1024)throw Error('资源包最多 32 MB');const count=await resourcePreview.load(new Uint8Array(await file.arrayBuffer()));$('resource-preview-status').textContent='已载入 '+count+' 个物品资源';$('resource-model-catalog').replaceChildren(...resourcePreview.items.map(k=>new Option(k,k)));rebuildScene();renderUI();toast('模型资源已载入，选择对应 itemModel 引用预览');}catch(error){toast(error.message,true);}e.target.value='';};
$('import-image').onclick=()=>$('image-file').click();
$('image-file').onchange=async e=>{const file=e.target.files[0];if(!file)return;try{if(file.size>16*1024*1024)throw Error('图片最多 16 MB');const key=await resourcePreview.addImage(new Uint8Array(await file.arrayBuffer()),file.name.replace(/\.png$/i,''));edit(()=>{part().type='item';part().itemMaterial='PAPER';part().itemModel=key;delete part().text;delete part().textStyle;},true);$('resource-preview-status').textContent='图片已导入；请导出资源包供客户端启用';}catch(error){toast(error.message,true);}e.target.value='';};


$('frame-visible').onchange=e=>edit(()=>{putFrame(activeClip(),selected,time,{...displayPose(part()),visible:e.target.checked});});
$('frame-interpolation').onchange=e=>edit(()=>{const choice=e.target.value;putFrame(activeClip(),selected,time,displayPose(part()));const f=activeClip().tracks[selected].find(f=>Math.abs(f.time-time)<.00051);if(choice==='inherit')delete f.interpolation;else f.interpolation=choice;});
$('clip-interpolation').onchange=e=>edit(()=>{if(e.target.value==='linear')delete activeClip().interpolation;else activeClip().interpolation=e.target.value;});
