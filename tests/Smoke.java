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
  String cpu="AMD Ryzen 5 7535HS with Radeon Graphics";
  var g=Hardware.gpuFields(List.of(
    new Hardware.Gpu("Meta Virtual Monitor",Hardware.gpuType("Meta Virtual Monitor",cpu),-1,"5.3","CIM"),
    new Hardware.Gpu("AMD Radeon(TM) Graphics",Hardware.gpuType("AMD Radeon(TM) Graphics",cpu),-1,"1","CIM"),
    new Hardware.Gpu("NVIDIA GeForce RTX 3050 Laptop GPU",Hardware.gpuType("NVIDIA GeForce RTX 3050 Laptop GPU",cpu),4294967296L,"2","OSHI")));
  if(!Hardware.overviewGpu(g).startsWith("NVIDIA")||!g.get("vGPU 1").equals("Meta Virtual Monitor")||!g.get("GPU 2").startsWith("AMD")||!g.get("VRAM 1").equals("4.00 GiB"))throw new AssertionError("GPU ordering / classification");
  if(!Hardware.virtualGpuFields(g).get("vGPU 1").equals("Meta Virtual Monitor")||Hardware.virtualGpuFields(g).containsKey("GPU 1"))throw new AssertionError("virtual GPU view");
  if(!Hardware.overviewGpu(Hardware.gpuFields(List.of(new Hardware.Gpu("Meta Virtual Monitor","Virtual / display adapter",-1,"N/A","CIM")))).contains("virtual/display"))throw new AssertionError("virtual only");
  if(Hardware.cpuListCount("0-3,6,8-9")!=7||Hardware.cpuListCount("0-3,2-5")!=6||Hardware.cpuListCount("broken")!=-1)throw new AssertionError("CPU list");
  if(Hardware.windowsAvailable(10000,Map.of("ram.available","5000"))!=5000||Hardware.windowsAvailable(10000,Map.of("ram.available","10001"))!=-1||Hardware.windowsAvailable(1048576,Map.of("ram.total","1024","ram.free","512"))!=524288)throw new AssertionError("Windows available memory");
  if(Hardware.androidPlatform("Windows 11","Termux",true,true,"com.termux"))throw new AssertionError("Windows must never enter Android collector");
  if(Hardware.androidPlatform("Mac OS X","Oracle",true,true,"com.termux"))throw new AssertionError("non-Linux desktop must not enter Android collector");
  if(!Hardware.androidPlatform("Linux","Termux",false,false,""))throw new AssertionError("Termux vendor");
  if(!Hardware.androidPlatform("Linux","Oracle",true,false,""))throw new AssertionError("Android getprop");
  if(!Hardware.androidPlatform("Android","Oracle",false,false,""))throw new AssertionError("Android OS");
  if(Hardware.androidPlatform("Linux","Oracle",false,false,""))throw new AssertionError("ordinary Linux");
  if(Hardware.windowsPlatform(System.getProperty("os.name",""))&&!Hardware.platformMode().equals("Windows"))throw new AssertionError("Windows collector mode");
  var nativePair=Hardware.nativeMemoryPair(Map.of("native.total","34359738368","native.available","8589934592"));
  if(nativePair[0]!=34359738368L||nativePair[1]!=8589934592L)throw new AssertionError("Windows native RAM pair");
  if(Hardware.nativeMemoryPair(Map.of("native.total","1","native.available","2"))[0]!=-1)throw new AssertionError("invalid native RAM pair");
  var nv=Hardware.parseNvidiaMemory("NVIDIA GeForce RTX 3050 Laptop GPU, 4096\nNVIDIA GeForce RTX 3060, [N/A]\nDuplicate, 1024\nDuplicate, 2048");
  if(nv.size()!=1||!Objects.equals(nv.get("nvidia geforce rtx 3050 laptop gpu"),4294967296L))throw new AssertionError("NVIDIA memory parse / ambiguity");
  var upgraded=Hardware.applyNvidiaMemory(List.of(new Hardware.Gpu("NVIDIA GeForce RTX 3050 Laptop GPU","Dedicated (inferred)",-1,"N/A","CIM")),nv);
  if(upgraded.get(0).vram()!=4294967296L)throw new AssertionError("NVIDIA exact model match");
  if(Hardware.procUptime("123.45 66.0")!=123||Hardware.procUptime("NaN")!=-1||Hardware.procUptime("Infinity")!=-1||Hardware.procUptime("-1")!=-1||Hardware.procUptime("")!=-1)throw new AssertionError("uptime validation");
  if(Hardware.elapsedSinceBoot(100,50)!=50||Hardware.elapsedSinceBoot(100,101)!=-1||Hardware.elapsedSinceBoot(100,0)!=-1)throw new AssertionError("boot time range");
  if(Hardware.bootTimeUptime("2026-01-01 00:00:00",1767225660L)!=60||Hardware.bootTimeUptime("2026-02-30 00:00:00",Long.MAX_VALUE)!=-1||Hardware.bootTimeUptime("garbage",1767225660L)!=-1)throw new AssertionError("Android uptime date parser");
  var sensors=new Hardware.Snapshot(java.time.Instant.EPOCH,Map.of("battery",Map.of("Battery 1","97.0%","Temperature 1","24.80 °C"),"temp",Map.of("CPU temperature","42.50 °C")),0,0,20,10);
  if(Hardware.batteryPercent(sensors)!=97||Hardware.batteryTemperature(sensors)!=24.8||Hardware.cpuTemperature(sensors)!=42.5||Hardware.temperatureValue("NaN °C",100)!=-1||Hardware.temperatureValue("999 °C",100)!=-1||Hardware.temperatureValue("N/A",100)!=-1||Hardware.temperatureValue("0.00 °C",100)!=0)throw new AssertionError("sensor history values");
  var h=new Hardware();var s=h.collect(20,12.5,60);if(!s.sections().keySet().containsAll(Hardware.SECTIONS))throw new AssertionError("missing section");
  var p=new Properties();p.setProperty("serverName","<script>alert(1)</script>");var c=new Config(p);String privateHtml=Report.render(s,c,false),publicHtml=Report.render(s,c,true);
  if(!privateHtml.contains("TPS history")||!privateHtml.contains("MSPT history")||!privateHtml.contains("Java heap history")||!privateHtml.contains("Java process CPU history"))throw new AssertionError("new trends");
  for(String title:List.of("Battery 1 charge history","Battery 1 temperature history","CPU temperature history")){
      if(!privateHtml.contains(title)||publicHtml.contains(title))throw new AssertionError("sensor trend privacy: "+title);
  }
  var sensorConfig=new Properties();sensorConfig.setProperty("publicSections","battery");
  String batteryHtml=Report.render(sensors,new Config(sensorConfig),true,List.of(sensors,sensors));
  if(!batteryHtml.contains("Battery 1 charge history")||!batteryHtml.contains("Battery 1 temperature history")||batteryHtml.contains("CPU temperature history")||!batteryHtml.contains("2 valid samples"))throw new AssertionError("battery trend permission and values");
  sensorConfig.setProperty("publicSections","temp");
  String cpuHtml=Report.render(sensors,new Config(sensorConfig),true,List.of(sensors));
  if(!cpuHtml.contains("CPU temperature history")||cpuHtml.contains("Battery 1 charge history")||cpuHtml.contains("Battery 1 temperature history"))throw new AssertionError("CPU temperature trend permission");
  var absent=new Hardware.Snapshot(java.time.Instant.EPOCH,Map.of(),-1,-1,-1,-1);
  if(!Report.render(absent,new Config(sensorConfig),true,List.of(absent)).contains("No valid samples / sensor unavailable"))throw new AssertionError("missing samples are not zero");
  var rolling=Hardware.withHistory(s,List.of(s));
  if(!rolling.sections().get("performance").get("TPS sampled avg (up to 1 min)").equals("20.00"))throw new AssertionError("rolling samples");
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
