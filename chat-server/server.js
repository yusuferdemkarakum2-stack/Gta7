const express=require("express");
const http=require("http");
const WebSocket=require("ws");
const app=express();
app.use(express.json({limit:"32kb"}));
app.get("/",(_req,res)=>res.json({name:"GTA Chat API",status:"online",websocket:"/ws"}));
app.get("/health",(_req,res)=>res.status(200).send("ok"));
const server=http.createServer(app);
const wss=new WebSocket.Server({server,path:"/ws"});
const open=()=>[...wss.clients].filter(c=>c.readyState===WebSocket.OPEN);
function presence(){const users=[...new Set(open().map(c=>c.username).filter(Boolean))];const data=JSON.stringify({type:"presence",count:users.length,users});open().forEach(c=>c.send(data));}
function error(ws,text){if(ws.readyState===WebSocket.OPEN)ws.send(JSON.stringify({type:"error",text}));}
wss.on("connection",ws=>{
 ws.username="";ws.send(JSON.stringify({type:"system",text:"GTA Chat'e bağlandın"}));
 ws.on("message",raw=>{
  if(raw.length>8192)return error(ws,"Mesaj çok uzun");
  let m;try{m=JSON.parse(raw.toString())}catch{return error(ws,"Geçersiz mesaj")}
  if(m.type==="join"){
   const username=typeof m.username==="string"?m.username.trim().replace(/[<>]/g,"").slice(0,32):"";
   if(!username)return error(ws,"Kullanıcı adı gerekli");
   if(open().some(c=>c!==ws&&c.username.toLowerCase()===username.toLowerCase()))return error(ws,"Bu kullanıcı adı kullanımda");
   ws.username=username;presence();return;
  }
  if(!ws.username)return error(ws,"Önce kullanıcı adıyla bağlan");
  const body=typeof m.text==="string"?m.text.trim().slice(0,2000):"";if(!body)return;
  if(m.type==="chat"){const data=JSON.stringify({type:"chat",username:ws.username,text:body,sentAt:new Date().toISOString()});open().forEach(c=>c.send(data));return;}
  if(m.type==="dm"){
   const to=typeof m.to==="string"?m.to.trim().slice(0,32):"";
   const target=open().find(c=>c.username.toLowerCase()===to.toLowerCase());
   if(!target)return error(ws,"Kullanıcı çevrimdışı veya bulunamadı");
   const data=JSON.stringify({type:"dm",from:ws.username,to:target.username,text:body,sentAt:new Date().toISOString()});
   ws.send(data);if(target!==ws)target.send(data);
  }
 });
 ws.on("close",presence);ws.on("error",presence);
});
const port=Number(process.env.PORT)||10000;
server.listen(port,"0.0.0.0",()=>console.log("GTA Chat server listening on "+port));