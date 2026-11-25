export function bindHierarchyDrag(handle,{start,drop,disabled}){
  let drag=null;
  const clean=()=>{if(!drag)return;drag.ghost.remove();document.querySelectorAll('.group-drop-target').forEach(n=>n.classList.remove('group-drop-target'));drag=null;window.removeEventListener('keydown',escape);};
  const escape=e=>{if(e.key==='Escape'&&drag){e.preventDefault();clean();}};
  handle.onclick=e=>e.stopPropagation();
  handle.onpointerdown=e=>{
    if(e.button!==0||disabled())return;e.preventDefault();e.stopPropagation();document.activeElement?.blur();
    const ids=start();if(!ids?.length)return;
    const ghost=document.createElement('div');ghost.className='hierarchy-ghost';ghost.textContent=`拖动 ${ids.length} 个元素到组、其他元素或「移出组」区域`;document.body.append(ghost);
    drag={ids,ghost,x:e.clientX,y:e.clientY,moved:false,target:null};handle.setPointerCapture(e.pointerId);window.addEventListener('keydown',escape);
  };
  handle.onpointermove=e=>{
    if(!drag)return;drag.moved ||=Math.hypot(e.clientX-drag.x,e.clientY-drag.y)>4;
    drag.ghost.style.left=e.clientX+12+'px';drag.ghost.style.top=e.clientY+12+'px';
    document.querySelectorAll('.group-drop-target').forEach(n=>n.classList.remove('group-drop-target'));
    const node=document.elementFromPoint(e.clientX,e.clientY)?.closest('[data-part-id],#ungroup-drop');
    drag.target=node?.id==='ungroup-drop'?'':node?.dataset.partId??null;node?.classList.add('group-drop-target');
    const list=document.getElementById('parts'),rect=list.getBoundingClientRect();if(e.clientY<rect.top+20)list.scrollTop-=12;else if(e.clientY>rect.bottom-20)list.scrollTop+=12;
  };
  handle.onpointerup=()=>{if(!drag)return;const {ids,target,moved}=drag;clean();if(moved&&target!==null)drop(ids,target);};
  handle.onpointercancel=handle.onlostpointercapture=clean;
}
