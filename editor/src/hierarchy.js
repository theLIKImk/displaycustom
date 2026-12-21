export function hierarchyNodes(model, collapsed = [], query = '') {
  const children = new Map(), closed = new Set(collapsed), rows = [];
  const term = query.trim().toLowerCase();
  for (const node of [...(model.groups ?? []), ...model.parts]) {
    const parent = node.group ?? '';
    if (!children.has(parent)) children.set(parent, []);
    children.get(parent).push(node);
  }
  function visit(parent, depth) {
    for (const node of children.get(parent) ?? []) {
      const branch = children.has(node.id);
      const expanded = !!term || !closed.has(node.id);
      if (!term || node.id.toLowerCase().includes(term) || node.comment?.toLowerCase().includes(term)) {
        rows.push({node, depth, branch, expanded});
      }
      if (branch && expanded) visit(node.id, depth + 1);
    }
  }
  visit('', 0);
  return rows;
}
