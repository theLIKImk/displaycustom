import {test} from 'node:test';
import assert from 'node:assert/strict';
import {Vector3} from 'three';
import {zipSync,strToU8,unzipSync,strFromU8} from 'fflate';
import {validateModel} from '../src/model.js';
import {sampleLayers,moveFrame,putFrame,newClip,soundEventsBetween} from '../src/animation.js';
import {partMatrix,groupParts,dissolveGroup} from '../src/groups.js';
import {makeDocument,isDirty,encodeWorkspace,decodeWorkspace} from '../src/documents.js';
import {resourceTestKit} from '../src/resource-pack.js';
import {SoundBank} from '../src/sound-bank.js';
const part=(id,x=0)=>({id,material:'IRON_BLOCK',position:[x,0,0],rotation:[0,0,0],scale:[1,1,1]});
const base=()=>validateModel({version:3,name:'studio_test',parts:[part('a',1),part('b',2)]});
test('group preserves existing keys and applies parent transform before child, including layer precedence',()=>{
  let m=base();m.animations={walk:newClip([m.parts[0]])};const old=structuredClone(m.animations);
  groupParts(m,['a','b'],'assembly');m=validateModel(m);assert.deepEqual(m.animations,old);
  const g=m.groups[0];g.position=[3,0,0];g.rotation=[0,0,90];g.scale=[2,2,2];
  assert.ok(new Vector3().applyMatrix4(partMatrix(m,m.parts[0],[],0)).distanceTo(new Vector3(3,2,0))<1e-8);
  const clip=newClip();putFrame(clip,g.id,0,{...g,position:[5,0,0]});
  assert.ok(new Vector3().applyMatrix4(partMatrix(m,m.parts[0],[clip],0)).distanceTo(new Vector3(5,2,0))<1e-8);
  assert.throws(()=>dissolveGroup(m,g.id));g.position=[0,0,0];g.rotation=[0,0,0];g.scale=[1,1,1];dissolveGroup(m,g.id);assert.equal(m.parts[0].group,undefined);
});
test('layered clips override tracked targets only and preserve deterministic order',()=>{
  const a=part('a'),c=newClip(),d=newClip();putFrame(c,'a',0,{...a,position:[1,0,0]});putFrame(d,'a',0,{...a,position:[2,0,0]});
  assert.deepEqual(sampleLayers(a,[c,newClip()],1).position,[1,0,0]);assert.deepEqual(sampleLayers(a,[c,d],1).position,[2,0,0]);assert.deepEqual(sampleLayers(a,[d,c],1).position,[1,0,0]);
});
test('moving keys preserves pose, sorts, rejects collisions and supports empty new clip',()=>{
  const clip=newClip();assert.deepEqual(clip.tracks,{});putFrame(clip,'a',0,part('a'));putFrame(clip,'a',1,part('a',2));
  assert.equal(moveFrame(clip,'a',1,.35),.35);assert.deepEqual(clip.tracks.a.map(f=>f.time),[0,.35]);assert.deepEqual(clip.tracks.a[1].position,[2,0,0]);assert.throws(()=>moveFrame(clip,'a',.35,0));
});
test('sound crossing at zero, repeated loops, pauses and end events neither repeats nor drops',()=>{
  const clip={duration:2,loop:true,sounds:[{time:0,sound:'test:start'},{time:.4,sound:'test:cue'},{time:2,sound:'test:end'}]};
  assert.deepEqual(soundEventsBetween(clip,-.000001,.1).map(e=>e.sound),['test:start']);assert.equal(soundEventsBetween(clip,.1,.1).length,0);
  assert.deepEqual(soundEventsBetween(clip,.1,2.1).map(e=>e.sound),['test:cue','test:start','test:end']);
  assert.equal(soundEventsBetween({...clip,loop:false},2,6).length,0);assert.equal(soundEventsBetween({...clip,loop:false},1.9,2).length,1);
});
test('v3 data survives resource kit and rejects invalid references and sound limits',()=>{
  const m=base();groupParts(m,['a'],'group');m.animations={move:newClip()};m.animations.move.sounds=[{time:.5,sound:'custom:mechanism.click',volume:.7,pitch:1.2}];m.playback={animations:['move']};
  const canonical=validateModel(m),zip=unzipSync(resourceTestKit(canonical)),round=JSON.parse(strFromU8(zip['models/studio_test.json']));
  assert.deepEqual(round.groups,canonical.groups);assert.deepEqual(round.playback,canonical.playback);assert.deepEqual(round.animations,canonical.animations);
  for(const mutate of [v=>v.parts[0].group='missing',v=>v.groups[0].id='a',v=>v.playback.animations.push('missing'),v=>v.animations.move.sounds[0].time=3,v=>v.animations.move.sounds[0].pitch=0,v=>v.animations.move.sounds[0].sound='bad']){const bad=structuredClone(m);mutate(bad);assert.throws(()=>validateModel(bad));}
});
test('document tabs retain separate models and histories, restore and track exported state',()=>{
  const a=makeDocument(base()),b=makeDocument({...base(),name:'other'});assert.equal(isDirty(a),false);a.model.parts[0].position[0]=9;a.history.push(base());assert.equal(isDirty(a),true);assert.equal(b.model.parts[0].position[0],1);
  const restored=decodeWorkspace(encodeWorkspace([a,b],b.id),validateModel);assert.equal(restored.active,b.id);assert.equal(restored.documents.length,2);assert.equal(isDirty(restored.documents[0]),true);assert.equal(isDirty(restored.documents[1]),false);assert.deepEqual(restored.documents[0].history,[]);
});
test('sound ZIP indexes custom namespaced sounds and filters unsafe paths',()=>{
  const bank=new SoundBank();const zip=zipSync({'assets/custom/sounds.json':strToU8(JSON.stringify({click:{sounds:['custom:click']},nested:{sounds:[{name:'custom:event',type:'event'}]}})),'assets/custom/sounds/click.ogg':new Uint8Array([79,103,103,83]),'assets/custom/sounds/../escape.ogg':new Uint8Array()});
  assert.equal(bank.load(zip),1);assert.ok(bank.events.has('custom:click'));assert.equal(bank.play({sound:'missing:cue'}),false);bank.urls.forEach(u=>URL.revokeObjectURL(u));
});
