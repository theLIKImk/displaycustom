const validKey = /^[a-z0-9_.-]+:[a-z0-9_./-]+$/;
const object = value => value && typeof value === 'object' && !Array.isArray(value);
const optionalBoolean = value => value == null || typeof value === 'boolean';
const validText = value => object(value) && typeof value.text === 'string' && value.text.length <= 256
  && (value.color == null || typeof value.color === 'string' && /^#[0-9a-f]{6}$/i.test(value.color))
  && ['bold', 'italic', 'underlined', 'strikethrough'].every(key => optionalBoolean(value[key]));
const validLines = value => value == null || Array.isArray(value) && value.length <= 12 && value.every(validText);

export function validateActionMenu(menu, targets, animations) {
  if (menu == null) return undefined;
  const fail = () => { throw Error('动作菜单的文本、选项、事件或模型引用无效'); };
  const ids = new Set(targets.map(node => node.id));
  const hasClip = name => typeof name === 'string' && Object.hasOwn(animations ?? {}, name);
  const knownTargets = list => list == null || Array.isArray(list) && list.every(id => ids.has(id))
    && new Set(list).size === list.length;
  if (!object(menu) || !validText(menu.title) || !validLines(menu.description) || !knownTargets(menu.initiallyHidden)
    || menu.mode != null && !['chest', 'dialog'].includes(menu.mode)
    || menu.pageSize != null && (!Number.isInteger(menu.pageSize) || menu.pageSize < 1 || menu.pageSize > 45)) fail();

  function checkEvent(event) {
    if (!object(event)) fail();
    switch (event.type) {
      case 'play':
        if (!hasClip(event.animation) || event.speed != null
          && (!Number.isFinite(event.speed) || event.speed < .05 || event.speed > 20)) fail();
        break;
      case 'stop':
        break;
      case 'show': case 'hide': case 'toggle':
        if (event.target != null && !ids.has(event.target)) fail();
        break;
      case 'outfit':
        if (!knownTargets(event.show) || !knownTargets(event.hide) || !(event.show?.length || event.hide?.length)) fail();
        break;
      default:
        fail();
    }
  }

  let count = 0;
  function checkEntries(entries, depth) {
    if (!Array.isArray(entries) || !entries.length || depth > 8) fail();
    for (const entry of entries) {
      if (++count > 256 || !object(entry) || !validText(entry.label) || !validLines(entry.description)
        || !validLines(entry.activeDescription) || entry.activeLabel != null && !validText(entry.activeLabel)
        || (entry.entries == null) === (entry.events == null)) fail();
      const {when, icon} = entry;
      if (when != null) {
        if (!object(when) || when.animation == null && when.visible == null && when.modelVisible == null
          || when.animation != null && !hasClip(when.animation) || when.visible != null && !ids.has(when.visible)
          || !optionalBoolean(when.modelVisible)) fail();
      } else if (entry.activeLabel != null || entry.activeDescription != null) fail();
      if (icon != null) {
        if (!object(icon) || typeof icon.material !== 'string' || !/^[A-Z0-9_]+$/.test(icon.material)
          || !optionalBoolean(icon.glint)) fail();
        for (const key of ['itemModel', 'sprite', 'atlas']) {
          const value = icon[key];
          if (value != null && (typeof value !== 'string' || value.length > 128 || !validKey.test(value))) fail();
        }
      }
      if (entry.entries != null) checkEntries(entry.entries, depth + 1);
      else {
        if (!Array.isArray(entry.events) || !entry.events.length || entry.events.length > 12) fail();
        entry.events.forEach(checkEvent);
      }
    }
  }
  checkEntries(menu.entries, 1);
  return structuredClone(menu);
}
