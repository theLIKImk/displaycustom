export const sameModel=(a,b)=>JSON.stringify(a)===JSON.stringify(b);
export function makeDocument(model){return {id:crypto.randomUUID(),model:structuredClone(model),selected:model.parts[0].id,selectedIds:[model.parts[0].id],collapsed:[],editMode:'base',clipName:'',time:0,history:[],future:[],exported:JSON.stringify(model)};}
export const isDirty=doc=>JSON.stringify(doc.model)!==doc.exported;
export function encodeWorkspace(documents,active){return JSON.stringify({version:1,active,documents:documents.map(d=>({...d,history:[],future:[]}))});}
export function decodeWorkspace(text,validate){
  const data=JSON.parse(text);
  if(data.version!==1||!Array.isArray(data.documents)||!data.documents.length||data.documents.length>20)throw Error('工作区格式无效');
  const documents=data.documents.map(d=>{
    const model=validate(d.model),ids=new Set([...(model.groups??[]),...model.parts].map(p=>p.id)),selected=ids.has(d.selected)?d.selected:model.parts[0].id;
    const clipName=typeof d.clipName==='string'&&Object.hasOwn(model.animations??{},d.clipName)?d.clipName:'';
    return {...makeDocument(model),id:typeof d.id==='string'?d.id:crypto.randomUUID(),selected,collapsed:Array.isArray(d.collapsed)?d.collapsed.filter(id=>ids.has(id)):[],selectedIds:Array.isArray(d.selectedIds)?d.selectedIds.filter(id=>ids.has(id)):[selected],editMode:d.editMode==='keyframe'&&clipName?'keyframe':'base',clipName,time:Number.isFinite(d.time)?Math.max(0,Math.min(d.time,model.animations?.[clipName]?.duration??0)):0,exported:typeof d.exported==='string'?d.exported:''};
  });
  if(new Set(documents.map(d=>d.id)).size!==documents.length)throw Error('标签 ID 重复');
  return {documents,active:documents.some(d=>d.id===data.active)?data.active:documents[0].id};
}
