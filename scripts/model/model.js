import {colorKey,keyColor} from './palette.js';
import {validateTextStyle} from './text-style.js';
import {vector,validateAnimations} from './animation.js';
import {commentFields,validateInfo,validateNodeTags} from './model-info.js';
import {validateActionMenu} from './action-menu.js';
import {validateAnimationGroups,validateEquipmentAppearance} from './model-triggers.js';
export const MATERIALS = {
  WHITE_CONCRETE: ['白色混凝土', '#d9dbe0'], ORANGE_CONCRETE: ['橙色混凝土', '#e76516'],
  MAGENTA_CONCRETE: ['品红色混凝土', '#ab32a5'], LIGHT_BLUE_CONCRETE: ['淡蓝色混凝土', '#2995c5'],
  YELLOW_CONCRETE: ['黄色混凝土', '#e9b32b'], LIME_CONCRETE: ['黄绿色混凝土', '#63a51c'],
  PINK_CONCRETE: ['粉红色混凝土', '#d5658e'], GRAY_CONCRETE: ['灰色混凝土', '#363a3e'],
  LIGHT_GRAY_CONCRETE: ['淡灰色混凝土', '#899082'], CYAN_CONCRETE: ['青色混凝土', '#15868c'],
  PURPLE_CONCRETE: ['紫色混凝土', '#65269b'], BLUE_CONCRETE: ['蓝色混凝土', '#30338b'],
  BROWN_CONCRETE: ['棕色混凝土', '#603c24'], GREEN_CONCRETE: ['绿色混凝土', '#485b24'],
  RED_CONCRETE: ['红色混凝土', '#a62823'], BLACK_CONCRETE: ['黑色混凝土', '#111519'],
  IRON_BLOCK: ['铁块', '#d3d8da'], GOLD_BLOCK: ['金块', '#f4d44c'],
  SEA_LANTERN: ['海晶灯', '#b0ded6'], GLASS: ['玻璃', '#bedee4'],
};
export const displayType=part=>part.type??(part.itemModel!=null?'item':'block');
export const BLOCK_TRANSFORM_LIMIT = 3.4028234663852886e38;
export const GROUP_PHYSICS_FIELDS = {
  frequency: {min: .5, max: 6, step: .1, initial: 2.5, label: '回弹频率（Hz）'},
  damping: {min: .2, max: 2, step: .05, initial: .7, label: '阻尼比'},
  response: {min: .1, max: 45, step: .1, initial: 4, label: '惯性响应'},
  maxAngle: {min: 1, max: 45, step: 1, initial: 15, label: '单轴最大摆角（°）'},
  frontDrape: {min: 0, max: 1, step: 'any', initial: 0, label: '抬头时前发下垂比例', optional: true},
  gravity: {min: 0, max: 1, step: 'any', initial: 0, label: '向下垂落比例', optional: true},
  fallResponse: {min: 0, max: 45, step: .1, initial: 0, label: '坠落上扬强度', optional: true},
};
export const GROUP_LOOK_FIELDS = {
  yawScale: {min: 0, max: 1, step: 'any', initial: 1, label: '水平跟随倍率'},
  pitchScale: {min: 0, max: 1, step: 'any', initial: 1, label: '俯仰跟随倍率'},
  maxYaw: {min: 0, max: 180, step: 'any', initial: 180, label: '水平上限（°）'},
  maxUp: {min: 0, max: 90, step: 'any', initial: 90, label: '抬头上限（°）'},
  maxDown: {min: 0, max: 90, step: 'any', initial: 90, label: '低头上限（°）'},
  lift: {min: 0, max: 4, step: 'any', initial: 0, label: '抬升补偿'},
};
export const CONTACT_FIELDS = {
  margin: {min: 0, max: 1, step: 'any', initial: .02, label: '碰撞留隙'},
  turnResponse: {min: 0, max: 45, step: 'any', initial: 5, label: '转身甩动强度'},
};

function validateGroupSettings(value, fields, setting) {
  if (value == null) return undefined;
  if (typeof value !== 'object' || Array.isArray(value)) throw Error(setting + '必须是对象');
  return Object.fromEntries(Object.entries(fields).filter(([key, spec]) => !spec.optional || value[key] !== undefined)
    .map(([key, {min, max, label}]) => {
    const number = value[key];
    if (!Number.isFinite(number) || number < min || number > max) throw Error(label + '需为 ' + min + '–' + max);
    return [key, number];
    }));
}

export function validateModel(value) {
  if (!value || !Number.isInteger(value.version) || value.version < 1 || value.version > 15) throw Error('只支持 version 为 1–15 的模型文件');
  const block = value.block;
  if (block != null && (typeof block !== 'object' || Array.isArray(block)
    || block.collision != null && typeof block.collision !== 'boolean'
    || block.movementBase != null && !['shulker','sulfur_cube'].includes(block.movementBase)
    || block.sulfurPhysics != null && (typeof block.sulfurPhysics !== 'boolean' || block.movementBase !== 'sulfur_cube')
    || block.breakTicks != null && (!Number.isInteger(block.breakTicks) || block.breakTicks < 0 || block.breakTicks > 12000)
    || block.blastResistance != null && (!Number.isFinite(block.blastResistance) || block.blastResistance < 0)
    || block.itemMaterial != null && (typeof block.itemMaterial !== 'string' || !/^[A-Z0-9_]+$/.test(block.itemMaterial))
    || block.itemModel != null && (typeof block.itemModel !== 'string' || !/^display_custom:[a-z0-9_-]+(?:\/[a-z0-9_-]+)*$/.test(block.itemModel)))) {
    throw Error('自定义方块的碰撞、挖掘、抗性或物品配置无效');
  }
  const positionLimit = block ? BLOCK_TRANSFORM_LIMIT : 32;
  const scaleLimit = block ? BLOCK_TRANSFORM_LIMIT : 16;
  const info=validateInfo(value.info);
  if (typeof value.name !== 'string' || !/^[a-z0-9_-]{1,48}$/.test(value.name)) throw Error('模型名需为 1–48 位小写字母、数字、下划线或短横线');
  if (!Array.isArray(value.parts) || value.parts.length < 1) throw Error('模型至少需要一个部件');
  const ids = new Set(),heldHands=new Set();
  const parts = value.parts.map(p => {
    if (!p || typeof p.id !== 'string' || !/^[a-zA-Z0-9_-]{1,48}$/.test(p.id) || ['__proto__','prototype','constructor'].includes(p.id) || ids.has(p.id)) throw Error('部件 ID 无效或重复');
    ids.add(p.id);
    const migratedModel=p.color!=null?colorKey(p.color):p.itemModel;
    const type=p.type??(migratedModel!=null?'item':'block'),material=p.material??'IRON_BLOCK';
    if(!['block','item','text'].includes(type))throw Error('部件类型必须为 block、item 或 text');
    if (!Object.hasOwn(MATERIALS, material)) throw Error(`编辑器暂不支持材质 ${material}，请使用内置材质列表`);
    if (p.itemModel != null && (typeof p.itemModel !== 'string' || !/^[a-z0-9_-]+:[a-z0-9_-]+(?:\/[a-z0-9_-]+)*$/.test(p.itemModel))) throw Error('自定义模型资源路径无效');
    const phase=p.phase??0;
    if (typeof phase !== 'number' || !Number.isFinite(phase) || Math.abs(phase) > 360) throw Error('动画相位需在 -360 至 360 之间');
    // Import 0.2 files once, then keep only the shared resource reference.
    const itemModel=migratedModel;
    if(itemModel!=null&&type!=='item')throw Error('只有物品部件可以设置模型资源引用');
    if(p.heldItem!=null){
      if(type!=='item'||itemModel!=null||!['left','right'].includes(p.heldItem)||heldHands.has(p.heldItem))
        throw Error('手持占位符需要物品类型，每只手最多一个，且不能设置 itemModel');
      heldHands.add(p.heldItem);
    }
    if(p.itemMaterial!=null&&(type!=='item'||typeof p.itemMaterial!=='string'||!/^[A-Z0-9_]+$/.test(p.itemMaterial)))throw Error('itemMaterial 需要有效的物品标识符');
    if(type==='text'){
      if(typeof p.text!=='string'||p.text.length>1024||p.text.split('\n').length>16)throw Error('文字需为不超过 1024 字符、16 行的字符串');
    }else if(p.text!=null)throw Error('text 字段只能用于文字部件');
    const textStyle=validateTextStyle(p.textStyle);if(textStyle&&type!=='text')throw Error('textStyle 只能用于文字部件');
    if(itemModel?.startsWith('display_custom:colors/')&&!keyColor(itemModel))throw Error('颜色资源不存在，请使用颜色选择器或 16 色命名别名');
    const tags=validateNodeTags(p.tags);
    if (p.emissive != null && typeof p.emissive !== 'boolean') throw Error('部件自发光属性 emissive 必须是布尔值');
    return {...commentFields(p.comment),id:p.id, material,...(tags?{tags}:{}), position:vector(p.position,-positionLimit,positionLimit,'位置'), rotation:vector(p.rotation,-360,360,'旋转'), scale:vector(p.scale,.01,scaleLimit,'尺寸'), swing:vector(p.swing??[0,0,0],-180,180,'摆动幅度'), phase,
      ...(p.group!=null?{group:p.group}:{}),...(p.type!=null?{type}:{}),...(itemModel != null ? {itemModel}:{} ),...(p.emissive?{emissive:true}:{}),
      ...(p.itemMaterial!=null?{itemMaterial:p.itemMaterial}:{}),...(type==='text'?{text:p.text}:{}),...(textStyle?{textStyle}:{}),...(p.heldItem?{heldItem:p.heldItem}:{})};
  });
  if(value.groups!=null&&!Array.isArray(value.groups))throw Error('元素组必须为数组');
  const groups=(value.groups??[]).map(g=>{
    if(!g||typeof g.id!=='string'||!/^[a-zA-Z0-9_-]{1,48}$/.test(g.id)||['__proto__','prototype','constructor'].includes(g.id)||ids.has(g.id))throw Error('组 ID 无效或与元素重复');
    ids.add(g.id);if(g.kind!=null&&!['group','bone'].includes(g.kind))throw Error('节点类型需为 group 或 bone');
    if(g.length!=null&&(!Number.isFinite(g.length)||g.length<.01||g.length>32))throw Error('骨骼长度需为 0.01–32');
    const tags=validateNodeTags(g.tags);
    const physics = validateGroupSettings(g.physics, GROUP_PHYSICS_FIELDS, '组的物理设置');
    const look = validateGroupSettings(g.look, GROUP_LOOK_FIELDS, '组的独立视角设置');
    const collider = g.collider == null ? undefined : {
      center: vector(g.collider.center, -32, 32, '碰撞盒中心'),
      size: vector(g.collider.size, .01, 32, '碰撞盒尺寸'),
    };
    const rawContact = g.physics?.contact;
    if (rawContact != null) {
      const contact = validateGroupSettings(rawContact, CONTACT_FIELDS, '骨骼碰撞设置');
      const {targets, points} = rawContact;
      if (!Array.isArray(targets) || !targets.length || new Set(targets).size !== targets.length
        || targets.some(id => typeof id !== 'string') || !Array.isArray(points) || !points.length)
        throw Error('骨骼碰撞至少需要一个碰撞盒和一个探测点，碰撞盒不能重复');
      physics.contact = {...contact, targets: [...targets], points: points.map(point => vector(point, -32, 32, '骨骼探测点'))};
    }
    return {...commentFields(g.comment),...(tags?{tags}:{}),...(physics?{physics}:{}),...(look?{look}:{}),...(collider?{collider}:{}),...(g.group!=null?{group:g.group}:{}),...(g.pivot?{pivot:vector(g.pivot,-positionLimit,positionLimit,'支点')}:{}),...(g.kind?{kind:g.kind}:{}),...(g.length!=null?{length:g.length}:{}),id:g.id,position:vector(g.position,-positionLimit,positionLimit,'组位置'),rotation:vector(g.rotation,-360,360,'组旋转'),scale:vector(g.scale,.01,scaleLimit,'组尺寸')};
  });
  const groupById = new Map(groups.map(g => [g.id, g]));
  const checkedGroups = new Set();
  for (const group of groups) {
    const chain = new Set();
    for (let id = group.id; id != null && !checkedGroups.has(id);) {
      if (chain.has(id)) throw Error('组或骨骼不能循环嵌套');
      chain.add(id);
      const ancestor = groupById.get(id);
      if (!ancestor) throw Error('父组不存在');
      id = ancestor.group;
    }
    for (const id of chain) checkedGroups.add(id);
  }
  for (const group of groups) {
    if (group.collider) {
      for (let node = group; node; node = groupById.get(node.group))
        if (node.physics) throw Error('碰撞盒需设置在没有摆动物理的分支上');
    }
    if (group.physics?.contact?.targets.some(id => !groupById.get(id)?.collider))
      throw Error('骨骼碰撞引用了没有碰撞盒的组');
  }
  for(const p of parts)if(p.group!=null&&!groupById.has(p.group))throw Error('元素引用不存在的组');
  const animations=validateAnimations(value.animations,[...parts,...groups],{positionLimit,scaleLimit});
  const equipmentAppearance = validateEquipmentAppearance(value.equipmentAppearance, ids, heldHands);
  const animationGroups = validateAnimationGroups(value.animationGroups, animations);
  const playableAnimations = {...animations,...animationGroups};
  if (block?.interactAnimation != null && (typeof block.interactAnimation !== 'string'
    || !Object.hasOwn(playableAnimations, block.interactAnimation))) throw Error('自定义方块的交互动画不存在');
  const actionMenu = validateActionMenu(value.actionMenu, [...parts, ...groups], playableAnimations);
  let playback;
  if(value.playback!=null){
    const names=value.playback.animations;
    if(!Array.isArray(names)||new Set(names).size!==names.length||names.some(n=>!Object.hasOwn(animations??{},n)))throw Error('播放列表引用无效或重复动画');
    playback={animations:[...names]};
  }
  const extended=groups.length||parts.some(p=>p.group!=null)||playback||Object.values(animations??{}).some(c=>c.sounds?.length);
  const modern=groups.some(g=>g.group||g.pivot||g.kind||g.length!=null)||Object.values(animations??{}).some(c=>Object.values(c.tracks).some(fs=>fs.some(f=>f.text!=null||f.textStyle)));
  const motion=Object.values(animations??{}).some(c=>c.interpolation||Object.values(c.tracks).some(fs=>fs.some(f=>f.visible!=null||f.interpolation)));
  const tagged=info||[...parts,...groups,...Object.values(animations??{})].some(p=>p.tags);
  const itemBinding=heldHands.size||Object.values(animations??{}).some(clip=>clip.itemUse);
  const parallel=Object.values(animations??{}).some(clip=>clip.parallel!=null||clip.itemUse?.timing||clip.tags?.includes('hurt'));
  const hidden=[...parts,...groups].some(node=>node.tags?.includes('hidden'));
  const formatVersion = hidden || block?.movementBase || groups.some(group=>group.look || group.collider || group.physics?.contact) ? 15 : equipmentAppearance || animationGroups ? 14 : block ? 13 : actionMenu ? 12 : parts.some(part=>part.emissive) ? 11 : groups.some(group=>group.physics) ? 10
    : parallel ? 9 : itemBinding ? 8 : tagged ? 7 : motion ? 6 : modern ? 5 : parts.some(p=>p.textStyle) ? 4
    : extended ? 3 : parts.some(p=>p.type!=null||p.itemMaterial!=null||p.text!=null) ? 2 : 1;
  const version = Math.max(value.version, formatVersion);
  return {version, name:value.name,...(info?{info}:{}), parts,...(groups.length?{groups}:{}),...(animations&&Object.keys(animations).length?{animations}:{}),...(playback?{playback}:{}),...(actionMenu?{actionMenu}:{}),...(block?{block:structuredClone(block)}:{}),...(equipmentAppearance?{equipmentAppearance}:{}),...(animationGroups?{animationGroups}:{})};
}

export function pose(part, seconds, playing) {
  const wave = playing ? Math.sin(seconds * Math.PI * 2 * .8 + part.phase * Math.PI / 180) : 0;
  const bob = playing ? Math.sin(seconds * Math.PI * 2 * .8) * .03 : 0;
  return {
    position:part.position.map((n,i) => n + (i === 1 ? bob : 0)),
    rotation:part.rotation.map((n,i) => (n + wave * part.swing[i]) * Math.PI / 180),
    scale:[...part.scale],
  };
}
