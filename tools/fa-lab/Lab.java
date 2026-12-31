import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import java.util.zip.*;
import java.io.*;
import java.security.*;
import java.time.*;
import java.time.format.*;
import javax.tools.ToolProvider;
import static java.nio.file.Files.*;
import static java.nio.charset.StandardCharsets.UTF_8;

class Lab {
 static Path sdk,bt,platform,adb,folder,javaExe,keys,cache;
 static String id="emulator-5554",pkg="com.mohdev.alathan.test",probe="dev.fa.tvprobe";
 static boolean checkOnly,scan,display,health,next,panels,visual,audit,all,focus;
 static void require(boolean good,String msg) throws IOException {if(!good)throw new IOException(msg);}
 static List<Path> list(Path p)throws IOException{
  if(!isDirectory(p))return List.of();
  try(var f=listFiles(p)){return f.sorted().collect(Collectors.toList());}
 }
 static Stream<Path> listFiles(Path p)throws IOException{return Files.list(p);}
 static int version(Path p){String n=p.getFileName().toString().replaceFirst("^android-","");if(!n.matches("[0-9]{1,3}(\\.[0-9]{1,3}){0,2}"))return -1;String[] a=n.split("\\.");int v=0;for(int i=0;i<3;i++)v=v*1000+(i<a.length?Integer.parseInt(a[i]):0);return v;}
 static void detect()throws Exception{
  javaExe=Path.of(System.getProperty("java.home"),"bin","java.exe");keys=javaExe.resolveSibling("keytool.exe");
  require(Runtime.version().feature()>=17&&ToolProvider.getSystemJavaCompiler()!=null,"Use JDK 17+ or Android Studio JBR with compiler");
  System.out.println("Java "+Runtime.version()+" at "+javaExe);
  Set<Path> roots=new LinkedHashSet<>();
  String local=System.getenv("LOCALAPPDATA");
  if(local!=null)roots.add(Path.of(local,"Android","Sdk"));
  for(String env:List.of("ANDROID_HOME","ANDROID_SDK_ROOT")){String v=System.getenv(env);if(v!=null&&!v.isBlank())roots.add(Path.of(v));}
  for(Path p:roots){
   System.out.println("Checking "+p);
   if(adb==null&&isRegularFile(p.resolve("platform-tools/adb.exe")))adb=p.resolve("platform-tools/adb.exe");
   for(Path a:list(p.resolve("platforms")))if(a.getFileName().toString().startsWith("android-")&&version(a)>=34000000&&isRegularFile(a.resolve("android.jar"))&&(platform==null||version(a)<version(platform.getParent())))platform=a.resolve("android.jar");
   for(Path b:list(p.resolve("build-tools")))if(version(b)>=34000000&&(bt==null||version(b)>version(bt))){
    boolean ok=true;for(String file:List.of("aapt2.exe","zipalign.exe","lib/d8.jar","lib/apksigner.jar"))if(!isRegularFile(b.resolve(file))){System.out.println("Missing "+b.resolve(file));ok=false;}
    if(ok)bt=b;
   }
  }
  System.out.println("ADB "+adb+"\nPlatform "+platform+"\nTools "+bt);
  require(adb!=null&&platform!=null&&bt!=null,"Missing Android SDK components");
  require(isRegularFile(keys),"Missing keytool.exe");
  require(isRegularFile(Path.of("Probe.java"))&&isRegularFile(Path.of("AndroidManifest.xml")),"Run from extracted folder");
  cache=Path.of(local,"FA-DeviceLab","TVProbe12");
 }
 static String run(Object...args)throws Exception{
  List<String> cmd=new ArrayList<>();for(Object o:args)cmd.add(o.toString());
  Process proc=new ProcessBuilder(cmd).redirectErrorStream(true).start();
  proc.getOutputStream().close();
  String out=new String(proc.getInputStream().readAllBytes(),UTF_8).trim();
  if(!out.isEmpty()&&(!cmd.contains("dumpsys")||proc.isAlive()&&out.length()<200))System.out.println(out);
  if(proc.waitFor()!=0)throw new IOException("Command failed: "+cmd.get(0)+" "+out.substring(0,Math.min(600,out.length())));
  return out;
 }
 static String device(String...args)throws Exception{List<String> cmd=new ArrayList<>(List.of(adb.toString(),"-s",id));cmd.addAll(Arrays.asList(args));return run(cmd.toArray());}
 static void pack(Path output,Path root)throws Exception{
  try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(output.toFile()));Stream<Path> path=walk(root)){
   for(Path p:path.filter(Files::isRegularFile).collect(Collectors.toList())){
    zip.putNextEntry(new ZipEntry(root.relativize(p).toString().replace('\\','/')));copy(p,zip);zip.closeEntry();
   }
  }
 }
 static Path build()throws Exception{
  MessageDigest hash=MessageDigest.getInstance("SHA-256");
  for(String n:List.of("Lab.java","Probe.java","AndroidManifest.xml"))hash.update(readAllBytes(Path.of(n)));
  hash.update((bt.toString()+platform).getBytes(UTF_8));
  createDirectories(cache);
  Path apk=cache.resolve(HexFormat.of().formatHex(hash.digest())+".apk");
  if(isRegularFile(apk)){System.out.println("Reusing compiled probe");return apk;}
  System.out.println("Building local probe...");
  Path work=createTempDirectory(cache,"compile"),classes=createDirectory(work.resolve("classes")),jar=work.resolve("probe.jar"),base=work.resolve("base.apk"),aligned=work.resolve("aligned.apk"),signed=work.resolve("signed.apk"),store=cache.resolve("probe.jks");
  int status=ToolProvider.getSystemJavaCompiler().run(null,System.out,System.err,"-source","11","-target","11","-encoding","UTF-8","-classpath",platform.toString(),"-d",classes.toString(),"Probe.java");
  require(status==0,"Probe compilation failed");pack(jar,classes);
  run(javaExe,"-cp",bt.resolve("lib/d8.jar"),"com.android.tools.r8.D8","--min-api","30","--lib",platform,"--output",work,jar);
  run(bt.resolve("aapt2.exe"),"link","--manifest","AndroidManifest.xml","-I",platform,"-o",base);
  try(FileSystem z=FileSystems.newFileSystem(base,Map.of())){copy(work.resolve("classes.dex"),z.getPath("/classes.dex"));}
  run(bt.resolve("zipalign.exe"),"-f","4",base,aligned);
  if(!exists(store))run(keys,"-genkeypair","-alias","probe","-keyalg","RSA","-keysize","2048","-validity","3650","-dname","CN=Local TV Probe","-keystore",store,"-storepass","android","-keypass","android");
  Path signer=bt.resolve("lib/apksigner.jar");
  run(javaExe,"-jar",signer,"sign","--ks",store,"--ks-pass","pass:android","--out",signed,aligned);
  run(javaExe,"-jar",signer,"verify",signed);
  return move(signed,apk);
 }

 static Map<String,String> prefs()throws Exception{
  Process proc=new ProcessBuilder(adb.toString(),"-s",id,"exec-out","run-as",pkg,"cat","shared_prefs/settings.xml").start();
  byte[] bytes=proc.getInputStream().readAllBytes();
  require(proc.waitFor()==0,"Cannot read test settings");
  var f=javax.xml.parsers.DocumentBuilderFactory.newInstance();
  f.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
  var nodes=f.newDocumentBuilder().parse(new ByteArrayInputStream(bytes)).getElementsByTagName("string");
  Map<String,String> values=new HashMap<>();
  for(int i=0;i<nodes.getLength();i++){
   var e=(org.w3c.dom.Element)nodes.item(i);values.put(e.getAttribute("name"),e.getTextContent());
  }
  return values;
 }
 static void inventory(Path rows,Map<String,String> before,Map<String,String> after)throws Exception{
  Map<String,String[]> seen=new HashMap<>();
  for(String row:readAllLines(rows,UTF_8)){
   String[] r=row.split("\t",-1);if(r.length==4)seen.put(r[0]+"\t"+r[1],r);
  }
  int count=0,found=0,errors=0;
  try(var out=new PrintWriter(folder.resolve("inventory.tsv").toFile(),"UTF-8")){
   out.println("\ufeffSection\tLabel\tKey\tType\tDefault\tMin\tMax\tStep\tUnit\tStoredOrDefault\tSource\tUI\tCheck");
   for(String line:readAllLines(Path.of("schema.tsv"),UTF_8)){
    String[] a=line.split("\t",-1);
    String[] r=seen.get(a[0]+"\t"+a[1]);
    if(Set.of("checkUpdates","updateMode","stats").contains(a[2])){
     if(r!=null){errors++;System.out.println("Unexpected DEBUG field "+a[2]);}
     out.println(line+"\t\tdebug\t\t"+(r==null?"EXCLUDED_DEBUG":"UNEXPECTED"));continue;
    }
    count++;
    String v=before.getOrDefault(a[2],a[4]),ui=r==null?"":r[2];
    String status=r==null?"MISSING":r[3].equals("true")?"REACHED":"CLIPPED";
    if(r!=null)found++;
    if(status.equals("REACHED")&&a[3].equals("Int")){
     int n=Integer.parseInt(v);
     status=n>=Integer.parseInt(a[5])&&n<=Integer.parseInt(a[6])&&ui.matches("^"+v+"([^0-9].*)?$")?"MATCH":"REVIEW";
    }
    if(status.equals("REACHED")&&a[3].equals("Bool"))status=ui.endsWith(v.equals("true")?"ON":"OFF")?"MATCH":"REVIEW";
    if(!Objects.equals(before.get(a[2]),after.get(a[2])))status="CHANGED";
    if(!Set.of("MATCH","REACHED").contains(status)){errors++;System.out.println(status+" "+a[2]);}
    if(Set.of("Text","Events").contains(a[3])){v="[private]";ui="";}
    out.println(line+"\t"+v+"\t"+(before.containsKey(a[2])?"stored":"default")+"\t"+ui+"\t"+status);
   }
  }
  System.out.println("TV-10A fields="+found+"/"+count+" review="+errors+" settingsStable="+before.equals(after));
  require(count==78&&errors==0&&before.equals(after),"Review inventory.tsv");
 }
 static String suite="all";
 static void test()throws Exception{
  require(device("emu","avd","name").lines().anyMatch(x->x.trim().equals("FA-Fast-TV-API34")),"Wrong emulator");
  require(device("shell","getprop","ro.build.version.sdk").equals("34"),"Expected API 34");
  String info=device("shell","dumpsys","package",pkg);
  {require(info.contains("versionCode="),"Test package missing");writeString(folder.resolve("build.txt"),info.lines().filter(l->l.contains("versionCode=")||l.contains("versionName=")).collect(Collectors.joining("\n")),UTF_8);}if(!focus)require(info.contains("versionCode=119 ")&&info.lines().anyMatch(x->x.trim().equals("versionName=1.0.4-test")),"Expected build 119");
  Map<String,String> defaults=new HashMap<>();defaults.putAll(Map.of("sunrisePosition","clock","weatherPosition","clock","occasionPosition","auto","layout","auto","headerAlign","center"));
  defaults.putAll(Map.of("boardScale","100","screenPad","48","headerGap","24","cardGap","16","cardPad","20","corner","24","cardHeight","0"));
  defaults.putAll(Map.of("clockSize","180","dateSize","32","countdownSize","48","nameSize","34","timeSize","56","iqamaSize","20"));
  defaults.putAll(Map.of("moonScale","100","moonGlow","45"));
  for(String row:readAllLines(Path.of("schema.tsv"),UTF_8)){String[] f=row.split("\t",-1);if(f[3].equals("Bool")) defaults.putIfAbsent(f[2],f[4]);}
  var before=prefs();defaults.forEach(before::putIfAbsent);
  for(var e:defaults.entrySet())if(!Set.of("true","false").contains(e.getValue()))require(before.get(e.getKey()).equals(e.getValue()),"Unexpected initial setting "+e.getKey()+"="+before.get(e.getKey()));
  Path apk=build();
  String old=device("shell","pidof",pkg);
  require(device("shell","dumpsys","window").lines().anyMatch(l->l.contains("mCurrentFocus=")&&l.contains(pkg+"/")),"Open the test app on dashboard or categories");
  require(!device("shell","pm","list","packages",probe).contains("package:"+probe),"Probe already installed, will not replace");
  require(device("install","-t",apk.toString()).contains("Success"),"Install failed");
  long start=System.nanoTime();
  try{
   System.out.println("Running tests, leave remote untouched");
   String session=device("shell","am","instrument","-w","-e","suite",suite,"-e","scan",scan?"1":"0","-e","display",display?"1":"0","-e","health",health?"1":"0","-e","next",next?"1":"0","-e","panels",panels?"1":"0","-e","visual",visual?"1":"0","-e","audit",audit?"1":"0","-e","all",all?"1":"0","-e","focus",focus?"1":"0",probe+"/.Probe");
   writeString(folder.resolve("session.txt"),session,UTF_8);
   device("pull","/sdcard/Android/data/"+probe+"/files/report",folder.toString());
   String current=device("shell","pidof",pkg);
   String timing="PID "+old+" -> "+current+" | "+((System.nanoTime()-start)/1000000)+" ms";
   writeString(folder.resolve("timing.txt"),timing,UTF_8);System.out.println(timing);
   Path report=folder.resolve("report/report.txt");
   if(!isRegularFile(report))report=folder.resolve("report.txt");
   require(isRegularFile(report),"Missing report.txt");
   String cause="Check report.txt";
   for(String line:readAllLines(report,UTF_8)){
    if(line.contains("Exception:")||line.contains("Error:"))cause=line;
    if(line.equals(cause)||line.matches(".*[|] (BEGIN |END |METRIC |SAVED |PASS Visual|PASS Focus|Gradient |UI |PASS HTTPS|FINAL|REVIEW|ORIGINAL|RESTORED|CHECK RESTORE|PASS Toggle|PASS Restored display).*")){for(int j=0;j<4;j++)line=line.replace(new String[]{"إظهار الثواني","إظهار الساعة","إظهار مرحلة القمر التقريبية","إظهار مؤشر أونلاين عند تحديث المواقيت"}[j],new String[]{"Seconds","Clock","Moon","Online indicator"}[j]);System.out.println(line.replace("تدرّج الخلفية","Gradient").replace("شريط رقم الإصدار","Version").replace("إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)","Background").replace("إظهار شريط المناسبات والعدّادات","Events").replace("إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)","Weather").replace("إظهار العد التنازلي","Countdown").replace("إظهار التاريخ الهجري","Hijri").replace("إظهار الشروق","Sunrise"));}
   }
   var after=prefs();defaults.forEach(after::putIfAbsent);
   for(String k:defaults.keySet())if(!before.get(k).equals(after.get(k)))System.out.println("CHECK RESTORE "+k+"="+before.get(k));
   require(before.equals(after),"Settings changed");System.out.println("effectiveSettingsRestored=true");
   require(current.equals(old),"Application PID changed");
   require(!session.contains("FA_RESULT=ERROR"),cause);if(suite.equals("all")||suite.equals("Inventory"))inventory(report.resolveSibling("rows.tsv"),before,after);
   require(session.contains("FA_RESULT=COMPLETE"),session.contains("FA_RESULT=REVIEW")?"Review report.txt":cause);
  }finally{device("uninstall",probe);}
 }
 public static void main(String[] args)throws Exception{
  if(args.length==1)suite=args[0];require(args.length<=1&&Set.of("all","Positions","Spacing","Inventory","Drafts","Fonts","Clock","Moon").contains(suite),"Unknown suite");scan=true;
  folder=createDirectories(Path.of(System.getProperty("user.home"),"FA-DeviceLab","screenshots","Mawaqit-Alathan",focus?"Focus":"1.0.4-test-119","TV-API34","Suite-"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))));
  try{detect();test();}catch(Exception e){try(PrintWriter w=new PrintWriter(folder.resolve("error.txt").toFile(),"UTF-8")){e.printStackTrace(w);}throw e;}
  finally{Path zip=Path.of(folder+".zip");pack(zip,folder);System.out.println("Report: "+zip);}
 }
}
