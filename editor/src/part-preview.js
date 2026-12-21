import * as THREE from 'three';
import {displayType,MATERIALS} from './model.js';
import {textStyle,textLayout} from './text-style.js';
import {keyColor} from './palette.js';
export const BASIC_ITEMS=['PAPER','DIAMOND_SWORD','IRON_SWORD','NETHERITE_SWORD','GOLDEN_SWORD','STONE_SWORD','WOODEN_SWORD','DIAMOND_PICKAXE','IRON_PICKAXE','DIAMOND_AXE','BOW','CROSSBOW','SHIELD','TRIDENT','MACE','DIAMOND','EMERALD','AMETHYST_SHARD','IRON_INGOT','GOLD_INGOT','NETHERITE_INGOT','COAL','REDSTONE','APPLE','GOLDEN_APPLE','BREAD','CARROT','TORCH','LANTERN','BOOK','WRITABLE_BOOK','CLOCK','COMPASS','ENDER_PEARL','FIREWORK_ROCKET','POTION','GLASS_BOTTLE','BUCKET','WATER_BUCKET','LEATHER_HELMET','DIAMOND_HELMET','ELYTRA','TOTEM_OF_UNDYING','STICK','BLAZE_ROD','STONE','GRASS_BLOCK','CHEST','OAK_LOG','MUSIC_DISC_11'];
export const partColor=p=>displayType(p)==='text'?textStyle(p).color:keyColor(p.itemModel)||MATERIALS[p.material][1];
function flat(canvas){const map=new THREE.CanvasTexture(canvas);map.colorSpace=THREE.SRGBColorSpace;map.minFilter=THREE.LinearFilter;map.magFilter=THREE.NearestFilter;return new THREE.MeshBasicMaterial({map,transparent:true,side:THREE.DoubleSide,alphaTest:.01,depthWrite:false,toneMapped:false});}
function textMesh(part){
  const style=textStyle(part),font=`${style.italic?'italic ':''}${style.bold?'bold ':''}27px monospace`;
  const canvas=document.createElement('canvas'),ctx=canvas.getContext('2d');ctx.font=font;
  const layout=textLayout(part.text,style,line=>ctx.measureText(line).width),{lines,width,height}=layout;
  // Bound the texture allocation for very narrow wrapping while keeping world geometry proportions.
  const ratio=Math.min(1,8192/height,4096/width);canvas.width=Math.max(1,Math.ceil(width*ratio));canvas.height=Math.max(1,Math.ceil(height*ratio));ctx.scale(ratio,ratio);
  ctx.fillStyle=style.backgroundColor;ctx.globalAlpha=style.backgroundOpacity/255;ctx.fillRect(0,0,width,height);
  ctx.font=font;ctx.textAlign=style.alignment;ctx.textBaseline='top';ctx.fillStyle=style.color;ctx.globalAlpha=style.opacity/255;
  if(style.shadow){ctx.shadowColor='#000';ctx.shadowBlur=2;ctx.shadowOffsetX=2;ctx.shadowOffsetY=2;}
  const x=style.alignment==='left'?9:style.alignment==='right'?width-9:width/2;
  lines.forEach((line,i)=>ctx.fillText(line,x,6+i*30));
  const geometry=new THREE.PlaneGeometry(width/120,height/120);geometry.translate(0,height/240,0);
  const material=flat(canvas);material.alphaTest=.0001;material.depthTest=!style.seeThrough;
  const mesh=new THREE.Mesh(geometry,material);mesh.renderOrder=style.seeThrough?10:0;return mesh;
}

function itemMesh(material){
  const canvas=document.createElement('canvas');canvas.width=canvas.height=128;const ctx=canvas.getContext('2d');ctx.scale(8,8);ctx.lineJoin='miter';ctx.lineWidth=.5;
  const metal=material.startsWith('DIAMOND')?'#62e6da':material.startsWith('GOLDEN')?'#f4d65b':material.startsWith('NETHERITE')?'#665d70':material.startsWith('WOODEN')?'#b58754':'#d4dce3';
  if(/SWORD|PICKAXE|AXE|TRIDENT|MACE/.test(material)){
    ctx.strokeStyle='#1c313d';ctx.fillStyle='#795239';ctx.fillRect(3,10,2,4);ctx.fillStyle='#c39b54';ctx.fillRect(2,9,5,2);ctx.fillStyle=metal;ctx.beginPath();ctx.moveTo(5,9);ctx.lineTo(11,1);ctx.lineTo(14,1);ctx.lineTo(14,4);ctx.lineTo(7,11);ctx.closePath();ctx.fill();ctx.stroke();ctx.fillStyle='#ffffff90';ctx.fillRect(11,2,1,2);
  }else if(material==='DIAMOND'||material==='EMERALD'){
    ctx.fillStyle=material==='DIAMOND'?'#58dedf':'#58d484';ctx.strokeStyle='#235967';ctx.beginPath();ctx.moveTo(4,3);ctx.lineTo(12,3);ctx.lineTo(15,7);ctx.lineTo(8,14);ctx.lineTo(1,7);ctx.closePath();ctx.fill();ctx.stroke();ctx.beginPath();ctx.moveTo(1,7);ctx.lineTo(15,7);ctx.moveTo(4,3);ctx.lineTo(8,14);ctx.lineTo(12,3);ctx.stroke();
  }else if(material.includes('APPLE')){
    ctx.fillStyle=material==='GOLDEN_APPLE'?'#efc342':'#db4b4f';ctx.beginPath();ctx.ellipse(8,9,5,5,0,0,Math.PI*2);ctx.fill();ctx.fillStyle='#68ad5a';ctx.fillRect(8,2,4,2);ctx.fillStyle='#735333';ctx.fillRect(7,1,1,4);
  }else if(material==='PAPER'||material.includes('BOOK')){
    ctx.fillStyle='#e9e2c7';ctx.strokeStyle='#67717d';ctx.fillRect(3,2,10,12);ctx.strokeRect(3,2,10,12);ctx.fillStyle='#aaa58d';for(let i=0;i<4;i++)ctx.fillRect(5,5+i*2,6,.5);
  }else{ctx.fillStyle='#386f81';ctx.strokeStyle='#9ad5df';ctx.fillRect(2,2,12,12);ctx.strokeRect(2,2,12,12);ctx.fillStyle='#e5f6f1';ctx.font='3px monospace';ctx.textAlign='center';ctx.fillText(material.slice(0,4),8,8);ctx.font='2px monospace';ctx.fillText('ITEM',8,11);}
  return new THREE.Mesh(new THREE.PlaneGeometry(1,1),flat(canvas));
}
export function createPartMesh(part,boxGeometry){
  const type=displayType(part);if(type==='text')return textMesh(part);if(type==='item'&&!part.itemModel)return itemMesh(part.itemMaterial||'PAPER');
  const glass = type === 'block' && part.material === 'GLASS';
  const appearance = {color: partColor(part), transparent: glass, opacity: glass ? .45 : 1,
    wireframe: type === 'item' && !keyColor(part.itemModel)};
  const material = part.emissive
    ? new THREE.MeshBasicMaterial({...appearance, toneMapped: false})
    : new THREE.MeshStandardMaterial({...appearance, roughness: .8, metalness: .02});
  return new THREE.Mesh(boxGeometry, material);
}
