import {Matrix4,Euler,Quaternion,Vector3} from 'three';
import {sampleLayers,trs,sampleFrameState} from './animation.js';
export function trsMatrix(value){return new Matrix4().compose(new Vector3(...value.position),new Quaternion().setFromEuler(new Euler(...value.rotation.map(n=>n*Math.PI/180),'XYZ')),new Vector3(...value.scale));}
function jointBase(pose, pivot) {
  const matrix = new Matrix4().makeTranslation(...pose.position).multiply(new Matrix4().makeTranslation(...pivot));
  const radians = Math.PI / 180;
  const rotation = new Euler(...pose.rotation.map(angle => angle * radians), 'XYZ');
  return matrix.multiply(new Matrix4().makeRotationFromEuler(rotation));
}
function finishMatrix(matrix, scale, pivot, swing) {
  const radians = Math.PI / 180;
  if (swing?.x) matrix.multiply(new Matrix4().makeRotationX(swing.x * radians));
  if (swing?.z) matrix.multiply(new Matrix4().makeRotationZ(swing.z * radians));
  return matrix.scale(new Vector3(...scale)).multiply(new Matrix4().makeTranslation(...pivot.map(value => -value)));
}
export function nodeMatrix(model, node, clips, time, wrap = true) {
  return nodeMatrices(model, clips, time, wrap)(node);
}

/** Frame-local matrix cache used by the preview and by its joint solver. */
export function nodeMatrices(model, clips, seconds, wrap, swingAt) {
  const groups = new Map((model.groups ?? []).map(group => [group.id, group]));
  const cache = new Map();
  const inverses = new Map();
  function colliderInverse(id) {
    if (!inverses.has(id)) inverses.set(id, matrixFor(groups.get(id)).clone().invert());
    return inverses.get(id);
  }
  function matrixFor(node) {
    if (cache.has(node.id)) return cache.get(node.id);
    const chain = new Map();
    for (let current = node; current && !cache.has(current.id); current = groups.get(current.group)) {
      if (chain.has(current.id)) throw Error('循环层级');
      chain.set(current.id, current);
    }
    for (const current of Array.from(chain.values()).reverse()) {
      if (!cache.has(current.id)) sampleNode(current);
    }
    return cache.get(node.id);
  }
  function sampleNode(node) {
    const parent = groups.get(node.group);
    const parentMatrix = parent ? cache.get(parent.id) : null;
    const pose = sampleLayers(node, clips, seconds, wrap);
    const pivot = node.pivot ?? [0, 0, 0];
    const base = jointBase(pose, pivot);
    if (parentMatrix) base.premultiply(parentMatrix);
    // Align local -Y with world down before adding swing and resolving contact.
    const gravity = node.physics?.gravity ?? 0;
    const drape = node.physics?.frontDrape;
    if (gravity || drape) {
      const e = base.elements;
      const x = Math.atan2(e[9], e[5]);
      const z = Math.atan2(-e[1], Math.hypot(e[5], e[9]));
      let weight = gravity;
      if (drape) {
        // Reduce inward pull only for the lock rotating over its shoulder.
        let root = parent, link = node;
        while (root && !root.look) { link = root; root = groups.get(root.group); }
        const gaze = root && cache.get(root.id).elements;
        weight += gaze ? drape * Math.max(0, Math.min(1, (gaze[9] - .4) / .32)) * Math.max(0, 1 - (Math.min(0, gaze[2] * Math.sign(link.position[0])) / .65) ** 2) : 0;
      }
      base.multiply(new Matrix4().makeRotationX(Math.min(1, weight) * x));
      base.multiply(new Matrix4().makeRotationZ(gravity * z));
    }
    let swing;
    if (node.physics && swingAt) {
      swing = swingAt(node, new Vector3().setFromMatrixPosition(base), base, pose.scale, pivot, colliderInverse);
    }
    const matrix = finishMatrix(base, pose.scale, pivot, swing);
    cache.set(node.id, matrix);
  }
  return matrixFor;
}
export function partMatrix(model,part,clips,time,wrap=true){return nodeMatrix(model,part,clips,time,wrap);}
export function ancestors(model,node){const result=[];let id=node.group;while(id){const g=model.groups?.find(g=>g.id===id);if(!g||result.some(a=>a.id===id))throw Error('无效层级');result.push(g);id=g.group;}return result;}
export function groupParts(model,ids,id){
  const members=[...(model.groups??[]),...model.parts].filter(p=>ids.includes(p.id));
  if(!members.length||members.length!==new Set(ids).size)throw Error('请选择有效元素或节点');
  // Identity group preserves every base pose and existing animation, without rebaking.
  model.groups??=[];model.groups.push({id,position:[0,0,0],rotation:[0,0,0],scale:[1,1,1]});
  members.filter(p=>!ancestors(model,p).some(a=>ids.includes(a.id))).forEach(p=>p.group=id);
}
export function moveToGroup(model,ids,groupId){
  if(groupId&&!model.groups?.some(g=>g.id===groupId))throw Error('目标组不存在');
  const members=[...(model.groups??[]),...model.parts].filter(p=>ids.includes(p.id));
  if(!members.length||members.length!==new Set(ids).size)throw Error('请选择有效元素或节点');
  for(const member of members)if(member.id===groupId||model.groups?.find(g=>g.id===groupId)&&ancestors(model,model.groups.find(g=>g.id===groupId)).some(g=>g.id===member.id))throw Error('不能移入自身或后代节点');
  const roots=members.filter(m=>!ancestors(model,m).some(a=>ids.includes(a.id)));
  for(const part of roots){if(groupId)part.group=groupId;else delete part.group;}
}
export function dissolveGroup(model,id){
  const group=model.groups?.find(g=>g.id===id);if(!group)return;
  if(group.collider||group.physics?.contact)throw Error('解组前请先移除碰撞设置');
  if(JSON.stringify(trs(group))!==JSON.stringify({position:[0,0,0],rotation:[0,0,0],scale:[1,1,1]})||Object.values(model.animations??{}).some(c=>c.tracks[id]))throw Error('组已有变换或动画；请先恢复组基础变换并删除组轨道，再解组，以免丢失动画');
  [...(model.groups??[]),...model.parts].forEach(p=>{if(p.group===id){if(group.group)p.group=group.group;else delete p.group;}});model.groups=model.groups.filter(g=>g.id!==id);
}

export function nodeVisible(model,node,clips,time,wrap=true){
 return [node,...ancestors(model,node)].every(target=>{if(target.tags?.includes('hidden'))return false;let visible=true;for(const clip of clips)if(clip?.tracks?.[target.id])visible=sampleFrameState(target,clip,time,wrap).visible;return visible;});
}
