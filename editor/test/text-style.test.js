import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {unzipSync,strFromU8} from 'fflate';
import {validateModel} from '../src/model.js';
import {TEXT_STYLE_DEFAULTS,textStyle,validateTextStyle,opacityByte,opacityPercent,textLayout} from '../src/text-style.js';
import {resourceTestKit} from '../src/resource-pack.js';
const raw=JSON.parse(readFileSync(new URL('../../src/test/resources/fixtures/text_style_demo.json',import.meta.url),'utf8'));
test('text styles round trip through JSON v4 and resource kits without replacing native colors',()=>{
  const m=validateModel(raw);assert.equal(m.version,4);assert.equal(validateModel({...raw,version:2}).version,4);assert.deepEqual(validateModel(JSON.parse(JSON.stringify(m))),m);
  const zip=unzipSync(resourceTestKit(m)),copy=JSON.parse(strFromU8(zip['models/text_style_demo.json']));
  assert.deepEqual(copy.parts.map(p=>p.textStyle),m.parts.map(p=>p.textStyle));assert.ok(copy.parts.every(p=>p.itemModel===undefined));
});
test('old text uses its original white, shadowed, transparent-background defaults without schema upgrade',()=>{
  const old=structuredClone(raw);old.version=2;old.parts.forEach(p=>delete p.textStyle);
  const m=validateModel(old);assert.equal(m.version,2);assert.ok(m.parts.every(p=>p.textStyle===undefined));assert.deepEqual(textStyle(m.parts[0]),TEXT_STYLE_DEFAULTS);
  assert.equal(validateTextStyle({color:'#ABCDEF'}).color,'#abcdef');assert.equal(validateTextStyle({}).backgroundOpacity,0);
});
test('wrong style types, foreign fields and out-of-range values fail instead of being lost',()=>{
  for(const style of ['wrong',[],{color:'red'},{color:1},{color:null},{opacity:-1},{opacity:256},{opacity:12.5},{backgroundOpacity:NaN},{backgroundColor:'#fff'},{shadow:'true'},{bold:1},{italic:null},{seeThrough:0},{lineWidth:0},{lineWidth:1001},{lineWidth:1.1},{alignment:'CENTER'},{unknown:true}])assert.throws(()=>validateTextStyle(style));
  const wrong=structuredClone(raw);Object.assign(wrong.parts[0],{type:'block'});delete wrong.parts[0].text;assert.throws(()=>validateModel(wrong));
});
test('opacity controls preserve endpoints and quantize browser percentages to unsigned bytes',()=>{
  assert.equal(opacityByte(0),0);assert.equal(opacityByte(100),255);assert.equal(opacityByte(50),128);assert.equal(opacityPercent(128),50);
  for(const n of [-1,101,NaN])assert.throws(()=>opacityByte(n));
  for(let n=0;n<=100;n++)assert.equal(opacityPercent(opacityByte(n)),n);
});
test('line wrapping retains explicit empty lines, respects code points and does not depend on opacity',()=>{
  const style={...TEXT_STYLE_DEFAULTS,lineWidth:10},measure=line=>[...line].length*10;
  const a=textLayout('ABCD\n\n😀XYZ',style,measure);assert.deepEqual(a.lines,['ABC','D','','😀XY','Z']);
  assert.deepEqual(textLayout('ABCD\n\n😀XYZ',{...style,opacity:0,backgroundOpacity:255},measure),a);
});
