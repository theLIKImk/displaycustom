import {test} from 'node:test';
import assert from 'node:assert/strict';
import {Vector3} from 'three';
import {validateModel} from '../src/model.js';
import {newClip,putFrame,sampleText} from '../src/animation.js';
import {nodeMatrix,partMatrix,groupParts,moveToGroup} from '../src/groups.js';
import {solveIK} from '../src/ik.js';
import {scaleSelection} from '../src/editing.js';
import {TEXT_STYLE_DEFAULTS} from '../src/text-style.js';
import {displayTime,secondsTime} from '../src/time-units.js';
import {ResourcePreview} from '../src/resource-preview.js';
import {resourceTestKit} from '../src/resource-pack.js';
import {strToU8,unzipSync,strFromU8} from 'fflate';
const pose={position:[0,0,0],rotation:[0,0,0],scale:[1,1,1]},part={...pose,id:'label',type:'text',text:'base',textStyle:{...TEXT_STYLE_DEFAULTS,color:'#ff0000'}};
test('text colors and alpha interpolate while text and boolean styles switch on their frame',()=>{
 const clip=newClip();putFrame(clip,'label',0,{...pose,text:'first',textStyle:{...TEXT_STYLE_DEFAULTS,color:'#ff0000'}});putFrame(clip,'label',2,{...pose,text:'second',textStyle:{...TEXT_STYLE_DEFAULTS,color:'#0000ff',opacity:0,bold:true}});
 assert.deepEqual(sampleText(part,clip,1,false),{text:'first',textStyle:{...TEXT_STYLE_DEFAULTS,color:'#800080',opacity:128}});
 assert.equal(sampleText(part,clip,2,false).text,'second');assert.equal(sampleText(part,clip,2,false).textStyle.bold,true);
 putFrame(clip,'label',1,pose);assert.equal(sampleText(part,clip,1,false).textStyle.opacity,128);
 const m=validateModel({version:4,name:'text_keys',parts:[part],animations:{fade:clip}});assert.equal(m.version,5);assert.deepEqual(validateModel(JSON.parse(JSON.stringify(m))),m);
});
test('nested transforms include bone pivot and prevent cyclic parenting',()=>{
 const m=validateModel({version:5,name:'nested',groups:[{id:'root',...pose,position:[2,0,0],rotation:[0,0,90]},{id:'bone',kind:'bone',group:'root',...pose,position:[0,1,0],pivot:[.5,0,0],rotation:[0,0,90],scale:[2,1,1]}],parts:[{...pose,id:'cube',material:'IRON_BLOCK',group:'bone',position:[1,0,0]}]});
 assert.ok(new Vector3().applyMatrix4(partMatrix(m,m.parts[0],[],0)).distanceTo(new Vector3(0,.5,0))<1e-6);
 assert.throws(()=>moveToGroup(m,['root'],'bone'));const bad=structuredClone(m);bad.groups[0].group='bone';assert.throws(()=>validateModel(bad));
 groupParts(m,['root'],'wrapper');assert.equal(m.groups[0].group,'wrapper');assert.equal(validateModel(m).groups.length,3);
});
test('CCD IK converges and baked poses survive validation and sampling',()=>{
 const m=validateModel({version:5,name:'ik_test',groups:[{id:'upper',kind:'bone',length:1,...pose},{id:'lower',kind:'bone',length:1,group:'upper',...pose,position:[0,1,0]}],parts:[{...pose,id:'cube',group:'lower',material:'IRON_BLOCK'}],animations:{reach:newClip()}});
 const original=structuredClone(m.groups),result=solveIK(m,'lower',[1,1,0],2,{mode:'keyframe',clipName:'reach',time:1});assert.ok(result.error<.002);assert.deepEqual(m.groups,original);
 const checked=validateModel(m),tip=new Vector3(0,1,0).applyMatrix4(nodeMatrix(checked,checked.groups[1],[checked.animations.reach],1,false));assert.ok(tip.distanceTo(new Vector3(1,1,0))<.002);
 m.groups[0].scale=[1,2,1];assert.throws(()=>solveIK(m,'lower',[1,1,0],2));
});
test('scale gizmo operations change node scales and reject invalid scale values',()=>{
 const m=validateModel({version:5,name:'stretch',groups:[{...pose,id:'g'}],parts:[{...pose,id:'cube',group:'g',material:'IRON_BLOCK'}]});scaleSelection(m,['g','cube'],[2,3,1],{mode:'base',clipName:'',time:0});assert.deepEqual(m.groups[0].scale,[2,3,1]);assert.deepEqual(m.parts[0].scale,[1,1,1]);assert.throws(()=>scaleSelection(m,['g'],[100,1,1],{mode:'base'}));
});
test('tick conversion preserves canonical seconds including imported fractional ticks',()=>{
 assert.equal(displayTime(1,'ticks'),20);assert.equal(secondsTime(30,'ticks'),1.5);assert.equal(displayTime(.025,'ticks'),.5);assert.equal(secondsTime(3,'seconds'),3);
});
test('external generated image dependencies are included without vanilla texture replacements',()=>{
 const bank=new ResourcePreview();bank.files={'assets/custom/items/picture.json':strToU8('{"model":{"type":"minecraft:model","model":"custom:picture"}}'),'assets/custom/models/picture.json':strToU8('{"parent":"minecraft:item/generated","textures":{"layer0":"custom:picture"}}'),'assets/custom/textures/picture.png':new Uint8Array([1,2,3])};
 const model=validateModel({version:2,name:'picture',parts:[{...pose,id:'image',type:'item',itemModel:'custom:picture',itemMaterial:'PAPER'}]}),kit=unzipSync(resourceTestKit(model,bank.filesForModel(model))),pack=unzipSync(kit['resourcepack.zip']);assert.ok(pack['assets/custom/textures/picture.png']);assert.ok(!Object.keys(pack).some(p=>p.startsWith('assets/minecraft/')));assert.equal(JSON.parse(strFromU8(kit['models/picture.json'])).parts[0].itemModel,'custom:picture');
});
