import {Vector3,Quaternion,Euler} from 'three';
import {nodeMatrix,ancestors} from './groups.js';
import {editPose} from './editing.js';
import {putFrame} from './animation.js';
export function solveIK(model,id,target,chainLength=2,options={mode:'base',clipName:'',time:0}){
 const end=model.groups?.find(g=>g.id===id&&g.kind==='bone');if(!end)throw Error('请选择末端骨骼');
 if(!Array.isArray(target)||target.length!==3||target.some(n=>!Number.isFinite(n)||Math.abs(n)>64)||!Number.isInteger(chainLength)||chainLength<1||chainLength>16)throw Error('IK 目标或链长度无效');
 const chain=[end,...ancestors(model,end)].filter(g=>g.kind==='bone').slice(0,chainLength),clips=options.mode==='keyframe'?[model.animations[options.clipName]]:[],goal=new Vector3(...target);
 for(const node of [end,...ancestors(model,end)]){const scale=editPose(model,node.id,options.clipName,options.time,options.mode).scale;if(Math.max(...scale)-Math.min(...scale)>1e-5)throw Error('IK 链及其父级需要等比缩放；可在解算后拉伸部件');}
 const tip=()=>new Vector3(...(end.pivot??[0,0,0])).add(new Vector3(0,end.length??1,0)).applyMatrix4(nodeMatrix(model,end,clips,options.time,false));
 let iterations=0;
 for(;iterations<48&&tip().distanceTo(goal)>.001;iterations++)for(const bone of chain){
  const matrix=nodeMatrix(model,bone,clips,options.time,false),joint=new Vector3(...(bone.pivot??[0,0,0])).applyMatrix4(matrix),a=tip().sub(joint),b=goal.clone().sub(joint);
  if(a.lengthSq()<1e-10||b.lengthSq()<1e-10)continue;
  const delta=new Quaternion().setFromUnitVectors(a.normalize(),b.normalize()),parent=model.groups.find(g=>g.id===bone.group),parentQ=parent?new Quaternion().setFromRotationMatrix(nodeMatrix(model,parent,clips,options.time,false).extractRotation(nodeMatrix(model,parent,clips,options.time,false))):new Quaternion();
  const pose=editPose(model,bone.id,options.clipName,options.time,options.mode),q=new Quaternion().setFromEuler(new Euler(...pose.rotation.map(n=>n*Math.PI/180),'XYZ'));
  q.premultiply(parentQ.clone().invert().multiply(delta).multiply(parentQ));const e=new Euler().setFromQuaternion(q,'XYZ');pose.rotation=[e.x,e.y,e.z].map(n=>n*180/Math.PI);
  if(options.mode==='keyframe')putFrame(model.animations[options.clipName],bone.id,options.time,pose);else bone.rotation=pose.rotation;
 }
 return {iterations,error:tip().distanceTo(goal),chain:chain.map(g=>g.id)};
}
