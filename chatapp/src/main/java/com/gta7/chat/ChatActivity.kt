package com.gta7.chat
import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ChatActivity:Activity(){
 private val blue=Color.rgb(45,125,235);private val pale=Color.rgb(241,246,252);private val ink=Color.rgb(35,48,67)
 private val baseUrl="https://gta-chat-server.onrender.com"
 private val client by lazy{OkHttpClient.Builder().pingInterval(25,TimeUnit.SECONDS).build()}
 private var token="";private var email="";private var myName="";private var socket:WebSocket?=null;private var connected=false;private var peer:String?=null;private var users=listOf<String>()
 private lateinit var root:LinearLayout;private lateinit var content:LinearLayout;private lateinit var emailInput:EditText;private lateinit var passInput:EditText;private lateinit var search:EditText;private lateinit var input:EditText;private lateinit var messages:LinearLayout;private lateinit var scroller:ScrollView
 private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 private fun bg(c:Int,r:Int=16)=GradientDrawable().apply{setColor(c);cornerRadius=dp(r).toFloat()}
 private fun txt(s:String,z:Float,c:Int,b:Boolean=false)=TextView(this).apply{text=s;textSize=z;setTextColor(c);if(b)setTypeface(typeface,Typeface.BOLD)}
 private fun base()=LinearLayout(this).apply{orientation=1;setBackgroundColor(pale)}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);login()}
 private fun login(){
  root=base().apply{gravity=Gravity.CENTER;setPadding(dp(25),dp(20),dp(25),dp(20))}
  root.addView(txt("G",42f,Color.WHITE,true).apply{gravity=Gravity.CENTER;background=bg(blue,24)},LinearLayout.LayoutParams(dp(76),dp(76)).apply{gravity=Gravity.CENTER})
  root.addView(txt("GTA Chat",29f,Color.rgb(28,43,65),true).apply{gravity=Gravity.CENTER;setPadding(0,dp(18),0,dp(4))})
  root.addView(txt("E-posta ve şifrenle devam et",14f,Color.GRAY).apply{gravity=Gravity.CENTER;setPadding(0,0,0,dp(22))})
  emailInput=EditText(this).apply{hint="E-posta adresi";inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;setSingleLine(true);background=bg(Color.WHITE);setPadding(dp(15),0,dp(15),0)}
  root.addView(emailInput,LinearLayout.LayoutParams(-1,dp(54)))
  passInput=EditText(this).apply{hint="Şifre (en az 8 karakter)";inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;setSingleLine(true);background=bg(Color.WHITE);setPadding(dp(15),0,dp(15),0)}
  root.addView(passInput,LinearLayout.LayoutParams(-1,dp(54)).apply{topMargin=dp(10)})
  val login=txt("Giriş yap",16f,Color.WHITE,true).apply{gravity=Gravity.CENTER;background=bg(blue);isClickable=true;setOnClickListener{auth("login")}}
  root.addView(login,LinearLayout.LayoutParams(-1,dp(52)).apply{topMargin=dp(16)})
  val register=Button(this).apply{text="Kayıt ol";textSize=15f;isAllCaps=false;setTextColor(blue);background=bg(Color.WHITE);isClickable=true;isFocusable=true;minHeight=dp(52);setOnClickListener{Toast.makeText(this@ChatActivity,"Kayıt isteği gönderiliyor…",Toast.LENGTH_SHORT).show();auth("register")}}
  root.addView(register,LinearLayout.LayoutParams(-1,dp(56)).apply{topMargin=dp(4)})
  setContentView(root)
 }
 private fun auth(action:String){
  val e=emailInput.text.toString().trim().lowercase();val p=passInput.text.toString()
  if(!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()){emailInput.error="Geçerli e-posta gir";return}
  if(p.length<8){passInput.error="Şifre en az 8 karakter olmalı";return}
  val body=JSONObject().put("email",e).put("password",p).toString().toRequestBody("application/json".toMediaType())
  val req=Request.Builder().url(baseUrl+"/auth/"+action).post(body).build()
  client.newCall(req).enqueue(object:Callback{
   override fun onFailure(call:Call,e:java.io.IOException){runOnUiThread{Toast.makeText(this@ChatActivity,"Sunucuya ulaşılamadı. Tekrar dene.",Toast.LENGTH_LONG).show()}}
   override fun onResponse(call:Call,response:Response){
    val raw=response.body?.string().orEmpty();val data=try{JSONObject(raw)}catch(_:Exception){JSONObject()}
    runOnUiThread{
     if(!response.isSuccessful){val detail=data.optString("error").ifBlank{data.optString("message").ifBlank{raw.trim().take(180).ifBlank{"Sunucudan boş yanıt geldi."}}};Toast.makeText(this@ChatActivity,"Kayıt başarısız (HTTP ${response.code}): $detail",Toast.LENGTH_LONG).show();return@runOnUiThread}
     token=data.optString("token");email=data.optString("email",e);myName=data.optString("username",e.substringBefore("@"));connect()
    }
   }
  })
 }
 private fun api(path:String,callback:(JSONObject)->Unit){
  val req=Request.Builder().url(baseUrl+path).header("Authorization","Bearer "+token).get().build()
  client.newCall(req).enqueue(object:Callback{
   override fun onFailure(call:Call,e:java.io.IOException){}
   override fun onResponse(call:Call,response:Response){val raw=response.body?.string().orEmpty();val data=try{JSONObject(raw)}catch(_:Exception){JSONObject()};runOnUiThread{callback(data)}}
  })
 }
 private fun connect(){
  val req=Request.Builder().url("wss://gta-chat-server.onrender.com/ws").header("Authorization","Bearer "+token).build()
  socket=client.newWebSocket(req,object:WebSocketListener(){
   override fun onOpen(ws:WebSocket,r:Response){connected=true;runOnUiThread{home();loadHistory()}}
   override fun onMessage(ws:WebSocket,t:String){runOnUiThread{receive(t)}}
   override fun onFailure(ws:WebSocket,t:Throwable,r:Response?){connected=false;runOnUiThread{Toast.makeText(this@ChatActivity,"Bağlantı koptu. Tekrar giriş yap.",Toast.LENGTH_LONG).show()}}
   override fun onClosed(ws:WebSocket,c:Int,r:String){connected=false}
  })
 }
 private fun home(){
  root=base();val top=LinearLayout(this).apply{orientation=1;setBackgroundColor(Color.WHITE);setPadding(dp(20),dp(18),dp(20),dp(14))}
  val line=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
  line.addView(txt("GTA Chat",25f,Color.rgb(28,43,65),true),LinearLayout.LayoutParams(0,-2,1f))
  line.addView(txt("Çıkış",13f,blue,true).apply{isClickable=true;setOnClickListener{socket?.close(1000,"logout");token="";peer=null;login()}})
  top.addView(line);top.addView(txt(email,13f,Color.GRAY).apply{setPadding(0,dp(5),0,0)})
  search=EditText(this).apply{hint="Kişi ara";setSingleLine(true);background=bg(pale);setPadding(dp(14),0,dp(14),0)}
  top.addView(search,LinearLayout.LayoutParams(-1,dp(45)).apply{topMargin=dp(14)});root.addView(top)
  val tabs=LinearLayout(this).apply{setBackgroundColor(Color.WHITE);setPadding(dp(16),dp(8),dp(16),dp(12))}
  val a=txt("Sohbetler",15f,blue,true).apply{gravity=Gravity.CENTER;isClickable=true}
  val b=txt("Kişiler",15f,Color.GRAY,true).apply{gravity=Gravity.CENTER;isClickable=true}
  tabs.addView(a,LinearLayout.LayoutParams(0,dp(42),1f));tabs.addView(b,LinearLayout.LayoutParams(0,dp(42),1f));root.addView(tabs)
  content=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(14),dp(18),dp(10))}
  root.addView(content,LinearLayout.LayoutParams(-1,0,1f));list()
  a.setOnClickListener{list()};b.setOnClickListener{contacts()}
  search.addTextChangedListener(object:android.text.TextWatcher{override fun beforeTextChanged(s:CharSequence?,st:Int,c:Int,a:Int){};override fun onTextChanged(s:CharSequence?,st:Int,b:Int,c:Int){list(s.toString())};override fun afterTextChanged(e:android.text.Editable?) {}})
  setContentView(root)
 }
 private fun section(s:String){content.addView(txt(s,13f,Color.GRAY,true).apply{setPadding(dp(2),dp(8),0,dp(12))})}
 private fun avatar(s:String)=txt(s.take(1).uppercase(),17f,Color.WHITE,true).apply{gravity=Gravity.CENTER;background=bg(blue,40);layoutParams=LinearLayout.LayoutParams(dp(46),dp(46))}
 private fun list(filter:String=""){
  if(!::content.isInitialized||peer!=null)return
  content.removeAllViews();section("MESAJLAR")
  val row=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;background=bg(Color.WHITE);setPadding(dp(12),dp(13),dp(12),dp(13));isClickable=true}
  row.addView(avatar("G"));val col=LinearLayout(this).apply{orientation=1;setPadding(dp(12),0,0,0)}
  col.addView(txt("Genel sohbet",16f,ink,true));col.addView(txt("Kaydedilen topluluk mesajları",13f,Color.GRAY))
  row.addView(col,LinearLayout.LayoutParams(0,-2,1f));row.addView(txt("›",28f,Color.LTGRAY));row.setOnClickListener{conversation(null)}
  if(filter.isBlank()||"genel sohbet".contains(filter,true))content.addView(row)
  section("KULLANICILAR · "+users.size)
  val found=users.filter{it!=myName&&(filter.isBlank()||it.contains(filter,true))}
  if(found.isEmpty())content.addView(txt("Şu an çevrimiçi başka kullanıcı yok.",14f,Color.GRAY))
  found.forEach{person(it)}
 }
 private fun contacts(){content.removeAllViews();section("KİŞİLER");val other=users.filter{it!=myName};other.forEach{person(it)};if(other.isEmpty())content.addView(txt("Çevrimiçi kişiler burada görünür.",14f,Color.GRAY))}
 private fun person(p:String){
  val row=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;background=bg(Color.WHITE);setPadding(dp(12),dp(11),dp(12),dp(11));isClickable=true}
  row.addView(avatar(p));row.addView(txt(p,15f,ink,true),LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(12)})
  row.addView(txt("Mesaj  ›",13f,blue,true));row.setOnClickListener{conversation(p)}
  content.addView(row,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(8)})
 }
 private fun conversation(target:String?){
  peer=target;root.removeAllViews()
  val head=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setBackgroundColor(Color.WHITE);setPadding(dp(14),dp(12),dp(14),dp(12))}
  head.addView(txt("‹",34f,blue).apply{gravity=Gravity.CENTER;isClickable=true;setOnClickListener{peer=null;home()}},LinearLayout.LayoutParams(dp(42),dp(48)))
  head.addView(avatar(target?:"G"));val title=LinearLayout(this).apply{orientation=1;setPadding(dp(11),0,0,0)}
  title.addView(txt(target?:"Genel sohbet",17f,ink,true));title.addView(txt(if(target==null)"Topluluk" else "Özel mesaj",12f,Color.GRAY));head.addView(title);root.addView(head)
  scroller=ScrollView(this).apply{isFillViewport=true;setPadding(dp(12),dp(12),dp(12),dp(12))}
  messages=LinearLayout(this).apply{orientation=1};scroller.addView(messages);root.addView(scroller,LinearLayout.LayoutParams(-1,0,1f))
  val bar=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setBackgroundColor(Color.WHITE);setPadding(dp(10),dp(9),dp(10),dp(9))}
  input=EditText(this).apply{hint="Mesaj yaz…";setSingleLine(true);imeOptions=EditorInfo.IME_ACTION_SEND;background=bg(pale,22);setPadding(dp(15),0,dp(15),0);setOnEditorActionListener{_,a,_->if(a==EditorInfo.IME_ACTION_SEND){send();true}else false}}
  bar.addView(input,LinearLayout.LayoutParams(0,dp(48),1f))
  bar.addView(txt("➤",20f,Color.WHITE,true).apply{gravity=Gravity.CENTER;background=bg(blue,40);isClickable=true;setOnClickListener{send()}},LinearLayout.LayoutParams(dp(48),dp(48)).apply{leftMargin=dp(8)})
  root.addView(bar);setContentView(root);loadHistory()
 }
 private fun loadHistory(){
  if(!::messages.isInitialized)return
  val path=if(peer==null)"/messages" else "/messages?peer="+URLEncoder.encode(peer,"UTF-8")
  api(path){data->if(peer!=null||root.indexOfChild(messages)>=0){messages.removeAllViews();val arr=data.optJSONArray("messages")?:JSONArray();for(i in 0 until arr.length()){val m=arr.optJSONObject(i)?:continue;val sender=if(m.has("from"))m.optString("from") else m.optString("username");bubble(m.optString("text"),sender==myName,sender)}}}
 }
 private fun send(){
  val body=input.text.toString().trim();if(body.isBlank())return
  if(!connected){Toast.makeText(this,"Bağlantı yok",Toast.LENGTH_SHORT).show();return}
  val msg=JSONObject().put("type",if(peer==null)"chat" else "dm").put("text",body);if(peer!=null)msg.put("to",peer)
  if(socket?.send(msg.toString())==true)input.text.clear() else Toast.makeText(this,"Gönderilemedi",Toast.LENGTH_SHORT).show()
 }
 private fun receive(raw:String){try{val d=JSONObject(raw);when(d.optString("type")){
  "presence"->{val a=d.optJSONArray("users");users=if(a==null)emptyList() else (0 until a.length()).map{a.optString(it)}.distinct();if(peer==null&&::content.isInitialized&&root.indexOfChild(content)>=0)list()}
  "chat"->if(peer==null)bubble(d.optString("text"),d.optString("username")==myName,d.optString("username"))
  "dm"->{val from=d.optString("from");val to=d.optString("to");if(peer!=null&&(from==peer||to==peer))bubble(d.optString("text"),from==myName,from)}
  "error"->Toast.makeText(this,d.optString("text"),Toast.LENGTH_SHORT).show()
 }}catch(_:Exception){}}
 private fun bubble(body:String,mine:Boolean,sender:String){
  if(!::messages.isInitialized)return
  val wrap=LinearLayout(this).apply{orientation=1;gravity=if(mine)Gravity.END else Gravity.START;setPadding(0,dp(3),0,dp(3))}
  if(!mine)wrap.addView(txt(sender,11f,blue,true))
  wrap.addView(txt(body,15f,if(mine)Color.WHITE else ink).apply{background=bg(if(mine)blue else Color.WHITE);setPadding(dp(13),dp(10),dp(13),dp(10));maxWidth=(resources.displayMetrics.widthPixels*.78f).toInt()})
  messages.addView(wrap,LinearLayout.LayoutParams(-1,-2));scroller.post{scroller.fullScroll(View.FOCUS_DOWN)}
 }
 @Deprecated("Deprecated") override fun onBackPressed(){if(peer!=null||::messages.isInitialized){peer=null;home()}else super.onBackPressed()}
 override fun onDestroy(){socket?.close(1000,"closed");client.dispatcher.executorService.shutdown();super.onDestroy()}
}