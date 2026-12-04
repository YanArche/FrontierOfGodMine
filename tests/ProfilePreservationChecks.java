import com.google.gson.JsonObject;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;
public class ProfilePreservationChecks {
 static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
 static void set(Path p,String s)throws Exception{Files.createDirectories(p.getParent());Files.writeString(p,s);}
 public static void main(String[] args)throws Exception{
  Path qa=Path.of(args[0]).toAbsolutePath(),res=qa.resolve("resources"),fresh=qa.resolve("fresh");
  Files.createDirectories(res);Files.createDirectories(fresh);
  var list=new LinkedHashMap<String,String>();
  list.put("options.txt","showSubtitles:false\r\nkey_key.simplerkeybinds.open:key.keyboard.k\r\n");
  list.put("config/DistantHorizons.toml","\t enableRendering = true # client preference\r\n\t enableCloudRendering = true\r\n");
  list.put("config/simplerkeybinds.json","{\"pages\":1}");
  list.put("config/fzzy_config/keybinds.toml","color = 1\n");
  list.put("config/test-personal.toml","value = 1\n");
  var index=new JsonObject();index.addProperty("format",1);index.addProperty("neoforge","21.1.267");var files=new JsonObject();
  try(var zip=new ZipOutputStream(Files.newOutputStream(res.resolve("payload.zip")))){
   for(var e:list.entrySet()){
    Path digest=qa.resolve("hash");set(digest,e.getValue());
    var ent=new JsonObject();ent.addProperty("server",false);ent.addProperty("sha256",Pack.digest(digest));files.add(e.getKey(),ent);
    zip.putNextEntry(new ZipEntry(e.getKey()));zip.write(e.getValue().getBytes(java.nio.charset.StandardCharsets.UTF_8));zip.closeEntry();
   }
  }
  index.add("files",files);set(res.resolve("index.json"),index.toString());
  var pack=new Pack(fresh,res,false,s->{});
  pack.update(true);
  require(Files.readString(fresh.resolve("options.txt")).contains("key.simplerkeybinds.open:key.keyboard.j"),"fresh J");
  String dh=Files.readString(fresh.resolve("config/DistantHorizons.toml"));
  require(dh.contains("enableRendering = false # client preference")&&dh.contains("enableCloudRendering = true"),"fresh DH only");
  var prefs=Map.of("options.txt","key_key.simplerkeybinds.open:key.mouse.5\r\nkey_key.jump:key.keyboard.z\n","config/DistantHorizons.toml","enableRendering = true\n","config/simplerkeybinds.json","{\"pages\":7}","config/fzzy_config/keybinds.toml","color = 99","config/test-personal.toml","value = custom");
  for(var item:prefs.entrySet())set(fresh.resolve(item.getKey()),item.getValue());
  for(int n=0;n<3;n++)pack.update(true);
  for(var item:prefs.entrySet())require(Files.readString(fresh.resolve(item.getKey())).equals(item.getValue()),"overwrote "+item.getKey());
  Path old=fresh.resolve("config/test-unedited.toml");set(old,"unchanged");
  var oldFiles=new JsonObject();var ent=new JsonObject();ent.addProperty("sha256",Pack.digest(old));oldFiles.add("config/test-unedited.toml",ent);
  require(!pack.preserveProfile("config/test-unedited.toml",old,oldFiles),"blocked unedited managed defaults");
  require(pack.preserveProfile("config/test-unedited.toml",old,new JsonObject()),"unknown local customization must be safe");
  set(old,"changed");require(pack.preserveProfile("config/test-unedited.toml",old,oldFiles),"modified config was not preserved");
  require(!new Pack(fresh,res,true,s->{}).preserveProfile("config/test-unedited.toml",old,oldFiles),"client default altered server config policy");
  System.out.println("PASS: actual Pack.update fresh + three launches; J, DH only on fresh files, mouse/Fzzy/wheel/config stay exact");
 }
}
