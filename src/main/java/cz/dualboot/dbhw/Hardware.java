package cz.dualboot.dbhw;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;
import com.sun.management.OperatingSystemMXBean;

/** JVM and platform hardware sampler; optional desktop-only hardware library. */
final class Hardware {
    static final String NA = "N/A";
    static final List<String> SECTIONS = List.of("cpu", "gpu", "ram", "storage", "motherboard", "device", "os", "java", "network", "temp", "uptime", "performance", "battery");
    record Snapshot(Instant time, Map<String,Map<String,String>> sections, double cpu, double ram, double tps, double mspt) {}
    static Object call(Object o, String method) {
        if (o == null) return null;
        try { return o.getClass().getMethod(method).invoke(o); }
        catch (ReflectiveOperationException | LinkageError | RuntimeException ex) { return null; }
    }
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

    // Never initialize the optional native hardware library on Android/Termux.
    // Keep its use limited to CPU, memory, graphics and sensors on desktop hosts.
    private static final boolean ANDROID=System.getProperty("os.name","").toLowerCase(Locale.ROOT).contains("android")
            ||Files.isExecutable(Path.of("/system/bin/getprop"))
            ||Files.isDirectory(Path.of("/system"))
            ||System.getenv("TERMUX_VERSION")!=null
            ||System.getenv("TERMUX_APP_PID")!=null
            ||System.getProperty("java.vendor","").toLowerCase(Locale.ROOT).contains("termux")
            ||System.getenv().getOrDefault("PREFIX","").contains("com.termux");
    private Object desktopHardware;
    private boolean desktopAttempted;
    private Object desktopHardware(){
        if(desktopAttempted||ANDROID)return desktopHardware;
        desktopAttempted=true;
        try{
            Object info=Class.forName("oshi.SystemInfo").getConstructor().newInstance();
            desktopHardware=call(info,"getHardware");
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ignored){}
        return desktopHardware;
    }
    private static long number(Object o){return o instanceof Number n?n.longValue():-1;}
    private static List<?> objects(Object o){return o instanceof List<?> l?l:List.of();}
    private static String positiveNumber(Object o){long n=number(o);return n>0?Long.toString(n):NA;}
    static String linkLabel(boolean wifi,boolean ethernet){
        return wifi?(ethernet?"Wi-Fi + Ethernet":"Wi-Fi"):(ethernet?"Ethernet":NA);
    }
    // Read link state and physical medium only. No addresses, route table or Wi-Fi configuration.
    static String linuxLinkType(Path root){
        boolean wifi=false,ethernet=false;
        Set<Path> candidates=new LinkedHashSet<>(paths(root.toString()));
        // Some Android builds deny directory listing even if a known link path can be read.
        candidates.add(root.resolve("wlan0"));candidates.add(root.resolve("eth0"));
        for(Path p:candidates){
            String name=p.getFileName().toString();
            if(!read(p+"/operstate").equals("up")&&!read(p+"/carrier").equals("1"))continue;
            boolean wireless=Files.isDirectory(p.resolve("wireless"))||Files.exists(p.resolve("phy80211"))
                    ||name.matches("(wlan|wlp|wlo|wlx|wifi)[a-zA-Z0-9._-]*");
            if(wireless){wifi=true;continue;}
            if(read(p+"/type").equals("1")&&Files.exists(p.resolve("device")))ethernet=true;
        }
        return linkLabel(wifi,ethernet);
    }
    private long lastWindowsLink;
    private String windowsLink=NA;
    private String windowsLinkType(){
        long now=System.nanoTime();
        if(lastWindowsLink!=0&&now-lastWindowsLink<java.util.concurrent.TimeUnit.SECONDS.toNanos(60))return windowsLink;
        lastWindowsLink=now;windowsLink=NA;
        String script="""
            $ErrorActionPreference='Stop'
            $wifi=$false;$ethernet=$false
            $rows=Get-CimInstance -Namespace root/StandardCimv2 -Query 'SELECT NdisPhysicalMedium,InterfaceType,MediaConnectState,HardwareInterface FROM MSFT_NetAdapter WHERE HardwareInterface = TRUE AND MediaConnectState = 1'
            foreach($row in $rows){
              if($row.NdisPhysicalMedium -in 1,9 -or $row.InterfaceType -eq 71){$wifi=$true}
              elseif($row.NdisPhysicalMedium -eq 14 -or $row.InterfaceType -eq 6){$ethernet=$true}
            }
            if($wifi -and $ethernet){'Wi-Fi + Ethernet'}elseif($wifi){'Wi-Fi'}elseif($ethernet){'Ethernet'}else{'N/A'}
            """;
        Process p=null;
        try{
            p=new ProcessBuilder("powershell.exe","-NoLogo","-NoProfile","-NonInteractive","-Command",script)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(p.waitFor(5,java.util.concurrent.TimeUnit.SECONDS)&&p.exitValue()==0){
                String v=new String(p.getInputStream().readNBytes(256),java.nio.charset.StandardCharsets.UTF_8).trim();
                if(Set.of("Wi-Fi","Ethernet","Wi-Fi + Ethernet").contains(v))windowsLink=v;
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(IOException|RuntimeException ignored){}
        finally{if(p!=null&&p.isAlive())p.destroyForcibly();}
        return windowsLink;
    }

    private static final boolean WINDOWS=System.getProperty("os.name","").toLowerCase(Locale.ROOT).startsWith("windows");
    private Map<String,String> windows;
    /** Query only selected non-identifying hardware properties, never network adapters. */
    private Map<String,String> windowsInventory(){
        if(windows!=null)return windows;
        Map<String,String> values=new LinkedHashMap<>();
        windows=values;
        if(!WINDOWS)return values;
        String script="""
            [Console]::OutputEncoding=[System.Text.UTF8Encoding]::new($false)
            $ErrorActionPreference='SilentlyContinue'
            function emit($key,$value) {
              if ($null -ne $value) {
                $v=([string]$value -replace '[\\r\\n\\t]',' ').Trim()
                if($v.Length -gt 200){$v=$v.Substring(0,200)}
                if($v){[Console]::WriteLine("$key=$v")}
              }
            }
            $cpus=@(Get-CimInstance Win32_Processor -Property Name,NumberOfCores,NumberOfLogicalProcessors,MaxClockSpeed)
            if($cpus.Count){
              emit 'cpu.model' $cpus[0].Name
              emit 'cpu.physical' (($cpus | Measure-Object NumberOfCores -Sum).Sum)
              emit 'cpu.logical' (($cpus | Measure-Object NumberOfLogicalProcessors -Sum).Sum)
              emit 'cpu.mhz' (($cpus | Measure-Object MaxClockSpeed -Maximum).Maximum)
            }
            $board=Get-CimInstance Win32_BaseBoard -Property Manufacturer,Product | Select-Object -First 1
            emit 'board.vendor' $board.Manufacturer
            emit 'board.model' $board.Product
            $device=Get-CimInstance Win32_ComputerSystem -Property Manufacturer,Model | Select-Object -First 1
            emit 'device.vendor' $device.Manufacturer
            emit 'device.model' $device.Model
            $os=Get-CimInstance Win32_OperatingSystem -Property Caption,LastBootUpTime | Select-Object -First 1
            emit 'os.name' $os.Caption
            if($os.LastBootUpTime){emit 'os.boot' (([DateTimeOffset]$os.LastBootUpTime).ToUnixTimeSeconds())}
            $i=0
            Get-CimInstance Win32_VideoController -Property Name,DriverVersion | Select-Object -First 8 | ForEach-Object {
              $i++;emit "gpu.$i" $_.Name;emit "driver.$i" $_.DriverVersion
            }
            $i=0
            Get-CimInstance Win32_DiskDrive -Property Model,Size | Select-Object -First 8 | ForEach-Object {
              $i++;emit "disk.$i" $_.Model;emit "size.$i" $_.Size
            }
            """;
        Process p=null;Path output=null;
        try{
            output=Files.createTempFile("dbhw-cim-",".txt");
            p=new ProcessBuilder("powershell.exe","-NoLogo","-NoProfile","-NonInteractive","-Command",script)
                    .redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(p.waitFor(5,java.util.concurrent.TimeUnit.SECONDS)&&p.exitValue()==0){
                for(String line:read(output.toString()).split("\\R")){
                    int eq=line.indexOf('=');
                    if(eq>0&&line.substring(0,eq).matches("(cpu\\.(model|physical|logical|mhz)|board\\.(vendor|model)|device\\.(vendor|model)|os\\.(name|boot)|(gpu|driver|disk|size)\\.[1-8])"))
                        values.put(line.substring(0,eq),line.substring(eq+1));
                }
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(IOException|RuntimeException ignored){}
        finally{
            if(p!=null&&p.isAlive()){
                p.destroyForcibly();
                try{p.waitFor(1,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}
            }
            if(output!=null)try{Files.deleteIfExists(output);}catch(IOException ignored){}
        }
        return values;
    }
    private static int physicalCores(){
        Set<String> groups=new HashSet<>();
        List<Path> cpus=paths("/sys/devices/system/cpu").stream()
                .filter(p->p.getFileName().toString().matches("cpu[0-9]+")).toList();
        if(cpus.isEmpty())return -1;
        for(Path p:cpus){
            String siblings=read(p+"/topology/thread_siblings_list");
            if(siblings.isBlank())siblings=read(p+"/topology/core_cpus_list");
            if(siblings.isBlank())return -1;
            groups.add(siblings);
        }
        return groups.size();
    }
    private static long maxFrequencyKHz(){
        long max=-1;
        for(Path p:paths("/sys/devices/system/cpu/cpufreq")){
            if(p.getFileName().toString().matches("policy[0-9]+"))
                max=Math.max(max,parse(read(p+"/cpuinfo_max_freq")));
        }
        if(max<=0)for(Path p:paths("/sys/devices/system/cpu")){
            if(p.getFileName().toString().matches("cpu[0-9]+"))
                max=Math.max(max,parse(read(p+"/cpufreq/cpuinfo_max_freq")));
        }
        return max;
    }
    private static long meminfoBytes(String info,String key){
        String value=field(info,key);
        if(!value.endsWith("kB"))return -1;
        long k=parse(value.substring(0,value.length()-2));
        return k>=0&&k<=Long.MAX_VALUE/1024?k*1024:-1;
    }

    private long[] prevTotal,prevIdle;
    private List<String> coreUsage(){String data=read("/proc/stat");List<long[]> rows=new ArrayList<>();for(String line:data.split("\\R")){if(!line.matches("cpu[0-9]+\\s+.*"))continue;String[] a=line.trim().split("\\s+");long total=0,idle=0;boolean ok=true;for(int i=1;i<Math.min(a.length,9);i++){long x=parse(a[i]);if(x<0){ok=false;break;}total+=x;if(i==4||i==5)idle+=x;}if(ok)rows.add(new long[]{total,idle});}long[] t=new long[rows.size()],d=new long[rows.size()];List<String> out=new ArrayList<>();for(int i=0;i<rows.size();i++){t[i]=rows.get(i)[0];d[i]=rows.get(i)[1];long delta=prevTotal!=null&&prevTotal.length==t.length?t[i]-prevTotal[i]:0;out.add(delta>0?pct(Math.max(0,Math.min(100,100.0*(delta-d[i]+prevIdle[i])/delta))):NA);}prevTotal=t;prevIdle=d;return out;}
    Snapshot collect(double tps,double mspt,long serverUptime){
        Map<String,Map<String,String>> all=new LinkedHashMap<>();
        var bean=ManagementFactory.getOperatingSystemMXBean(); var ext=bean instanceof OperatingSystemMXBean x?x:null;
        var win=windowsInventory();
        Object hal=desktopHardware();
        Object processor=call(hal,"getProcessor"),identifier=call(processor,"getProcessorIdentifier");
        Object memory=call(hal,"getMemory");
        double cpu=-1;
        long total=-1,free=-1;
        if(ext!=null){
            try{cpu=ext.getCpuLoad();}catch(RuntimeException|LinkageError ignored){}
            try{total=ext.getTotalMemorySize();free=ext.getFreeMemorySize();}catch(RuntimeException|LinkageError ignored){}
        }
        cpu=cpu>=0&&cpu<=1?cpu*100:-1;
        // Prefer a consistent memory source; keep JVM/container-visible limits when available.
        // MemAvailable includes reclaimable cache; prefer it on unrestricted Linux.
        String meminfo=read("/proc/meminfo");
        long procTotal=meminfoBytes(meminfo,"MemTotal"),procAvailable=meminfoBytes(meminfo,"MemAvailable");
        if(procTotal>0&&procAvailable>=0&&procAvailable<=procTotal&&(total<=0||procTotal<=total)){
            total=procTotal;free=procAvailable;
        }
        if(total<=0||free<0||free>total){
            total=number(call(memory,"getTotal"));free=number(call(memory,"getAvailable"));
        }
        // On restricted Android, the JVM may report free pages, not reclaimable memory.
        // Do not label that as available or infer RAM pressure from it.
        if(ANDROID&&!(procTotal>0&&procAvailable>=0&&procAvailable<=procTotal&&total==procTotal))free=-1;
        double ram=total>0&&free>=0&&free<=total?100.0*(total-free)/total:-1;
        var m=section(all,"cpu");
        String cpuinfo=read("/proc/cpuinfo");
        put(m,"Model",first(prop("ro.soc.model"),read("/sys/devices/soc0/soc_id"),
                field(cpuinfo,"Hardware"),call(identifier,"getName"),win.get("cpu.model"),field(cpuinfo,"model name","Processor"),
                System.getenv("PROCESSOR_IDENTIFIER")));
        put(m,"Architecture",System.getProperty("os.arch"));
        int physical=physicalCores();
        put(m,"Physical cores",physical>0?Integer.toString(physical):first(positiveNumber(call(processor,"getPhysicalProcessorCount")),win.get("cpu.physical")));
        List<String> cores=coreUsage();
        put(m,"Logical CPUs (OS)",!cores.isEmpty()?Integer.toString(cores.size()):first(positiveNumber(call(processor,"getLogicalProcessorCount")),win.get("cpu.logical")));
        put(m,"CPUs available to JVM",Runtime.getRuntime().availableProcessors());
        long khz=maxFrequencyKHz(),mhz=parse(win.getOrDefault("cpu.mhz","")),hz=number(call(processor,"getMaxFreq"));
        put(m,"Maximum frequency",dec(khz>0?khz/1e6:hz>0?hz/1e9:mhz>0?mhz/1e3:-1," GHz"));
        put(m,"CPU load",pct(cpu));
        for(int i=0;i<Math.min(cores.size(),128);i++)put(m,"Core "+i,cores.get(i));
        m=section(all,"gpu");
        int i=0;
        for(Object gpu:objects(call(hal,"getGraphicsCards"))){
            String name=str(call(gpu,"getName"));
            if(name.equals(NA))continue;
            if(++i>32)break;
            put(m,"GPU "+i,name);
            long vram=number(call(gpu,"getVRam"));
            put(m,"VRAM "+i,bytes(vram>0?vram:-1));
            put(m,"Driver / version "+i,call(gpu,"getVersionInfo"));
        }
        if(i==0)for(int n=1;n<=8;n++){
            if(!win.containsKey("gpu."+n))continue;
            i++;put(m,"GPU "+i,win.get("gpu."+n));put(m,"Driver / version "+i,win.get("driver."+n));
        }
        if(i==0)for(Path p:paths("/sys/class/drm")){
            if(!p.getFileName().toString().matches("card[0-9]+"))continue;
            if(++i>32)break;
            String name=first(read(p+"/device/of_node/compatible"),read(p+"/device/of_node/name"));
            String vendor=read(p+"/device/vendor"),device=read(p+"/device/device");
            if(name.equals(NA)&&!vendor.isBlank()&&!device.isBlank())name="PCI "+vendor+":"+device;
            put(m,"GPU "+i,name);
            long vram=parse(read(p+"/device/mem_info_vram_total"));
            put(m,"VRAM "+i,bytes(vram>0?vram:-1));
            try{put(m,"Driver "+i,Files.readSymbolicLink(Path.of(p+"/device/driver")).getFileName());}
            catch(IOException|RuntimeException ex){put(m,"Driver "+i,NA);}
        }
        if(i==0)put(m,"GPU",NA);
        m=section(all,"ram");
        put(m,"Total physical / visible RAM",bytes(total));
        put(m,"Available RAM",bytes(free));
        put(m,"Used RAM",bytes(total>=0&&free>=0&&free<=total?total-free:-1));
        put(m,"RAM load",pct(ram));
        m=section(all,"storage");i=0;
        for(int n=1;n<=8;n++)if(win.containsKey("disk."+n))
            put(m,"Disk "+(++i),first(win.get("disk."+n))+" / "+bytes(parse(win.getOrDefault("size."+n,""))));
        if(i==0)for(Path p:paths("/sys/block")){
            String n=p.getFileName().toString();if(n.startsWith("loop")||n.startsWith("ram"))continue;
            if(++i>32)break;
            long sectors=parse(read(p+"/size"));
            put(m,"Disk "+i,n+" / "+first(read(p+"/device/model"),read(p+"/device/name"))+" / "+bytes(sectors>=0&&sectors<=Long.MAX_VALUE/512?sectors*512:-1));
        }
        try{FileStore fs=Files.getFileStore(Path.of(".").toAbsolutePath());put(m,"Server filesystem total",bytes(fs.getTotalSpace()));put(m,"Server filesystem available",bytes(fs.getUsableSpace()));}
        catch(IOException|RuntimeException ex){put(m,"Server filesystem",NA);}
        m=section(all,"motherboard");
        put(m,"Manufacturer",first(win.get("board.vendor"),read("/sys/class/dmi/id/board_vendor")));
        put(m,"Model",first(win.get("board.model"),read("/sys/class/dmi/id/board_name")));
        m=section(all,"device");
        put(m,"Manufacturer",first(prop("ro.product.manufacturer"),win.get("device.vendor"),read("/sys/class/dmi/id/sys_vendor")));
        put(m,"Model",first(prop("ro.product.model"),read("/proc/device-tree/model"),read("/sys/firmware/devicetree/base/model"),win.get("device.model"),read("/sys/class/dmi/id/product_name")));
        put(m,"SoC",first(prop("ro.soc.model"),read("/sys/devices/soc0/soc_id"),read("/proc/device-tree/compatible")));
        m=section(all,"os");
        String release=read("/etc/os-release");
        String pretty=Arrays.stream(release.split("\\R")).filter(s->s.startsWith("PRETTY_NAME=")).map(s->s.substring(12).replace("\"","")).findFirst().orElse("");
        String android=prop("ro.build.version.release");
        put(m,"Operating system",first(android.isBlank()?"":"Android "+android,pretty,win.get("os.name"),System.getProperty("os.name")));
        put(m,"Kernel / OS version",System.getProperty("os.version"));
        put(m,"Architecture",System.getProperty("os.arch"));
        m=section(all,"java");Runtime rt=Runtime.getRuntime();
        put(m,"Minecraft target","26.2");put(m,"Java",System.getProperty("java.version"));
        put(m,"Vendor",System.getProperty("java.vendor"));
        put(m,"Heap used",bytes(rt.totalMemory()-rt.freeMemory()));
        put(m,"Heap committed",bytes(rt.totalMemory()));put(m,"Heap maximum",bytes(rt.maxMemory()));
        m=section(all,"network");
        put(m,"Connection type",WINDOWS?windowsLinkType():linuxLinkType(Path.of("/sys/class/net")));
        m=section(all,"temp");i=0;boolean cpuSensor=false;
        for(Path p:paths("/sys/class/thermal")){
            if(!p.getFileName().toString().startsWith("thermal_zone"))continue;
            long v=parse(read(p+"/temp"));String type=read(p+"/type");
            if(v>0&&v<200000){
                put(m,"Sensor "+(++i)+" ("+first(type)+")",dec(v/1000.0," °C"));
                String label=type.toLowerCase(Locale.ROOT);
                if(!cpuSensor&&(label.contains("cpu")||label.contains("x86_pkg"))){
                    put(m,"CPU temperature",dec(v/1000.0," °C"));cpuSensor=true;
                }
            }
        }
        if(!cpuSensor){double temp=dbl(call(call(hal,"getSensors"),"getCpuTemperature"));put(m,"CPU temperature",temp>0&&temp<200?dec(temp," °C"):NA);}
        m=section(all,"uptime");
        long up=-1,boot=parse(win.getOrDefault("os.boot",""));
        if(boot>0)up=Math.max(0,Instant.now().getEpochSecond()-boot);
        else try{up=(long)Double.parseDouble(read("/proc/uptime").split("\\s+")[0]);}catch(RuntimeException ignored){}
        put(m,"Device uptime",duration(up));put(m,"Minecraft server uptime",duration(serverUptime));
        put(m,"Java process uptime",duration(ManagementFactory.getRuntimeMXBean().getUptime()/1000));
        m=section(all,"performance");put(m,"TPS (measured)",dec(tps,""));
        put(m,"MSPT (server average)",dec(mspt," ms"));put(m,"CPU load",pct(cpu));put(m,"RAM load",pct(ram));
        m=section(all,"battery");i=0;
        for(Path p:paths("/sys/class/power_supply")){
            if(!read(p+"/type").equalsIgnoreCase("Battery"))continue;
            long cap=parse(read(p+"/capacity"));put(m,"Battery "+(++i),pct(cap>=0&&cap<=100?cap:-1));
            put(m,"Status "+i,read(p+"/status"));
            long bt=parse(read(p+"/temp"));put(m,"Temperature "+i,bt>0&&bt<1000?dec(bt/10.0," °C"):NA);
        }
        if(i==0)put(m,"Battery",NA);
        Map<String,Map<String,String>> frozen=new LinkedHashMap<>();all.forEach((k,v)->frozen.put(k,Collections.unmodifiableMap(v)));return new Snapshot(Instant.now(),Collections.unmodifiableMap(frozen),cpu,ram,tps,mspt);
    }
}
