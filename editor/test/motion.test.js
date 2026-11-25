import test from 'node:test';
import assert from 'node:assert/strict';
import {samplePart,sampleFrameState,sampleText,putFrame} from '../src/animation.js';
import {nodeVisible} from '../src/groups.js';
import {validateModel} from '../src/model.js';
const p={id:'label',type:'text',text:'A',position:[0,0,0],rotation:[0,0,0],scale:[1,1,1]};
const frame=(time,x,extra={})=>({time,position:[x,0,0],rotation:[0,0,x*90],scale:[1+x,1,1],...extra});
test('step holds TRS until exact next frame; frame override can restore linear motion',()=>{
 const clip={duration:2,loop:true,interpolation:'step',tracks:{label:[frame(0,0),frame(1,1,{interpolation:'linear'}),frame(2,0)]}};
 assert.deepEqual(samplePart(p,clip,.999).position,[0,0,0]);
 assert.deepEqual(samplePart(p,clip,1).position,[1,0,0]);
 assert.deepEqual(samplePart(p,clip,1.5).position,[.5,0,0]);
 assert.deepEqual(samplePart(p,clip,2).position,[0,0,0]);
});
test('visibility defaults to shown, persists sparse events, wraps and respects hidden ancestors',()=>{
 const group={...p,id:'root',type:undefined},child={...p,group:'root'};
 const clip={duration:2,loop:true,tracks:{root:[frame(.5,0,{visible:false}),frame(1,0),frame(1.5,0,{visible:true})],label:[frame(0,0,{visible:true})]}};
 const model={groups:[group]};
 assert.equal(nodeVisible(model,child,[clip],.49),true);
 assert.equal(nodeVisible(model,child,[clip],.5),false);
 assert.equal(nodeVisible(model,child,[clip],1.2),false);
 assert.equal(nodeVisible(model,child,[clip],1.5),true);
 assert.equal(sampleFrameState(group,clip,2).visible,true);
 assert.equal(nodeVisible(model,child,[],1),true);
});
test('step also holds text color and alpha while content changes on the event',()=>{
 const clip={duration:1,loop:false,interpolation:'step',tracks:{label:[frame(0,0,{text:'A',textStyle:{color:'#ff0000',opacity:255}}),frame(1,1,{text:'B',textStyle:{color:'#0000ff',opacity:0}})]}};
 const m=validateModel({version:5,name:'test',parts:[p],animations:{stop:clip}}),c=m.animations.stop;
 assert.equal(m.version,6);assert.equal(sampleText(m.parts[0],c,.9).textStyle.color,'#ff0000');
 assert.equal(sampleText(m.parts[0],c,.9).textStyle.opacity,255);
 assert.equal(sampleText(m.parts[0],c,1).text,'B');assert.equal(sampleText(m.parts[0],c,1).textStyle.opacity,0);
});
test('frame updates preserve visibility and transition and reject invalid payloads',()=>{
 const clip={duration:1,loop:false,tracks:{label:[frame(0,0,{visible:false,interpolation:'step'}),frame(1,1)]}};
 putFrame(clip,'label',0,p);assert.equal(clip.tracks.label[0].visible,false);assert.equal(clip.tracks.label[0].interpolation,'step');
 const input={version:5,name:'test',parts:[p],animations:{stop:clip}};
 assert.equal(validateModel(input).version,6);
 for(const extra of [{visible:'false'},{interpolation:'cubic'}])assert.throws(()=>validateModel({...input,animations:{stop:{...clip,tracks:{label:[frame(0,0,extra)]}}}}));
});
