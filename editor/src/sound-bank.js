import {unzipSync,strFromU8} from 'fflate';
export class SoundBank{
  constructor(){this.events=new Map();this.urls=[];this.playing=new Set();}
  load(data){
    let total=0;
    const files=unzipSync(data,{filter:file=>{
      if(!/^assets\/[a-z0-9_.-]+\/(sounds\.json|sounds\/[a-z0-9_./-]+\.ogg)$/.test(file.name)||file.name.includes('..'))return false;
      total+=file.originalSize;if(file.originalSize>16*1024*1024||total>128*1024*1024)throw Error('音频资源解压后过大');return true;
    }});
    const next=new Map(),urls=[];
    try{for(const [path,bytes] of Object.entries(files))if(path.endsWith('/sounds.json')){
      const ns=path.split('/')[1],json=JSON.parse(strFromU8(bytes));
      for(const [event,definition] of Object.entries(json)){
        const entry=definition.sounds?.find(s=>typeof s==='string'||(!s.type||s.type==='sound'));
        const ref=typeof entry==='string'?entry:entry?.name;if(!ref)continue;
        const [namespace,name]=ref.includes(':')?ref.split(':'):[ns,ref],ogg=files[`assets/${namespace}/sounds/${name}.ogg`];
        if(!ogg)continue;const url=URL.createObjectURL(new Blob([ogg],{type:'audio/ogg'}));urls.push(url);next.set(`${ns}:${event}`,url);
      }
    }}catch(e){urls.forEach(u=>URL.revokeObjectURL(u));throw e;}
    this.stop();this.urls.forEach(u=>URL.revokeObjectURL(u));this.events=next;this.urls=urls;return next.size;
  }
  play(event){const url=this.events.get(event.sound);if(!url)return false;const audio=new Audio(url);audio.volume=Math.min(1,event.volume??1);audio.playbackRate=event.pitch??1;audio.preservesPitch=false;this.playing.add(audio);audio.onended=()=>this.playing.delete(audio);audio.play().catch(()=>this.playing.delete(audio));return true;}
  stop(){for(const audio of this.playing)audio.pause();this.playing.clear();}
}
