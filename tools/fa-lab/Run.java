import java.nio.file.*;
import java.util.*;
import java.io.*;
import java.time.*;
import static java.nio.file.Files.*;
class Run {
 static int launch(Path dir,List<String> args)throws Exception{
  var pb=new ProcessBuilder(args).directory(dir.toFile()).inheritIO();
  pb.environment().put("JAVA_HOME",System.getProperty("java.home"));
  return pb.start().waitFor();
 }
 public static void main(String[] args)throws Exception{
  boolean win=System.getProperty("os.name").startsWith("Windows");
  if(args.length>0&&args[0].equals("gradle")){
   if(args.length<2)throw new IllegalArgumentException("gradle <trusted repo path> [tasks...]");
   Path dir=Path.of(args[1]).toRealPath();
   if(!isRegularFile(dir.resolve(win?"gradlew.bat":"gradlew")))throw new IOException("Missing Gradle wrapper");
   var cmd=new ArrayList<>(win?List.of("cmd.exe","/d","/c","gradlew.bat"):List.of("sh","./gradlew"));
   var tasks=args.length==2?List.of("testDebugUnitTest","lintDebug","assembleDebug"):Arrays.asList(args).subList(2,args.length);
   for(String t:tasks)if(!t.matches("[:A-Za-z0-9_-]+")||t.startsWith("-"))throw new IllegalArgumentException(t);
   cmd.addAll(tasks);cmd.addAll(List.of("--parallel","--build-cache","--continue","--console=plain"));
   long start=System.nanoTime();int status=launch(dir,cmd);
   Path out=createDirectories(dir.resolve("build/reports/fa-lab")).resolve("last-run.txt");
   writeString(out,Instant.now()+" tasks="+tasks+" exit="+status+" ms="+((System.nanoTime()-start)/1000000));
   System.out.println(out);System.exit(status);
  }
  if(args.length>1)throw new IllegalArgumentException("Use one suite");
  String mode=args.length==0?"all":args[0];
  if(!Set.of("all","Positions","Spacing","Drafts","Moon","Fonts","Inventory","Clock").contains(mode))throw new IllegalArgumentException(mode);
  var java=Path.of(System.getProperty("java.home"),"bin",win?"java.exe":"java");
  String entry=isRegularFile(Path.of("Update.java"))?"Update.java":"Lab.java";
  System.exit(launch(Path.of("."),List.of(java.toString(),entry,mode)));
 }
}
