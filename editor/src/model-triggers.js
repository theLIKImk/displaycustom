import { isHurt, itemSelector } from './animation.js';

const object = value => value && typeof value === 'object' && !Array.isArray(value);
const hands = ['left', 'right'];
const slots = [...hands, 'head', 'chest', 'legs', 'feet'];

export function validateEquipmentAppearance(rules, ids, heldHands) {
  if (rules == null) return undefined;
  const known = idsToCheck => idsToCheck == null || Array.isArray(idsToCheck) && idsToCheck.every(id => ids.has(id));
  const validVisual = (item, slot) => item == null || heldHands.has(slot) && object(item)
    && typeof item.material === 'string' && /^[A-Z0-9_]+$/.test(item.material)
    && (item.itemModel == null || typeof item.itemModel === 'string' && /^[a-z0-9_.-]+:[a-z0-9_./-]+$/.test(item.itemModel));
  if (!Array.isArray(rules) || rules.length > 64 || rules.some(rule => !object(rule) || !slots.includes(rule.slot)
    || rule.state != null && rule.state !== 'equipped' && (rule.state !== 'using' || !hands.includes(rule.slot))
    || !Array.isArray(rule.items) || !rule.items.length || rule.items.length > 64 || !rule.items.every(itemSelector)
    || !known(rule.show) || !known(rule.hide) || !validVisual(rule.item, rule.slot)
    || rule.item == null && !rule.show?.length && !rule.hide?.length)) {
    throw Error('装备外观的槽位、物品条件、替换物品或显隐目标无效');
  }
  return structuredClone(rules);
}

export function validateAnimationGroups(groups, clips) {
  if (groups == null) return undefined;
  const fail = () => { throw Error('动画组的 ID、播放方式、触发动画或成员无效'); };
  if (!object(groups) || Object.keys(groups).length > 64) fail();
  const hasClip = name => typeof name === 'string' && Object.hasOwn(clips ?? {}, name);
  const triggers = new Set();
  for (const [id, group] of Object.entries(groups)) {
    if (!/^[a-z][a-z0-9_-]{0,47}$/.test(id) || ['constructor', 'prototype'].includes(id)
      || !object(group) || !['random', 'sequence'].includes(group.mode)
      || !Array.isArray(group.animations) || !group.animations.length || group.animations.length > 64
      || !group.animations.every(hasClip)
      || hasClip(id) && group.trigger !== id) fail();
    const {trigger} = group;
    if (trigger == null) continue;
    if (!hasClip(trigger) || triggers.has(trigger) || Object.hasOwn(groups, trigger) && trigger !== id
      || isHurt(clips[trigger]) && group.animations.some(name => clips[name].loop)) fail();
    triggers.add(trigger);
  }
  return structuredClone(groups);
}
