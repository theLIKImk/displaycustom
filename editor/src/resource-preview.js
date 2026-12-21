import * as THREE from 'three';
import {unzipSync,strToU8,strFromU8} from 'fflate';
const keyPath=(key,folder,extension)=>{const [ns,name]=key.includes(':')?key.split(':'):['minecraft',key];if(!/^[a-z0-9_.-]+$/.test(ns)||!name||name.includes('..')||!/^[a-z0-9_./-]+$/.test(name))throw Error('无效资源路径');return `assets/${ns}/${folder}/${name}.${extension}`;};
export class ResourcePreview {
 constructor(){this.files={};this.textures=new Map();this.items=[];this.messages=new Map();}
 async load(bytes){
  let size=0;const files=unzipSync(bytes,{filter:f=>{if(!/^assets\/[a-z0-9_.-]+\/(items|models|textures)\/[a-z0-9_./-]+\.(json|png)$/.test(f.name)||f.name.includes('..'))return false;size+=f.originalSize;if(f.originalSize>16*1024*1024||size>128*1024*1024)throw Error('模型资源解压后过大');return true;}});
  await this.install(files);return this.items.length;
 }
 async install(files){
  const textures=new Map();try{for(const [path,data] of Object.entries(files))if(path.endsWith('.png')){
   // Texture.flipY is ignored for ImageBitmap uploads. Flip during decoding
   // so native top-down UVs mapped to Three's bottom-up V sample the same rows.
   const bitmap=await createImageBitmap(new Blob([data],{type:'image/png'}),{imageOrientation:'flipY',premultiplyAlpha:'none',colorSpaceConversion:'none'});if(bitmap.width*bitmap.height>16777216){bitmap.close();throw Error('贴图像素过大');}
   const texture=new THREE.Texture(bitmap);texture.colorSpace=THREE.SRGBColorSpace;texture.magFilter=THREE.NearestFilter;texture.minFilter=THREE.NearestFilter;texture.needsUpdate=true;textures.set(path,texture);
  }}catch(e){for(const t of textures.values()){t.image.close();t.dispose();}throw e;}
  for(const t of this.textures.values()){t.image.close();t.dispose();}this.files=files;this.textures=textures;this.messages.clear();
  this.items=Object.keys(files).filter(p=>/^assets\/[^/]+\/items\/.+\.json$/.test(p)).map(p=>p.replace(/^assets\/([^/]+)\/items\/(.+)\.json$/,'$1:$2'));
 }
 async addImage(bytes,name){
  if(![137,80,78,71,13,10,26,10].every((n,i)=>bytes[i]===n))throw Error('请选择有效的 PNG 图片');
  const id='image_'+name.toLowerCase().replace(/[^a-z0-9_-]/g,'_').slice(0,20)+'_'+Date.now().toString(36),key='display_custom_user:'+id;
  const files={...this.files,[keyPath(key,'items','json')]:strToU8(JSON.stringify({model:{type:'minecraft:model',model:key}})),[keyPath(key,'models','json')]:strToU8(JSON.stringify({parent:'minecraft:item/generated',textures:{layer0:'display_custom_user:item/'+id}})),[keyPath('display_custom_user:item/'+id,'textures','png')]:bytes};
  await this.install(files);return key;
 }
 json(path,used){const file=this.files[path];if(!file)throw Error('资源包缺少 '+path);used?.add(path);return JSON.parse(strFromU8(file));}
 model(key,used,seen=new Set()){
  if(seen.has(key)||seen.size>32)throw Error('模型父级循环或过深');seen.add(key);const value=this.json(keyPath(key,'models','json'),used);
  let parent={};if(value.parent&&!['minecraft:item/generated','minecraft:item/handheld','item/generated','item/handheld','minecraft:block/block','block/block'].includes(value.parent))parent=this.model(value.parent,used,seen);
  return {...parent,...value,textures:{...parent.textures,...value.textures},elements:value.elements??parent.elements};
 }
 texture(ref,textures,used){let i=0;while(ref?.startsWith('#')&&i++<32)ref=textures[ref.slice(1)];if(!ref||ref.startsWith('#'))throw Error('贴图引用无效');const path=keyPath(ref,'textures','png');used?.add(path);const source=this.textures.get(path);if(!source)throw Error('资源包缺少贴图 '+ref);const texture=source.clone();texture.needsUpdate=true;return texture;}
 definition(key,used){const item=this.json(keyPath(key,'items','json'),used),node=item.model;if(!node||!['minecraft:model','model'].includes(node.type))throw Error('预览目前支持静态 minecraft:model 物品定义');return this.model(node.model,used);}
 mesh(key){
  const group=new THREE.Group();try{
   const value=this.definition(key),textures=value.textures??{};
   const material=ref=>new THREE.MeshBasicMaterial({map:this.texture(ref,textures),transparent:true,alphaTest:.01,side:THREE.DoubleSide,toneMapped:false});
   if(value.elements){for(const e of value.elements){const from=e.from,to=e.to;if(!Array.isArray(from)||!Array.isArray(to)||[...from,...to].some(n=>!Number.isFinite(n)||Math.abs(n)>64))throw Error('不支持的模型尺寸');
    const box=new THREE.BoxGeometry(...to.map((n,i)=>(n-from[i])/16)),order=['east','west','up','down','south','north'],materials=[];
    order.forEach((side,i)=>{const face=e.faces?.[side];if(!face){materials.push(new THREE.MeshBasicMaterial({visible:false}));return;}const m=material(face.texture);materials.push(m);const uv=face.uv??[0,0,16,16],coords=[[uv[0]/16,1-uv[1]/16],[uv[2]/16,1-uv[1]/16],[uv[0]/16,1-uv[3]/16],[uv[2]/16,1-uv[3]/16]];let corners=[0,1,2,3];for(let r=0;r<(face.rotation??0)/90;r++)corners=[corners[2],corners[0],corners[3],corners[1]];for(let j=0;j<4;j++)box.attributes.uv.setXY(i*4+j,...coords[corners[j]]);});
    const mesh=new THREE.Mesh(box,materials);mesh.position.fromArray(to.map((n,i)=>(n+from[i])/32-.5));
    if(e.rotation){const pivot=new THREE.Group();pivot.position.fromArray(e.rotation.origin.map(n=>n/16-.5));mesh.position.sub(pivot.position);pivot.rotation[e.rotation.axis]=(e.rotation.angle??0)*Math.PI/180;pivot.add(mesh);group.add(pivot);}else group.add(mesh);
   }}else{let count=0;for(let i=0;i<5;i++)if(textures['layer'+i]){const mesh=new THREE.Mesh(new THREE.PlaneGeometry(1,1),material(textures['layer'+i]));mesh.position.z=i*.001;group.add(mesh);count++;}if(!count)throw Error('模型没有 elements 或 layer0');}
   // Match ItemDisplayRenderer's native 180-degree item-facing correction.
   group.rotation.y=Math.PI;
   // updatePose owns the returned root matrix. Keep the native item rotation
   // below it so bone matrices and direct TRS updates cannot overwrite it.
   const root=new THREE.Group();root.add(group);
   this.messages.set(key,'已从资源包预览静态模型/图片');return root;
  }catch(error){group.traverse(o=>{o.geometry?.dispose();for(const m of o.material?Array.isArray(o.material)?o.material:[o.material]:[]){m.map?.dispose();m.dispose();}});this.messages.set(key,error.message);return null;}
 }
 filesForModel(model){
  const used=new Set();
  const models = new Set(model.parts.map(part => part.itemModel).filter(Boolean));
  if (model.block?.itemModel && !['display_custom:block_items/default','display_custom:block_items/example'].includes(model.block.itemModel)) {
   models.add(model.block.itemModel);
  }
  for(const key of models)if(!key.startsWith('display_custom:colors/')){
   const value=this.definition(key,used);for(const ref of Object.values(value.textures??{})){if(ref.startsWith('#'))continue;used.add(keyPath(ref,'textures','png'));}
  }
  return Object.fromEntries([...used].map(path=>{if(!this.files[path])throw Error('缺少资源 '+path);return [path,this.files[path]];}));
 }
}
