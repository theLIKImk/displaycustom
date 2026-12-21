import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import * as THREE from 'three';
import {validateModel,pose,MAX_PARTS} from '../src/model.js';
const demo=JSON.parse(readFileSync(new URL('../../src/test/resources/fixtures/demo.json',import.meta.url),'utf8'));
test('block models keep large transforms and their placement item on round trip', () => {
  const raw = JSON.parse(readFileSync(new URL('../../src/main/resources/models/block_example.json', import.meta.url), 'utf8'));
  raw.parts[0].scale[0] = 80;
  raw.parts[0].position[0] = -44;
  const model = validateModel(raw);
  assert.equal(model.version, 13);
  assert.equal(model.parts[0].scale[0], 80);
  assert.deepEqual(model.block, raw.block);
  delete raw.block;
  assert.throws(() => validateModel(raw), /位置/);
});
test('nested action menus survive editor import and reject stale target references', () => {
  const raw = JSON.parse(readFileSync(new URL('../../src/test/resources/fixtures/action_menu_demo.json', import.meta.url), 'utf8'));
  assert.deepEqual(validateModel(raw).actionMenu, raw.actionMenu);
  raw.version = 11;
  assert.equal(validateModel(raw).version, 12);
  raw.actionMenu.entries[0].entries[0].events[0].animation = 'missing';
  assert.throws(() => validateModel(raw), /动作菜单/);
});

test('expanded part limit accepts 129 and 1024 parts and rejects 1025',()=>{
  const large=count=>({...structuredClone(demo),parts:Array.from({length:count},(_,i)=>({...structuredClone(demo.parts[0]),id:'piece_'+i}))});
  assert.equal(MAX_PARTS,1024);
  for(const count of [129,MAX_PARTS])assert.equal(validateModel(large(count)).parts.length,count);
  assert.throws(()=>validateModel(large(MAX_PARTS+1)),/部件数量/);
});

test('bundled model survives editor export and import without losing data',()=>{
  assert.deepEqual(validateModel(JSON.parse(JSON.stringify(validateModel(demo)))),demo);
});
test('invalid imports fail atomically, including duplicated IDs and non-finite geometry',()=>{
  for(const mutate of [m=>m.parts.push({...m.parts[0]}),m=>m.parts[0].scale[0]=0,m=>m.parts[0].position[2]=NaN,m=>m.name='../escape',m=>m.parts[0].material='constructor',m=>m.version=15]){
    const copy=structuredClone(demo);mutate(copy);assert.throws(()=>validateModel(copy));
  }
  assert.equal(demo.parts[0].scale[0],.78);
});
test('equipment appearances and animation groups survive round trips and reject dangling references', () => {
  const raw = JSON.parse(readFileSync(new URL('../../docs/examples/equipment_variants.json',import.meta.url),'utf8'));
  raw.version = 13;
  const reopened = validateModel(JSON.parse(JSON.stringify(validateModel(raw))));
  assert.equal(reopened.version, 14);
  assert.deepEqual(reopened.equipmentAppearance, raw.equipmentAppearance);
  assert.deepEqual(reopened.animationGroups, raw.animationGroups);
  raw.animationGroups.attack.animations.push('missing');
  assert.throws(() => validateModel(raw), /动画组/);
  raw.animationGroups.attack.animations.pop();
  raw.equipmentAppearance[0].slot = 'right';
  raw.equipmentAppearance[0].show = ['missing'];
  assert.throws(() => validateModel(raw), /装备外观/);
});
test('only emissive parts export the v11 switch and use an unlit preview material', async () => {
  const {createPartMesh} = await import('../src/part-preview.js');
  const draft = structuredClone(demo);
  draft.parts[0].emissive = true;
  const model = validateModel(draft);
  assert.equal(model.version, 11);
  const [lit, plain] = validateModel(JSON.parse(JSON.stringify(model))).parts;
  assert.equal(lit.emissive, true);
  assert.equal(plain.emissive, undefined);
  const geometry = new THREE.BoxGeometry();
  assert.ok(createPartMesh(lit, geometry).material.isMeshBasicMaterial);
  assert.ok(createPartMesh(plain, geometry).material.isMeshStandardMaterial);
  draft.parts[0].emissive = 'true';
  assert.throws(() => validateModel(draft), /布尔值/);
});
test('physics settings upgrade the model to v10 and survive export', () => {
  const draft = structuredClone(demo);
  const physics = {frequency: 2.5, damping: .7, response: 4, maxAngle: 15};
  draft.groups = [{id: 'hair', position: [0, 0, 0], rotation: [0, 0, 0], scale: [1, 1, 1], physics}];
  const model = validateModel(draft);
  assert.equal(model.version, 10);
  assert.deepEqual(validateModel(JSON.parse(JSON.stringify(model))).groups[0].physics, physics);
  draft.groups[0].physics.damping = '0.7';
  assert.throws(() => validateModel(draft), /阻尼/);
});
test('hand placeholders and item triggers survive an editor round trip',()=>{
  const draft=structuredClone(demo),part=draft.parts[0];
  delete part.itemModel;part.type='item';part.heldItem='right';
  draft.animations={draw:{duration:1,loop:false,tracks:{},itemUse:{state:'charge',items:['example:longbow','#bow']}}};
  const exported=validateModel(draft);
  assert.equal(exported.version,8);
  const reopened=validateModel(JSON.parse(JSON.stringify(exported)));
  assert.equal(reopened.parts[0].heldItem,'right');
  assert.deepEqual(reopened.animations.draw.itemUse,draft.animations.draw.itemUse);
  draft.animations.duplicate=structuredClone(draft.animations.draw);
  assert.throws(()=>validateModel(draft),/重复/);
});
test('centered box matches plugin corner transform under combined XYZ rotation',()=>{
  const p={...demo.parts[0],position:[2,3,4],rotation:[30,45,60],scale:[1,2,3]};
  const v=pose(p,0,false);
  const mesh=new THREE.Matrix4().compose(new THREE.Vector3(...v.position),new THREE.Quaternion().setFromEuler(new THREE.Euler(...v.rotation,'XYZ')),new THREE.Vector3(...v.scale));
  const corner=mesh.clone().multiply(new THREE.Matrix4().makeTranslation(-.5,-.5,-.5));
  const center=new THREE.Vector3(.5,.5,.5).applyMatrix4(corner);
  assert.ok(center.distanceTo(new THREE.Vector3(2,3,4))<1e-10);
  // Reference corner is independently checked in ModelTest using JOML.
  const actual=new THREE.Vector3(0,0,0).applyMatrix4(corner);
  assert.ok(actual.distanceTo(new THREE.Vector3(1.3749355686193363,2.94011525419727,2.2376980185442363))<1e-6);
});
test('animation phase gives opposite arm swings; stop returns the exact base pose',()=>{
  const left=demo.parts.find(p=>p.id==='arm_left'),right=demo.parts.find(p=>p.id==='arm_right');
  const a=pose(left,.3125,true),b=pose(right,.3125,true);
  assert.ok(Math.abs(a.rotation[0]+b.rotation[0])<1e-10);
  assert.ok(Math.abs(a.rotation[0]-20*Math.PI/180)<1e-10);
  assert.deepEqual(pose(left,100,false).position,left.position);
  assert.deepEqual(pose(left,100,false).rotation,[0,0,0]);
});
