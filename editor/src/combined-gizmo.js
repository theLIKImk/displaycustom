import {frameQueue} from './frame-queue.js';
import {Object3D,Raycaster,Vector2} from 'three';
import {TransformControls} from 'three/addons/controls/TransformControls.js';
// One pointer owner prevents overlapping tools from starting competing drags.
export function createCombinedGizmo(camera,canvas,scene,{start,change,end,cancel}){
 const tools=['translate','rotate','scale'].map((mode,i)=>{
  const control=new TransformControls(camera,canvas);control.disconnect();control.setMode(mode);control.setSpace(mode==='scale'?'local':'world');
  control.setTranslationSnap(.05);control.setRotationSnap(Math.PI/180);control.setScaleSnap(.05);control.setSize([1.25,1.8,.6][i]);
  const proxy=new Object3D();scene.add(proxy,control.getHelper());return {mode,control,proxy};
 });
 let active=null;const ray=new Raycaster();canvas.style.touchAction='none';
 const pointer=e=>{const r=canvas.getBoundingClientRect();return {x:(e.clientX-r.left)/r.width*2-1,y:1-(e.clientY-r.top)/r.height*2,button:e.button};};
 const choose=e=>{
  ray.setFromCamera(new Vector2(pointer(e).x,pointer(e).y),camera);let winner=null;
  for(const t of tools)t.control.axis=null;
  for(const t of [...tools].sort((a,b)=>['scale','translate','rotate'].indexOf(a.mode)-['scale','translate','rotate'].indexOf(b.mode))){if(!t.control.object)continue;t.control.getHelper().updateMatrixWorld(true);
   // Three.js r182 exposes picker geometry through its helper's gizmo child.
   const picker=t.control.getHelper().children[0].picker[t.mode];
   const hit=ray.intersectObject(picker,true).find(h=>h.object.visible);
   if(hit){winner=t;break;}
  }
  winner?.control.pointerHover(pointer(e));return winner;
 };
 const motion=frameQueue(e=>{
   if(active)active.control.pointerMove(pointer(e));
   else choose(e);
 });
 canvas.addEventListener('pointerdown',e=>{motion.cancel();if(e.button!==0||active||e.altKey)return;const t=choose(e);if(!t)return;e.preventDefault();e.stopImmediatePropagation();document.activeElement?.blur();active=t;canvas.setPointerCapture(e.pointerId);start(t);t.control.pointerDown(pointer(e));if(!t.control.dragging){active=null;cancel(t);}},true);
 canvas.addEventListener('pointermove',e=>{if(active){e.preventDefault();e.stopImmediatePropagation();}motion.push(e);},true);
 canvas.addEventListener('pointerup',e=>{if(!active)return;motion.flush();const t=active;t.control.pointerUp(pointer(e));active=null;end(t);},true);
 for(const t of tools)t.control.addEventListener('objectChange',()=>{if(active===t)change(t);});
 const abort=()=>{motion.cancel();if(!active)return;const t=active;active=null;t.control.reset();t.control.dragging=false;t.control.axis=null;cancel(t);};
 canvas.addEventListener('pointercancel',abort,true);document.addEventListener('keydown',e=>{if(e.key==='Escape'&&active){e.preventDefault();abort();}});
 return {tools,get dragging(){return !!active;},hits(e){return !!choose(e);}};
}
