import {Matrix3,Matrix4,Quaternion,Euler,Vector3} from 'three';
import {trs,samplePart,putFrame} from './animation.js';
import {trsMatrix,nodeMatrix,ancestors} from './groups.js';
import {colorKey} from './palette.js';
import {BLOCK_TRANSFORM_LIMIT} from './model.js';

export function editPose(model,id,clipName,time,mode){
  const target=[...(model.groups??[]),...model.parts].find(p=>p.id===id);
  if(!target)throw Error('元素不存在');
  return mode==='keyframe'&&model.animations?.[clipName]?samplePart(target,model.animations[clipName],time,false):trs(target);
}
export function setCoordinate(model,id,key,index,value,{clipName,time,mode}){
  const target=[...(model.groups??[]),...model.parts].find(p=>p.id===id);
  if(mode==='keyframe'&&key!=='swing'){
    const clip=model.animations?.[clipName];if(!clip)throw Error('请先选择动画');
    const pose=editPose(model,id,clipName,time,mode);pose[key][index]=value;putFrame(clip,id,time,pose);
  }else target[key][index]=value;
}
export function resizeClip(clip,duration){
  if(!Number.isFinite(duration)||duration<.1||duration>120)throw Error('时长需为 0.1–120 秒');
  const last=Math.max(0,...Object.values(clip.tracks).flatMap(frames=>frames.map(f=>f.time)),...(clip.sounds??[]).map(s=>s.time));
  if(duration<last)throw Error(`不能短于最后一个关键帧或声音（${last.toFixed(3)} 秒）；请先移动或删除尾部内容`);
  clip.duration=duration;
}
export function applyCubeColor(part,hex){
  if(part.type==='text'||part.text!=null)throw Error('文字不支持立方体颜色');
  part.type='item';part.itemMaterial='PAPER';part.itemModel=colorKey(hex);
}
export function rootSelection(model,ids){
  const selected=new Set(ids);
  return [...(model.groups??[]),...model.parts].filter(t=>selected.has(t.id)&&!ancestors(model,t).some(g=>selected.has(g.id)));
}
export function translateSelection(model,ids,delta,options){
  for(const target of rootSelection(model,ids)){
    let offset=new Vector3(...delta);
    if(target.group){
      const parent=model.groups.find(g=>g.id===target.group),clips=options.mode==='keyframe'?[model.animations[options.clipName]]:[];
      offset.applyMatrix3(new Matrix3().setFromMatrix4(nodeMatrix(model,parent,clips,options.time,false).invert()));
    }
    const pose=editPose(model,target.id,options.clipName,options.time,options.mode);
    const position=pose.position.map((n,i)=>Math.round((n+offset.getComponent(i))*1e6)/1e6);
    const limit = model.block ? BLOCK_TRANSFORM_LIMIT : 32;
    if(position.some(n=>!Number.isFinite(n)||Math.abs(n)>limit))throw Error('移动后局部位置超出支持范围');
    if(options.mode==='keyframe')putFrame(model.animations[options.clipName],target.id,options.time,{...pose,position});
    else target.position=position;
  }
}
export function selectIds(current,id,ordered,{toggle=false,range=false,anchor=id}={}){
  if(range){const a=ordered.indexOf(anchor),b=ordered.indexOf(id);if(a>=0&&b>=0)return new Set([...current,...ordered.slice(Math.min(a,b),Math.max(a,b)+1)]);}
  if(!toggle)return new Set([id]);
  const next=new Set(current);if(next.has(id))next.delete(id);else next.add(id);return next;
}
export const timePixels=(seconds,pixelsPerSecond)=>seconds*pixelsPerSecond;

export function scaleSelection(model,ids,factors,options){
 for(const target of rootSelection(model,ids)){
  const value=editPose(model,target.id,options.clipName,options.time,options.mode);value.scale=value.scale.map((n,i)=>n*factors[i]);
  const limit = model.block ? BLOCK_TRANSFORM_LIMIT : 16;
  if(value.scale.some(n=>!Number.isFinite(n)||n<.01||n>limit))throw Error('缩放超出支持范围');
  if(options.mode==='keyframe')putFrame(model.animations[options.clipName],target.id,options.time,value);else target.scale=value.scale;
 }
}

export function nearestEuler(quaternion,reference){
 const e=new Euler().setFromQuaternion(quaternion,'XYZ'),v=[e.x,e.y,e.z].map(n=>n*180/Math.PI);
 const candidates=[v,[v[0]+180,180-v[1],v[2]+180]].map(a=>a.map((n,i)=>n+360*Math.round((reference[i]-n)/360)));
 const result=candidates.sort((a,b)=>a.reduce((s,n,i)=>s+(n-reference[i])**2,0)-b.reduce((s,n,i)=>s+(n-reference[i])**2,0))[0];
 return result.map(n=>{while(n>360.000001)n-=360;while(n< -360.000001)n+=360;return Math.abs(n)<1e-8?0:Math.round(n*1e6)/1e6;});
}
export function rotateSelection(model,ids,delta,pivot,options){
 const clips=options.mode==='keyframe'?[model.animations[options.clipName]]:[],roots=rootSelection(model,ids);
 for(const target of roots){
  const value=editPose(model,target.id,options.clipName,options.time,options.mode),parent=model.groups?.find(g=>g.id===target.group),parentMatrix=parent?nodeMatrix(model,parent,clips,options.time,false):new Matrix4();
  const axes=[0,1,2].map(i=>new Vector3().setFromMatrixColumn(parentMatrix,i)),lengths=axes.map(a=>a.length());if(Math.max(...lengths)-Math.min(...lengths)>1e-5||axes.some((a,i)=>axes.some((b,j)=>i!==j&&Math.abs(a.dot(b))>1e-5)))throw Error('世界旋转手柄要求父级等比缩放；可在属性面板设置局部旋转');
  const parentQ=new Quaternion().setFromRotationMatrix(new Matrix4().extractRotation(parentMatrix));
  const localDelta=parentQ.clone().invert().multiply(delta).multiply(parentQ),q=new Quaternion().setFromEuler(new Euler(...value.rotation.map(n=>n*Math.PI/180),'XYZ')).premultiply(localDelta);
  const ref=options.referenceModel?editPose(options.referenceModel,target.id,options.clipName,options.time,options.mode).rotation:value.rotation;
  value.rotation=nearestEuler(q,ref);
  if(roots.length>1){const joint=new Vector3(...value.position).add(new Vector3(...(target.pivot??[0,0,0]))).applyMatrix4(parentMatrix);joint.sub(pivot).applyQuaternion(delta).add(pivot).applyMatrix4(parentMatrix.clone().invert()).sub(new Vector3(...(target.pivot??[0,0,0])));value.position=joint.toArray();}
  if(options.mode==='keyframe')putFrame(model.animations[options.clipName],target.id,options.time,value);else {target.rotation=value.rotation;target.position=value.position;}
 }
}
