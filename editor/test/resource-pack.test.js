import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {unzipSync,strFromU8} from 'fflate';
import {colorDemo,resourcePackFiles,resourceTestKit,colorLibraryFiles,fullColorLibraryZip} from '../src/resource-pack.js';
import {PALETTE,colorKey,keyColor,allColorCodes,NAMED_COLORS} from '../src/palette.js';
import {validateModel} from '../src/model.js';
const demo=JSON.parse(readFileSync(new URL('../../src/test/resources/fixtures/demo.json',import.meta.url),'utf8'));
const parse=data=>JSON.parse(strFromU8(data));

test('full library has 4096 unique RGB colors, 16 aliases and no vanilla replacements',()=>{
  const files=colorLibraryFiles(),codes=allColorCodes();
  assert.equal(codes.length,4096);assert.equal(new Set(codes).size,4096);
  assert.ok(Object.keys(files).every(k=>k==='pack.mcmeta'||k.startsWith('assets/display_custom/')));
  assert.equal(Object.keys(files).filter(k=>k.includes('/items/')).length,4112);
  assert.equal(Object.keys(files).filter(k=>k.endsWith('.png')).length,1);
  const geometry=parse(files['assets/display_custom/models/colors/unit_cube.json']);
  assert.ok(Object.values(geometry.elements[0].faces).every(face=>face.tintindex===0));
  assert.deepEqual(parse(files['pack.mcmeta']).pack.min_format,[97,1]);
  const seen=new Set();
  for(const code of codes){
    const item=parse(files[`assets/display_custom/items/colors/${code}.json`]);
    assert.equal(item.model.model,'display_custom:colors/unit_cube');
    assert.equal(item.model.tints[0].type,'minecraft:constant');
    assert.equal(item.model.tints[0].value,parseInt(code,16));seen.add(item.model.tints[0].value);
  }
  assert.equal(seen.size,4096);
  for(const [name,hex] of Object.entries(NAMED_COLORS))assert.equal(parse(files[`assets/display_custom/items/colors/${name}.json`]).model.tints[0].value,parseInt(hex.slice(1),16));
  assert.ok(unzipSync(fullColorLibraryZip())['assets/display_custom/items/colors/ffffff.json']);
});
test('colors resolve through stable shared references without a color parameter',()=>{
  assert.equal(colorKey('#123abc'),'display_custom:colors/1133bb');
  assert.equal(keyColor('display_custom:colors/red'),'#ff0000');
  assert.equal(keyColor('display_custom:colors/123abc'),null);
  const before=JSON.stringify(demo),variants=Object.keys(PALETTE).map(k=>colorDemo(demo,k));
  assert.equal(new Set(variants.map(m=>m.parts[0].itemModel)).size,8);
  assert.equal(JSON.stringify(demo),before);
  const pack=resourcePackFiles(variants);
  for(const m of pack.models)for(const p of m.parts){
    assert.equal(Object.hasOwn(p,'color'),false);
    assert.ok(pack.files[`assets/display_custom/items/${p.itemModel.split(':')[1]}.json`]);
  }
});
test('legacy color migrates, export drops it and kits retain keyframe animations',()=>{
  const old=structuredClone(demo);old.parts[0].color='#123abc';
  const migrated=validateModel(old);
  assert.equal(migrated.parts[0].itemModel,'display_custom:colors/1133bb');assert.equal(Object.hasOwn(migrated.parts[0],'color'),false);
  const animated=JSON.parse(readFileSync(new URL('../../src/test/resources/fixtures/animation_demo.json',import.meta.url),'utf8'));
  const kit=unzipSync(resourceTestKit(animated)),model=parse(kit['models/animation_demo.json']);
  assert.deepEqual(model.animations,animated.animations);
  const files=unzipSync(kit['resourcepack.zip']);
  assert.ok(files['assets/display_custom/items/'+model.parts[0].itemModel.split(':')[1]+'.json']);
  assert.ok(kit['README.txt']);
});
test('unsafe input, unlisted RGB codes, duplicate models and external assets fail clearly',()=>{
  for(const mutate of [p=>p.itemModel='display_custom:../escape',p=>p.color='#oops',p=>p.itemModel='display_custom:colors/123abc']){
    const m=structuredClone(demo);mutate(m.parts[0]);assert.throws(()=>validateModel(m));
  }
  assert.throws(()=>resourcePackFiles([demo,demo]));assert.throws(()=>colorLibraryFiles(['123abc']));
  const m=structuredClone(demo);m.parts[0].itemModel='other:custom/model';assert.throws(()=>resourceTestKit(m));
});
