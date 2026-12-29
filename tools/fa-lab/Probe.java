package dev.fa.tvprobe;
import android.app.*;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.graphics.*;
import java.util.*;
import java.io.*;


public class Probe extends Instrumentation {
 static final String PKG="com.mohdev.alathan.test", FIRST="المحتوى", HEAD="الإعدادات", BACK="العودة إلى الأقسام";
 static final String[] OPT={"إظهار الثواني","إظهار الساعة","إظهار مرحلة القمر التقريبية","إظهار مؤشر أونلاين عند تحديث المواقيت","إظهار التاريخ الهجري","إظهار الشروق","إظهار العد التنازلي","إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)","إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)","إظهار شريط المناسبات والعدّادات","تدرّج الخلفية","شريط رقم الإصدار"};
 static final String[] PR={"الفجر","الظهر","العصر","المغرب","العشاء"};
 static final List<String> SECTIONS=Arrays.asList(FIRST,"الطقس","خلفيات الصور","المناسبات والعدّادات","التخطيط والمسافات","أحجام الخطوط","الألوان","النظام");
 static final int UP=19,DOWN=20,OK=23,EXIT=4;
 UiAutomation ui; File dir; PrintWriter log; long start; String stage="";boolean focusOnly,allMode,auditMode,visualMode,panelsMode,nextMode,healthOnly,displayOnly,readOnly,failed;
 String pending; boolean original; String baseline; int keys;
 static long now(){return SystemClock.elapsedRealtime();}
 static void check(boolean b,String m){if(!b)throw new IllegalStateException(m);}
 static String clean(String s){return s.replaceAll("[\\u200e\\u200f\\u2066-\\u2069]","").trim();}
 static class State {
  ArrayList<String> t=new ArrayList<>(), f=new ArrayList<>();
  Rect focus,viewport,clockRect; String clock=""; boolean enabled;
  void scan(AccessibilityNodeInfo n,boolean inside){
   Rect r=new Rect(); n.getBoundsInScreen(r);
   if(n.isScrollable() && viewport==null)viewport=r;
   if(n.isFocused()){focus=r;enabled=n.isEnabled()&&n.isClickable();inside=true;}
   CharSequence raw=n.getText();
   if(raw!=null){
    String a=clean(raw.toString());
    if(!a.isEmpty()){
     t.add(a);
     if(inside && !a.equals("›"))f.add(a);
     if(a.matches("[0-9]{2}:[0-9]{2}(:[0-9]{2})?") && r.top<500 && r.height()>90 && r.left<1000){clock=a;clockRect=r;}
    }
   }
   for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)scan(c,inside);}
  }
  String label(){return f.isEmpty()?"":f.get(0);}
  boolean menu(){return t.contains(HEAD)&&!t.contains(BACK)&&viewport!=null;}
  boolean content(){
   return sub() && viewport!=null && !label().isEmpty() &&
     t.contains("إعادة تحميل المواقيت") && t.contains(OPT[0]) &&
     (t.contains("رابط المسجد على mawaqit.net") || t.contains(OPT[1]));
  }
  boolean sub(){return t.contains(BACK);}
  boolean dash(){return !sub()&&!t.contains(HEAD)&&t.contains("الفجر")&&t.contains("العشاء")&&viewport==null;}
  String sig(){return menu()+"|"+sub()+"|"+f.toString();}
  boolean value(){String v=f.toString();boolean on=v.contains("ON"),off=v.contains("OFF");check(on!=off,"Unknown switch "+v);return on;}
  String prayers(){
   StringBuilder b=new StringBuilder();
   for(String p:PR){int i=t.indexOf(p); check(i>=0&&i+2<t.size()&&t.get(i+1).matches("[0-9]{2}:[0-9]{2}")&&t.get(i+2).matches("الإقامة +[0-9]{2}:[0-9]{2}"),"Missing prayer/iqama "+p);b.append(t.get(i+1)).append(" ").append(t.get(i+2)).append(" / ");}
   return b.toString();
  }
  boolean moon(){for(String a:t)if(a.matches(".*[🌑🌒🌓🌔🌕🌖🌗🌘].*")||a.contains("هـ")&&a.contains("%"))return true;return false;}
 }
 State read(){
  AccessibilityNodeInfo n=ui.getRootInActiveWindow(); State s=new State();
  if(n==null)return s;
  check(PKG.contentEquals(String.valueOf(n.getPackageName())),"Unexpected foreground package "+n.getPackageName());
  s.scan(n,false);return s;
 }
 void note(String m){log.println((now()-start)+" ms | "+m);log.flush();}
 void result(boolean ok,String m){note((ok?"PASS ":"REVIEW ")+m);if(!ok)failed=true;}
 void image(String name)throws Exception{
  read(); Bitmap b=ui.takeScreenshot(); if(b==null){note("No image "+name);return;}
  try(FileOutputStream o=new FileOutputStream(new File(dir,stage+name+".jpg"))){b.compress(Bitmap.CompressFormat.JPEG,90,o);}finally{b.recycle();}
 }
 State ready(){
  long end=now()+2600; do{State s=read();if(s.dash()||((s.menu()||s.sub())&&!s.label().isEmpty()))return s;SystemClock.sleep(60);}while(now()<end);
  throw new IllegalStateException("Expected dashboard or Arabic settings");
 }
 State key(State prev,int k){
  check(++keys<=(allMode?750:350),"Key limit");
  State guard=read();check(guard.sig().equals(prev.sig())&&(guard.menu()||guard.sub()||guard.dash()),"Focus changed externally");
  if(k==OK)check(guard.dash()||guard.enabled&&(guard.menu()&&SECTIONS.contains(guard.label())||guard.sub()&&Arrays.asList(OPT).contains(guard.label())&&guard.label().equals(pending)),"Unsafe selection "+guard.f);
  long down=SystemClock.uptimeMillis();
  for(int action=0;action<2;action++)check(ui.injectInputEvent(new KeyEvent(down,SystemClock.uptimeMillis(),action,k,0,0,-1,0,0,InputDevice.SOURCE_DPAD),true),"Key injection failed");
  long end=now()+((k==UP||k==DOWN)?650:2300);
  SystemClock.sleep(k==UP||k==DOWN?45:100);
  do{
   State s=read();
   if(!s.sig().equals(prev.sig())&&(s.dash()||((s.sub()||s.menu())&&!s.label().isEmpty()))){
    SystemClock.sleep(k==UP||k==DOWN?45:100);State last=read();if(last.sig().equals(s.sig()))return last;
   }
   SystemClock.sleep(35);
  }while(now()<end);
  return ready();
 }
 State categories(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.dash())s=key(s,OK);
  check(s.menu(),"Expected categories");
  for(int i=0;i<24&&!FIRST.equals(s.label());i++){s=key(s,UP);check(s.menu(),"Left menu");}
  check(FIRST.equals(s.label()),"Content unreachable");return s;
 }
 State dashboard(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.menu())s=key(s,EXIT);
  check(s.dash(),"Dashboard missing");SystemClock.sleep(240);s=ready();check(s.dash(),"Not dashboard");
  String data=s.prayers();if(baseline==null)baseline=data;
  result(data.equals(baseline),"Prayer/iqama "+data);
  note("Clock "+s.clock+" "+s.clockRect+" moon="+s.moon()+" weather="+s.t.toString().contains("°C"));
  return s;
 }
 void inspect(String tag,State s)throws Exception{
  if(s.viewport!=null&&s.focus!=null&&!s.viewport.contains(s.focus)){SystemClock.sleep(260);s=read();}
  boolean ok=s.focus!=null&&s.enabled&&(s.viewport==null||s.viewport.contains(s.focus));
  result(ok,tag+" "+s.f+" "+s.focus+" viewport="+s.viewport);
  if(!ok)image("review-"+keys);
 }
 ArrayList<String> names=new ArrayList<>();
 State walk(State s,String tag,boolean menu)throws Exception{
  HashSet<String> seen=new HashSet<>(); int repeats=0;
  for(int i=0;i<42;i++){
   check(menu?s.menu():s.sub(),"Unexpected screen "+tag);
   if(seen.add(s.f.toString())){
    inspect(tag,s);
    if(menu){names.add(s.label());if(s.label().equals("النظام"))image("system");}
   }else if(repeats==0){note("Repeated row or wrap "+s.f);break;}
   State next=key(s,DOWN);
   if(next.sig().equals(s.sig())){if(++repeats==2){note("DOWN boundary "+tag+" "+s.f);return next;}}
   else repeats=0;
   s=next;
   if(i==41)result(false,"Scan limit "+tag);
  }return s;
 }
 void discovery()throws Exception{
  State s=walk(categories(),"category",true);image("bottom");
  result(names.containsAll(SECTIONS),"Known categories reached "+names);
  boolean reverse=s.label().equals(names.get(names.size()-1));
  for(int i=names.size()-2;i>=0&&reverse;i--){s=key(s,UP);inspect("up",s);reverse=names.get(i).equals(s.label());}
  result(reverse&&s.label().equals(FIRST),"Reverse order");
  s=categories();image("top");
  for(String name:names){
   if(!SECTIONS.contains(name)){note(name.equals("إغلاق")?"SKIP close button":"SKIP unknown section "+name);continue;}
   s=ready();
   if(!s.menu()||names.indexOf(s.label())<0||names.indexOf(s.label())>names.indexOf(name))s=categories();
   for(int i=0;i<24&&!s.label().equals(name);i++){s=key(s,DOWN);check(s.menu(),"Menu lost");}
   check(s.menu()&&s.label().equals(name),"Cannot locate "+name);
   s=key(s,OK);check(s.sub(),"Unexpected category "+name);
   note("Section "+name+" "+s.t);image("section-"+names.indexOf(name));
   walk(s,name,false);s=ready();check(s.sub(),"Submenu lost");
   s=key(s,EXIT);check(s.menu(),"Return failed");
   result(s.label().equals(name),"Back from "+name+" -> "+s.label());
  }
 }
 State option(String label){
  if(label.equals(OPT[10])||label.equals(OPT[11])){
   int dest=label.equals(OPT[10])?6:7;
   State s=categories();
   for(int k=1;k<=dest;k++){s=key(s,DOWN);check(s.menu()&&s.label().equals(SECTIONS.get(k)),"Wrong section");}
   s=key(s,OK);
   for(int k=0;k<4&&s.sub()&&!s.label().equals(label);k++)s=key(s,DOWN);
   check(s.sub()&&s.enabled&&s.label().equals(label),"Wrong switch "+s.f);s.value();return s;
  }
  if(label.equals(OPT[8])||label.equals(OPT[9])){
   int dest=label.equals(OPT[8])?2:3;
   State s=categories();
   for(int i=1;i<=dest;i++){s=key(s,DOWN);check(s.menu()&&s.label().equals(SECTIONS.get(i)),"Category mismatch");}
   s=key(s,OK);check(s.sub()&&s.enabled&&label.equals(s.label()),"Unexpected switch "+s.f);
   s.value();return s;
  }
  if(label.equals(OPT[7])){
   State row=key(categories(),DOWN);
   check(row.menu()&&row.label().equals("الطقس"),"Weather category missing");
   State sw=key(row,OK);
   check(sw.sub()&&sw.enabled&&sw.label().equals(label),"Weather switch missing "+sw.f);
   sw.value();return sw;
  }
  State s=key(categories(),OK);
  long limit=now()+1800;
  while(!s.content() && now()<limit){SystemClock.sleep(60);s=read();}
  if(!s.content())note("Unexpected screen "+s.t);
  check(s.content(),"Content controls missing, focus="+s.f);
  if(Arrays.asList(OPT).contains(s.label())&&!s.label().equals(label)){
   for(int i=0;i<8&&!s.label().equals(label)&&Arrays.asList(OPT).indexOf(s.label())>Arrays.asList(OPT).indexOf(label);i++){
    s=key(s,UP);check(s.sub(),"Left content");
   }
  }
  for(int i=0;i<15&&!s.label().equals(label);i++){State next=key(s,DOWN);check(next.sub()&&!next.sig().equals(s.sig()),"Missing "+label);s=next;}
  check(s.enabled&&label.equals(s.label()),"Wrong option");s.value();return s;
 }
 void restore(){
  if(pending==null)return;
  State s=ready();if(!s.sub()||!s.enabled||!pending.equals(s.label()))s=option(pending);if(s.value()!=original)s=key(s,OK);
  check(s.label().equals(pending)&&s.value()==original,"Restore failed "+pending);
  note("RESTORED "+pending+"="+original);pending=null;
 }
 void display()throws Exception{
  State base=dashboard();image("baseline");
  note("Before changes: "+base.t);
  for(int i=0;i<4;i++){
   String label=OPT[i];State s=option(label);original=s.value();pending=label;note("ORIGINAL "+label+"="+original);
   try{
    State after=key(s,OK);
    check(after.label().equals(label)&&after.value()!=original,"Switch did not change "+label);
    result(true,"Toggle "+label);
    State d=dashboard();image("changed-"+i);
    if(i==0&&base.clock.isEmpty())result(false,"Cannot compare seconds with clock hidden");
    if(i==0&&!base.clock.isEmpty())result(d.clock.length()==(original?5:8),"Seconds "+d.clock+" "+d.clockRect);
    if(i==0&&base.clockRect!=null&&d.clockRect!=null)note("Clock box center delta px="+(d.clockRect.centerX()-base.clockRect.centerX())+","+(d.clockRect.centerY()-base.clockRect.centerY()));
    if(i==1)result(d.clock.isEmpty()==original,"Clock visibility");
    if(i==2)result(d.moon()!=original,"Moon visibility");
    if(i==3)note("Online indicator: switch only, no reload");
   }finally{restore();}
   State back=dashboard();result(back.clock.length()==base.clock.length()&&back.moon()==base.moon(),"Restored display "+label);
  }
  image("restored");
 }
 static final String[] URLS={
  "https://mawaqit.net/ar/byty-saarbrucken-66115-germany",
  "https://api.open-meteo.com/v1/forecast?latitude=49.23&longitude=7.00&current=temperature_2m",
  "https://geocoding-api.open-meteo.com/v1/search?name=Saarbr%C3%BCcken&count=1&countryCode=DE"
 };
 static boolean marker(int i,String raw){
  String body=raw.toLowerCase(Locale.ROOT).replaceAll("\\s+","");
  if(i==0)return body.contains("<html")&&body.contains("saarbr")&&!body.contains("justamoment");
  if(i==1)return body.contains("\"current\":{")&&body.matches("(?s).*\"temperature_2m\":-?[0-9].*");
  return body.contains("\"results\":[{")&&body.contains("saarbr")&&body.contains("\"latitude\":");
 }
 static boolean allowed(java.net.URL u){
  return "https".equalsIgnoreCase(u.getProtocol())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)
   &&("mawaqit.net".equalsIgnoreCase(u.getHost())||"www.mawaqit.net".equalsIgnoreCase(u.getHost()));
 }
 static String fetch(int i){
  long t=now();javax.net.ssl.HttpsURLConnection c=null;
  String chain="";
  try{
   java.net.URL target=new java.net.URL(URLS[i]);
   Set<String> seen=new HashSet<>();
   for(int hop=0;;hop++){
   if(!seen.add(target.toString()))return chain+"loop";
   c=(javax.net.ssl.HttpsURLConnection)target.openConnection();
   c.setConnectTimeout(5000);c.setReadTimeout(6000);c.setUseCaches(false);
   c.setInstanceFollowRedirects(false);
   int code=c.getResponseCode();
   if(i==0 && (code==301||code==302||code==303||code==307||code==308)){
    String loc=c.getHeaderField("Location");chain+=code+"->";
    if(loc==null||hop>=4)return chain+"missing location or limit";
    target=target.toURI().resolve(loc).toURL();
    if(!allowed(target))return chain+"refused host="+target.getHost();
    chain+=target.getHost()+" ";
    c.disconnect();continue;
   }
   String meta=chain+"HTTP="+code+" type="+c.getContentType()+" TLS="+c.getCipherSuite();
   if(code!=200)return meta+" ms="+(now()-t);
   ByteArrayOutputStream body=new ByteArrayOutputStream();
   try(InputStream in=c.getInputStream()){
    byte[] buf=new byte[8192];int n;
    while(body.size()<524288 && now()-t<12000 && (n=in.read(buf))!=-1)body.write(buf,0,n);
   }
   return meta+" bytes="+body.size()+" marker="+marker(i,body.toString("UTF-8"))+" ms="+(now()-t);
   }
  }catch(Exception e){return chain+e.getClass().getSimpleName()+" ms="+(now()-t);}
  finally{if(c!=null)c.disconnect();}
 }
 static String status(State s){
  String all=s.t.toString();
  boolean warn=all.contains("مواقيت المسجد")||all.contains("المواقيت المحفوظة")||all.contains("⚠");
  String weather=all.contains("تحميل الطقس")?"LOADING":all.contains("الطقس غير متاح")?"UNAVAILABLE":
    all.contains("°C")&&all.contains("آخر تحديث")?(s.t.stream().anyMatch(x->x.contains("آخر تحديث")&&x.contains("محفوظ"))?"CACHED":"VISIBLE"):"UNKNOWN";
  return "warning="+warn+" weather="+weather;
 }
 void health()throws Exception{
  State s=dashboard();note("Initial "+s.t);image("initial");
  java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(3);
  ArrayList<java.util.concurrent.Future<String>> jobs=new ArrayList<>();
  try{
   long until=now()+20000;
   for(int i=0;i<3;i++){final int index=i;jobs.add(pool.submit(()->fetch(index)));}
   int stable=0;
   do{
    s=ready();check(s.dash(),"Dashboard lost");
    String view=status(s);note("UI "+view+" clock="+s.clock);
    stable=view.equals("warning=false weather=VISIBLE")?stable+1:0;
    boolean done=true;for(java.util.concurrent.Future<String> f:jobs)done&=f.isDone();
    if(stable>=2&&done||now()>=until)break;
    SystemClock.sleep(1500);
   }while(true);
   for(int i=0;i<3;i++){
    String detail=jobs.get(i).isDone()?jobs.get(i).get():"TIMEOUT";
    result(detail.contains(" marker=true "),"HTTPS "+new java.net.URL(URLS[i]).getHost()+" "+detail);
   }
   result(stable>=2,"Two consecutive clear dashboard samples");
   result(s.prayers().equals(baseline),"Prayer/iqama unchanged");
   note("Last "+s.t);image("final");
  }finally{pool.shutdownNow();}
 }
 static boolean extraVisible(State s,int i){
  for(String x:s.t)if(i==4?x.matches(".*[0-9٠-٩]{4} *هـ.*"):x.equals("الشروق"))return true;
  return false;
 }
 void extra()throws Exception{
  State base=dashboard();
  for(int i=4;i<6;i++){
   State s=option(OPT[i]);original=s.value();
   check(extraVisible(base,i)==original,"Unexpected baseline "+OPT[i]);
   pending=OPT[i];note("ORIGINAL "+pending+"="+original);
   String name=i==4?"Hijri":"Sunrise";
   try{
    State after=key(s,OK);
    check(after.label().equals(pending)&&after.value()!=original,"Switch did not change");
    State d=dashboard();image("changed-"+name);
    result(extraVisible(d,i)!=original,"Toggle "+name);
   }finally{restore();}
   State back=dashboard();result(extraVisible(back,i)==original,"Restored display "+name);
  }
  image("restored-extra");
 }
 static boolean panel(State s,int i){
  if(i==7)return s.t.stream().anyMatch(x->x.contains("Open-Meteo")||x.contains("°C")||x.contains("الطقس"));
  int times=0;
  for(String x:s.t)if(x.matches("[0-9]{2}:[0-9]{2}:[0-9]{2}"))times++;
  return times>(s.clock.length()==8?1:0);
 }
 static boolean city(State s){return s.t.stream().anyMatch(x->x.contains("Saarbrücken, Saarland, DE"));}
 void panels()throws Exception{
  State base=dashboard();image("before");
  for(int i=6;i<=7;i++){
   String name=i==6?"Countdown":"Weather";
   State s=option(OPT[i]);original=s.value();
   if(!original||!panel(base,i)||i==7&&!city(base)){
    result(false,"Skipped "+name+" (disabled or baseline missing)");base=dashboard();continue;
   }
   pending=OPT[i];note("ORIGINAL "+name+"="+original);
   try{
    State after=key(s,OK);
    check(after.label().equals(pending)&&!after.value(),"Switch did not change");
    State d=dashboard();image("hidden-"+name);
    note("Hidden "+name+" "+d.t);
    result(!panel(d,i)&&(i!=7||!city(d)),"Toggle "+name);
   }finally{restore();}
   base=dashboard();
   if(i==7){
    long end=now()+12000;
    while(!(city(base)&&status(base).endsWith("=VISIBLE"))&&now()<end){
     SystemClock.sleep(500);base=ready();check(base.dash(),"Dashboard lost");
    }
    result(city(base)&&status(base).endsWith("=VISIBLE"),"Weather city and data "+status(base));
    result(base.prayers().equals(baseline),"Final prayer/iqama");
   }
   note("After "+name+" "+base.t);image("restored-"+name);
   result(panel(base,i),"Restored display "+name);
  }
 }
 int[] sampleBg(){return capture(false);}
 int[] capture(boolean edges){
  Bitmap b=ui.takeScreenshot();check(b!=null,"Missing screenshot");
  try{
   int[] a=new int[300];int k=0;
   if(edges){
    for(int y=0;y<50;y++)for(int x:new int[]{1,2,3,97,98,99})
     a[k++]=b.getPixel(x*b.getWidth()/100,(20+y*3)*b.getHeight()/200);
   }else for(int y=2;y<12;y++)for(int x=20;x<80;x+=2)a[k++]=b.getPixel(x*b.getWidth()/100,y*b.getHeight()/100);
   return a;
  }finally{b.recycle();}
 }
 int diff(int[] a){
  return difference(a,sampleBg());}
 static int difference(int[] a,int[] b){int count=0;
  for(int j=0;j<a.length;j++)for(int shift=0;shift<=16;shift+=8)
   if(Math.abs(((a[j]>>shift)&255)-((b[j]>>shift)&255))>12){count++;break;}
  return count;
 }
 boolean events(State s){return s.t.stream().anyMatch(x->x.contains("رمضان")||x.contains("عيد الفطر")||x.contains("عيد الأضحى")||x.matches("[0-9]+ يوم.*"));}
 void visual()throws Exception{
  State base=dashboard();image("baseline");
  for(int i=8;i<=9;i++){
   String name=i==8?"Background":"Events";
   int[] a=sampleBg();
   State s=option(OPT[i]);original=s.value();
   if(i==8&&(original||!s.t.toString().contains("Wikimedia Commons"))||i==9&&(!original||!events(base))){
    result(false,"Unexpected baseline "+name);base=dashboard();continue;
   }
   pending=OPT[i];note("ORIGINAL "+name+"="+original);
   try{
    State after=key(s,OK);
    check(after.label().equals(pending)&&after.value()!=original,"Switch did not change");
    State d=dashboard();
    if(i==8){
     long end=now()+8000;int n=diff(a);
     while(n<90&&now()<end){SystemClock.sleep(500);check(ready().dash(),"Dashboard lost");n=diff(a);}
     result(n>=90,"Background changed samples="+n+"/300");
     String prev="";int hits=0;
     for(int k=0;k<22;k++){
      d=ready();check(d.dash(),"Dashboard lost");
      String credit=d.t.stream().filter(x->x.contains("Wikimedia Commons")).findFirst().orElse("");
      hits=credit.isEmpty()?0:credit.equals(prev)?hits+1:1;prev=credit;
      if(hits>=2)break;
      SystemClock.sleep(350);
     }
     result(hits>=2,"Stable Wikimedia credit "+prev);
    }else result(!events(d),"Events hidden");
    note(name+" "+d.t);image("changed-"+name);
   }finally{restore();}
   base=dashboard();image("restored-"+name);
   result(i==8?diff(a)<30:events(base),"Restored display "+name);
  }
 }
 static final String[] LAYOUT={"تكبير واجهة العرض", "موضع الشروق والجمعة", "موضع الطقس", "موضع المناسبات", "شكل العرض", "محاذاة الساعة", "هامش الشاشة (Overscan)", "مسافة بعد الساعة", "المسافة بين البطاقات", "حشوة البطاقة", "استدارة الزوايا", "ارتفاع البطاقة (0 = تلقائي)"};
 static final String[] FONTS={"خط النصوص", "خط الأوقات والأرقام", "تراخيص الخطوط", "حجم القمر", "توهج القمر", "حجم الساعة", "حجم التاريخ", "حجم العد التنازلي", "حجم اسم الصلاة", "حجم وقت الصلاة", "حجم الإقامة"};
 void audit()throws Exception{
  State base=dashboard();image("baseline");
  for(int j=4;j<=5;j++){
   State s=categories();
   for(int k=1;k<=j;k++){s=key(s,DOWN);check(s.menu()&&s.label().equals(SECTIONS.get(k)),"Wrong category");}
   s=key(s,OK);check(s.sub(),"Missing section");
   String[] wanted=j==4?LAYOUT:FONTS;
   for(int k=0;k<wanted.length;k++){
    if(k>0)s=key(s,DOWN);
    check(s.sub()&&s.label().equals(wanted[k]),"Unexpected row "+s.f);
    inspect(SECTIONS.get(j),s);
    if(k==0||k==wanted.length-1)image("section-"+j+"-"+k);
   }
   result(true,"Rows "+wanted.length+" section="+j);
   base=dashboard();
  }
  for(int i=10;i<=11;i++){
   String name=i==10?"Gradient":"Version";
   int[] a=capture(true);State s=option(OPT[i]);original=s.value();
   if(!original||i==11&&!versionShown(base)){result(false,"Skipped "+name);base=dashboard();continue;}
   pending=OPT[i];note("ORIGINAL "+name+"="+original);
   try{
    State after=key(s,OK);check(after.label().equals(pending)&&!after.value(),"Switch unchanged");
    State d=dashboard();image("changed-"+name);
    int delta=difference(a,capture(true));if(i==10)note("Gradient changed="+delta+"/300");
    result(i==10?delta>=60:!versionShown(d),"Toggle "+name);
   }finally{restore();}
   base=dashboard();image("restored-"+name);
   int residual=difference(a,capture(true));if(i==10)note("Gradient restored="+residual+"/300");result(i==10?residual<30:versionShown(base),"Restored display "+name);
  }
 }
 boolean versionShown(State s){return s.t.stream().anyMatch(x->x.contains("1.0.4-test")&&x.endsWith("· 119"));}
 void focusTest()throws Exception{
  State s=categories();
  for(int i=0;i<SECTIONS.size();i++){
   int pos=SECTIONS.indexOf(s.label());
   if(pos<0||pos>i){s=categories();pos=0;}
   while(pos<i){s=key(s,DOWN);pos++;check(s.menu()&&s.label().equals(SECTIONS.get(pos)),"Unexpected category");}
   s=key(s,OK);check(s.sub(),"Section missing");
   s=key(s,EXIT);check(s.menu(),"Menu missing");
   String first=s.label();SystemClock.sleep(650);s=ready();check(s.menu(),"Menu lost");
   note("Expected="+SECTIONS.get(i)+" first="+first+" settled="+s.label());
   boolean ok=SECTIONS.get(i).equals(s.label())&&s.enabled&&s.focus!=null&&s.viewport.contains(s.focus);
   result(ok,"Focus expected="+(i+1)+" first="+(SECTIONS.indexOf(first)+1)+" settled="+(SECTIONS.indexOf(s.label())+1));
   if(!ok)image("return-"+(i+1));
  }
  categories();
 }
 String mode;
 public void onCreate(Bundle b){super.onCreate(b);mode=b==null?"all":b.getString("suite");allMode=true;start();}
 public void onStart(){
  start=now();String outcome="ERROR";
  try{
   dir=new File(getContext().getExternalFilesDir(null),"report");check(dir.mkdirs()||dir.isDirectory(),"Report directory");
   log=new PrintWriter(new File(dir,"report.txt"),"UTF-8");
   ui=getUiAutomation();
   if("all".equals(mode)){
    stage="health-";health();focusTest();dashboard();
    stage="display-";display();stage="extra-";extra();stage="panels-";panels();
    stage="visual-";visual();stage="audit-";audit();dashboard();
   }
   int total=keys;
   if("all".equals(mode)||"Positions".equals(mode)){
    Positions test=new Positions();test.ui=ui;test.log=log;test.start=start;test.dir=dir;
    note("BEGIN Positions");test.inventory();total+=test.keys;failed|=test.failed;
    note("END Positions "+(test.failed?"REVIEW":"PASS"));
   }
   if("all".equals(mode)||"Spacing".equals(mode)){
    Spacing test=new Spacing();test.ui=ui;test.log=log;test.start=start;test.dir=dir;
    note("BEGIN Spacing");test.inventory();total+=test.keys;failed|=test.failed;
    note("END Spacing "+(test.failed?"REVIEW":"PASS"));
   }
   if("all".equals(mode)||"Inventory".equals(mode)){
    Inventory test=new Inventory();test.ui=ui;test.log=log;test.start=start;test.dir=dir;
    note("BEGIN Inventory");test.inventory();total+=test.keys;failed|=test.failed;
    note("END Inventory "+(test.failed?"REVIEW":"PASS"));
   }
   if("all".equals(mode)||"Drafts".equals(mode)){
    Drafts test=new Drafts();test.ui=ui;test.log=log;test.start=start;test.dir=dir;
    note("BEGIN Drafts");test.inventory();total+=test.keys;failed|=test.failed;
    note("END Drafts "+(test.failed?"REVIEW":"PASS"));
   }
   if("all".equals(mode)||"Fonts".equals(mode)){
    Fonts test=new Fonts();test.ui=ui;test.log=log;test.start=start;test.dir=dir;
    note("BEGIN Fonts");test.inventory();total+=test.keys;failed|=test.failed;
    note("END Fonts "+(test.failed?"REVIEW":"PASS"));
   }
   if("all".equals(mode)||"Clock".equals(mode)){
    Clock test=new Clock();test.ui=ui;test.log=log;test.start=start;test.dir=dir;
    note("BEGIN Clock");test.inventory();total+=test.keys;failed|=test.failed;
    note("END Clock "+(test.failed?"REVIEW":"PASS"));
   }
   if("all".equals(mode)||"Moon".equals(mode)){
    Moon test=new Moon();test.ui=ui;test.log=log;test.start=start;test.dir=dir;
    note("BEGIN Moon");test.inventory();total+=test.keys;failed|=test.failed;
    note("END Moon "+(test.failed?"REVIEW":"PASS"));
   }
   check(total>0,"No tests selected");keys=total;outcome=failed?"REVIEW":"COMPLETE";
  }catch(Throwable e){if(log!=null)e.printStackTrace(log);}
  if(log!=null){note("FINAL "+outcome+" keys="+keys);log.close();}
  Bundle b=new Bundle();b.putString("FA_RESULT",outcome);finish(Activity.RESULT_OK,b);
 }
}

class Positions {
 static final String PKG="com.mohdev.alathan.test", FIRST="المحتوى", HEAD="الإعدادات", BACK="العودة إلى الأقسام";
 static final String[] OPT={"إظهار الثواني","إظهار الساعة","إظهار مرحلة القمر التقريبية","إظهار مؤشر أونلاين عند تحديث المواقيت","إظهار التاريخ الهجري","إظهار الشروق","إظهار العد التنازلي","إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)","إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)","إظهار شريط المناسبات والعدّادات","تدرّج الخلفية","شريط رقم الإصدار"};
 static final String[] PR={"الفجر","الظهر","العصر","المغرب","العشاء"};
 static final List<String> SECTIONS=Arrays.asList(FIRST,"الطقس","خلفيات الصور","المناسبات والعدّادات","التخطيط والمسافات","أحجام الخطوط","الألوان","النظام");
 static final int UP=19,DOWN=20,OK=23,EXIT=4;
 UiAutomation ui; File dir; PrintWriter log; long start; String stage="";boolean focusOnly,allMode,auditMode,visualMode,panelsMode,nextMode,healthOnly,displayOnly,readOnly,failed;
 String pending; boolean original; String baseline; int keys;
 static long now(){return SystemClock.elapsedRealtime();}
 static void check(boolean b,String m){if(!b)throw new IllegalStateException(m);}
 static String clean(String s){return s.replaceAll("[\\u200e\\u200f\\u2066-\\u2069]","").trim();}
 static class State { ArrayList<Rect> box=new ArrayList<>();
  ArrayList<String> t=new ArrayList<>(), f=new ArrayList<>();
  Rect focus,viewport,clockRect; String clock=""; boolean enabled;
  void scan(AccessibilityNodeInfo n,boolean inside){
   Rect r=new Rect(); n.getBoundsInScreen(r);
   if(n.isScrollable() && viewport==null)viewport=r;
   if(n.isFocused()){focus=r;enabled=n.isEnabled()&&n.isClickable();inside=true;}
   CharSequence raw=n.getText();
   if(raw!=null){
    String a=clean(raw.toString());
    if(!a.isEmpty()){
     t.add(a);box.add(r);
     if(inside && !a.equals("›"))f.add(a);
     if(a.matches("[0-9]{2}:[0-9]{2}(:[0-9]{2})?") && r.top<500 && r.height()>90 && r.left<1000){clock=a;clockRect=r;}
    }
   }
   for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)scan(c,inside);}
  }
  String label(){return f.isEmpty()?"":f.get(0);}
  boolean menu(){return t.contains(HEAD)&&!t.contains(BACK)&&viewport!=null;}
  boolean content(){
   return sub() && viewport!=null && !label().isEmpty() &&
     t.contains("إعادة تحميل المواقيت") && t.contains(OPT[0]) &&
     (t.contains("رابط المسجد على mawaqit.net") || t.contains(OPT[1]));
  }
  boolean sub(){return t.contains(BACK);}
  boolean dash(){return !sub()&&!t.contains(HEAD)&&t.contains("الفجر")&&t.contains("العشاء")&&viewport==null;}
  String sig(){return menu()+"|"+sub()+"|"+f.toString();}
  boolean value(){String v=f.toString();boolean on=v.contains("ON"),off=v.contains("OFF");check(on!=off,"Unknown switch "+v);return on;}
  String prayers(){
   StringBuilder b=new StringBuilder();
   for(String p:PR){int i=t.indexOf(p); check(i>=0&&i+2<t.size()&&t.get(i+1).matches("[0-9]{2}:[0-9]{2}")&&t.get(i+2).matches("الإقامة +[0-9]{2}:[0-9]{2}"),"Missing prayer/iqama "+p);b.append(t.get(i+1)).append(" ").append(t.get(i+2)).append(" / ");}
   return b.toString();
  }
  boolean moon(){for(String a:t)if(a.matches(".*[🌑🌒🌓🌔🌕🌖🌗🌘].*")||a.contains("هـ")&&a.contains("%"))return true;return false;}
 }
 State read(){
  AccessibilityNodeInfo n=ui.getRootInActiveWindow(); State s=new State();
  if(n==null)return s;
  check(PKG.contentEquals(String.valueOf(n.getPackageName())),"Unexpected foreground package "+n.getPackageName());
  s.scan(n,false);return s;
 }
 void note(String m){log.println((now()-start)+" ms | "+m);log.flush();}
 void result(boolean ok,String m){note((ok?"PASS ":"REVIEW ")+m);if(!ok)failed=true;}
 State ready(){
  long end=now()+2600; do{State s=read();if(s.dash()||((s.menu()||s.sub())&&!s.label().isEmpty()))return s;SystemClock.sleep(60);}while(now()<end);
  throw new IllegalStateException("Expected dashboard or Arabic settings");
 }
 State key(State prev,int k){
  check(++keys<=(allMode?750:600),"Key limit");
  State guard=read();check(guard.sig().equals(prev.sig())&&(guard.menu()||guard.sub()||guard.dash()),"Focus changed externally");
  if(k==OK)check(guard.dash()||guard.enabled&&(guard.menu()&&SECTIONS.contains(guard.label())),"Unsafe selection");
  long down=SystemClock.uptimeMillis();
  for(int action=0;action<2;action++)check(ui.injectInputEvent(new KeyEvent(down,SystemClock.uptimeMillis(),action,k,0,0,-1,0,0,InputDevice.SOURCE_DPAD),true),"Key injection failed");
  long end=now()+((k==UP||k==DOWN)?650:2300);
  SystemClock.sleep(k==UP||k==DOWN?45:100);
  do{
   State s=read();
   if(!s.sig().equals(prev.sig())&&(s.dash()||((s.sub()||s.menu())&&!s.label().isEmpty()))){
    SystemClock.sleep(k==UP||k==DOWN?45:100);State last=read();if(last.sig().equals(s.sig()))return last;
   }
   SystemClock.sleep(35);
  }while(now()<end);
  return ready();
 }
 State categories(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.dash())s=key(s,OK);
  check(s.menu(),"Expected categories");
  for(int i=0;i<24&&!FIRST.equals(s.label());i++){s=key(s,UP);check(s.menu(),"Left menu");}
  check(FIRST.equals(s.label()),"Content unreachable");return s;
 }
 State dashboard(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.menu())s=key(s,EXIT);
  check(s.dash(),"Dashboard missing");SystemClock.sleep(240);s=ready();check(s.dash(),"Not dashboard");
  String data=s.prayers();if(baseline==null)baseline=data;
  result(data.equals(baseline),"Prayer/iqama "+data);
  note("Clock "+s.clock+" "+s.clockRect+" moon="+s.moon()+" weather="+s.t.toString().contains("°C"));
  return s;
 }

 static AccessibilityNodeInfo button(AccessibilityNodeInfo n,String title,AccessibilityNodeInfo parent){
  if(n==null)return null;
  if(n.isClickable())parent=n;
  if(title.equals(clean(String.valueOf(n.getText()))))return parent;
  for(int j=0;j<n.getChildCount();j++){AccessibilityNodeInfo b=button(n.getChild(j),title,parent);if(b!=null)return b;}
  return null;
 }
 State locate(int i){
  State s=ready();
  if(s.sub()&&s.label().equals(labels[i]))return s;
  s=categories();
  for(int n=0;n<4;n++)s=key(s,DOWN);
  check(s.menu()&&s.label().equals(SECTIONS.get(4)),"Layout section missing");
  s=key(s,OK);
  for(int n=0;n<15&&!s.label().equals(labels[i]);n++){check(s.sub(),"Lost layout panel");s=key(s,DOWN);}
  return s;
 }
 static final String[] labels={"موضع الشروق والجمعة","موضع الطقس","موضع المناسبات","شكل العرض","محاذاة الساعة"};
 static final String[] ids={"sunrisePosition","weatherPosition","occasionPosition","layout","headerAlign"};
 static final String[][] opts={{"بجانب الساعة","أعلى الشاشة","الشروق مع الصلوات"},{"مع الساعة","بعد الصلوات"},{"تلقائي","أعلى الشاشة","بعد الصلوات"},{"تلقائي حسب الشاشة","صف أفقي","شبكة","قائمة عمودية"},{"وسط","بداية","نهاية"}};
 String valueAt(State s,int i){
  check(s.sub()&&s.label().equals(labels[i])&&s.enabled&&s.f.size()>1,"Row "+ids[i]);
  return s.f.get(1).replace("›","").trim();
 }
 void click(String title){
  AccessibilityNodeInfo n=ui.getRootInActiveWindow();
  check(n!=null&&PKG.contentEquals(String.valueOf(n.getPackageName())),"Wrong target");
  AccessibilityNodeInfo b=button(n,title,null);
  check(b!=null&&b.isEnabled()&&b.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Cannot click "+title);
  SystemClock.sleep(160);
 }
 void waitText(String title){
  long until=now()+2400;
  do{if(read().t.contains(title))return;SystemClock.sleep(50);}while(now()<until);
  throw new IllegalStateException("Missing "+title);
 }
 void select(int i,String from,String to){
  String v=valueAt(locate(i),i);
  if(v.equals(to))return;
  check(v.equals(from),"Unexpected value "+v);
  click(labels[i]);waitText("●  "+from);waitText("○  "+to);
  click("○  "+to);waitText("●  "+to);click("حفظ");SystemClock.sleep(200);
  check(valueAt(ready(),i).equals(to),"Save "+ids[i]);
 }
 int y(State s,String match){
  for(int j=0;j<s.t.size();j++)if(s.t.get(j).contains(match))return s.box.get(j).centerY();
  return -1;
 }
 int[] capture(String tag)throws Exception{
  State s=dashboard();Bitmap b=ui.takeScreenshot();check(b!=null,"No bitmap");
  int left=1920,right=0;
  try{
   check(b.getWidth()==1920&&b.getHeight()==1080,"Expected 1080p");
   for(int x=510;x<1410;x+=2)for(int y=225;y<380;y+=2){
    int c=b.getPixel(x,y);if((c&255)>210&&(c>>16&255)>210){left=Math.min(left,x);right=Math.max(right,x);}
   }
   try(FileOutputStream o=new FileOutputStream(new File(dir,tag+".jpg"))){check(b.compress(Bitmap.CompressFormat.JPEG,96,o),"JPEG");}
  }finally{b.recycle();}
  int[] a={y(s,"الشروق"),y(s,"الجمعة"),y(s,"°C"),y(s,"رمضان"),right>left?(left+right)/2:-1,0,0,0,0,0};
  for(int j=0;j<5;j++)a[5+j]=s.box.get(s.t.indexOf(PR[j])).centerY();
  note("METRIC "+tag+" sunrise Friday weather Ramadan clockX prayers "+Arrays.toString(a));return a;
 }
 boolean effect(int i,int j,int[] a,int[] b){
  int first=b[5],last=b[9];
  switch(i){
   case 0:return j==1?b[0]>0&&b[1]>0&&b[0]<a[0]-40&&b[1]<a[1]-40:b[0]>=first-25&&b[0]<=last+30;
   case 1:return a[2]>0&&b[2]>last;
   case 2:return b[3]>0&&(j==1?b[3]<first&&b[3]<a[3]-40:b[3]>last);
   case 3:int rows=1;for(int k=6;k<=9;k++)if(b[k]>b[k-1]+10)rows++;
    return j==1?rows==1:j==2?rows>1&&rows<5:rows==5;
   default:return a[4]>0&&b[4]>0&&(j==1?b[4]>a[4]+12:b[4]<a[4]-12);
  }
 }
 void inventory()throws Exception{
  for(int i=0;i<ids.length;i++){
   String original=opts[i][0];int[] a=capture(ids[i]+"-before");
   check(valueAt(locate(i),i).equals(original),"Initial value "+ids[i]);
   String current=original,pendingValue=original;
   try{
    for(int j=1;j<opts[i].length;j++){
     pendingValue=opts[i][j];select(i,current,pendingValue);current=pendingValue;
     note("SAVED "+ids[i]+" option="+j+" "+current);
     int[] b=capture(ids[i]+"-"+j);
     result(effect(i,j,a,b),"Visual "+ids[i]+" option="+j);
    }
   }finally{
    State s=read();if(s.t.contains("إلغاء")&&s.t.contains(labels[i]))click("إلغاء");
    String v=valueAt(locate(i),i);check(v.equals(current)||v.equals(pendingValue)||v.equals(original),"Unexpected selection");
    select(i,v,original);note("RESTORED "+ids[i]+"="+original);
   }
   int[] b=capture(ids[i]+"-restored");
   boolean ok=true;for(int k=0;k<a.length;k++)if(Math.abs(a[k]-b[k])>(k==4?25:5))ok=false;
   result(ok,"Visual restored "+ids[i]);
  }
 }
}

class Spacing {
 static final String PKG="com.mohdev.alathan.test", FIRST="المحتوى", HEAD="الإعدادات", BACK="العودة إلى الأقسام";
 static final String[] OPT={"إظهار الثواني","إظهار الساعة","إظهار مرحلة القمر التقريبية","إظهار مؤشر أونلاين عند تحديث المواقيت","إظهار التاريخ الهجري","إظهار الشروق","إظهار العد التنازلي","إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)","إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)","إظهار شريط المناسبات والعدّادات","تدرّج الخلفية","شريط رقم الإصدار"};
 static final String[] PR={"الفجر","الظهر","العصر","المغرب","العشاء"};
 static final List<String> SECTIONS=Arrays.asList(FIRST,"الطقس","خلفيات الصور","المناسبات والعدّادات","التخطيط والمسافات","أحجام الخطوط","الألوان","النظام");
 static final int UP=19,DOWN=20,OK=23,EXIT=4;
 UiAutomation ui; File dir; PrintWriter log; long start; String stage="";boolean focusOnly,allMode,auditMode,visualMode,panelsMode,nextMode,healthOnly,displayOnly,readOnly,failed;
 String pending; boolean original; String baseline; int keys;
 static long now(){return SystemClock.elapsedRealtime();}
 static void check(boolean b,String m){if(!b)throw new IllegalStateException(m);}
 static String clean(String s){return s.replaceAll("[\\u200e\\u200f\\u2066-\\u2069]","").trim();}
 static class State { ArrayList<Rect> box=new ArrayList<>();
  ArrayList<String> t=new ArrayList<>(), f=new ArrayList<>();
  Rect focus,viewport,clockRect; String clock=""; boolean enabled;
  void scan(AccessibilityNodeInfo n,boolean inside){
   Rect r=new Rect(); n.getBoundsInScreen(r);
   if(n.isScrollable() && viewport==null)viewport=r;
   if(n.isFocused()){focus=r;enabled=n.isEnabled()&&n.isClickable();inside=true;}
   CharSequence raw=n.getText();
   if(raw!=null){
    String a=clean(raw.toString());
    if(!a.isEmpty()){
     t.add(a);box.add(r);
     if(inside && !a.equals("›"))f.add(a);
     if(a.matches("[0-9]{2}:[0-9]{2}(:[0-9]{2})?") && r.top<500 && r.height()>90 && r.left<1000){clock=a;clockRect=r;}
    }
   }
   for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)scan(c,inside);}
  }
  String label(){return f.isEmpty()?"":f.get(0);}
  boolean menu(){return t.contains(HEAD)&&!t.contains(BACK)&&viewport!=null;}
  boolean content(){
   return sub() && viewport!=null && !label().isEmpty() &&
     t.contains("إعادة تحميل المواقيت") && t.contains(OPT[0]) &&
     (t.contains("رابط المسجد على mawaqit.net") || t.contains(OPT[1]));
  }
  boolean sub(){return t.contains(BACK);}
  boolean dash(){return !sub()&&!t.contains(HEAD)&&t.contains("الفجر")&&t.contains("العشاء")&&viewport==null;}
  String sig(){return menu()+"|"+sub()+"|"+f.toString();}
  boolean value(){String v=f.toString();boolean on=v.contains("ON"),off=v.contains("OFF");check(on!=off,"Unknown switch "+v);return on;}
  String prayers(){
   StringBuilder b=new StringBuilder();
   for(String p:PR){int i=t.indexOf(p); check(i>=0&&i+2<t.size()&&t.get(i+1).matches("[0-9]{2}:[0-9]{2}")&&t.get(i+2).matches("الإقامة +[0-9]{2}:[0-9]{2}"),"Missing prayer/iqama "+p);b.append(t.get(i+1)).append(" ").append(t.get(i+2)).append(" / ");}
   return b.toString();
  }
  boolean moon(){for(String a:t)if(a.matches(".*[🌑🌒🌓🌔🌕🌖🌗🌘].*")||a.contains("هـ")&&a.contains("%"))return true;return false;}
 }
 State read(){
  AccessibilityNodeInfo n=ui.getRootInActiveWindow(); State s=new State();
  if(n==null)return s;
  check(PKG.contentEquals(String.valueOf(n.getPackageName())),"Unexpected foreground package "+n.getPackageName());
  s.scan(n,false);return s;
 }
 void note(String m){log.println((now()-start)+" ms | "+m);log.flush();}
 void result(boolean ok,String m){note((ok?"PASS ":"REVIEW ")+m);if(!ok)failed=true;}
 State ready(){
  long end=now()+2600; do{State s=read();if(s.dash()||((s.menu()||s.sub())&&!s.label().isEmpty()))return s;SystemClock.sleep(60);}while(now()<end);
  throw new IllegalStateException("Expected dashboard or Arabic settings");
 }
 State key(State prev,int k){
  check(++keys<=(allMode?750:600),"Key limit");
  State guard=read();check(guard.sig().equals(prev.sig())&&(guard.menu()||guard.sub()||guard.dash()),"Focus changed externally");
  if(k==OK)check(guard.dash()||guard.enabled&&(guard.menu()&&SECTIONS.contains(guard.label())),"Unsafe selection");
  long down=SystemClock.uptimeMillis();
  for(int action=0;action<2;action++)check(ui.injectInputEvent(new KeyEvent(down,SystemClock.uptimeMillis(),action,k,0,0,-1,0,0,InputDevice.SOURCE_DPAD),true),"Key injection failed");
  long end=now()+((k==UP||k==DOWN)?650:2300);
  SystemClock.sleep(k==UP||k==DOWN?45:100);
  do{
   State s=read();
   if(!s.sig().equals(prev.sig())&&(s.dash()||((s.sub()||s.menu())&&!s.label().isEmpty()))){
    SystemClock.sleep(k==UP||k==DOWN?45:100);State last=read();if(last.sig().equals(s.sig()))return last;
   }
   SystemClock.sleep(35);
  }while(now()<end);
  return ready();
 }
 State categories(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.dash())s=key(s,OK);
  check(s.menu(),"Expected categories");
  for(int i=0;i<24&&!FIRST.equals(s.label());i++){s=key(s,UP);check(s.menu(),"Left menu");}
  check(FIRST.equals(s.label()),"Content unreachable");return s;
 }
 State dashboard(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.menu())s=key(s,EXIT);
  check(s.dash(),"Dashboard missing");SystemClock.sleep(240);s=ready();check(s.dash(),"Not dashboard");
  String data=s.prayers();if(baseline==null)baseline=data;
  result(data.equals(baseline),"Prayer/iqama "+data);
  note("Clock "+s.clock+" "+s.clockRect+" moon="+s.moon()+" weather="+s.t.toString().contains("°C"));
  return s;
 }

 static final String[] labels={"تكبير واجهة العرض","هامش الشاشة (Overscan)","مسافة بعد الساعة","المسافة بين البطاقات","حشوة البطاقة","استدارة الزوايا","ارتفاع البطاقة (0 = تلقائي)"},ids={"boardScale","screenPad","headerGap","cardGap","cardPad","corner","cardHeight"};
 static final int[] steps={5,4,4,2,2,2,10},targets={90,64,40,24,28,12,60};
 static String unit(int i){return i==0?"%":"dp";}
 static AccessibilityNodeInfo button(AccessibilityNodeInfo n,String title,AccessibilityNodeInfo parent){
  if(n==null)return null;
  if(n.isClickable())parent=n;
  if(title.equals(clean(String.valueOf(n.getText()))))return parent;
  for(int j=0;j<n.getChildCount();j++){AccessibilityNodeInfo b=button(n.getChild(j),title,parent);if(b!=null)return b;}
  return null;
 }
 boolean dialog(State s,int i){return s.t.contains(labels[i])&&s.t.contains("حفظ")&&s.t.contains("إلغاء")&&s.t.contains("+")&&s.t.contains("−");}
 void draft(int i,int expected,String press){
  long end=now()+2600;
  do{
   State s=read();
   if(dialog(s,i)&&s.t.contains(expected+" "+unit(i))){
    if(press==null)return;
    check(press.equals("+")||press.equals("−")||press.equals("حفظ"),"Unexpected button");
    AccessibilityNodeInfo root=ui.getRootInActiveWindow();
    if(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName()))){
     AccessibilityNodeInfo b=button(root,press,null);
     if(b!=null&&b.isEnabled()){check(b.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Click rejected");return;}
    }
   }
   SystemClock.sleep(55);
  }while(now()<end);
  throw new IllegalStateException(ids[i]+" expected="+expected+" action="+press);
 }
 static final int[] defaults={100,48,24,16,20,24,0};
 State locate(int i){
  State s=ready();
  if(s.sub()&&s.label().equals(labels[i]))return s;
  s=categories();
  for(int n=0;n<4;n++)s=key(s,DOWN);
  check(s.menu()&&s.label().equals(SECTIONS.get(4)),"Layout section missing");
  s=key(s,OK);
  for(int n=0;n<15&&!s.label().equals(labels[i]);n++){check(s.sub(),"Lost layout panel");s=key(s,DOWN);}
  return s;
 }
 int number(State s,int i){
  check(s.sub()&&s.label().equals(labels[i])&&s.f.size()>1&&s.enabled,"Wrong row "+ids[i]);
  String v=s.f.get(1).replace("›","").trim();
  int n=Integer.parseInt(v.split(" ")[0]);check(v.equals(n+" "+unit(i)),"Unexpected unit");return n;
 }
 void change(int i,int from,int to){
  State s=locate(i);int v=number(s,i);
  if(v==to)return;
  check(v==from,"Unexpected value "+v);
  AccessibilityNodeInfo root=ui.getRootInActiveWindow();
  check(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName())),"Wrong target");
  AccessibilityNodeInfo row=button(root,labels[i],null);
  check(row!=null&&row.isFocused()&&row.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Cannot open "+ids[i]);
  int delta=to>from?steps[i]:-steps[i];
  check(Math.abs(to-from)<=60&&Math.abs(to-from)%steps[i]==0,"Layout delta");for(int j=0;j<Math.abs(to-from)/steps[i];j++){draft(i,v,delta>0?"+":"−");v+=delta;}
  check(v==to,"Invalid target");
  draft(i,to,"حفظ");SystemClock.sleep(300);
  check(number(ready(),i)==to,"Save verification failed");
 }
 static class Strip{
  int top=-1,bottom=-1;
  int height(){return top<0?-1:bottom-top+1;}
  void measure(Bitmap b){
   for(int y=500;y<970;y++){
    int run=0;
    for(int x=70;x<1850;x+=3){
     int c=b.getPixel(x,y),r=(c>>16)&255,g=(c>>8)&255,blue=c&255;
     if(r>160&&g>135&&r-blue>30)run++;else run=0;
     if(run>=46){if(top<0)top=y;bottom=y;break;}
    }
   }
  }
  int[] pixels=new int[890*115];
  int diff(Strip other){
   int n=0;
   for(int j=0;j<pixels.length;j++){
    int d=0;
    for(int k=0;k<=16;k+=8)d+=Math.abs(((pixels[j]>>k)&255)-((other.pixels[j]>>k)&255));
    if(d>24)n++;
   }
   return n;
  }
 }
 Strip capture(String tag)throws Exception{
  State state=dashboard();Strip strip=new Strip();
  Bitmap b=ui.takeScreenshot();check(b!=null,"No screenshot");
  try{
   check(b.getWidth()==1920&&b.getHeight()==1080,"Expected 1080p");
   try(FileOutputStream out=new FileOutputStream(new File(dir,tag+".jpg"))){check(b.compress(Bitmap.CompressFormat.JPEG,96,out),"Image write failed");}
   strip.measure(b);
   note("METRIC "+tag+" highlightedCard top="+strip.top+" height="+strip.height());
   for(String prayer:PR){
    int at=state.t.indexOf(prayer);
    note("Bounds "+prayer+" "+state.box.get(at)+" "+state.box.get(at+1)+" "+state.box.get(at+2));
   }
   int j=0;
   for(int y=655;y<885;y+=2)for(int x=70;x<1850;x+=2)strip.pixels[j++]=b.getPixel(x,y);
   return strip;
  }finally{b.recycle();}
 }
 void inventory()throws Exception{
  for(int i=0;i<ids.length;i++){
   int v=defaults[i],up=targets[i];
   Strip base=capture(ids[i]+"-before"),changed;
   check(number(locate(i),i)==v,"Unexpected original "+ids[i]);
   note("ORIGINAL "+ids[i]+"="+v);
   try{
    change(i,v,up);
    changed=capture(ids[i]+"-changed");
    check(number(locate(i),i)==up,"Reopen failed");
    note("SAVED "+ids[i]+"="+up);
   }finally{
    SystemClock.sleep(200);
    if(dialog(read(),i)){
     AccessibilityNodeInfo root=ui.getRootInActiveWindow();
     check(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName())),"Unexpected window");
     AccessibilityNodeInfo cancel=button(root,"إلغاء",null);
     if(cancel!=null)cancel.performAction(AccessibilityNodeInfo.ACTION_CLICK);
     SystemClock.sleep(300);
    }
    change(i,up,v);
    check(number(ready(),i)==v,"Check restore "+ids[i]);
    note("RESTORED "+ids[i]+"="+v);
   }
   Strip restored=capture(ids[i]+"-restored");
   int a=base.diff(changed),b=base.diff(restored);
   boolean geometry=base.height()>70&&base.top==restored.top&&base.bottom==restored.bottom&&changed.height()>70;
   if(i==2)geometry &= changed.top>base.top+5;
   if(i==6)geometry &= changed.height()<base.height()-10;
   result(geometry&&a>Math.max(40,5*b)&&b<80,"Visual "+ids[i]+" "+v+"->"+up+"->"+v+" changedSamples="+a+" restoredDiff="+b);
  }
 }
}

class Inventory {
 static final String PKG="com.mohdev.alathan.test", FIRST="المحتوى", HEAD="الإعدادات", BACK="العودة إلى الأقسام";
 static final String[] OPT={"إظهار الثواني","إظهار الساعة","إظهار مرحلة القمر التقريبية","إظهار مؤشر أونلاين عند تحديث المواقيت","إظهار التاريخ الهجري","إظهار الشروق","إظهار العد التنازلي","إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)","إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)","إظهار شريط المناسبات والعدّادات","تدرّج الخلفية","شريط رقم الإصدار"};
 static final String[] PR={"الفجر","الظهر","العصر","المغرب","العشاء"};
 static final List<String> SECTIONS=Arrays.asList(FIRST,"الطقس","خلفيات الصور","المناسبات والعدّادات","التخطيط والمسافات","أحجام الخطوط","الألوان","النظام");
 static final int UP=19,DOWN=20,OK=23,EXIT=4;
 UiAutomation ui; File dir; PrintWriter log; long start; String stage="";boolean focusOnly,allMode,auditMode,visualMode,panelsMode,nextMode,healthOnly,displayOnly,readOnly,failed;
 String pending; boolean original; String baseline; int keys;
 static long now(){return SystemClock.elapsedRealtime();}
 static void check(boolean b,String m){if(!b)throw new IllegalStateException(m);}
 static String clean(String s){return s.replaceAll("[\\u200e\\u200f\\u2066-\\u2069]","").trim();}
 static class State {
  ArrayList<String> t=new ArrayList<>(), f=new ArrayList<>();
  Rect focus,viewport,clockRect; String clock=""; boolean enabled;
  void scan(AccessibilityNodeInfo n,boolean inside){
   Rect r=new Rect(); n.getBoundsInScreen(r);
   if(n.isScrollable() && viewport==null)viewport=r;
   if(n.isFocused()){focus=r;enabled=n.isEnabled()&&n.isClickable();inside=true;}
   CharSequence raw=n.getText();
   if(raw!=null){
    String a=clean(raw.toString());
    if(!a.isEmpty()){
     t.add(a);
     if(inside && !a.equals("›"))f.add(a);
     if(a.matches("[0-9]{2}:[0-9]{2}(:[0-9]{2})?") && r.top<500 && r.height()>90 && r.left<1000){clock=a;clockRect=r;}
    }
   }
   for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)scan(c,inside);}
  }
  String label(){return f.isEmpty()?"":f.get(0);}
  boolean menu(){return t.contains(HEAD)&&!t.contains(BACK)&&viewport!=null;}
  boolean content(){
   return sub() && viewport!=null && !label().isEmpty() &&
     t.contains("إعادة تحميل المواقيت") && t.contains(OPT[0]) &&
     (t.contains("رابط المسجد على mawaqit.net") || t.contains(OPT[1]));
  }
  boolean sub(){return t.contains(BACK);}
  boolean dash(){return !sub()&&!t.contains(HEAD)&&t.contains("الفجر")&&t.contains("العشاء")&&viewport==null;}
  String sig(){return menu()+"|"+sub()+"|"+f.toString();}
  boolean value(){String v=f.toString();boolean on=v.contains("ON"),off=v.contains("OFF");check(on!=off,"Unknown switch "+v);return on;}
  String prayers(){
   StringBuilder b=new StringBuilder();
   for(String p:PR){int i=t.indexOf(p); check(i>=0&&i+2<t.size()&&t.get(i+1).matches("[0-9]{2}:[0-9]{2}")&&t.get(i+2).matches("الإقامة +[0-9]{2}:[0-9]{2}"),"Missing prayer/iqama "+p);b.append(t.get(i+1)).append(" ").append(t.get(i+2)).append(" / ");}
   return b.toString();
  }
  boolean moon(){for(String a:t)if(a.matches(".*[🌑🌒🌓🌔🌕🌖🌗🌘].*")||a.contains("هـ")&&a.contains("%"))return true;return false;}
 }
 State read(){
  AccessibilityNodeInfo n=ui.getRootInActiveWindow(); State s=new State();
  if(n==null)return s;
  check(PKG.contentEquals(String.valueOf(n.getPackageName())),"Unexpected foreground package "+n.getPackageName());
  s.scan(n,false);return s;
 }
 void note(String m){log.println((now()-start)+" ms | "+m);log.flush();}
 void result(boolean ok,String m){note((ok?"PASS ":"REVIEW ")+m);if(!ok)failed=true;}
 State ready(){
  long end=now()+2600; do{State s=read();if(s.dash()||((s.menu()||s.sub())&&!s.label().isEmpty()))return s;SystemClock.sleep(60);}while(now()<end);
  throw new IllegalStateException("Expected dashboard or Arabic settings");
 }
 State key(State prev,int k){
  check(++keys<=(allMode?750:350),"Key limit");
  State guard=read();check(guard.sig().equals(prev.sig())&&(guard.menu()||guard.sub()||guard.dash()),"Focus changed externally");
  if(k==OK)check(guard.dash()||guard.enabled&&(guard.menu()&&SECTIONS.contains(guard.label())),"Unsafe selection");
  long down=SystemClock.uptimeMillis();
  for(int action=0;action<2;action++)check(ui.injectInputEvent(new KeyEvent(down,SystemClock.uptimeMillis(),action,k,0,0,-1,0,0,InputDevice.SOURCE_DPAD),true),"Key injection failed");
  long end=now()+((k==UP||k==DOWN)?650:2300);
  SystemClock.sleep(k==UP||k==DOWN?45:100);
  do{
   State s=read();
   if(!s.sig().equals(prev.sig())&&(s.dash()||((s.sub()||s.menu())&&!s.label().isEmpty()))){
    SystemClock.sleep(k==UP||k==DOWN?45:100);State last=read();if(last.sig().equals(s.sig()))return last;
   }
   SystemClock.sleep(35);
  }while(now()<end);
  return ready();
 }
 State categories(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.dash())s=key(s,OK);
  check(s.menu(),"Expected categories");
  for(int i=0;i<24&&!FIRST.equals(s.label());i++){s=key(s,UP);check(s.menu(),"Left menu");}
  check(FIRST.equals(s.label()),"Content unreachable");return s;
 }
 State dashboard(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.menu())s=key(s,EXIT);
  check(s.dash(),"Dashboard missing");SystemClock.sleep(240);s=ready();check(s.dash(),"Not dashboard");
  String data=s.prayers();if(baseline==null)baseline=data;
  result(data.equals(baseline),"Prayer/iqama "+data);
  note("Clock "+s.clock+" "+s.clockRect+" moon="+s.moon()+" weather="+s.t.toString().contains("°C"));
  return s;
 }

 void inventory() throws Exception {
  dashboard();
  State s=categories();
  try(PrintWriter rows=new PrintWriter(new File(dir,"rows.tsv"),"UTF-8")){
   for(int i=0;i<SECTIONS.size();i++){
    String group=SECTIONS.get(i);
    if(i>0)s=key(s,DOWN);
    check(s.menu()&&s.label().equals(group),"Unexpected category "+i);
    s=key(s,OK);
    check(s.sub(),"Section did not open "+i);
    Set<String> labels=new HashSet<>();
    for(int j=0;j<42;j++){
     check(s.sub()&&!s.label().isEmpty(),"Lost section");
     if(s.focus!=null&&s.viewport!=null&&!s.viewport.contains(s.focus)){SystemClock.sleep(260);s=ready();}
     String l=s.label();
     if(!labels.add(l)){result(false,"Duplicate row "+i);break;}
     boolean fit=s.focus!=null&&s.enabled&&(s.viewport==null||s.viewport.contains(s.focus));
     if(!fit)result(false,"Focus bounds "+i+" row="+j);
     String value=s.f.size()<2?"":s.f.get(1).replace("›","").trim();
     if(!Arrays.asList("إظهار الثواني","إظهار الساعة","إظهار مرحلة القمر التقريبية","إظهار مؤشر أونلاين عند تحديث المواقيت","عرض طراز الجهاز محلياً","إظهار التاريخ الهجري","إظهار الشروق","إظهار الإقامة","إظهار العد التنازلي","نظام 24 ساعة","شكل التاريخ الميلادي","شكل الأرقام","سُمك الخط","إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)","إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)","مصدر الصور","تبديل الصورة كل","تعتيم الصورة","إظهار شريط المناسبات والعدّادات","رمضان","عيد الفطر","عيد الأضحى","العشر من ذي الحجة","يوم عرفة","رأس السنة الهجرية","عاشوراء","العشر الأواخر من رمضان","الأيام البيض","عدّاد الفجر","عدّاد المغرب","عدادا الفجر والمغرب في رمضان فقط","إظهار المناسبات القريبة قبلها بـ","تصحيح التقويم الهجري التقديري","وضع عرض عدّاد الصيام","التذكير على الشاشة مساء اليوم السابق","تذكير بالمناسبات الخاصة","تذكير مساء الأحد والأربعاء","تكبير واجهة العرض","موضع الشروق والجمعة","موضع الطقس","موضع المناسبات","شكل العرض","محاذاة الساعة","هامش الشاشة (Overscan)","مسافة بعد الساعة","المسافة بين البطاقات","حشوة البطاقة","استدارة الزوايا","ارتفاع البطاقة (0 = تلقائي)","خط النصوص","خط الأوقات والأرقام","حجم القمر","توهج القمر","حجم الساعة","حجم التاريخ","حجم العد التنازلي","حجم اسم الصلاة","حجم وقت الصلاة","حجم الإقامة","نمط جاهز (يغيّر الألوان)","لون الخلفية 1","لون الخلفية 2","تدرّج الخلفية","خلفية متغيرة حسب أوقات المسجد","لون البطاقة","شفافية البطاقة","لون النص","لون النص الثانوي","لون الصلاة القادمة","لون الصلوات الماضية","اللغة","شريط رقم الإصدار","حماية الشاشة (تحريك الزخرفة فقط)","فحص التحديث عند التشغيل","نمط التحديث","التحكم من الهاتف وسجل الأخطاء (الشبكة المحلية)","إحصاءات مجهولة وتقارير الأخطاء (بدون بيانات شخصية)").contains(l)||value.contains("://"))value="";
     rows.println(group+"\t"+l.replace('\t',' ').replace('\n',' ')+"\t"+value.replace('\t',' ').replace('\n',' ')+"\t"+fit);
     State next=key(s,DOWN);
     if(next.sig().equals(s.sig())){s=next;break;}
     s=next;
     check(j<41,"Row limit");
    }
    s=key(s,EXIT);
    check(s.menu()&&s.label().equals(group),"Back focus "+i);
    note("SECTION "+(i+1)+" rows="+labels.size()+" back=PASS");
   }
  }
  dashboard();
 }
}

class Drafts {
 static final String PKG="com.mohdev.alathan.test", FIRST="المحتوى", HEAD="الإعدادات", BACK="العودة إلى الأقسام";
 static final String[] OPT={"إظهار الثواني","إظهار الساعة","إظهار مرحلة القمر التقريبية","إظهار مؤشر أونلاين عند تحديث المواقيت","إظهار التاريخ الهجري","إظهار الشروق","إظهار العد التنازلي","إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)","إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)","إظهار شريط المناسبات والعدّادات","تدرّج الخلفية","شريط رقم الإصدار"};
 static final String[] PR={"الفجر","الظهر","العصر","المغرب","العشاء"};
 static final List<String> SECTIONS=Arrays.asList(FIRST,"الطقس","خلفيات الصور","المناسبات والعدّادات","التخطيط والمسافات","أحجام الخطوط","الألوان","النظام");
 static final int UP=19,DOWN=20,OK=23,EXIT=4;
 UiAutomation ui; File dir; PrintWriter log; long start; String stage="";boolean focusOnly,allMode,auditMode,visualMode,panelsMode,nextMode,healthOnly,displayOnly,readOnly,failed;
 String pending; boolean original; String baseline; int keys;
 static long now(){return SystemClock.elapsedRealtime();}
 static void check(boolean b,String m){if(!b)throw new IllegalStateException(m);}
 static String clean(String s){return s.replaceAll("[\\u200e\\u200f\\u2066-\\u2069]","").trim();}
 static class State {
  ArrayList<String> t=new ArrayList<>(), f=new ArrayList<>();
  Rect focus,viewport,clockRect; String clock=""; boolean enabled;
  void scan(AccessibilityNodeInfo n,boolean inside){
   Rect r=new Rect(); n.getBoundsInScreen(r);
   if(n.isScrollable() && viewport==null)viewport=r;
   if(n.isFocused()){focus=r;enabled=n.isEnabled()&&n.isClickable();inside=true;}
   CharSequence raw=n.getText();
   if(raw!=null){
    String a=clean(raw.toString());
    if(!a.isEmpty()){
     t.add(a);
     if(inside && !a.equals("›"))f.add(a);
     if(a.matches("[0-9]{2}:[0-9]{2}(:[0-9]{2})?") && r.top<500 && r.height()>90 && r.left<1000){clock=a;clockRect=r;}
    }
   }
   for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)scan(c,inside);}
  }
  String label(){return f.isEmpty()?"":f.get(0);}
  boolean menu(){return t.contains(HEAD)&&!t.contains(BACK)&&viewport!=null;}
  boolean content(){
   return sub() && viewport!=null && !label().isEmpty() &&
     t.contains("إعادة تحميل المواقيت") && t.contains(OPT[0]) &&
     (t.contains("رابط المسجد على mawaqit.net") || t.contains(OPT[1]));
  }
  boolean sub(){return t.contains(BACK);}
  boolean dash(){return !sub()&&!t.contains(HEAD)&&t.contains("الفجر")&&t.contains("العشاء")&&viewport==null;}
  String sig(){return menu()+"|"+sub()+"|"+f.toString();}
  boolean value(){String v=f.toString();boolean on=v.contains("ON"),off=v.contains("OFF");check(on!=off,"Unknown switch "+v);return on;}
  String prayers(){
   StringBuilder b=new StringBuilder();
   for(String p:PR){int i=t.indexOf(p); check(i>=0&&i+2<t.size()&&t.get(i+1).matches("[0-9]{2}:[0-9]{2}")&&t.get(i+2).matches("الإقامة +[0-9]{2}:[0-9]{2}"),"Missing prayer/iqama "+p);b.append(t.get(i+1)).append(" ").append(t.get(i+2)).append(" / ");}
   return b.toString();
  }
  boolean moon(){for(String a:t)if(a.matches(".*[🌑🌒🌓🌔🌕🌖🌗🌘].*")||a.contains("هـ")&&a.contains("%"))return true;return false;}
 }
 State read(){
  AccessibilityNodeInfo n=ui.getRootInActiveWindow(); State s=new State();
  if(n==null)return s;
  check(PKG.contentEquals(String.valueOf(n.getPackageName())),"Unexpected foreground package "+n.getPackageName());
  s.scan(n,false);return s;
 }
 void note(String m){log.println((now()-start)+" ms | "+m);log.flush();}
 void result(boolean ok,String m){note((ok?"PASS ":"REVIEW ")+m);if(!ok)failed=true;}
 State ready(){
  long end=now()+2600; do{State s=read();if(s.dash()||((s.menu()||s.sub())&&!s.label().isEmpty()))return s;SystemClock.sleep(60);}while(now()<end);
  throw new IllegalStateException("Expected dashboard or Arabic settings");
 }
 State key(State prev,int k){
  check(++keys<=(allMode?750:350),"Key limit");
  State guard=read();check(guard.sig().equals(prev.sig())&&(guard.menu()||guard.sub()||guard.dash()),"Focus changed externally");
  if(k==OK)check(guard.dash()||guard.enabled&&(guard.menu()&&SECTIONS.contains(guard.label())),"Unsafe selection");
  long down=SystemClock.uptimeMillis();
  for(int action=0;action<2;action++)check(ui.injectInputEvent(new KeyEvent(down,SystemClock.uptimeMillis(),action,k,0,0,-1,0,0,InputDevice.SOURCE_DPAD),true),"Key injection failed");
  long end=now()+((k==UP||k==DOWN)?650:2300);
  SystemClock.sleep(k==UP||k==DOWN?45:100);
  do{
   State s=read();
   if(!s.sig().equals(prev.sig())&&(s.dash()||((s.sub()||s.menu())&&!s.label().isEmpty()))){
    SystemClock.sleep(k==UP||k==DOWN?45:100);State last=read();if(last.sig().equals(s.sig()))return last;
   }
   SystemClock.sleep(35);
  }while(now()<end);
  return ready();
 }
 State categories(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.dash())s=key(s,OK);
  check(s.menu(),"Expected categories");
  for(int i=0;i<24&&!FIRST.equals(s.label());i++){s=key(s,UP);check(s.menu(),"Left menu");}
  check(FIRST.equals(s.label()),"Content unreachable");return s;
 }
 State dashboard(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.menu())s=key(s,EXIT);
  check(s.dash(),"Dashboard missing");SystemClock.sleep(240);s=ready();check(s.dash(),"Not dashboard");
  String data=s.prayers();if(baseline==null)baseline=data;
  result(data.equals(baseline),"Prayer/iqama "+data);
  note("Clock "+s.clock+" "+s.clockRect+" moon="+s.moon()+" weather="+s.t.toString().contains("°C"));
  return s;
 }

 static final String[] labels={"حجم القمر","توهج القمر","حجم الساعة","حجم التاريخ","حجم العد التنازلي","حجم اسم الصلاة","حجم وقت الصلاة","حجم الإقامة"};
 static final int[] steps={10,5,4,2,2,2,2,2};
 static final int[] lo={40,0,30,12,12,12,14,10},hi={250,100,320,90,140,120,180,90};
 static final String[] ids={"moonScale","moonGlow","clockSize","dateSize","countdownSize","nameSize","timeSize","iqamaSize"};
 static String unit(int i){return i<2?"%":"sp";}
 static AccessibilityNodeInfo button(AccessibilityNodeInfo n,String title,AccessibilityNodeInfo parent){
  if(n==null)return null;
  if(n.isClickable())parent=n;
  if(title.equals(clean(String.valueOf(n.getText()))))return parent;
  for(int j=0;j<n.getChildCount();j++){AccessibilityNodeInfo b=button(n.getChild(j),title,parent);if(b!=null)return b;}
  return null;
 }
 boolean dialog(State s,int i){return s.t.contains(labels[i])&&s.t.contains("حفظ")&&s.t.contains("إلغاء")&&s.t.contains("+")&&s.t.contains("−");}
 void draft(int i,int expected,String press){
  long end=now()+2600;
  do{
   State s=read();
   if(dialog(s,i)&&s.t.contains(expected+" "+unit(i))){
    if(press==null)return;
    check(press.equals("+")||press.equals("−")||press.equals("إلغاء"),"Unexpected button");
    AccessibilityNodeInfo root=ui.getRootInActiveWindow();
    if(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName()))){
     AccessibilityNodeInfo b=button(root,press,null);
     if(b!=null&&b.isEnabled()){check(b.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Click rejected");return;}
    }
   }
   SystemClock.sleep(55);
  }while(now()<end);
  throw new IllegalStateException(ids[i]+" expected="+expected+" action="+press);
 }
 void inventory()throws Exception{
  dashboard();State s=categories();
  for(int n=0;n<5;n++)s=key(s,DOWN);
  check(s.menu()&&s.label().equals(SECTIONS.get(5)),"Font section missing");
  s=key(s,OK);
  for(int i=0;i<labels.length;i++){
   for(int n=0;n<15&&!s.label().equals(labels[i]);n++){check(s.sub(),"Lost font panel");s=key(s,DOWN);}
   check(s.sub()&&s.label().equals(labels[i])&&s.f.size()>1&&s.enabled,"Wrong row "+ids[i]);
   String initial=s.f.get(1).replace("›","").trim();
   int v=Integer.parseInt(initial.split(" ")[0]);
   check(initial.equals(v+" "+unit(i))&&v>lo[i]&&v<hi[i],"Need interior value for "+ids[i]);
   AccessibilityNodeInfo root=ui.getRootInActiveWindow();
   check(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName())),"Wrong target");
   AccessibilityNodeInfo row=button(root,labels[i],null);
   check(row!=null&&row.isFocused()&&row.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Cannot open "+ids[i]);
   try{
    int up=Math.min(v+steps[i],hi[i]),back=Math.max(lo[i],up-steps[i]),down=Math.max(lo[i],back-steps[i]);
    draft(i,v,"+");draft(i,up,"−");draft(i,back,"−");draft(i,down,"إلغاء");
    SystemClock.sleep(250);s=ready();
    check(s.sub()&&labels[i].equals(s.label())&&s.f.size()>1&&s.f.get(1).replace("›","").trim().equals(initial),"Cancel or focus failed "+ids[i]);
    note("PASS Draft "+ids[i]+" "+v+" -> "+up+" -> "+back+" -> "+down+" cancel="+v);
   }finally{
    if(dialog(read(),i)){
     AccessibilityNodeInfo b=button(ui.getRootInActiveWindow(),"إلغاء",null);
     if(b!=null)b.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
   }
  }
  dashboard();
 }
}

class Fonts {
 static final String PKG="com.mohdev.alathan.test", FIRST="المحتوى", HEAD="الإعدادات", BACK="العودة إلى الأقسام";
 static final String[] OPT={"إظهار الثواني","إظهار الساعة","إظهار مرحلة القمر التقريبية","إظهار مؤشر أونلاين عند تحديث المواقيت","إظهار التاريخ الهجري","إظهار الشروق","إظهار العد التنازلي","إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)","إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)","إظهار شريط المناسبات والعدّادات","تدرّج الخلفية","شريط رقم الإصدار"};
 static final String[] PR={"الفجر","الظهر","العصر","المغرب","العشاء"};
 static final List<String> SECTIONS=Arrays.asList(FIRST,"الطقس","خلفيات الصور","المناسبات والعدّادات","التخطيط والمسافات","أحجام الخطوط","الألوان","النظام");
 static final int UP=19,DOWN=20,OK=23,EXIT=4;
 UiAutomation ui; File dir; PrintWriter log; long start; String stage="";boolean focusOnly,allMode,auditMode,visualMode,panelsMode,nextMode,healthOnly,displayOnly,readOnly,failed;
 String pending; boolean original; String baseline; int keys;
 static long now(){return SystemClock.elapsedRealtime();}
 static void check(boolean b,String m){if(!b)throw new IllegalStateException(m);}
 static String clean(String s){return s.replaceAll("[\\u200e\\u200f\\u2066-\\u2069]","").trim();}
 static class State { ArrayList<Rect> box=new ArrayList<>();
  ArrayList<String> t=new ArrayList<>(), f=new ArrayList<>();
  Rect focus,viewport,clockRect; String clock=""; boolean enabled;
  void scan(AccessibilityNodeInfo n,boolean inside){
   Rect r=new Rect(); n.getBoundsInScreen(r);
   if(n.isScrollable() && viewport==null)viewport=r;
   if(n.isFocused()){focus=r;enabled=n.isEnabled()&&n.isClickable();inside=true;}
   CharSequence raw=n.getText();
   if(raw!=null){
    String a=clean(raw.toString());
    if(!a.isEmpty()){
     t.add(a);box.add(r);
     if(inside && !a.equals("›"))f.add(a);
     if(a.matches("[0-9]{2}:[0-9]{2}(:[0-9]{2})?") && r.top<500 && r.height()>90 && r.left<1000){clock=a;clockRect=r;}
    }
   }
   for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)scan(c,inside);}
  }
  String label(){return f.isEmpty()?"":f.get(0);}
  boolean menu(){return t.contains(HEAD)&&!t.contains(BACK)&&viewport!=null;}
  boolean content(){
   return sub() && viewport!=null && !label().isEmpty() &&
     t.contains("إعادة تحميل المواقيت") && t.contains(OPT[0]) &&
     (t.contains("رابط المسجد على mawaqit.net") || t.contains(OPT[1]));
  }
  boolean sub(){return t.contains(BACK);}
  boolean dash(){return !sub()&&!t.contains(HEAD)&&t.contains("الفجر")&&t.contains("العشاء")&&viewport==null;}
  String sig(){return menu()+"|"+sub()+"|"+f.toString();}
  boolean value(){String v=f.toString();boolean on=v.contains("ON"),off=v.contains("OFF");check(on!=off,"Unknown switch "+v);return on;}
  String prayers(){
   StringBuilder b=new StringBuilder();
   for(String p:PR){int i=t.indexOf(p); check(i>=0&&i+2<t.size()&&t.get(i+1).matches("[0-9]{2}:[0-9]{2}")&&t.get(i+2).matches("الإقامة +[0-9]{2}:[0-9]{2}"),"Missing prayer/iqama "+p);b.append(t.get(i+1)).append(" ").append(t.get(i+2)).append(" / ");}
   return b.toString();
  }
  boolean moon(){for(String a:t)if(a.matches(".*[🌑🌒🌓🌔🌕🌖🌗🌘].*")||a.contains("هـ")&&a.contains("%"))return true;return false;}
 }
 State read(){
  AccessibilityNodeInfo n=ui.getRootInActiveWindow(); State s=new State();
  if(n==null)return s;
  check(PKG.contentEquals(String.valueOf(n.getPackageName())),"Unexpected foreground package "+n.getPackageName());
  s.scan(n,false);return s;
 }
 void note(String m){log.println((now()-start)+" ms | "+m);log.flush();}
 void result(boolean ok,String m){note((ok?"PASS ":"REVIEW ")+m);if(!ok)failed=true;}
 State ready(){
  long end=now()+2600; do{State s=read();if(s.dash()||((s.menu()||s.sub())&&!s.label().isEmpty()))return s;SystemClock.sleep(60);}while(now()<end);
  throw new IllegalStateException("Expected dashboard or Arabic settings");
 }
 State key(State prev,int k){
  check(++keys<=(allMode?750:600),"Key limit");
  State guard=read();check(guard.sig().equals(prev.sig())&&(guard.menu()||guard.sub()||guard.dash()),"Focus changed externally");
  if(k==OK)check(guard.dash()||guard.enabled&&(guard.menu()&&SECTIONS.contains(guard.label())),"Unsafe selection");
  long down=SystemClock.uptimeMillis();
  for(int action=0;action<2;action++)check(ui.injectInputEvent(new KeyEvent(down,SystemClock.uptimeMillis(),action,k,0,0,-1,0,0,InputDevice.SOURCE_DPAD),true),"Key injection failed");
  long end=now()+((k==UP||k==DOWN)?650:2300);
  SystemClock.sleep(k==UP||k==DOWN?45:100);
  do{
   State s=read();
   if(!s.sig().equals(prev.sig())&&(s.dash()||((s.sub()||s.menu())&&!s.label().isEmpty()))){
    SystemClock.sleep(k==UP||k==DOWN?45:100);State last=read();if(last.sig().equals(s.sig()))return last;
   }
   SystemClock.sleep(35);
  }while(now()<end);
  return ready();
 }
 State categories(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.dash())s=key(s,OK);
  check(s.menu(),"Expected categories");
  for(int i=0;i<24&&!FIRST.equals(s.label());i++){s=key(s,UP);check(s.menu(),"Left menu");}
  check(FIRST.equals(s.label()),"Content unreachable");return s;
 }
 State dashboard(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.menu())s=key(s,EXIT);
  check(s.dash(),"Dashboard missing");SystemClock.sleep(240);s=ready();check(s.dash(),"Not dashboard");
  String data=s.prayers();if(baseline==null)baseline=data;
  result(data.equals(baseline),"Prayer/iqama "+data);
  note("Clock "+s.clock+" "+s.clockRect+" moon="+s.moon()+" weather="+s.t.toString().contains("°C"));
  return s;
 }

 static final String[] labels={"حجم القمر","توهج القمر","حجم الساعة","حجم التاريخ","حجم العد التنازلي","حجم اسم الصلاة","حجم وقت الصلاة","حجم الإقامة"};
 static final int[] steps={10,5,4,2,2,2,2,2};
 static final int[] lo={40,0,30,12,12,12,14,10},hi={250,100,320,90,140,120,180,90};
 static final String[] ids={"moonScale","moonGlow","clockSize","dateSize","countdownSize","nameSize","timeSize","iqamaSize"};
 static String unit(int i){return i<2?"%":"sp";}
 static AccessibilityNodeInfo button(AccessibilityNodeInfo n,String title,AccessibilityNodeInfo parent){
  if(n==null)return null;
  if(n.isClickable())parent=n;
  if(title.equals(clean(String.valueOf(n.getText()))))return parent;
  for(int j=0;j<n.getChildCount();j++){AccessibilityNodeInfo b=button(n.getChild(j),title,parent);if(b!=null)return b;}
  return null;
 }
 boolean dialog(State s,int i){return s.t.contains(labels[i])&&s.t.contains("حفظ")&&s.t.contains("إلغاء")&&s.t.contains("+")&&s.t.contains("−");}
 void draft(int i,int expected,String press){
  long end=now()+2600;
  do{
   State s=read();
   if(dialog(s,i)&&s.t.contains(expected+" "+unit(i))){
    if(press==null)return;
    check(press.equals("+")||press.equals("−")||press.equals("حفظ"),"Unexpected button");
    AccessibilityNodeInfo root=ui.getRootInActiveWindow();
    if(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName()))){
     AccessibilityNodeInfo b=button(root,press,null);
     if(b!=null&&b.isEnabled()){check(b.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Click rejected");return;}
    }
   }
   SystemClock.sleep(55);
  }while(now()<end);
  throw new IllegalStateException(ids[i]+" expected="+expected+" action="+press);
 }
 static final int[] defaults={100,45,180,32,48,34,56,20};
 State locate(int i){
  State s=ready();
  if(s.sub()&&s.label().equals(labels[i]))return s;
  s=categories();
  for(int n=0;n<5;n++)s=key(s,DOWN);
  check(s.menu()&&s.label().equals(SECTIONS.get(5)),"Font section missing");
  s=key(s,OK);
  for(int n=0;n<15&&!s.label().equals(labels[i]);n++){check(s.sub(),"Lost font panel");s=key(s,DOWN);}
  return s;
 }
 int number(State s,int i){
  check(s.sub()&&s.label().equals(labels[i])&&s.f.size()>1&&s.enabled,"Wrong row "+ids[i]);
  String v=s.f.get(1).replace("›","").trim();
  int n=Integer.parseInt(v.split(" ")[0]);check(v.equals(n+" sp"),"Unexpected unit");return n;
 }
 void change(int i,int from,int to){
  State s=locate(i);int v=number(s,i);
  if(v==to)return;
  check(v==from,"Unexpected value "+v);
  AccessibilityNodeInfo root=ui.getRootInActiveWindow();
  check(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName())),"Wrong target");
  AccessibilityNodeInfo row=button(root,labels[i],null);
  check(row!=null&&row.isFocused()&&row.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Cannot open "+ids[i]);
  int delta=to>from?steps[i]:-steps[i];
  for(int j=0;j<3;j++){draft(i,v,delta>0?"+":"−");v+=delta;}
  check(v==to,"Invalid target");
  draft(i,to,"حفظ");SystemClock.sleep(300);
  check(number(ready(),i)==to,"Save verification failed");
 }
 int measure(int i,String tag)throws Exception{
  State s=dashboard();
  Bitmap b=ui.takeScreenshot();check(b!=null,"No image");
  try{
   try(FileOutputStream out=new FileOutputStream(new File(dir,tag+".jpg"))){check(b.compress(Bitmap.CompressFormat.JPEG,94,out),"Image write failed");}
   int clock=s.t.indexOf(s.clock);
   check(clock>=0&&clock+1<s.t.size(),"Clock/date missing");
   int timer=-1;
   for(int k=0;k<s.t.size();k++)if(k!=clock&&s.t.get(k).matches("[0-9]{2}:[0-9]{2}:[0-9]{2}"))timer=k;
   check(timer>=0,"Countdown missing");
   int total=0;
   ArrayList<Rect> used=new ArrayList<>();
   for(int j=2;j<=7;j++)for(int k=0;k<(j<5?1:5);k++){
    int idx=j==2?clock:j==3?clock+1:j==4?timer:s.t.indexOf(PR[k])+j-5;
    Rect r=s.box.get(idx);
    check(r.left>=0&&r.top>=0&&r.right<=b.getWidth()&&r.bottom<=b.getHeight(),"Bounds");
    for(Rect q:used)if(Math.min(q.right,r.right)-Math.max(q.left,r.left)>2&&Math.min(q.bottom,r.bottom)-Math.max(q.top,r.top)>2)result(false,"Overlap "+tag+" "+r+" "+q);
    used.add(r);
    int top=r.bottom,bot=-1,left=r.right,right=-1;
    for(int y=r.top;y<r.bottom;y++)for(int x=r.left;x<r.right;x++){
     int c=b.getPixel(x,y);
     if(((c>>16)&255)>145&&((c>>8)&255)>135){
      top=Math.min(top,y);bot=Math.max(bot,y);left=Math.min(left,x);right=Math.max(right,x);
     }
    }
    int h=bot-top+1;
    if(h<=0||(top==r.top&&bot==r.bottom-1)||left==r.left||right==r.right-1)result(false,"Inspect edges "+tag+" "+ids[j]+" "+k);
    if(j==i){total+=h;note("PIXEL "+tag+" "+k+" height="+h+" bounds="+r);}
   }
   return total;
  }finally{b.recycle();}
 }
 void inventory()throws Exception{
  for(int i=3;i<=7;i++){
   int v=defaults[i],up=v+steps[i]*3;
   int before=measure(i,ids[i]+"-before"),changed=0;
   check(number(locate(i),i)==v,"Need original "+ids[i]+"="+v);
   note("ORIGINAL "+ids[i]+"="+v);
   try{
    change(i,v,up);
    changed=measure(i,ids[i]+"-larger");
    check(number(locate(i),i)==up,"Reopen failed");
   }finally{
    SystemClock.sleep(200);
    if(dialog(read(),i)){
     AccessibilityNodeInfo root=ui.getRootInActiveWindow();
     check(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName())),"Unexpected window");
     AccessibilityNodeInfo cancel=button(root,"إلغاء",null);
     if(cancel!=null)cancel.performAction(AccessibilityNodeInfo.ACTION_CLICK);
     SystemClock.sleep(300);
    }
    change(i,up,v);
    check(number(ready(),i)==v,"Check restore "+ids[i]);
    note("RESTORED "+ids[i]+"="+v);
   }
   int restored=measure(i,ids[i]+"-restored");
   result(changed>before&&Math.abs(restored-before)<=(i==3?10:3),"Visual "+ids[i]+" "+v+"->"+up+"->"+v+" pixelHeightSum="+before+"/"+changed+"/"+restored);
  }
 }
}

class Clock {
 static final String PKG="com.mohdev.alathan.test", FIRST="المحتوى", HEAD="الإعدادات", BACK="العودة إلى الأقسام";
 static final String[] OPT={"إظهار الثواني","إظهار الساعة","إظهار مرحلة القمر التقريبية","إظهار مؤشر أونلاين عند تحديث المواقيت","إظهار التاريخ الهجري","إظهار الشروق","إظهار العد التنازلي","إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)","إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)","إظهار شريط المناسبات والعدّادات","تدرّج الخلفية","شريط رقم الإصدار"};
 static final String[] PR={"الفجر","الظهر","العصر","المغرب","العشاء"};
 static final List<String> SECTIONS=Arrays.asList(FIRST,"الطقس","خلفيات الصور","المناسبات والعدّادات","التخطيط والمسافات","أحجام الخطوط","الألوان","النظام");
 static final int UP=19,DOWN=20,OK=23,EXIT=4;
 UiAutomation ui; File dir; PrintWriter log; long start; String stage="";boolean focusOnly,allMode,auditMode,visualMode,panelsMode,nextMode,healthOnly,displayOnly,readOnly,failed;
 String pending; boolean original; String baseline; int keys;
 static long now(){return SystemClock.elapsedRealtime();}
 static void check(boolean b,String m){if(!b)throw new IllegalStateException(m);}
 static String clean(String s){return s.replaceAll("[\\u200e\\u200f\\u2066-\\u2069]","").trim();}
 static class State { ArrayList<Rect> box=new ArrayList<>();
  ArrayList<String> t=new ArrayList<>(), f=new ArrayList<>();
  Rect focus,viewport,clockRect; String clock=""; boolean enabled;
  void scan(AccessibilityNodeInfo n,boolean inside){
   Rect r=new Rect(); n.getBoundsInScreen(r);
   if(n.isScrollable() && viewport==null)viewport=r;
   if(n.isFocused()){focus=r;enabled=n.isEnabled()&&n.isClickable();inside=true;}
   CharSequence raw=n.getText();
   if(raw!=null){
    String a=clean(raw.toString());
    if(!a.isEmpty()){
     t.add(a);box.add(r);
     if(inside && !a.equals("›"))f.add(a);
     if(a.matches("[0-9]{2}:[0-9]{2}(:[0-9]{2})?") && r.top<500 && r.height()>90 && r.left<1000){clock=a;clockRect=r;}
    }
   }
   for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)scan(c,inside);}
  }
  String label(){return f.isEmpty()?"":f.get(0);}
  boolean menu(){return t.contains(HEAD)&&!t.contains(BACK)&&viewport!=null;}
  boolean content(){
   return sub() && viewport!=null && !label().isEmpty() &&
     t.contains("إعادة تحميل المواقيت") && t.contains(OPT[0]) &&
     (t.contains("رابط المسجد على mawaqit.net") || t.contains(OPT[1]));
  }
  boolean sub(){return t.contains(BACK);}
  boolean dash(){return !sub()&&!t.contains(HEAD)&&t.contains("الفجر")&&t.contains("العشاء")&&viewport==null;}
  String sig(){return menu()+"|"+sub()+"|"+f.toString();}
  boolean value(){String v=f.toString();boolean on=v.contains("ON"),off=v.contains("OFF");check(on!=off,"Unknown switch "+v);return on;}
  String prayers(){
   StringBuilder b=new StringBuilder();
   for(String p:PR){int i=t.indexOf(p); check(i>=0&&i+2<t.size()&&t.get(i+1).matches("[0-9]{2}:[0-9]{2}")&&t.get(i+2).matches("الإقامة +[0-9]{2}:[0-9]{2}"),"Missing prayer/iqama "+p);b.append(t.get(i+1)).append(" ").append(t.get(i+2)).append(" / ");}
   return b.toString();
  }
  boolean moon(){for(String a:t)if(a.matches(".*[🌑🌒🌓🌔🌕🌖🌗🌘].*")||a.contains("هـ")&&a.contains("%"))return true;return false;}
 }
 State read(){
  AccessibilityNodeInfo n=ui.getRootInActiveWindow(); State s=new State();
  if(n==null)return s;
  check(PKG.contentEquals(String.valueOf(n.getPackageName())),"Unexpected foreground package "+n.getPackageName());
  s.scan(n,false);return s;
 }
 void note(String m){log.println((now()-start)+" ms | "+m);log.flush();}
 void result(boolean ok,String m){note((ok?"PASS ":"REVIEW ")+m);if(!ok)failed=true;}
 State ready(){
  long end=now()+2600; do{State s=read();if(s.dash()||((s.menu()||s.sub())&&!s.label().isEmpty()))return s;SystemClock.sleep(60);}while(now()<end);
  throw new IllegalStateException("Expected dashboard or Arabic settings");
 }
 State key(State prev,int k){
  check(++keys<=(allMode?750:600),"Key limit");
  State guard=read();check(guard.sig().equals(prev.sig())&&(guard.menu()||guard.sub()||guard.dash()),"Focus changed externally");
  if(k==OK)check(guard.dash()||guard.enabled&&(guard.menu()&&SECTIONS.contains(guard.label())),"Unsafe selection");
  long down=SystemClock.uptimeMillis();
  for(int action=0;action<2;action++)check(ui.injectInputEvent(new KeyEvent(down,SystemClock.uptimeMillis(),action,k,0,0,-1,0,0,InputDevice.SOURCE_DPAD),true),"Key injection failed");
  long end=now()+((k==UP||k==DOWN)?650:2300);
  SystemClock.sleep(k==UP||k==DOWN?45:100);
  do{
   State s=read();
   if(!s.sig().equals(prev.sig())&&(s.dash()||((s.sub()||s.menu())&&!s.label().isEmpty()))){
    SystemClock.sleep(k==UP||k==DOWN?45:100);State last=read();if(last.sig().equals(s.sig()))return last;
   }
   SystemClock.sleep(35);
  }while(now()<end);
  return ready();
 }
 State categories(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.dash())s=key(s,OK);
  check(s.menu(),"Expected categories");
  for(int i=0;i<24&&!FIRST.equals(s.label());i++){s=key(s,UP);check(s.menu(),"Left menu");}
  check(FIRST.equals(s.label()),"Content unreachable");return s;
 }
 State dashboard(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.menu())s=key(s,EXIT);
  check(s.dash(),"Dashboard missing");SystemClock.sleep(240);s=ready();check(s.dash(),"Not dashboard");
  String data=s.prayers();if(baseline==null)baseline=data;
  result(data.equals(baseline),"Prayer/iqama "+data);
  note("Clock "+s.clock+" "+s.clockRect+" moon="+s.moon()+" weather="+s.t.toString().contains("°C"));
  return s;
 }

 static final String[] labels={"حجم القمر","توهج القمر","حجم الساعة","حجم التاريخ","حجم العد التنازلي","حجم اسم الصلاة","حجم وقت الصلاة","حجم الإقامة"};
 static final int[] steps={10,5,4,2,2,2,2,2};
 static final int[] lo={40,0,30,12,12,12,14,10},hi={250,100,320,90,140,120,180,90};
 static final String[] ids={"moonScale","moonGlow","clockSize","dateSize","countdownSize","nameSize","timeSize","iqamaSize"};
 static String unit(int i){return i<2?"%":"sp";}
 static AccessibilityNodeInfo button(AccessibilityNodeInfo n,String title,AccessibilityNodeInfo parent){
  if(n==null)return null;
  if(n.isClickable())parent=n;
  if(title.equals(clean(String.valueOf(n.getText()))))return parent;
  for(int j=0;j<n.getChildCount();j++){AccessibilityNodeInfo b=button(n.getChild(j),title,parent);if(b!=null)return b;}
  return null;
 }
 boolean dialog(State s,int i){return s.t.contains(labels[i])&&s.t.contains("حفظ")&&s.t.contains("إلغاء")&&s.t.contains("+")&&s.t.contains("−");}
 void draft(int i,int expected,String press){
  long end=now()+2600;
  do{
   State s=read();
   if(dialog(s,i)&&s.t.contains(expected+" "+unit(i))){
    if(press==null)return;
    check(press.equals("+")||press.equals("−")||press.equals("حفظ"),"Unexpected button");
    AccessibilityNodeInfo root=ui.getRootInActiveWindow();
    if(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName()))){
     AccessibilityNodeInfo b=button(root,press,null);
     if(b!=null&&b.isEnabled()){check(b.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Click rejected");return;}
    }
   }
   SystemClock.sleep(55);
  }while(now()<end);
  throw new IllegalStateException(ids[i]+" expected="+expected+" action="+press);
 }
 static final int[] defaults={100,45,180,32,48,34,56,20};
 State locate(int i){
  State s=ready();
  if(s.sub()&&s.label().equals(labels[i]))return s;
  s=categories();
  for(int n=0;n<5;n++)s=key(s,DOWN);
  check(s.menu()&&s.label().equals(SECTIONS.get(5)),"Font section missing");
  s=key(s,OK);
  for(int n=0;n<15&&!s.label().equals(labels[i]);n++){check(s.sub(),"Lost font panel");s=key(s,DOWN);}
  return s;
 }
 int number(State s,int i){
  check(s.sub()&&s.label().equals(labels[i])&&s.f.size()>1&&s.enabled,"Wrong row "+ids[i]);
  String v=s.f.get(1).replace("›","").trim();
  int n=Integer.parseInt(v.split(" ")[0]);check(v.equals(n+" sp"),"Unexpected unit");return n;
 }
 void change(int i,int from,int to){
  State s=locate(i);int v=number(s,i);
  if(v==to)return;
  check(v==from,"Unexpected value "+v);
  AccessibilityNodeInfo root=ui.getRootInActiveWindow();
  check(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName())),"Wrong target");
  AccessibilityNodeInfo row=button(root,labels[i],null);
  check(row!=null&&row.isFocused()&&row.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Cannot open "+ids[i]);
  int delta=to>from?steps[i]:-steps[i];
  check(Math.abs(to-from)<=60&&Math.abs(to-from)%4==0,"Clock delta");for(int j=0;j<Math.abs(to-from)/4;j++){draft(i,v,delta>0?"+":"−");v+=delta;}
  check(v==to,"Invalid target");
  draft(i,to,"حفظ");SystemClock.sleep(300);
  check(number(ready(),i)==to,"Save verification failed");
 }
 int measure(int i,String tag)throws Exception{
  State s=dashboard();
  Bitmap b=ui.takeScreenshot();check(b!=null,"No image");
  try{
   try(FileOutputStream out=new FileOutputStream(new File(dir,tag+".jpg"))){check(b.compress(Bitmap.CompressFormat.JPEG,94,out),"Image write failed");}
   int clock=s.t.indexOf(s.clock);
   check(clock>=0&&clock+1<s.t.size(),"Clock/date missing");
   int timer=-1;
   for(int k=0;k<s.t.size();k++)if(k!=clock&&s.t.get(k).matches("[0-9]{2}:[0-9]{2}:[0-9]{2}"))timer=k;
   check(timer>=0,"Countdown missing");
   int total=0;
   ArrayList<Rect> used=new ArrayList<>();
   for(int j=2;j<=7;j++)for(int k=0;k<(j<5?1:5);k++){
    int idx=j==2?clock:j==3?clock+1:j==4?timer:s.t.indexOf(PR[k])+j-5;
    Rect r=s.box.get(idx);
    check(r.left>=0&&r.top>=0&&r.right<=b.getWidth()&&r.bottom<=b.getHeight(),"Bounds");
    for(Rect q:used)if(Math.min(q.right,r.right)-Math.max(q.left,r.left)>2&&Math.min(q.bottom,r.bottom)-Math.max(q.top,r.top)>2)result(false,"Overlap "+tag+" "+r+" "+q);
    used.add(r);
    int top=r.bottom,bot=-1,left=r.right,right=-1;
    for(int y=r.top;y<r.bottom;y++)for(int x=r.left;x<r.right;x++){
     int c=b.getPixel(x,y);
     if(((c>>16)&255)>145&&((c>>8)&255)>135){
      top=Math.min(top,y);bot=Math.max(bot,y);left=Math.min(left,x);right=Math.max(right,x);
     }
    }
    int h=bot-top+1;
    if(h<=0||(top==r.top&&bot==r.bottom-1)||left==r.left||right==r.right-1)result(false,"Inspect edges "+tag+" "+ids[j]+" "+k);
    if(j==i){total+=h;note("PIXEL "+tag+" "+k+" height="+h+" bounds="+r);}
   }
   return total;
  }finally{b.recycle();}
 }
 void inventory()throws Exception{
  int i=2,v=180;
  int before=measure(i,"clock180-before");
  check(number(locate(i),i)==v,"Expected 180");
  note("ORIGINAL clockSize=180");
  int[] targets={120,144,168};
  int[] heights=new int[3];
  try{
   int prev=v;
   for(int k=0;k<targets.length;k++){
    change(i,prev,targets[k]);
    heights[k]=measure(i,"clock"+targets[k]);
    check(number(locate(i),i)==targets[k],"Reopen failed");
    note("CLOCK size="+targets[k]+" pixelHeight="+heights[k]);
    prev=targets[k];
   }
   }finally{
    SystemClock.sleep(200);
    if(dialog(read(),i)){
     AccessibilityNodeInfo root=ui.getRootInActiveWindow();
     check(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName())),"Unexpected window");
     AccessibilityNodeInfo cancel=button(root,"إلغاء",null);
     if(cancel!=null)cancel.performAction(AccessibilityNodeInfo.ACTION_CLICK);
     SystemClock.sleep(300);
    }
    int actual=number(locate(i),i);check(actual==v||actual==120||actual==144||actual==168,"Unexpected clock value");change(i,actual,v);
    check(number(ready(),i)==v,"Check restore "+ids[i]);
    note("RESTORED "+ids[i]+"="+v);
   }
   int restored=measure(i,ids[i]+"-restored");
   result(heights[0]+3<heights[1]&&heights[1]<=heights[2]+2&&heights[2]<=before+2&&heights[0]+5<before&&Math.abs(restored-before)<=3,"Visual clock 180/120/144/168/180 px="+before+"/"+heights[0]+"/"+heights[1]+"/"+heights[2]+"/"+restored);
 }
}

class Moon {
 static final String PKG="com.mohdev.alathan.test", FIRST="المحتوى", HEAD="الإعدادات", BACK="العودة إلى الأقسام";
 static final String[] OPT={"إظهار الثواني","إظهار الساعة","إظهار مرحلة القمر التقريبية","إظهار مؤشر أونلاين عند تحديث المواقيت","إظهار التاريخ الهجري","إظهار الشروق","إظهار العد التنازلي","إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)","إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)","إظهار شريط المناسبات والعدّادات","تدرّج الخلفية","شريط رقم الإصدار"};
 static final String[] PR={"الفجر","الظهر","العصر","المغرب","العشاء"};
 static final List<String> SECTIONS=Arrays.asList(FIRST,"الطقس","خلفيات الصور","المناسبات والعدّادات","التخطيط والمسافات","أحجام الخطوط","الألوان","النظام");
 static final int UP=19,DOWN=20,OK=23,EXIT=4;
 UiAutomation ui; File dir; PrintWriter log; long start; String stage="";boolean focusOnly,allMode,auditMode,visualMode,panelsMode,nextMode,healthOnly,displayOnly,readOnly,failed;
 String pending; boolean original; String baseline; int keys;
 static long now(){return SystemClock.elapsedRealtime();}
 static void check(boolean b,String m){if(!b)throw new IllegalStateException(m);}
 static String clean(String s){return s.replaceAll("[\\u200e\\u200f\\u2066-\\u2069]","").trim();}
 static class State { ArrayList<Rect> box=new ArrayList<>();
  ArrayList<String> t=new ArrayList<>(), f=new ArrayList<>();
  Rect focus,viewport,clockRect; String clock=""; boolean enabled;
  void scan(AccessibilityNodeInfo n,boolean inside){
   Rect r=new Rect(); n.getBoundsInScreen(r);
   if(n.isScrollable() && viewport==null)viewport=r;
   if(n.isFocused()){focus=r;enabled=n.isEnabled()&&n.isClickable();inside=true;}
   CharSequence raw=n.getText();
   if(raw!=null){
    String a=clean(raw.toString());
    if(!a.isEmpty()){
     t.add(a);box.add(r);
     if(inside && !a.equals("›"))f.add(a);
     if(a.matches("[0-9]{2}:[0-9]{2}(:[0-9]{2})?") && r.top<500 && r.height()>90 && r.left<1000){clock=a;clockRect=r;}
    }
   }
   for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)scan(c,inside);}
  }
  String label(){return f.isEmpty()?"":f.get(0);}
  boolean menu(){return t.contains(HEAD)&&!t.contains(BACK)&&viewport!=null;}
  boolean content(){
   return sub() && viewport!=null && !label().isEmpty() &&
     t.contains("إعادة تحميل المواقيت") && t.contains(OPT[0]) &&
     (t.contains("رابط المسجد على mawaqit.net") || t.contains(OPT[1]));
  }
  boolean sub(){return t.contains(BACK);}
  boolean dash(){return !sub()&&!t.contains(HEAD)&&t.contains("الفجر")&&t.contains("العشاء")&&viewport==null;}
  String sig(){return menu()+"|"+sub()+"|"+f.toString();}
  boolean value(){String v=f.toString();boolean on=v.contains("ON"),off=v.contains("OFF");check(on!=off,"Unknown switch "+v);return on;}
  String prayers(){
   StringBuilder b=new StringBuilder();
   for(String p:PR){int i=t.indexOf(p); check(i>=0&&i+2<t.size()&&t.get(i+1).matches("[0-9]{2}:[0-9]{2}")&&t.get(i+2).matches("الإقامة +[0-9]{2}:[0-9]{2}"),"Missing prayer/iqama "+p);b.append(t.get(i+1)).append(" ").append(t.get(i+2)).append(" / ");}
   return b.toString();
  }
  boolean moon(){for(String a:t)if(a.matches(".*[🌑🌒🌓🌔🌕🌖🌗🌘].*")||a.contains("هـ")&&a.contains("%"))return true;return false;}
 }
 State read(){
  AccessibilityNodeInfo n=ui.getRootInActiveWindow(); State s=new State();
  if(n==null)return s;
  check(PKG.contentEquals(String.valueOf(n.getPackageName())),"Unexpected foreground package "+n.getPackageName());
  s.scan(n,false);return s;
 }
 void note(String m){log.println((now()-start)+" ms | "+m);log.flush();}
 void result(boolean ok,String m){note((ok?"PASS ":"REVIEW ")+m);if(!ok)failed=true;}
 State ready(){
  long end=now()+2600; do{State s=read();if(s.dash()||((s.menu()||s.sub())&&!s.label().isEmpty()))return s;SystemClock.sleep(60);}while(now()<end);
  throw new IllegalStateException("Expected dashboard or Arabic settings");
 }
 State key(State prev,int k){
  check(++keys<=(allMode?750:600),"Key limit");
  State guard=read();check(guard.sig().equals(prev.sig())&&(guard.menu()||guard.sub()||guard.dash()),"Focus changed externally");
  if(k==OK)check(guard.dash()||guard.enabled&&(guard.menu()&&SECTIONS.contains(guard.label())),"Unsafe selection");
  long down=SystemClock.uptimeMillis();
  for(int action=0;action<2;action++)check(ui.injectInputEvent(new KeyEvent(down,SystemClock.uptimeMillis(),action,k,0,0,-1,0,0,InputDevice.SOURCE_DPAD),true),"Key injection failed");
  long end=now()+((k==UP||k==DOWN)?650:2300);
  SystemClock.sleep(k==UP||k==DOWN?45:100);
  do{
   State s=read();
   if(!s.sig().equals(prev.sig())&&(s.dash()||((s.sub()||s.menu())&&!s.label().isEmpty()))){
    SystemClock.sleep(k==UP||k==DOWN?45:100);State last=read();if(last.sig().equals(s.sig()))return last;
   }
   SystemClock.sleep(35);
  }while(now()<end);
  return ready();
 }
 State categories(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.dash())s=key(s,OK);
  check(s.menu(),"Expected categories");
  for(int i=0;i<24&&!FIRST.equals(s.label());i++){s=key(s,UP);check(s.menu(),"Left menu");}
  check(FIRST.equals(s.label()),"Content unreachable");return s;
 }
 State dashboard(){
  State s=ready();if(s.sub())s=key(s,EXIT);if(s.menu())s=key(s,EXIT);
  check(s.dash(),"Dashboard missing");SystemClock.sleep(240);s=ready();check(s.dash(),"Not dashboard");
  String data=s.prayers();if(baseline==null)baseline=data;
  result(data.equals(baseline),"Prayer/iqama "+data);
  note("Clock "+s.clock+" "+s.clockRect+" moon="+s.moon()+" weather="+s.t.toString().contains("°C"));
  return s;
 }

 static final String[] labels={"حجم القمر","توهج القمر","حجم الساعة","حجم التاريخ","حجم العد التنازلي","حجم اسم الصلاة","حجم وقت الصلاة","حجم الإقامة"};
 static final int[] steps={10,5,4,2,2,2,2,2};
 static final int[] lo={40,0,30,12,12,12,14,10},hi={250,100,320,90,140,120,180,90};
 static final String[] ids={"moonScale","moonGlow","clockSize","dateSize","countdownSize","nameSize","timeSize","iqamaSize"};
 static String unit(int i){return i<2?"%":"sp";}
 static AccessibilityNodeInfo button(AccessibilityNodeInfo n,String title,AccessibilityNodeInfo parent){
  if(n==null)return null;
  if(n.isClickable())parent=n;
  if(title.equals(clean(String.valueOf(n.getText()))))return parent;
  for(int j=0;j<n.getChildCount();j++){AccessibilityNodeInfo b=button(n.getChild(j),title,parent);if(b!=null)return b;}
  return null;
 }
 boolean dialog(State s,int i){return s.t.contains(labels[i])&&s.t.contains("حفظ")&&s.t.contains("إلغاء")&&s.t.contains("+")&&s.t.contains("−");}
 void draft(int i,int expected,String press){
  long end=now()+2600;
  do{
   State s=read();
   if(dialog(s,i)&&s.t.contains(expected+" "+unit(i))){
    if(press==null)return;
    check(press.equals("+")||press.equals("−")||press.equals("حفظ"),"Unexpected button");
    AccessibilityNodeInfo root=ui.getRootInActiveWindow();
    if(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName()))){
     AccessibilityNodeInfo b=button(root,press,null);
     if(b!=null&&b.isEnabled()){check(b.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Click rejected");return;}
    }
   }
   SystemClock.sleep(55);
  }while(now()<end);
  throw new IllegalStateException(ids[i]+" expected="+expected+" action="+press);
 }
 static final int[] defaults={100,45,180,32,48,34,56,20};
 State locate(int i){
  State s=ready();
  if(s.sub()&&s.label().equals(labels[i]))return s;
  s=categories();
  for(int n=0;n<5;n++)s=key(s,DOWN);
  check(s.menu()&&s.label().equals(SECTIONS.get(5)),"Font section missing");
  s=key(s,OK);
  for(int n=0;n<15&&!s.label().equals(labels[i]);n++){check(s.sub(),"Lost font panel");s=key(s,DOWN);}
  return s;
 }
 int number(State s,int i){
  check(s.sub()&&s.label().equals(labels[i])&&s.f.size()>1&&s.enabled,"Wrong row "+ids[i]);
  String v=s.f.get(1).replace("›","").trim();
  int n=Integer.parseInt(v.split(" ")[0]);check(v.equals(n+" "+unit(i)),"Unexpected unit");return n;
 }
 void change(int i,int from,int to){
  State s=locate(i);int v=number(s,i);
  if(v==to)return;
  check(v==from,"Unexpected value "+v);
  AccessibilityNodeInfo root=ui.getRootInActiveWindow();
  check(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName())),"Wrong target");
  AccessibilityNodeInfo row=button(root,labels[i],null);
  check(row!=null&&row.isFocused()&&row.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Cannot open "+ids[i]);
  int delta=to>from?steps[i]:-steps[i];
  check(Math.abs(to-from)<=60&&Math.abs(to-from)%steps[i]==0,"Moon delta");for(int j=0;j<Math.abs(to-from)/steps[i];j++){draft(i,v,delta>0?"+":"−");v+=delta;}
  check(v==to,"Invalid target");
  draft(i,to,"حفظ");SystemClock.sleep(300);
  check(number(ready(),i)==to,"Save verification failed");
 }
 static class Strip{
  String text;int[] pixels;
  int center, density;
  void locateMoon(){
   int[] col=new int[880];
   for(int j=0;j<pixels.length;j++)if((pixels[j]>>16&255)>185)col[j%880]++;
   for(int x=0;x<=848;x++){
    int sum=0;for(int u=x;u<x+32;u++)sum+=col[u];
    if(sum>density){density=sum;center=x+16;}
   }
  }
  int brighter(Strip other){
   int count=0;
   for(int j=0;j<pixels.length;j++)if(Math.abs(j%880-center)<52 &&
    (other.pixels[j]>>16&255)-(pixels[j]>>16&255)>15)count++;
   return count;
  }
  int diff(Strip other){
   int n=0;
   for(int j=0;j<pixels.length;j++){
    int a=pixels[j],b=other.pixels[j];
    if(Math.abs((a&255)-(b&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a>>16&255)-(b>>16&255))>55)n++;
   }
   return n;
  }
 }
 Strip capture(String tag)throws Exception{
  State s=dashboard();Strip strip=new Strip();
  for(String t:s.t)if(t.contains("هـ")&&t.contains("%"))strip.text=t;
  check(strip.text!=null,"Need combined Hijri and Moon line");
  Bitmap b=ui.takeScreenshot();check(b!=null,"No screenshot");
  try{
   check(b.getWidth()==1920&&b.getHeight()==1080,"Expected 1080p");
   try(FileOutputStream out=new FileOutputStream(new File(dir,tag+".jpg"))){check(b.compress(Bitmap.CompressFormat.JPEG,96,out),"Image write failed");}
   strip.pixels=new int[880*70];int p=0,light=0;
   for(int y=470;y<540;y++)for(int x=520;x<1400;x++){
    int c=b.getPixel(x,y);strip.pixels[p++]=c;if((c>>16&255)>150)light++;
   }
   check(light>300,"Unexpected line geometry");
   strip.locateMoon();note("LINE "+tag+" "+strip.text+" bright="+light);
   return strip;
  }finally{b.recycle();}
 }
 void inventory()throws Exception{
  for(int i=0;i<2;i++){
   int v=defaults[i],up=i==0?150:95;
   Strip base=capture(ids[i]+"-before"),changed;
   check(number(locate(i),i)==v,"Unexpected original "+ids[i]);
   note("ORIGINAL "+ids[i]+"="+v);
   try{
    change(i,v,up);
    changed=capture(ids[i]+"-changed");
    check(number(locate(i),i)==up,"Reopen failed");
    note("SAVED "+ids[i]+"="+up);
   }finally{
    SystemClock.sleep(200);
    if(dialog(read(),i)){
     AccessibilityNodeInfo root=ui.getRootInActiveWindow();
     check(root!=null&&PKG.contentEquals(String.valueOf(root.getPackageName())),"Unexpected window");
     AccessibilityNodeInfo cancel=button(root,"إلغاء",null);
     if(cancel!=null)cancel.performAction(AccessibilityNodeInfo.ACTION_CLICK);
     SystemClock.sleep(300);
    }
    change(i,up,v);
    check(number(ready(),i)==v,"Check restore "+ids[i]);
    note("RESTORED "+ids[i]+"="+v);
   }
   Strip restored=capture(ids[i]+"-restored");
   int a=base.diff(changed),b=base.diff(restored);
   boolean comparable=base.text.equals(changed.text)&&base.text.equals(restored.text);
   int bright=base.brighter(changed);
   note("METRIC "+ids[i]+" density="+base.density+"/"+changed.density+"/"+restored.density+" brighter="+bright);
   boolean effect=i==0?changed.density>base.density+50:bright>100;
   result(effect&&comparable&&a>Math.max(100,4*b)&&b<80,"Visual "+ids[i]+" changedPixels="+a+" restoredDiff="+b+" sameText="+comparable);
  }
 }
}
