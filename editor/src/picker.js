export function choose(title, items, accept) {
  const dialog = document.createElement('dialog');
  dialog.className = 'studio-picker';
  dialog.innerHTML = '<div class="trigger-dialog-header"><h2></h2><form method="dialog"><button>取消</button></form></div><input type="search" placeholder="搜索名称或注释" aria-label="搜索名称或注释"><div class="picker-results"></div>';
  dialog.querySelector('h2').textContent = title;
  const input = dialog.querySelector('input'), results = dialog.lastChild;
  function refresh() {
    const term = input.value.trim().toLowerCase();
    const fragment = document.createDocumentFragment();
    for (const {id, comment, label} of items) {
      if (![id, comment, label].some(v => v?.toLowerCase().includes(term))) continue;
      const button = document.createElement('button');
      button.textContent = label ?? id;
      if (comment) {
        const note = document.createElement('small');
        note.textContent = comment;
        button.append(note);
      }
      button.onclick = () => { dialog.close(); accept(id); };
      fragment.append(button);
    }
    results.replaceChildren(fragment);
    if (!results.childElementCount) results.textContent = '没有匹配项';
    results.scrollTop = 0;
  }
  input.oninput = refresh;
  input.onkeydown = e => {
    if (!e.isComposing && e.key === 'Enter') results.firstElementChild?.click();
  };
  dialog.onclose = () => dialog.remove();
  document.body.append(dialog);
  refresh();
  dialog.showModal();
  input.focus();
}
