export function hierarchyNodes(model,collapsed=[]){
 const all=[...(model.groups??[]),...model.parts],closed=new Set(collapsed),out=[];
 const visit=(parent,depth)=>{for(const node of all.filter(n=>(n.group??'')===parent)){const branch=all.some(n=>n.group===node.id);out.push({node,depth,branch,expanded:!closed.has(node.id)});if(branch&&!closed.has(node.id))visit(node.id,depth+1);}};
 visit('',0);return out;
}
