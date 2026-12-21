import {displayTime,secondsTime,timeLabel} from './time-units.js';
import {moveFrame,putFrame,trs} from './animation.js';
import {timePixels} from './editing.js';
export function createTimeline({root,getState,edit,seek,select,enterKeyframe,notify,addTrack}){
  let picked=null,clipboard=null,dragging=false;
  const tools=document.createElement('div');tools.className='frame-tools';
  tools.innerHTML='<label>选中帧时间 <input aria-label="选中帧时间" type="number" min="0" step="0.05"></label><button>移动帧</button><button>复制帧</button><button>粘贴到游标</button><button>删除选中帧</button>';
  const [move,copy,paste,remove]=tools.querySelectorAll('button'),input=tools.querySelector('input');
  const add=document.createElement('button');
  add.textContent='＋ 新增轨道';add.onclick=addTrack;tools.prepend(add);
  const rows=document.createElement('div');rows.className='track-rows';root.append(tools,rows);
  const current=()=>{const s=getState();return {...s,clip:s.model.animations?.[s.clipName]};};
  const frame=()=>{const s=current();return s.clip?.tracks[picked?.id]?.find(f=>Math.abs(f.time-picked.time)<.0001);};
  move.onclick=()=>{const s=current();if(picked&&edit(()=>{picked.time=moveFrame(s.clip,picked.id,picked.time,secondsTime(input.value,s.unit));}))seek(picked.time);};
  copy.onclick=()=>{if(frame()){clipboard=structuredClone(frame());notify('已复制关键帧；选择目标轨道与时间后粘贴');render();}};
  paste.onclick=()=>{const s=current();if(!s.clip||!clipboard)return;enterKeyframe();edit(()=>{
    if(s.clip.tracks[s.selected]?.some(f=>Math.abs(f.time-s.time)<.0001))throw Error('当前时间已有关键帧，请先移动游标');
    const target=[...(s.model.groups??[]),...s.model.parts].find(p=>p.id===s.selected);putFrame(s.clip,s.selected,s.time,target.type==='text'?clipboard:{...trs(clipboard),...(clipboard.visible!=null?{visible:clipboard.visible}:{}),...(clipboard.interpolation?{interpolation:clipboard.interpolation}:{})});picked={id:s.selected,time:s.time};
  });};
  remove.onclick=()=>{const s=current();if(!picked)return;edit(()=>{const list=(s.clip.tracks[picked.id]??[]).filter(f=>Math.abs(f.time-picked.time)>.0001);if(list.length)s.clip.tracks[picked.id]=list;else delete s.clip.tracks[picked.id];picked=null;});};
  function render(){
    if(dragging)return;const scrollLeft=rows.scrollLeft,scrollTop=rows.scrollTop,s=current();if(!frame())picked=null;
    input.value=picked?displayTime(picked.time,s.unit):'';input.max=displayTime(s.clip?.duration??120,s.unit);input.step=s.unit==='ticks'?1:.05;
    for(const b of [move,copy,remove])b.disabled=!picked||s.playing;
    input.disabled=!picked||s.playing;paste.disabled=!s.clip||!clipboard||s.playing;
    add.disabled=!s.clip||s.playing;
    rows.replaceChildren();if(!s.clip){rows.textContent='新建动画，选择元素或组后记录关键帧。';return;}
    const px=Number(document.getElementById('timeline-zoom').value)||160;
    rows.style.setProperty('--time-width',timePixels(s.clip.duration,px)+'px');rows.style.setProperty('--second-width',px/(s.unit==='ticks'?20:1)+'px');
    const ruler=document.createElement('div');ruler.className='timeline-ruler';const title=document.createElement('span');title.className='track-label';title.textContent=s.unit==='ticks'?'tick / 拖动帧':'秒 / 拖动帧';ruler.append(title);
    const marks=document.createElement('div');marks.className='ruler-lane';
    const interval=s.unit==='ticks'?(px<100?.5:.25):px<100?2:1;for(let t=0;t<=s.clip.duration;t+=interval){const tick=document.createElement('span');tick.textContent=timeLabel(t,s.unit);tick.style.left=timePixels(t,px)+'px';marks.append(tick);}
    const end=document.createElement('span');end.className='duration-mark';end.textContent=timeLabel(s.clip.duration,s.unit);end.style.left=timePixels(s.clip.duration,px)+'px';marks.append(end);ruler.append(marks);rows.append(ruler);
    for(const target of [...(s.model.groups??[]),...s.model.parts]){
      if(!s.clip.tracks[target.id]?.length)continue;
      const row=document.createElement('div');row.className='element-track'+(target.id===s.selected?' active':'');
      const name=document.createElement('button');name.className='track-label';name.textContent=(s.model.groups?.includes(target)?'▣ ':'')+target.id;name.title=target.comment||target.id;name.onclick=()=>select(target.id);
      const lane=document.createElement('div');lane.className='frame-lane';lane.setAttribute('aria-label',target.id+' 关键帧轨道');
      const at=e=>Math.max(0,Math.min(s.clip.duration,(e.clientX-lane.getBoundingClientRect().left)/lane.clientWidth*s.clip.duration));
      lane.onclick=e=>{if(e.target===lane&&!s.playing){select(target.id);seek(Math.round(at(e)*20)/20);}};
      lane.ondblclick=e=>{if(e.target===lane&&!s.playing){select(target.id);seek(Math.round(at(e)*20)/20);document.getElementById('record-frame').click();}};
      const cursor=document.createElement('i');cursor.className='frame-cursor';cursor.style.left=Math.min(100,s.time/s.clip.duration*100)+'%';lane.append(cursor);
      for(const f of s.clip.tracks[target.id]??[]){
        const key=document.createElement('button');key.className='frame-key'+(picked?.id===target.id&&Math.abs(picked.time-f.time)<.0001?' picked':'');key.textContent=f.visible===false?'◇':f.interpolation==='step'?'■':'◆';key.style.left=f.time/s.clip.duration*100+'%';key.title=`${target.id} · ${timeLabel(f.time,s.unit)}`;key.setAttribute('aria-label',key.title);key.disabled=s.playing;
        key.onclick=e=>{e.stopPropagation();if(e.detail===0){picked={id:target.id,time:f.time};enterKeyframe();select(target.id);seek(f.time);}};
        key.onpointerdown=e=>{
          if(e.button!==0||s.playing)return;e.preventDefault();e.stopPropagation();dragging=true;document.activeElement?.blur();
          const start=e.clientX,rect=lane.getBoundingClientRect();let to=f.time,moved=false;dragging=true;key.setPointerCapture(e.pointerId);
          const cleanup=()=>{dragging=false;key.onpointermove=key.onpointerup=key.onpointercancel=key.onlostpointercapture=null;window.removeEventListener('keydown',escape);};
          const cancel=()=>{cleanup();render();};
          const escape=ev=>{if(ev.key==='Escape'){ev.preventDefault();cancel();}};window.addEventListener('keydown',escape);
          key.onpointermove=ev=>{if(Math.abs(ev.clientX-start)>3)moved=true;if(moved){const step=ev.shiftKey ? (s.unit==='ticks'?.005:.001) : .05;to=Math.round(Math.max(0,Math.min(s.clip.duration,f.time+(ev.clientX-start)/rect.width*s.clip.duration))/step)*step;to=Math.min(to,s.clip.duration);key.style.left=to/s.clip.duration*100+'%';input.value=displayTime(to,s.unit);}};
          key.onpointerup=()=>{cleanup();picked={id:target.id,time:f.time};enterKeyframe();if(moved){if(edit(()=>{picked.time=moveFrame(current().clip,target.id,f.time,to);}))seek(to);else render();}else{select(target.id);seek(f.time);}};
          key.onpointercancel=key.onlostpointercapture=cancel;
        };
        lane.append(key);
      }
      row.append(name,lane);rows.append(row);
    }
    if(!s.clip.sounds?.length){
      if(rows.childElementCount===1)rows.append('点击「新增轨道」选择部件、组或骨骼。');
      rows.scrollLeft=scrollLeft;rows.scrollTop=scrollTop;return;
    }
    const soundRow=document.createElement('div');soundRow.className='element-track sound-track';
    const label=document.createElement('span');label.className='track-label';label.textContent='♪ 声音事件';
    const lane=document.createElement('div');lane.className='frame-lane';lane.setAttribute('aria-label','声音事件轨道');
    const cursor=document.createElement('i');cursor.className='frame-cursor';cursor.style.left=Math.min(100,s.time/s.clip.duration*100)+'%';lane.append(cursor);
    for(const [index,event] of (s.clip.sounds??[]).entries()){
      const marker=document.createElement('button');marker.className='frame-key sound-key';marker.textContent='♪';marker.style.left=event.time/s.clip.duration*100+'%';marker.disabled=s.playing;marker.title=`声音 ${index+1} · ${timeLabel(event.time,s.unit)} · ${event.sound}`;marker.setAttribute('aria-label',marker.title);
      marker.onclick=e=>{e.stopPropagation();if(e.detail===0)seek(event.time);};
      marker.onpointerdown=e=>{
        if(e.button!==0||s.playing)return;e.preventDefault();e.stopPropagation();dragging=true;document.activeElement?.blur();marker.setPointerCapture(e.pointerId);dragging=true;
        const start=e.clientX,width=lane.getBoundingClientRect().width;let to=event.time,moved=false;
        const cleanup=()=>{dragging=false;marker.onpointerup=marker.onpointermove=marker.onpointercancel=marker.onlostpointercapture=null;window.removeEventListener('keydown',escape);};
        const cancel=()=>{cleanup();render();},escape=ev=>{if(ev.key==='Escape'){ev.preventDefault();cancel();}};window.addEventListener('keydown',escape);
        marker.onpointermove=ev=>{if(Math.abs(ev.clientX-start)>3)moved=true;if(moved){const step=ev.shiftKey ? (s.unit==='ticks'?.005:.001) : .05;to=Math.max(0,Math.min(s.clip.duration,Math.round((event.time+(ev.clientX-start)/width*s.clip.duration)/step)*step));marker.style.left=to/s.clip.duration*100+'%';}};
        marker.onpointerup=()=>{cleanup();if(moved)edit(()=>{current().clip.sounds[index].time=to;});seek(to);};marker.onpointercancel=marker.onlostpointercapture=cancel;
      };lane.append(marker);
    }
    soundRow.append(label,lane);rows.append(soundRow);rows.scrollLeft=scrollLeft;rows.scrollTop=scrollTop;
  }
  function sync(time,duration){for(const cursor of rows.querySelectorAll('.frame-cursor'))cursor.style.left=Math.max(0,Math.min(100,time/duration*100))+'%';}
  return {render,sync,reset(){picked=null;}};
}
