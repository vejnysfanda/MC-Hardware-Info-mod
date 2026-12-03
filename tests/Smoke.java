package cz.dualboot.dbhw;
import java.nio.file.*;
import java.util.*;
public class Smoke {
 public static void main(String[] args)throws Exception {
  if(!new Config(new Properties()).name.equals("Your server name"))throw new AssertionError("neutral server name");
  if(new Config(new Properties()).termuxBatteryApi)throw new AssertionError("optional battery API must default off");
  if(!Hardware.knownDimensity700("T Phone Pro","MT6833")||Hardware.knownDimensity700("Other phone","MT6833"))throw new AssertionError("SoC identity");
  if(!Hardware.cpuMarketingName("T Phone Pro","MT6833").equals("MediaTek Dimensity 700 (MT6833)"))throw new AssertionError("CPU model mapping");
  if(!Hardware.cpuMarketingName("Other phone","MT6833").equals("MT6833"))throw new AssertionError("ambiguous SoC must not be renamed");
  if(Hardware.kibibytes(1024)!=1048576||Hardware.kibibytes(-1)!=-1||Hardware.kibibytes(Long.MAX_VALUE)!=-1)throw new AssertionError("memory units");
  if(Hardware.displayTps(20.96,20)!=20||Hardware.displayTps(25,30)!=25||Hardware.displayTps(-1,20)!=-1)throw new AssertionError("TPS display");
  String batteryJson="{\"percentage\":86,\"temperature\":34.5,\"status\":\"CHARGING\"}";
  if(!Hardware.jsonBatteryField(batteryJson,"percentage").equals("86")||!Hardware.jsonBatteryField(batteryJson,"temperature").equals("34.5")||!Hardware.jsonBatteryField(batteryJson,"status").equals("CHARGING")||!Hardware.jsonBatteryField(batteryJson,"other").isEmpty())throw new AssertionError("battery parsing");
  if(!Hardware.batteryStatus(6).equals("Charging")||!Hardware.batteryStatus(-1).equals("N/A"))throw new AssertionError("battery status");
  var h=new Hardware();var s=h.collect(20,12.5,60);if(!s.sections().keySet().containsAll(Hardware.SECTIONS))throw new AssertionError("missing section");
  var p=new Properties();p.setProperty("serverName","<script>alert(1)</script>");var c=new Config(p);String privateHtml=Report.render(s,c,false),publicHtml=Report.render(s,c,true);
  if(privateHtml.contains("<script>")||!privateHtml.contains("&lt;script&gt;"))throw new AssertionError("escaping");
  if(publicHtml.contains("<h2>network</h2>")||publicHtml.contains("<h2>motherboard</h2>"))throw new AssertionError("privacy");
  p.setProperty("publicSections","network,cpu");var networkAllowed=new Config(p);
  if(Report.render(s,networkAllowed,true).contains("<h2>network</h2>"))throw new AssertionError("network must never be published");
  var network=s.sections().get("network");
  if(!network.keySet().equals(Set.of("Connection type")))throw new AssertionError("unexpected network fields: "+network.keySet());
  if(!Set.of("Wi-Fi","Ethernet","Wi-Fi + Ethernet","N/A").contains(network.get("Connection type")))throw new AssertionError("unexpected connection type");
  Path fixture=Files.createTempDirectory(Path.of(args[0]).toAbsolutePath().getParent(),"link-fixture");
  Path wifi=Files.createDirectories(fixture.resolve("wlan0"));
  Files.writeString(wifi.resolve("operstate"),"down");
  Files.writeString(wifi.resolve("carrier"),"0");
  if(!Hardware.linuxLinkType(fixture).equals("N/A"))throw new AssertionError("inactive link");
  Files.writeString(wifi.resolve("carrier"),"1");
  if(!Hardware.linuxLinkType(fixture).equals("Wi-Fi"))throw new AssertionError("wifi classification");
  Path ethernet=Files.createDirectories(fixture.resolve("enp1s0"));
  Files.createDirectory(ethernet.resolve("device"));
  Files.writeString(ethernet.resolve("type"),"1");
  Files.writeString(ethernet.resolve("operstate"),"up");
  if(!Hardware.linuxLinkType(fixture).equals("Wi-Fi + Ethernet"))throw new AssertionError("dual link classification");
  Files.writeString(wifi.resolve("carrier"),"0");
  if(!Hardware.linuxLinkType(fixture).equals("Ethernet"))throw new AssertionError("ethernet classification");
  Files.writeString(ethernet.resolve("operstate"),"down");
  Path virtual=Files.createDirectories(fixture.resolve("veth0"));
  Files.writeString(virtual.resolve("type"),"1");Files.writeString(virtual.resolve("carrier"),"1");
  if(!Hardware.linuxLinkType(fixture).equals("N/A"))throw new AssertionError("virtual link classification");
  Path out=Path.of(args[0]);Report.write(out,privateHtml);if(!Files.exists(out))throw new AssertionError("write");
  h.collect(20,12,61);System.out.println("PASS: hardware sampling, report, HTML escaping, public section filtering, atomic write.");
 }
}
