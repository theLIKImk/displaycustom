export function setupPanels(){
 const root=document.documentElement,settings={sidebar:230,inspector:280,timeline:220};try{Object.assign(settings,JSON.parse(localStorage.getItem('dc-panel-sizes')??'{}'));}catch{}
 const apply=()=>{root.style.setProperty('--sidebar-width',Math.max(160,Math.min(480,settings.sidebar))+'px');root.style.setProperty('--inspector-width',Math.max(220,Math.min(520,settings.inspector))+'px');root.style.setProperty('--timeline-height',Math.max(90,Math.min(700,settings.timeline))+'px');};apply();
 for(const [key,id,sign,min,max] of [['sidebar','resize-sidebar',1,160,480],['inspector','resize-inspector',-1,220,520],['timeline','resize-timeline',-1,90,700]]){
  const handle=document.getElementById(id);let start=null;
  handle.onpointerdown=e=>{if(e.button!==0)return;e.preventDefault();start={at:key==='timeline'?e.clientY:e.clientX,value:settings[key]};handle.setPointerCapture(e.pointerId);};
  handle.onpointermove=e=>{if(!start)return;settings[key]=Math.max(min,Math.min(max,start.value+((key==='timeline'?e.clientY:e.clientX)-start.at)*sign));apply();};
  const finish=()=>{if(!start)return;start=null;localStorage.setItem('dc-panel-sizes',JSON.stringify(settings));};handle.onpointerup=finish;handle.onpointercancel=()=>{if(start){settings[key]=start.value;apply();start=null;}};
  handle.onkeydown=e=>{if(!['ArrowLeft','ArrowRight','ArrowUp','ArrowDown'].includes(e.key))return;e.preventDefault();settings[key]=Math.max(min,Math.min(max,settings[key]+(['ArrowRight','ArrowDown'].includes(e.key)?10:-10)*sign));apply();localStorage.setItem('dc-panel-sizes',JSON.stringify(settings));};
 }
}
