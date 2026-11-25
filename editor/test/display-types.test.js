import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {unzipSync,strFromU8} from 'fflate';
import {displayType,validateModel} from '../src/model.js';
import {resourceTestKit} from '../src/resource-pack.js';
import {scrubValue} from '../src/numeric-scrub.js';
const raw=JSON.parse(readFileSync(new URL('../../src/test/resources/fixtures/display_types_demo.json',import.meta.url),'utf8'));
test('mixed display types and their attributes survive a model round trip',()=>{
  const model=validateModel(raw);
  assert.equal(model.version,2);
  assert.equal(validateModel({...raw,version:1}).version,2);
  assert.deepEqual(model.parts.map(displayType),['block','item','item','text']);
  assert.equal(model.parts[1].itemMaterial,'DIAMOND_SWORD');
  assert.equal(model.parts[3].text,'Display Custom\n方块 · 物品 · 文字');
  assert.deepEqual(validateModel(JSON.parse(JSON.stringify(model))),model);
  assert.equal(displayType({material:'IRON_BLOCK'}),'block');assert.equal(displayType({itemModel:'display_custom:colors/red'}),'item');
});
test('wrong type attributes, oversized text and invalid carriers fail before export',()=>{
  for(const mutate of [m=>m.parts[0].type='unknown',m=>m.parts[0].text='wrong',m=>m.parts[3].text=9,m=>m.parts[3].text='x'.repeat(1025),m=>m.parts[3].text='\n'.repeat(16),m=>m.parts[1].itemMaterial='diamond sword',m=>m.parts[3].itemModel='display_custom:colors/red',m=>m.parts[3].color='#ff0000']){
    const model=structuredClone(raw);mutate(model);assert.throws(()=>validateModel(model));
  }
});
test('resource test kit preserves native item, text and animation data',()=>{
  const zip=unzipSync(resourceTestKit(raw));
  const model=JSON.parse(strFromU8(zip['models/display_types_demo.json']));
  assert.equal(model.parts[0].type,'item');
  assert.equal(model.parts[1].itemMaterial,'DIAMOND_SWORD');assert.equal(model.parts[1].itemModel,undefined);
  assert.equal(model.parts[3].type,'text');assert.equal(model.parts[3].text,raw.parts[3].text);
  assert.deepEqual(model.animations,raw.animations);
});
test('numeric scrubbing supports fine/coarse input and bounds without floating point drift',()=>{
  assert.equal(scrubValue(1,60,.05,-32,32),1.5);
  assert.equal(scrubValue(1,60,.05,-32,32,{shiftKey:true}),1.05);
  assert.equal(scrubValue(1,60,.05,-32,32,{ctrlKey:true}),6);
  assert.equal(scrubValue(31,600,.05,-32,32),32);
  assert.equal(scrubValue(.1,-600,.05,.01,16),.01);
  assert.equal(scrubValue(0,-6,5,-360,360),-5);
});
