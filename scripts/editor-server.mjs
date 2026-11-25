import {createServer} from 'node:http';
import {readFile,stat} from 'node:fs/promises';
import {resolve,extname,sep} from 'node:path';
import {fileURLToPath} from 'node:url';
import {spawn} from 'node:child_process';
const root=fileURLToPath(new URL('../editor/dist/',import.meta.url));
const port=Number(process.env.PORT||4173);
const mime={'.html':'text/html; charset=utf-8','.js':'text/javascript; charset=utf-8','.css':'text/css; charset=utf-8','.json':'application/json','.svg':'image/svg+xml'};
if(!(await stat(resolve(root,'index.html')).catch(()=>null))?.isFile()){
  console.error('编辑器尚未构建。请先在 editor 目录运行 npm install 和 npm run build。');process.exit(1);
}
const server=createServer(async(req,res)=>{
  try{
    const pathname=decodeURIComponent(new URL(req.url,'http://localhost').pathname);
    const path=resolve(root,'.'+(pathname==='/'?'/index.html':pathname));
    if(!path.startsWith(resolve(root)+sep)){res.writeHead(403);res.end('Forbidden');return;}
    const file=await readFile(path);res.writeHead(200,{'Content-Type':mime[extname(path)]||'application/octet-stream','Cache-Control':'no-cache','X-Content-Type-Options':'nosniff'});res.end(file);
  }catch{res.writeHead(404);res.end('Not found');}
});
server.on('error',e=>{console.error('无法启动编辑器：'+e.message);process.exitCode=1;});
server.listen(port,'127.0.0.1',()=>{
  const url=`http://127.0.0.1:${port}`;
  console.log(`Display Studio: ${url}\nPress Ctrl+C to stop.`);
  if(process.argv.includes('--open') && process.platform==='win32'){
    const child=spawn('powershell.exe',['-NoProfile','-NonInteractive','-Command',`Start-Process '${url}'`],{windowsHide:true,stdio:'ignore'});
    child.on('error',()=>console.log('请手动在浏览器打开上面的地址。'));
  }
});
