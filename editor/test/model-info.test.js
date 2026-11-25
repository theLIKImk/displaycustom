import {test} from 'node:test';
import assert from 'node:assert/strict';
import {validateModel} from '../src/model.js';
import {resourceTestKit} from '../src/resource-pack.js';
import {unzipSync,strFromU8} from 'fflate';
const sample=()=>({version:7,name:'binding',info:{name:'显示名称',author:'作者',description:'第一行\n第二行',contact:'test@example.invalid',copyright:'许可'},groups:[{id:'neck',kind:'bone',tags:['head'],position:[0,1,0],rotation:[0,0,0],scale:[1,1,1]}],parts:[{id:'p',group:'neck',material:'IRON_BLOCK',position:[0,0,0],rotation:[0,0,0],scale:[1,1,1]}],animations:{breathe:{tags:['stand'],duration:2,loop:true,tracks:{}},stroll:{tags:['walk','run'],duration:1,loop:true,tracks:{}}}});
test('metadata and node/state tags survive editor validation and resource-pack export',()=>{
 const m=validateModel(sample());assert.equal(m.version,7);assert.deepEqual(validateModel(JSON.parse(JSON.stringify(m))),m);
 const kit=unzipSync(resourceTestKit(m)),copy=JSON.parse(strFromU8(kit['models/binding.json']));
 assert.deepEqual(copy.info,m.info);assert.deepEqual(copy.groups[0].tags,['head']);assert.deepEqual(copy.animations.stroll.tags,['walk','run']);
 const old=sample();old.version=6;assert.equal(validateModel(old).version,7); // Editor auto-upgrades authored fields.
});
test('invalid info, competing roles and repeated tags within one animation fail atomically',()=>{
 for(const mutate of [m=>m.info=4,m=>m.info.author=12,m=>m.info.author='a'.repeat(129),m=>m.info.extra='unknown',m=>m.info.name='§cRed',m=>m.groups[0].tags='head',m=>m.groups[0].tags=['head','body'],m=>m.animations.stroll.tags=['stand','stand'],m=>m.animations.stroll.tags=['dance'],m=>m.animations.stroll.tags=[3]]){const m=sample();mutate(m);assert.throws(()=>validateModel(m));}
});
test('animations can share tags and retain priority order through export',()=>{
 const input=sample();
 input.animations.stroll.tags=['stand','walk'];
 const hurt={tags:['hurt'],duration:.35,loop:false,parallel:true,tracks:{}};
 Object.assign(input.animations,{first_hurt:hurt,second_hurt:hurt});
 const model=validateModel(input);
 const zip=unzipSync(resourceTestKit(model)),copy=JSON.parse(strFromU8(zip['models/binding.json']));
 assert.deepEqual(Object.keys(copy.animations),['breathe','stroll','first_hurt','second_hurt']);
 assert.deepEqual(copy.animations.stroll.tags,['stand','walk']);
 assert.deepEqual(copy.animations.second_hurt.tags,['hurt']);
 for(let i=0;i<29;i++)input.animations['extra_'+i]=hurt;
 assert.doesNotThrow(()=>validateModel(input));
 input.animations.overflow=hurt;
 assert.throws(()=>validateModel(input),/最多 32 段动画/);
});
test('JSON v7 stays v7 even when all optional fields are removed or motion keys remain',()=>{
 const m=sample();delete m.info;delete m.groups[0].tags;for(const c of Object.values(m.animations))delete c.tags;
 m.animations.breathe.interpolation='linear';assert.equal(validateModel(m).version,7);
});
