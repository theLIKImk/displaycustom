import {test} from 'node:test';
import assert from 'node:assert/strict';
import {Vector3} from 'three';
import {validateModel} from '../src/model.js';
import {trs,newClip,putFrame} from '../src/animation.js';
import {partMatrix,groupParts,moveToGroup} from '../src/groups.js';
import {editPose,setCoordinate,resizeClip,applyCubeColor,translateSelection,selectIds,timePixels} from '../src/editing.js';
import {makeDocument,encodeWorkspace,decodeWorkspace} from '../src/documents.js';
const target=(id,x=0)=>({id,material:'IRON_BLOCK',position:[x,1,0],rotation:[0,0,0],scale:[1,1,1]});
const model=()=>validateModel({version:3,name:'editing_test',parts:[target('a'),target('b',2)],animations:{move:newClip([target('a')])}});
test('toggle checkboxes and range selection preserve all selected IDs independently of primary focus',()=>{
  let ids=selectIds(new Set(['a']),'b',['a','b','c'],{toggle:true});assert.deepEqual([...ids],['a','b']);
  ids=selectIds(ids,'a',['a','b','c'],{toggle:true});assert.deepEqual([...ids],['b']);
  ids=selectIds(ids,'c',['a','b','c'],{range:true,anchor:'a'});assert.deepEqual(new Set(ids),new Set(['a','b','c']));
  assert.deepEqual([...selectIds(ids,'b',['a','b','c'])],['b']);
});
test('base coordinates remain editable with a clip selected and never mutate or add animation tracks',()=>{
  const m=model(),before=structuredClone(m.animations);
  setCoordinate(m,'a','position',0,5,{mode:'base',clipName:'move',time:1});
  setCoordinate(m,'b','position',1,3,{mode:'base',clipName:'move',time:1});
  assert.equal(m.parts[0].position[0],5);assert.equal(m.parts[1].position[1],3);assert.deepEqual(m.animations,before);
  assert.equal(editPose(m,'a','move',1,'base').position[0],5);
  setCoordinate(m,'a','position',0,7,{mode:'keyframe',clipName:'move',time:1});
  assert.equal(m.parts[0].position[0],5);assert.equal(m.animations.move.tracks.a[1].position[0],7);
});
test('extending the duration appends empty time and keeps keys, sound cues and pixel positions unchanged',()=>{
  const clip=newClip([target('a')]);clip.sounds=[{time:1.25,sound:'test:cue',volume:1,pitch:1}];
  const frames=structuredClone(clip.tracks),sounds=structuredClone(clip.sounds),pixel=timePixels(1,160);
  resizeClip(clip,7);assert.equal(clip.duration,7);assert.deepEqual(clip.tracks,frames);assert.deepEqual(clip.sounds,sounds);assert.equal(timePixels(1,160),pixel);
  assert.throws(()=>resizeClip(clip,1.5));assert.equal(clip.duration,7);
  resizeClip(clip,2);assert.equal(clip.duration,2);assert.deepEqual(clip.tracks,frames);
});
test('duration cannot cut off sound-only events and invalid sizes leave it unchanged',()=>{
  const clip=newClip();clip.sounds=[{time:1.8,sound:'test:cue',volume:1,pitch:1}];
  for(const duration of [1.7,0,NaN,121])assert.throws(()=>resizeClip(clip,duration));assert.equal(clip.duration,2);
});
test('a block color uses the shared item resource without changing geometry, group or animations',()=>{
  const m=model();groupParts(m,['a'],'group');const before=trs(m.parts[0]),clips=structuredClone(m.animations);
  applyCubeColor(m.parts[0],'#00ff88');const checked=validateModel(m);
  assert.equal(checked.parts[0].type,'item');assert.equal(checked.parts[0].itemMaterial,'PAPER');assert.equal(checked.parts[0].itemModel,'display_custom:colors/00ff88');assert.equal(checked.parts[0].color,undefined);
  assert.equal(checked.parts[0].group,'group');assert.deepEqual(trs(checked.parts[0]),before);assert.deepEqual(checked.animations,clips);
});
test('moving multiple children through rotated nonuniform groups gives the same world offset',()=>{
  const m=model();groupParts(m,['a','b'],'group');Object.assign(m.groups[0],{position:[3,2,0],rotation:[0,0,90],scale:[2,3,1]});
  const before=m.parts.map(p=>new Vector3().applyMatrix4(partMatrix(m,p,[],0)));
  translateSelection(m,['a','b'],[.6,.4,0],{mode:'base',clipName:'move',time:1});
  m.parts.forEach((p,i)=>assert.ok(new Vector3().applyMatrix4(partMatrix(m,p,[],0)).distanceTo(before[i].add(new Vector3(.6,.4,0)))<2e-6));
});
test('moving a selected group plus its child does not move the child twice, and keyframe mode preserves bases',()=>{
  const m=model();groupParts(m,['a','b'],'group');const before=structuredClone(m.parts);
  translateSelection(m,['group','a'],[0,2,0],{mode:'base',clipName:'move',time:1});assert.deepEqual(m.parts,before);assert.equal(m.groups[0].position[1],2);
  translateSelection(m,['group','a'],[0,1,0],{mode:'keyframe',clipName:'move',time:1});assert.equal(m.groups[0].position[1],2);assert.equal(m.animations.move.tracks.group[0].position[1],3);assert.equal(m.animations.move.tracks.a.length,2);
});
test('drop groups can take several parts, ungroup them, and reject nonexistent or nested group IDs',()=>{
  const m=model();groupParts(m,['a'],'group');moveToGroup(m,['a','b'],'group');assert.ok(m.parts.every(p=>p.group==='group'));
  moveToGroup(m,['a','b'],'');assert.ok(m.parts.every(p=>p.group===undefined));
  assert.throws(()=>moveToGroup(m,['group'],'group'));assert.throws(()=>moveToGroup(m,['a'],'missing'));
});
test('workspace restores multiselection and independent edit modes, defaulting old tabs to base editing',()=>{
  const a=makeDocument(model());a.selectedIds=['a','b'];a.clipName='move';a.editMode='keyframe';
  const b=makeDocument({...model(),name:'second'});b.clipName='move';delete b.editMode;
  const restored=decodeWorkspace(encodeWorkspace([a,b],a.id),validateModel);
  assert.deepEqual(restored.documents[0].selectedIds,['a','b']);assert.equal(restored.documents[0].editMode,'keyframe');assert.equal(restored.documents[1].editMode,'base');
});
