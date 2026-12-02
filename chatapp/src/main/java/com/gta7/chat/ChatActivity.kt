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
import android.text.*
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ChatActivity : Activity() {
 private val blue=Color.rgb(45,125,235); private val pale=Color.rgb(241,246,252); private val ink=Color.rgb(35,48,67)
 private val client by lazy { OkHttpClient.Builder().pingInterval(25,TimeUnit.SECONDS).build() }
 private var socket:WebSocket?=null; private var connected=false; private var myName=""; private var peer:String?=null; private var users=listOf<String>()
 private lateinit var root:LinearLayout; private lateinit var content:LinearLayout; private lateinit var name:EditText; private lateinit var search:EditText; private lateinit var input:EditText; private lateinit var messages:LinearLayout; private lateinit var scroller:ScrollView
 private fun dp(n:Int)= (n*resources.displayMetrics.density).toInt()
 private fun bg(c:Int,r:Int=16)=GradientDrawable().apply{setColor(c);cornerRadius=dp(r).toFloat()}
 private fun txt(s:String,z:Float,c:Int,b:Boolean=false)=TextView(this).apply{text=s;textSize=z;setTextColor(c);if(b)setTypeface(typeface,Typeface.BOLD)}
 private fun base()=LinearLayout(this).apply{orientation=1;setBackgroundColor(pale)}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);login()}
 private fun login(){
  root=base().apply{gravity=Gravity.CENTER;setPadding(dp(25),dp(20),dp(25),dp(20))}
  root.addView(txt("G",42f,Color.WHITE,true).apply{gravity=Gravity.CENTER;background=bg(blue,24)},LinearLayout.LayoutParams(dp(76),dp(76)).apply{gravity=Gravity.CENTER})
  root.addView(txt("GTA Chat",30f,Color.rgb(28,43,65),true).apply{gravity=Gravity.CENTER;setPadding(0,dp(20),0,dp(5))})
  root.addView(txt("Mesajlaşmanın yeni ve sade yolu",15f,Color.GRAY).apply{gravity=Gravity.CENTER;setPadding(0,0,0,dp(25))})
  name=EditText(this).apply{hint="Kullanıcı adın";setSingleLine(true);background=bg(Color.WHITE);setPadding(dp(15),0,dp(15),0)}
  root.addView(name,LinearLayout.LayoutParams(-1,dp(54)))
  root.addView(txt("Sohbete başla",16f,Color.WHITE,true).apply{gravity=Gravity.CENTER;background=bg(blue);isClickable=true;setOnClickListener{
   myName=name.text.toString().trim().take(32);if(myName.isBlank()){name.error="Kullanıcı adı gir";return@setOnClickListener};connect()
  }},LinearLayout.LayoutParams(-1,dp(54)).apply{topMargin=dp(14)})
  setContentView(root)
 }
 private fun connect(){
  socket=client.newWebSocket(Request.Builder().url("wss://gta-chat-server.onrender.com/ws").build(),object:WebSocketListener(){
   override fun onOpen(ws:WebSocket,r:Response){connected=true;ws.send(JSONObject().put("type","join").put("username",myName).toString());runOnUiThread{home()}}
   override fun onMessage(ws:WebSocket,t:String){runOnUiThread{receive(t)}}
   override fun onFailure(ws:WebSocket,t:Throwable,r:Response?){connected=false;runOnUiThread{Toast.makeText(this@ChatActivity,"Bağlanamadı. Tekrar dene.",Toast.LENGTH_LONG).show()}}
   override fun onClosed(ws:WebSocket,c:Int,r:String){connected=false}
  })
 }
 private fun home(){
  root=base()
  val top=LinearLayout(this).apply{orientation=1;setBackgroundColor(Color.WHITE);setPadding(dp(20),dp(18),dp(20),dp(14))}
  val line=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
  line.addView(txt("GTA Chat",25f,Color.rgb(28,43,65),true),LinearLayout.LayoutParams(0,-2,1f));line.addView(txt("● Çevrimiçi",13f,Color.rgb(25,160,105),true));top.addView(line)
  top.addView(txt("Merhaba, "+myName,14f,Color.GRAY).apply{setPadding(0,dp(5),0,0)})
  search=EditText(this).apply{hint="Sohbet veya kişi ara";setSingleLine(true);textSize=14f;background=bg(pale);setPadding(dp(14),0,dp(14),0)}
  top.addView(search,LinearLayout.LayoutParams(-1,dp(46)).apply{topMargin=dp(15)});root.addView(top)
  val tabs=LinearLayout(this).apply{setBackgroundColor(Color.WHITE);setPadding(dp(16),dp(8),dp(16),dp(12))}
  val t1=txt("Sohbetler",15f,blue,true).apply{gravity=Gravity.CENTER;background=bg(Color.rgb(235,243,255),12);isClickable=true}
  val t2=txt("Kişiler",15f,Color.GRAY,true).apply{gravity=Gravity.CENTER;isClickable=true}
  tabs.addView(t1,LinearLayout.LayoutParams(0,dp(42),1f));tabs.addView(t2,LinearLayout.LayoutParams(0,dp(42),1f));root.addView(tabs)
  content=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(14),dp(18),dp(10))};root.addView(content,LinearLayout.LayoutParams(-1,0,1f))
  list()
  t1.setOnClickListener{list()};t2.setOnClickListener{contacts()}
  search.addTextChangedListener(object:TextWatcher{override fun beforeTextChanged(s:CharSequence?,st:Int,c:Int,a:Int){};override fun onTextChanged(s:CharSequence?,st:Int,b:Int,c:Int){list(s.toString())};override fun afterTextChanged(e:Editable?) {}})
  setContentView(root)
 }
 private fun section(s:String){content.addView(txt(s,13f,Color.GRAY,true).apply{setPadding(dp(2),dp(8),0,dp(12))})}
 private fun avatar(s:String)=txt(s.take(1).uppercase(),17f,Color.WHITE,true).apply{gravity=Gravity.CENTER;background=bg(blue,40);layoutParams=LinearLayout.LayoutParams(dp(48),dp(48))}
 private fun list(filter:String=""){
  if(!::content.isInitialized||peer!=null)return
  content.removeAllViews();section("MESAJLAR")
  if(filter.isBlank()||"genel sohbet".contains(filter,true)){
   val row=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;background=bg(Color.WHITE);setPadding(dp(12),dp(13),dp(12),dp(13));isClickable=true}
   row.addView(avatar("G"));val col=LinearLayout(this).apply{orientation=1;setPadding(dp(12),0,0,0)}
   col.addView(txt("Genel sohbet",16f,ink,true));col.addView(txt("Herkesle aynı odada konuş",13f,Color.GRAY).apply{setPadding(0,dp(4),0,0)})
   row.addView(col,LinearLayout.LayoutParams(0,-2,1f));row.addView(txt("›",28f,Color.LTGRAY));row.setOnClickListener{conversation(null)};content.addView(row)
  }
  section("ÇEVRİMİÇİ KİŞİLER ("+users.size+")")
  val found=users.filter{it!=myName&&(filter.isBlank()||it.contains(filter,true))}
  if(found.isEmpty())content.addView(txt("Şu anda başka kimse çevrimiçi değil.",14f,Color.GRAY))
  found.forEach{person(it)}
 }
 private fun contacts(){content.removeAllViews();section("KİŞİLER");val other=users.filter{it!=myName};other.forEach{person(it)};if(other.isEmpty())content.addView(txt("Kişiler çevrimiçi olduğunda burada görünür.",14f,Color.GRAY))}
 private fun person(p:String){
  val row=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;background=bg(Color.WHITE);setPadding(dp(12),dp(11),dp(12),dp(11));isClickable=true}
  row.addView(avatar(p));val col=LinearLayout(this).apply{orientation=1;setPadding(dp(12),0,0,0)}
  col.addView(txt(p,15f,ink,true));col.addView(txt("● Çevrimiçi",12f,Color.rgb(25,160,105)).apply{setPadding(0,dp(3),0,0)})
  row.addView(col,LinearLayout.LayoutParams(0,-2,1f));row.addView(txt("Mesaj  ›",13f,blue,true));row.setOnClickListener{conversation(p)}
  content.addView(row,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(9)})
 }
 private fun conversation(target:String?){
  peer=target;root.removeAllViews()
  val head=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setBackgroundColor(Color.WHITE);setPadding(dp(14),dp(12),dp(14),dp(12))}
  head.addView(txt("‹",34f,blue).apply{gravity=Gravity.CENTER;isClickable=true;setOnClickListener{peer=null;home()}},LinearLayout.LayoutParams(dp(42),dp(48)))
  head.addView(avatar(target?: "G"));val title=LinearLayout(this).apply{orientation=1;setPadding(dp(11),0,0,0)}
  title.addView(txt(target?:"Genel sohbet",17f,ink,true));title.addView(txt(if(target==null)"Topluluk sohbeti" else "Özel sohbet",12f,Color.GRAY));head.addView(title);root.addView(head)
  scroller=ScrollView(this).apply{isFillViewport=true;setPadding(dp(12),dp(12),dp(12),dp(12))}
  messages=LinearLayout(this).apply{orientation=1};scroller.addView(messages);root.addView(scroller,LinearLayout.LayoutParams(-1,0,1f))
  val bar=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setBackgroundColor(Color.WHITE);setPadding(dp(10),dp(9),dp(10),dp(9))}
  input=EditText(this).apply{hint="Mesaj yaz…";setSingleLine(true);imeOptions=EditorInfo.IME_ACTION_SEND;background=bg(pale,22);setPadding(dp(15),0,dp(15),0);setOnEditorActionListener{_,a,_->if(a==EditorInfo.IME_ACTION_SEND){send();true}else false}}
  bar.addView(input,LinearLayout.LayoutParams(0,dp(48),1f))
  bar.addView(txt("➤",20f,Color.WHITE,true).apply{gravity=Gravity.CENTER;background=bg(blue,40);isClickable=true;setOnClickListener{send()}},LinearLayout.LayoutParams(dp(48),dp(48)).apply{leftMargin=dp(8)})
  root.addView(bar);setContentView(root);bubble(if(target==null)"Genel sohbet. Mesajın bu odadaki herkese görünür." else target+" ile özel sohbet.",false,"Sistem")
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
  if(!mine&&sender!="Sistem")wrap.addView(txt(sender,11f,blue,true))
  wrap.addView(txt(body,15f,if(mine)Color.WHITE else ink).apply{background=bg(if(mine)blue else Color.WHITE);setPadding(dp(13),dp(10),dp(13),dp(10));maxWidth=(resources.displayMetrics.widthPixels*.78f).toInt()})
  wrap.addView(txt("Şimdi",10f,Color.GRAY).apply{gravity=if(mine)Gravity.END else Gravity.START})
  messages.addView(wrap,LinearLayout.LayoutParams(-1,-2));scroller.post{scroller.fullScroll(View.FOCUS_DOWN)}
 }
 @Deprecated("Deprecated in Android") override fun onBackPressed(){if(peer!=null||::messages.isInitialized){peer=null;home()}else super.onBackPressed()}
 override fun onDestroy(){socket?.close(1000,"App closed");client.dispatcher.executorService.shutdown();super.onDestroy()}
}