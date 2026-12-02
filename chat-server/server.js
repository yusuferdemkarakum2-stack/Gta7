const express=require("express");
const http=require("http");
const WebSocket=require("ws");
const bcrypt=require("bcryptjs");
const jwt=require("jsonwebtoken");
const {Pool}=require("pg");
const app=express(); app.use(express.json({limit:"32kb"}));
const JWT_SECRET=process.env.JWT_SECRET;
if(!process.env.DATABASE_URL||!JWT_SECRET) throw new Error("DATABASE_URL ve JWT_SECRET Render ortam değişkenlerinde tanımlanmalı");
const pool=new Pool({connectionString:process.env.DATABASE_URL,ssl:process.env.DATABASE_URL.includes("localhost")?false:{rejectUnauthorized:false}});
async function initDb(){
 await pool.query(`CREATE TABLE IF NOT EXISTS users(id BIGSERIAL PRIMARY KEY,email TEXT NOT NULL UNIQUE,password_hash TEXT NOT NULL,created_at TIMESTAMPTZ NOT NULL DEFAULT NOW())`);
 await pool.query(`CREATE TABLE IF NOT EXISTS messages(id BIGSERIAL PRIMARY KEY,kind TEXT NOT NULL CHECK(kind IN ('group','dm')),sender_id BIGINT NOT NULL REFERENCES users(id),recipient_id BIGINT REFERENCES users(id),body TEXT NOT NULL,created_at TIMESTAMPTZ NOT NULL DEFAULT NOW())`);
 await pool.query("CREATE INDEX IF NOT EXISTS messages_group_idx ON messages(kind,id)");
 await pool.query("CREATE INDEX IF NOT EXISTS messages_dm_idx ON messages(sender_id,recipient_id,id)");
}
const tokenFor=u=>jwt.sign({id:String(u.id),email:u.email},JWT_SECRET,{expiresIn:"30d"});
function auth(req,res,next){const h=req.headers.authorization||"";try{req.user=jwt.verify(h.replace(/^Bearer /,""),JWT_SECRET);next()}catch{return res.status(401).json({error:"Oturum geçersiz. Tekrar giriş yap."})}}
app.get("/",(_q,r)=>r.json({name:"GTA Chat API",status:"online",database:"connected"}));
app.get("/health",async(_q,r)=>{try{await pool.query("SELECT 1");r.send("ok")}catch{r.status(503).send("database unavailable")}});
app.post("/auth/register",async(req,res)=>{try{
 const email=String(req.body.email||"").trim().toLowerCase(),password=String(req.body.password||"");
 if(!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email))return res.status(400).json({error:"Geçerli bir e-posta adresi gir."});
 if(password.length<8)return res.status(400).json({error:"Şifre en az 8 karakter olmalı."});
 const hash=await bcrypt.hash(password,12);
 const q=await pool.query("INSERT INTO users(email,password_hash) VALUES($1,$2) RETURNING id,email",[email,hash]);
 const u=q.rows[0];res.json({token:tokenFor(u),email:u.email,username:u.email.split("@")[0]});
 }catch(e){if(e.code==="23505")return res.status(409).json({error:"Bu e-posta zaten kayıtlı. Giriş yap."});console.error(e);res.status(500).json({error:"Kayıt yapılamadı."})}});
app.post("/auth/login",async(req,res)=>{try{
 const email=String(req.body.email||"").trim().toLowerCase(),password=String(req.body.password||"");
 const q=await pool.query("SELECT id,email,password_hash FROM users WHERE email=$1",[email]);const u=q.rows[0];
 if(!u||!(await bcrypt.compare(password,u.password_hash)))return res.status(401).json({error:"E-posta veya şifre hatalı."});
 res.json({token:tokenFor(u),email:u.email,username:u.email.split("@")[0]});
 }catch(e){console.error(e);res.status(500).json({error:"Giriş yapılamadı."})}});
app.get("/messages",auth,async(req,res)=>{try{
 const peer=String(req.query.peer||"");
 let q;
 if(!peer)q=await pool.query("SELECT m.id,m.kind,m.body,m.created_at,u.email AS sender_email FROM messages m JOIN users u ON u.id=m.sender_id WHERE m.kind='group' ORDER BY m.id DESC LIMIT 100");
 else q=await pool.query("SELECT m.id,m.kind,m.body,m.created_at,u.email AS sender_email FROM messages m JOIN users u ON u.id=m.sender_id LEFT JOIN users r ON r.id=m.recipient_id WHERE m.kind='dm' AND ((m.sender_id=$1 AND r.email=$2) OR (m.recipient_id=$1 AND u.email=$2)) ORDER BY m.id DESC LIMIT 100",[req.user.id,peer]);
 res.json({messages:q.rows.reverse().map(m=>({id:m.id,type:m.kind==="group"?"chat":"dm",username:m.sender_email.split("@")[0],from:m.sender_email.split("@")[0],text:m.body,sentAt:m.created_at}))});
 }catch(e){console.error(e);res.status(500).json({error:"Mesajlar yüklenemedi."})}});
const server=http.createServer(app),wss=new WebSocket.Server({noServer:true});
const open=()=>[...wss.clients].filter(c=>c.readyState===WebSocket.OPEN);
function presence(){const users=[...new Set(open().map(c=>c.username).filter(Boolean))];const data=JSON.stringify({type:"presence",count:users.length,users});open().forEach(c=>c.send(data))}
function wsError(ws,text){if(ws.readyState===WebSocket.OPEN)ws.send(JSON.stringify({type:"error",text}))}
server.on("upgrade",(req,socket,head)=>{
 if(req.url!=="/ws"){socket.destroy();return}
 try{const token=(req.headers.authorization||"").replace(/^Bearer /,"");const user=jwt.verify(token,JWT_SECRET);wss.handleUpgrade(req,socket,head,ws=>{ws.userId=Number(user.id);ws.email=user.email;ws.username=user.email.split("@")[0];wss.emit("connection",ws,req)})}
 catch{socket.write("HTTP/1.1 401 Unauthorized\r\n\r\n");socket.destroy()}
});
wss.on("connection",ws=>{
 presence();
 ws.on("message",async raw=>{try{
  if(raw.length>8192)return wsError(ws,"Mesaj çok uzun");
  const m=JSON.parse(raw.toString()),body=typeof m.text==="string"?m.text.trim().slice(0,2000):"";
  if(!body)return;
  if(m.type==="chat"){
   const saved=await pool.query("INSERT INTO messages(kind,sender_id,body) VALUES('group',$1,$2) RETURNING id,created_at",[ws.userId,body]);
   const out=JSON.stringify({type:"chat",id:saved.rows[0].id,username:ws.username,text:body,sentAt:saved.rows[0].created_at});
   open().forEach(c=>c.send(out));return;
  }
  if(m.type==="dm"){
   const email=String(m.to||"").trim().toLowerCase()+"@"+(ws.email.split("@")[1]||"");
   const targetQ=await pool.query("SELECT id,email FROM users WHERE split_part(email,'@',1)=$1",[String(m.to||"").toLowerCase()]);
   const target=targetQ.rows[0];if(!target)return wsError(ws,"Kullanıcı hesabı bulunamadı.");
   const saved=await pool.query("INSERT INTO messages(kind,sender_id,recipient_id,body) VALUES('dm',$1,$2,$3) RETURNING id,created_at",[ws.userId,target.id,body]);
   const out=JSON.stringify({type:"dm",id:saved.rows[0].id,from:ws.username,to:target.email.split("@")[0],text:body,sentAt:saved.rows[0].created_at});
   if(ws.readyState===WebSocket.OPEN)ws.send(out);
   open().filter(c=>c.userId===Number(target.id)&&c!==ws).forEach(c=>c.send(out));
  }
 }catch(e){console.error(e);wsError(ws,"Mesaj işlenemedi.")}});
 ws.on("close",presence);ws.on("error",presence);
});
const port=Number(process.env.PORT)||10000;
initDb().then(()=>server.listen(port,"0.0.0.0",()=>console.log("GTA Chat server listening on "+port))).catch(e=>{console.error("Database init failed",e);process.exit(1)});
