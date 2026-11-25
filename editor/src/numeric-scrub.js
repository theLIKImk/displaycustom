export function scrubValue(start,pixels,step,min,max,{shiftKey=false,ctrlKey=false}={}){
  const factor=shiftKey?.1:ctrlKey?10:1;return +Math.max(min,Math.min(max,start+pixels*step/6*factor)).toFixed(6);
}
export function bindNumericScrub({grip,input,onStart,onPreview,onCommit,onCancel}){
  let active=null;
  grip.addEventListener('click',e=>e.preventDefault());
  const finish=cancel=>{if(!active)return;const state=active;active=null;grip.classList.remove('scrubbing');if(grip.hasPointerCapture(state.id))grip.releasePointerCapture(state.id);if(cancel||!state.moved)onCancel();else {onCommit();grip.focus({preventScroll:true});}};
  grip.addEventListener('pointerdown',e=>{if(e.button!==0||input.disabled)return;e.preventDefault();input.focus();active={id:e.pointerId,x:e.clientX,value:Number(input.value),moved:false};onStart();grip.setPointerCapture(e.pointerId);grip.classList.add('scrubbing');});
  grip.addEventListener('pointermove',e=>{if(!active||e.pointerId!==active.id)return;const delta=e.clientX-active.x;if(Math.abs(delta)<2&&!active.moved)return;active.moved=true;const value=scrubValue(active.value,delta,Number(input.step)||1,Number(input.min),Number(input.max),e);input.value=value;if(onPreview(value)===false)finish(true);});
  grip.addEventListener('pointerup',e=>{if(active?.id===e.pointerId)finish(false);});
  grip.addEventListener('pointercancel',()=>finish(true));grip.addEventListener('lostpointercapture',()=>finish(true));
  document.addEventListener('keydown',e=>{if(active&&e.key==='Escape'){e.preventDefault();finish(true);}});
  input.addEventListener('wheel',e=>{if(input.disabled||document.activeElement!==input||active||e.deltaY===0)return;e.preventDefault();onStart();const value=scrubValue(Number(input.value),e.deltaY<0?6:-6,Number(input.step)||1,Number(input.min),Number(input.max),e);input.value=value;if(onPreview(value)===false)onCancel();else onCommit();},{passive:false});
}
