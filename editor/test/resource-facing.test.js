import {test} from 'node:test';
import assert from 'node:assert/strict';
import {Matrix4,Texture,Vector3} from 'three';
import {strToU8} from 'fflate';
import {ResourcePreview} from '../src/resource-preview.js';

test('native item facing survives bone matrices and direct pose updates',()=>{
 const bank=new ResourcePreview();
 bank.files={
  'assets/test/items/face.json':strToU8(JSON.stringify({model:{type:'minecraft:model',model:'test:face'}})),
  'assets/test/models/face.json':strToU8(JSON.stringify({textures:{face:'test:item/face'},elements:[{from:[0,0,0],to:[16,16,16],faces:{north:{texture:'#face',uv:[0,0,16,16]}}}]}))
 };
 bank.textures.set('assets/test/textures/item/face.png',new Texture());
 const root=bank.mesh('test:face');assert(root);
 const geometry=root.children[0].children[0];
 const check=expected=>{
  root.updateMatrixWorld(true);
  const actual=new Vector3(0,0,-1).transformDirection(geometry.matrixWorld);
  assert(actual.distanceTo(expected)<1e-8);
 };
 // Same root updates used by the editor for grouped/animated and plain parts.
 root.matrixAutoUpdate=false;root.matrix.copy(new Matrix4().makeTranslation(2,3,4));
 check(new Vector3(0,0,1));
 root.matrix.copy(new Matrix4().makeRotationY(Math.PI/2));
 check(new Vector3(1,0,0));
 root.matrixAutoUpdate=true;root.rotation.set(0,0,0);root.position.set(4,1,2);
 check(new Vector3(0,0,1));
});

test('bitmap loading requests vertical decoding flip and straight alpha',async t=>{
 const calls=[];
 const previous=Object.getOwnPropertyDescriptor(globalThis,'createImageBitmap');
 t.after(()=>{if(previous)Object.defineProperty(globalThis,'createImageBitmap',previous);else delete globalThis.createImageBitmap;});
 globalThis.createImageBitmap=async(blob,options)=>{
  calls.push(options);return {width:2,height:2,close(){}};
 };
 const bank=new ResourcePreview();
 await bank.install({'assets/test/textures/item/face.png':new Uint8Array([1])});
 assert.deepEqual(calls,[{imageOrientation:'flipY',premultiplyAlpha:'none',colorSpaceConversion:'none'}]);
 const source=bank.textures.get('assets/test/textures/item/face.png');
 assert.equal(source.colorSpace,'srgb');
});
