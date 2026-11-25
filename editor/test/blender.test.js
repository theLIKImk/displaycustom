import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import * as THREE from 'three';
import {validateModel,MATERIALS} from '../src/model.js';
import {samplePart} from '../src/animation.js';
import {NAMED_COLORS} from '../src/palette.js';
const read=path=>JSON.parse(readFileSync(new URL(path,import.meta.url),'utf8'));

test('actual Blender 4.5 export is accepted and web geometry matches Blender world corners',()=>{
  const raw=read('../../src/test/resources/blender/model.json'),model=validateModel(raw);
  assert.deepEqual(model,raw);
  const cases=read('../../src/test/resources/blender/expected.json');
  for(const c of cases){
    const part=model.parts.find(p=>p.id===c.part),pose=samplePart(part,model.animations[c.clip],c.time,false);
    const matrix=new THREE.Matrix4().compose(new THREE.Vector3(...pose.position),new THREE.Quaternion().setFromEuler(new THREE.Euler(...pose.rotation.map(v=>v*Math.PI/180),'XYZ')),new THREE.Vector3(...pose.scale));
    let n=0;
    for(const x of [-.5,.5])for(const y of [-.5,.5])for(const z of [-.5,.5]){
      const actual=new THREE.Vector3(x,y,z).applyMatrix4(matrix),expected=new THREE.Vector3(...c.corners[n++]);
      assert.ok(actual.distanceTo(expected)<1e-5,`Blender corner mismatch at ${c.time}s`);
    }
  }
});
test('Blender resource manifest matches editor materials and public color names',()=>{
  const contract=read('../../blender_addon/display_custom_blender/contract.json');
  assert.deepEqual(contract.materials,MATERIALS);assert.deepEqual(contract.namedColors,NAMED_COLORS);
  assert.equal(contract.schema,1);assert.equal(contract.maxParts,128);assert.equal(contract.maxFramesPerTrack,128);
});
