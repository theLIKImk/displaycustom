import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {Quaternion,Vector3,Euler} from 'three';
import {nearestEuler,rotateSelection} from '../src/editing.js';
import {hierarchyNodes} from '../src/hierarchy.js';
import {validateModel} from '../src/model.js';
import {nodeMatrix} from '../src/groups.js';
import {makeDocument,encodeWorkspace,decodeWorkspace} from '../src/documents.js';
const node=id=>({id,position:[0,0,0],rotation:[0,0,0],scale:[1,1,1]});
const options={mode:'base',time:0,clipName:''};
test('rotation uses the bone pivot, preserves children and maps world axes to parent space',()=>{
 const m=validateModel({version:5,name:'test',groups:[{...node('root'),rotation:[0,0,90]},{...node('bone'),kind:'bone',pivot:[.2,0,0],group:'root'}],parts:[{...node('cube'),group:'bone',position:[0,1,0]}]});
 const joint=()=>new Vector3(.2,0,0).applyMatrix4(nodeMatrix(m,m.groups[1],[],0));const before=joint();
 rotateSelection(m,['bone','cube'],new Quaternion().setFromAxisAngle(new Vector3(0,0,1),Math.PI/2),before,options);
 assert.ok(joint().distanceTo(before)<1e-6);assert.deepEqual(m.parts[0].rotation,[0,0,0]);assert.ok(Math.abs(m.groups[1].rotation[2]-90)<1e-5);
 m.groups[0].scale=[2,1,1];assert.throws(()=>rotateSelection(m,['bone'],new Quaternion(),before,options),/等比/);
});
test('multiple roots orbit the shared pivot and keyframe rotation preserves frame metadata',()=>{
 const m=validateModel({version:6,name:'test',parts:[{...node('a'),position:[1,0,0]},{...node('b'),position:[-1,0,0]}],animations:{turn:{duration:1,loop:false,tracks:{a:[{time:0,...node('a'),visible:false,interpolation:'step'}]}}}});
 rotateSelection(m,['a','b'],new Quaternion().setFromAxisAngle(new Vector3(0,0,1),Math.PI/2),new Vector3(),options);
 assert.ok(new Vector3(...m.parts[0].position).distanceTo(new Vector3(0,1,0))<1e-6);
 rotateSelection(m,['a'],new Quaternion().setFromAxisAngle(new Vector3(0,1,0),Math.PI/2),new Vector3(),{mode:'keyframe',time:0,clipName:'turn'});
 assert.equal(m.animations.turn.tracks.a[0].visible,false);assert.equal(m.animations.turn.tracks.a[0].interpolation,'step');
});
test('Euler unwrapping crosses 180 degrees and retains a full 360 degree turn',()=>{
 const q=degrees=>new Quaternion().setFromEuler(new Euler(0,0,degrees*Math.PI/180));
 assert.deepEqual(nearestEuler(q(190),[0,0,179]),[0,0,190]);assert.deepEqual(nearestEuler(q(360),[0,0,350]),[0,0,360]);
});
test('collapsed hierarchy hides descendants, preserves siblings and survives workspace restore',()=>{
 const m=validateModel({version:5,name:'test',groups:[node('root'),{...node('arm'),group:'root'}],parts:[{...node('hand'),group:'arm'},node('other')]});
 assert.deepEqual(hierarchyNodes(m,['root']).map(r=>r.node.id),['root','other']);
 assert.deepEqual(hierarchyNodes(m,['arm']).map(r=>r.node.id),['root','arm','other']);
 const doc=makeDocument(m);doc.collapsed=['arm'];assert.deepEqual(decodeWorkspace(encodeWorkspace([doc],doc.id),validateModel).documents[0].collapsed,['arm']);
});
test('humanoid fixture has valid connected limbs and an independently playable wave',()=>{
 const m=validateModel(JSON.parse(readFileSync(new URL('../../src/test/resources/fixtures/humanoid_demo.json',import.meta.url))));
 assert.equal(m.groups.filter(g=>g.kind==='bone').length,13);assert.ok(m.groups.find(g=>g.id==='left_forearm').group==='left_upper_arm');assert.ok(m.animations.wave);
 for(const p of m.parts)assert.ok(nodeMatrix(m,p,[],0).elements.every(Number.isFinite));
 assert.equal(m.animations.turn.tracks.rig.at(-1).rotation[1],360);
});

test('hierarchy search finds collapsed descendants without changing folds',()=>{
 const m={groups:[{id:'Root'},{id:'arm',group:'Root'}],parts:[{id:'ArmTip',group:'arm'},{id:'leg'}]};
 const closed=new Set(['Root']);
 assert.deepEqual(hierarchyNodes(m,closed,' ARM ').map(r=>[r.node.id,r.depth]),[['arm',1],['ArmTip',2]]);
 assert.deepEqual(hierarchyNodes(m,closed,'missing'),[]);
 assert.deepEqual(hierarchyNodes(m,closed,' ').map(r=>r.node.id),['Root','leg']);
});

test('comments survive workspace reload and search on groups, parts and clips',()=>{
 const m=validateModel({version:5,name:'test',
   groups:[{...node('arm'),kind:'bone',comment:'关节'}],
   parts:[{...node('cube'),group:'arm',comment:'手掌'}],
   animations:{wave:{duration:1,loop:true,tracks:{},comment:'招手'}}
 });
 const doc=makeDocument(m);
 const restored=decodeWorkspace(encodeWorkspace([doc],doc.id),validateModel).documents[0].model;
 assert.equal(restored.animations.wave.comment,'招手');
 assert.equal(hierarchyNodes(restored,[],'关节')[0].node.id,'arm');
 assert.equal(hierarchyNodes(restored,['arm'],'手掌')[0].node.id,'cube');
 restored.parts[0].comment='';
 assert.ok(!Object.hasOwn(validateModel(restored).parts[0],'comment'));
 restored.groups[0].comment='a'.repeat(1001);
 assert.throws(()=>validateModel(restored),/注释/);
});
