import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {validateModel} from '../src/model.js';
import {samplePart,newClip,putFrame,validateAnimations} from '../src/animation.js';
const demo=JSON.parse(readFileSync(new URL('../../src/test/resources/fixtures/demo.json',import.meta.url),'utf8'));

test('absolute translation, rotation and scale interpolate at matching reference points',()=>{
  const p=demo.parts[0],clip={duration:2,loop:false,tracks:{[p.id]:[
    {time:0,position:[0,1,0],rotation:[0,0,0],scale:[1,1,1]},
    {time:2,position:[4,3,2],rotation:[180,90,360],scale:[3,5,1]},
  ]}};
  assert.deepEqual(samplePart(p,clip,.5),{position:[1,1.5,.5],rotation:[45,22.5,90],scale:[1.5,2,1]});
  assert.deepEqual(samplePart(p,clip,1).rotation,[90,45,180]);
  assert.deepEqual(samplePart(p,clip,99).position,[4,3,2]);
});
test('loop playback wraps while timeline scrubbing retains the end frame',()=>{
  const p=demo.parts[0],clip=newClip([p]);clip.tracks[p.id][1].position=[5,6,7];
  assert.deepEqual(samplePart(p,clip,2).position,p.position);
  assert.deepEqual(samplePart(p,clip,2,false).position,[5,6,7]);
  assert.deepEqual(samplePart(p,clip,2.5),samplePart(p,clip,.5));
});
test('recording replaces one timestamp without corrupting base pose or other tracks',()=>{
  const clip=newClip(demo.parts),before=structuredClone(demo),other=structuredClone(clip.tracks.head);
  const frame={position:[1,2,3],rotation:[10,20,30],scale:[1,2,1]};
  putFrame(clip,'body',1,frame);putFrame(clip,'body',1,{...frame,position:[2,2,3]});
  assert.equal(clip.tracks.body.length,3);
  assert.deepEqual(clip.tracks.body.map(f=>f.time),[0,1,2]);
  assert.deepEqual(clip.tracks.head,other);assert.deepEqual(demo,before);
  frame.rotation[0]=90;assert.equal(clip.tracks.body[1].rotation[0],10);
  const short=newClip([demo.parts[0]],.1237);
  putFrame(short,'body',.1237,frame);
  assert.equal(short.tracks.body.length,2);
  assert.equal(short.tracks.body[1].time,.1237);
});
test('animation round trip preserves tracks and rejects invalid times and missing parts',()=>{
  const model={...structuredClone(demo),animations:{wave:newClip(demo.parts)}};
  assert.deepEqual(validateModel(JSON.parse(JSON.stringify(model))),model);
  for(const mutate of [m=>m.animations.wave.duration=0,m=>m.animations.wave.tracks.no_such_part=[m.animations.wave.tracks.body[0]],m=>m.animations.wave.tracks.body[1].time=0,m=>m.animations.wave.tracks.body[1].time=3,m=>m.animations.wave.tracks.body[0].scale[0]=0]){
    const bad=structuredClone(model);mutate(bad);assert.throws(()=>validateModel(bad));
  }
  assert.throws(()=>validateAnimations({constructor:newClip(demo.parts)},demo.parts));
});
test('animation fixture loads and moves both arms',()=>{
  const model=validateModel(JSON.parse(readFileSync(new URL('../../src/test/resources/fixtures/animation_demo.json',import.meta.url),'utf8')));
  const left=model.parts.find(p=>p.id==='arm_left'),right=model.parts.find(p=>p.id==='arm_right');
  assert.equal(samplePart(left,model.animations.wave,1).rotation[2],-65);
  assert.equal(samplePart(right,model.animations.wave,1).rotation[2],65);
});
