package cz.dualboot.dbhw;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Stream;
import com.sun.management.OperatingSystemMXBean;

/** No extra native libraries: use Minecraft's OSHI if available, then JVM/Linux fallbacks. */
final class Hardware {
    static final String NA = "N/A";
    static final List<String> SECTIONS = List.of("cpu", "gpu", "ram", "storage", "motherboard", "device", "os", "java", "network", "temp", "uptime", "performance", "battery");
    record Snapshot(Instant time, Map<String,Map<String,String>> sections, double cpu, double ram, double tps, double mspt) {}
    private Object hw, os;
    Hardware() {
        try { Object si = Class.forName("oshi.SystemInfo").getConstructor().newInstance(); hw = call(si,"getHardware"); os = call(si,"getOperatingSystem"); }
        catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) { }
    }
    static Object call(Object o, String method) {
        if (o == null) return null;
        try { return o.getClass().getMethod(method).invoke(o); }
        catch (ReflectiveOperationException | LinkageError | RuntimeException ex) { return null; }
    }
    static List<?> list(Object o) { return o instanceof List<?> l ? l : List.of(); }
    static long num(Object o) { return o instanceof Number n ? n.longValue() : -1; }
    static double dbl(Object o) { return o instanceof Number n ? n.doubleValue() : -1; }
    static String str(Object o) { if(o==null) return NA; String s=o.toString().replaceAll("[\\p{Cntrl}]+"," ").trim(); return s.isBlank() || s.equalsIgnoreCase("unknown") ? NA : s.substring(0,Math.min(240,s.length())); }
    static String first(Object... values) { for(Object o:values) { String s=str(o); if(!s.equals(NA)) return s; } return NA; }
    static String bytes(long n) { if(n<0)return NA; return String.format(Locale.ROOT,"%.2f GiB",n/1073741824.0); }
    static String pct(double n) { return n<0||!Double.isFinite(n)?NA:String.format(Locale.ROOT,"%.1f%%",n); }
    static String dec(double n,String unit) { return n<0||!Double.isFinite(n)?NA:String.format(Locale.ROOT,"%.2f%s",n,unit); }
    static String duration(long sec) { return sec<0?NA:String.format(Locale.ROOT,"%dd %02dh %02dm %02ds",sec/86400,sec/3600%24,sec/60%60,sec%60); }
    static String read(String p) { try(InputStream in=Files.newInputStream(Path.of(p))) {return new String(in.readNBytes(65536),java.nio.charset.StandardCharsets.UTF_8).replace('\0',' ').trim();}catch(IOException|RuntimeException ex){return "";} }
    static String field(String data,String... keys) { for(String k:keys)for(String line:data.split("\\R")){int i=line.indexOf(':');if(i>=0&&line.substring(0,i).trim().equalsIgnoreCase(k))return line.substring(i+1).trim();}return ""; }
    static List<Path> paths(String p) { try(Stream<Path> s=Files.list(Path.of(p))){return s.sorted().limit(128).toList();}catch(IOException|RuntimeException ex){return List.of();} }
    static long parse(String s) {try{return Long.parseLong(s.trim());}catch(RuntimeException e){return -1;}}
    static String prop(String key) { if(!Files.isExecutable(Path.of("/system/bin/getprop")))return ""; Process p=null;try{p=new ProcessBuilder("/system/bin/getprop",key).redirectErrorStream(true).start();if(p.waitFor(350,java.util.concurrent.TimeUnit.MILLISECONDS))return new String(p.getInputStream().readNBytes(1024),java.nio.charset.StandardCharsets.UTF_8).trim();}catch(InterruptedException e){Thread.currentThread().interrupt();}catch(IOException|RuntimeException ignored){}finally{if(p!=null&&p.isAlive())p.destroyForcibly();}return ""; }
    static Map<String,String> section(Map<String,Map<String,String>> all,String key) {Map<String,String> m=new LinkedHashMap<>();all.put(key,m);return m;}
    static void put(Map<String,String> m,String k,Object v){m.put(k,str(v));}
    private long[] prevTotal,prevIdle;
    private List<String> coreUsage(){String data=read("/proc/stat");List<long[]> rows=new ArrayList<>();for(String line:data.split("\\R")){if(!line.matches("cpu[0-9]+\\s+.*"))continue;String[] a=line.trim().split("\\s+");long total=0,idle=0;boolean ok=true;for(int i=1;i<Math.min(a.length,9);i++){long x=parse(a[i]);if(x<0){ok=false;break;}total+=x;if(i==4||i==5)idle+=x;}if(ok)rows.add(new long[]{total,idle});}long[] t=new long[rows.size()],d=new long[rows.size()];List<String> out=new ArrayList<>();for(int i=0;i<rows.size();i++){t[i]=rows.get(i)[0];d[i]=rows.get(i)[1];long delta=prevTotal!=null&&prevTotal.length==t.length?t[i]-prevTotal[i]:0;out.add(delta>0?pct(Math.max(0,Math.min(100,100.0*(delta-d[i]+prevIdle[i])/delta))):NA);}prevTotal=t;prevIdle=d;return out;}
    Snapshot collect(double tps,double mspt,long serverUptime){
        Map<String,Map<String,String>> all=new LinkedHashMap<>();
        var bean=ManagementFactory.getOperatingSystemMXBean(); var ext=bean instanceof OperatingSystemMXBean x?x:null;
        Object proc=call(hw,"getProcessor"), id=call(proc,"getProcessorIdentifier"), mem=call(hw,"getMemory"), sys=call(hw,"getComputerSystem"), board=call(sys,"getBaseboard"), sensors=call(hw,"getSensors");
        double cpu=-1;try{if(ext!=null)cpu=ext.getCpuLoad();}catch(RuntimeException|LinkageError ignored){}cpu=cpu<0?-1:cpu*100;
        long total=num(call(mem,"getTotal")), free=num(call(mem,"getAvailable"));if(total<=0&&ext!=null){total=ext.getTotalMemorySize();free=ext.getFreeMemorySize();}double ram=total>0&&free>=0&&free<=total?100.0*(total-free)/total:-1;
        var m=section(all,"cpu");String cpuinfo=read("/proc/cpuinfo");put(m,"Model",first(prop("ro.soc.model"),read("/sys/devices/soc0/soc_id"),field(cpuinfo,"Hardware"),call(id,"getName"),field(cpuinfo,"model name","Processor"),System.getenv("PROCESSOR_IDENTIFIER")));put(m,"Architecture",System.getProperty("os.arch"));put(m,"Physical cores",first(call(proc,"getPhysicalProcessorCount")));put(m,"Logical CPUs (OSHI)",first(call(proc,"getLogicalProcessorCount")));put(m,"CPUs available to JVM",Runtime.getRuntime().availableProcessors());put(m,"Maximum frequency",dec(num(call(proc,"getMaxFreq"))/1e9," GHz"));put(m,"CPU load",pct(cpu));List<String> cores=coreUsage();for(int i=0;i<Math.min(cores.size(),128);i++)put(m,"Core "+i,cores.get(i));
        m=section(all,"gpu");int i=0;for(Object gpu:list(call(hw,"getGraphicsCards"))){i++;put(m,"GPU "+i,call(gpu,"getName"));put(m,"VRAM "+i,bytes(num(call(gpu,"getVRam"))));put(m,"Driver / version "+i,call(gpu,"getVersionInfo"));}if(i==0){for(Path p:paths("/sys/class/drm")){if(!p.getFileName().toString().matches("card[0-9]+"))continue;String name=first(read(p+"/device/of_node/compatible"),read(p+"/device/device"));put(m,"GPU "+(++i),name);}}if(i==0)put(m,"GPU",NA);
        m=section(all,"ram");put(m,"Total physical / visible RAM",bytes(total));put(m,"Available RAM",bytes(free));put(m,"Used RAM",bytes(total>=0&&free>=0&&free<=total?total-free:-1));put(m,"RAM load",pct(ram));
        m=section(all,"storage");i=0;for(Object disk:list(call(hw,"getDiskStores"))){if(++i>32)break;put(m,"Disk "+i,first(call(disk,"getModel"),call(disk,"getName"))+" / "+bytes(num(call(disk,"getSize"))));}if(i==0)for(Path p:paths("/sys/block")){String n=p.getFileName().toString();if(n.startsWith("loop")||n.startsWith("ram"))continue;long sectors=parse(read(p+"/size"));put(m,"Disk "+(++i),n+" / "+first(read(p+"/device/model"),read(p+"/device/name"))+" / "+bytes(sectors>=0&&sectors<=Long.MAX_VALUE/512?sectors*512:-1));}try{FileStore fs=Files.getFileStore(Path.of(".").toAbsolutePath());put(m,"Server filesystem total",bytes(fs.getTotalSpace()));put(m,"Server filesystem available",bytes(fs.getUsableSpace()));}catch(IOException|RuntimeException ex){put(m,"Server filesystem",NA);}
        m=section(all,"motherboard");put(m,"Manufacturer",first(call(board,"getManufacturer"),read("/sys/class/dmi/id/board_vendor")));put(m,"Model",first(call(board,"getModel"),read("/sys/class/dmi/id/board_name")));
        m=section(all,"device");put(m,"Manufacturer",first(prop("ro.product.manufacturer"),call(sys,"getManufacturer")));put(m,"Model",first(prop("ro.product.model"),read("/proc/device-tree/model"),read("/sys/firmware/devicetree/base/model"),call(sys,"getModel")));put(m,"SoC",first(prop("ro.soc.model"),read("/sys/devices/soc0/soc_id"),read("/proc/device-tree/compatible")));
        m=section(all,"os");String release=read("/etc/os-release");String pretty=Arrays.stream(release.split("\\R")).filter(s->s.startsWith("PRETTY_NAME=")).map(s->s.substring(12).replace("\"","")).findFirst().orElse("");String android=prop("ro.build.version.release");put(m,"Operating system",first(android.isBlank()?"":"Android "+android,pretty,call(os,"toString"),System.getProperty("os.name")));put(m,"Kernel / OS version",System.getProperty("os.version"));put(m,"Architecture",System.getProperty("os.arch"));
        m=section(all,"java");Runtime rt=Runtime.getRuntime();put(m,"Minecraft target","26.2");put(m,"Java",System.getProperty("java.version"));put(m,"Vendor",System.getProperty("java.vendor"));put(m,"Heap used",bytes(rt.totalMemory()-rt.freeMemory()));put(m,"Heap committed",bytes(rt.totalMemory()));put(m,"Heap maximum",bytes(rt.maxMemory()));
        m=section(all,"network");
        i=0;
        // Linux and Android: avoid OSHI/NetworkInterface enumeration, which can
        // implicitly request hardware (MAC) addresses even when we do not use them.
        String platform=System.getProperty("os.name","").toLowerCase(Locale.ROOT);
        boolean linuxOrAndroid=platform.contains("linux")||platform.contains("android")
                ||Files.isDirectory(Path.of("/sys/class/net"))
                ||Files.isExecutable(Path.of("/system/bin/getprop"));
        if(linuxOrAndroid){
            for(Path p:paths("/sys/class/net")){
                if(++i>32)break;
                long speed=parse(read(p+"/speed")); // sysfs reports Mbps
                put(m,"Interface "+i,p.getFileName()+" / "+dec(speed>0?speed:-1," Mbps link"));
                put(m,"Traffic "+i,bytes(parse(read(p+"/statistics/rx_bytes")))+" received / "+bytes(parse(read(p+"/statistics/tx_bytes")))+" sent (cumulative)");
            }
        }else{
            // Preserve Windows/macOS support. OSHI may query MAC internally;
            // DBHW neither requests that field explicitly nor reports it.
            for(Object nic:list(call(hw,"getNetworkIFs"))){
                if(++i>32)break;
                long speed=num(call(nic,"getSpeed"));
                put(m,"Interface "+i,first(call(nic,"getName"))+" / "+dec(speed>0?speed/1e6:-1," Mbps link"));
                put(m,"Traffic "+i,bytes(num(call(nic,"getBytesRecv")))+" received / "+bytes(num(call(nic,"getBytesSent")))+" sent (cumulative)");
            }
        }
        if(i==0)put(m,"Interfaces",NA);
        m=section(all,"temp");double temp=dbl(call(sensors,"getCpuTemperature"));put(m,"CPU temperature",temp>0&&temp<200?dec(temp," °C"):NA);i=0;for(Path p:paths("/sys/class/thermal")){if(!p.getFileName().toString().startsWith("thermal_zone"))continue;long v=parse(read(p+"/temp"));if(v>0&&v<200000)put(m,"Sensor "+(++i)+" ("+first(read(p+"/type"))+")",dec(v/1000.0," °C"));}
        m=section(all,"uptime");long up=num(call(os,"getSystemUptime"));if(up<0)try{up=(long)Double.parseDouble(read("/proc/uptime").split("\\s+")[0]);}catch(RuntimeException ignored){}put(m,"Device uptime",duration(up));put(m,"Minecraft server uptime",duration(serverUptime));put(m,"Java process uptime",duration(ManagementFactory.getRuntimeMXBean().getUptime()/1000));
        m=section(all,"performance");put(m,"TPS (measured)",dec(tps,""));put(m,"MSPT (server average)",dec(mspt," ms"));put(m,"CPU load",pct(cpu));put(m,"RAM load",pct(ram));
        m=section(all,"battery");i=0;for(Object b:list(call(hw,"getPowerSources"))){i++;double cap=dbl(call(b,"getRemainingCapacityPercent"));put(m,"Battery "+i,pct(cap>=0&&cap<=1?cap*100:-1));put(m,"Charging "+i,call(b,"isCharging"));double bt=dbl(call(b,"getTemperature"));put(m,"Temperature "+i,bt>0&&bt<100?dec(bt," °C"):NA);}if(i==0)for(Path p:paths("/sys/class/power_supply")){if(!read(p+"/type").equalsIgnoreCase("Battery"))continue;long cap=parse(read(p+"/capacity"));put(m,"Battery "+(++i),pct(cap>=0&&cap<=100?cap:-1));put(m,"Status "+i,read(p+"/status"));long bt=parse(read(p+"/temp"));put(m,"Temperature "+i,bt>0&&bt<1000?dec(bt/10.0," °C"):NA);}if(i==0)put(m,"Battery",NA);
        Map<String,Map<String,String>> frozen=new LinkedHashMap<>();all.forEach((k,v)->frozen.put(k,Collections.unmodifiableMap(v)));return new Snapshot(Instant.now(),Collections.unmodifiableMap(frozen),cpu,ram,tps,mspt);
    }
}
