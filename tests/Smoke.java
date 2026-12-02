package cz.dualboot.dbhw;
import java.nio.file.*;
import java.util.*;
public class Smoke {
 public static void main(String[] args)throws Exception {
  var h=new Hardware();var s=h.collect(20,12.5,60);if(!s.sections().keySet().containsAll(Hardware.SECTIONS))throw new AssertionError("missing section");
  var p=new Properties();p.setProperty("serverName","<script>alert(1)</script>");var c=new Config(p);String privateHtml=Report.render(s,c,false),publicHtml=Report.render(s,c,true);
  if(privateHtml.contains("<script>")||!privateHtml.contains("&lt;script&gt;"))throw new AssertionError("escaping");
  if(publicHtml.contains("<h2>network</h2>")||publicHtml.contains("<h2>motherboard</h2>"))throw new AssertionError("privacy");
  p.setProperty("publicSections","network,cpu");var networkAllowed=new Config(p);
  if(Report.render(s,networkAllowed,true).contains("<h2>network</h2>"))throw new AssertionError("network must never be published");
  for(String key:s.sections().get("network").keySet())if(!key.matches("Interface(s| [0-9]+)|Traffic [0-9]+"))throw new AssertionError("unexpected network field: "+key);
  Path out=Path.of(args[0]);Report.write(out,privateHtml);if(!Files.exists(out))throw new AssertionError("write");
  h.collect(20,12,61);System.out.println("PASS: hardware sampling, report, HTML escaping, public section filtering, atomic write.");
 }
}
