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
        catch (IllegalAccessException ex) {
            // Some library implementations expose public methods on non-public classes.
            try { var m=publicMethod(o.getClass(),method);return m==null?null:m.invoke(o); }
            catch(ReflectiveOperationException|LinkageError|RuntimeException ignored){return null;}
        }
        catch (ReflectiveOperationException | LinkageError | RuntimeException ex) { return null; }
    }
    private static java.lang.reflect.Method publicMethod(Class<?> type,String name){
        if(type==null)return null;
        if(java.lang.reflect.Modifier.isPublic(type.getModifiers()))try{
            var m=type.getMethod(name);
            if(java.lang.reflect.Modifier.isPublic(m.getDeclaringClass().getModifiers()))return m;
        }catch(NoSuchMethodException ignored){}
        for(Class<?> iface:type.getInterfaces()){var m=publicMethod(iface,name);if(m!=null)return m;}
        return publicMethod(type.getSuperclass(),name);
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
    static boolean windowsPlatform(String os){return os.toLowerCase(Locale.ROOT).startsWith("windows");}
    static boolean androidPlatform(String os,String vendor,boolean getprop,boolean termuxEnv,String prefix){
        String name=os.toLowerCase(Locale.ROOT);
        if(windowsPlatform(os))return false;
        if(name.contains("android"))return true;
        if(!name.contains("linux"))return false;
        return getprop||termuxEnv||vendor.toLowerCase(Locale.ROOT).contains("termux")||prefix.contains("com.termux");
    }
    private static final String OS_NAME=System.getProperty("os.name","");
    private static final boolean WINDOWS=windowsPlatform(OS_NAME);
    private static final boolean ANDROID=!WINDOWS&&androidPlatform(OS_NAME,System.getProperty("java.vendor",""),
            Files.isExecutable(Path.of("/system/bin/getprop")),
            System.getenv("TERMUX_VERSION")!=null||System.getenv("TERMUX_APP_PID")!=null,
            System.getenv().getOrDefault("PREFIX",""));
    static String platformMode(){return WINDOWS?"Windows":ANDROID?"Android / Termux":"Desktop / other";}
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
    record Gpu(String name,String type,long vram,String driver,String source){}
    static String gpuType(String name,String cpuModel){
        String n=name.toLowerCase(Locale.ROOT),c=cpuModel.toLowerCase(Locale.ROOT);
        if(n.contains("virtual monitor")||n.contains("virtual display")||n.contains("remote display")||n.contains("indirect display")||n.contains("displaylink")||n.contains("microsoft basic render driver")||n.contains("vmware svga")||n.contains("virtualbox graphics")||n.contains("virtio gpu")||n.contains("hyper-v video"))return "Virtual / display adapter";
        if(n.contains("geforce rtx")||n.contains("geforce gtx")||n.contains("radeon rx ")&&!n.contains("vega")||n.contains("intel arc a")||n.contains("intel arc b"))return "Dedicated (inferred)";
        if(n.contains("mali-")||n.contains("adreno")||n.contains("intel uhd")||n.contains("intel hd graphics")||n.contains("intel iris")||n.equals("amd radeon(tm) graphics")&&c.contains("with radeon graphics"))return "Integrated (inferred)";
        return "Unclassified";
    }
    static int gpuRank(Gpu g){return g.type().startsWith("Dedicated")?0:g.type().startsWith("Integrated")?1:g.type().startsWith("Virtual")?3:2;}
    static Map<String,String> gpuFields(List<Gpu> devices){
        List<Gpu> ordered=new ArrayList<>(devices);ordered.sort(Comparator.comparingInt(Hardware::gpuRank));
        Map<String,String> m=new LinkedHashMap<>();int physical=0,virtual=0;
        for(Gpu g:ordered){
            if(gpuRank(g)==3){int n=++virtual;put(m,"vGPU "+n,g.name());put(m,"vGPU type "+n,g.type());put(m,"vGPU driver "+n,g.driver());continue;}
            int n=++physical;put(m,"GPU "+n,g.name());put(m,"Type "+n,g.type());
            put(m,"VRAM "+n,gpuRank(g)==1?"Shared system memory; capacity unknown":bytes(g.vram()>0?g.vram():-1));
            put(m,"Driver / version "+n,g.driver());if(!g.source().isBlank())put(m,"GPU source "+n,g.source());
        }
        if(physical==0)put(m,"GPU",NA);
        return m;
    }
    static Map<String,String> virtualGpuFields(Map<String,String> gpu){
        Map<String,String> result=new LinkedHashMap<>();
        gpu.forEach((k,v)->{if(k.startsWith("vGPU "))result.put(k,v);});
        if(result.isEmpty())result.put("vGPU",NA);
        return result;
    }
    // Only query model and total framebuffer memory. No UUID, serial or PCI address.
    static Map<String,Long> parseNvidiaMemory(String csv){
        Map<String,Long> values=new LinkedHashMap<>();
        Set<String> ambiguous=new HashSet<>();
        for(String line:csv.split("\\R")){
            int comma=line.lastIndexOf(',');if(comma<1)continue;
            String name=line.substring(0,comma).trim().toLowerCase(Locale.ROOT);
            long mib=parse(line.substring(comma+1));
            if(name.isBlank()||mib<=0||mib>Long.MAX_VALUE/1048576)continue;
            if(values.containsKey(name))ambiguous.add(name);
            else values.put(name,mib*1048576);
        }
        ambiguous.forEach(values::remove);
        return values;
    }
    private long lastNvidia;
    private Map<String,Long> nvidiaMemory=Map.of();
    private String nvidiaProbe="Not applicable";
    private Map<String,Long> nvidiaMemory(){
        if(ANDROID){nvidiaProbe="Not applicable (Android / Termux)";return Map.of();}
        long now=System.nanoTime();
        if(lastNvidia!=0&&now-lastNvidia<java.util.concurrent.TimeUnit.MINUTES.toNanos(10))return nvidiaMemory;
        lastNvidia=now;nvidiaMemory=Map.of();nvidiaProbe="Tool not found";
        List<Path> candidates=new ArrayList<>();
        if(WINDOWS){
            String root=System.getenv("SystemRoot"),programs=System.getenv("ProgramFiles");
            if(root!=null&&!root.isBlank())candidates.add(Path.of(root,"System32","nvidia-smi.exe"));
            if(programs!=null&&!programs.isBlank())candidates.add(Path.of(programs,"NVIDIA Corporation","NVSMI","nvidia-smi.exe"));
        }else{candidates.add(Path.of("/usr/bin/nvidia-smi"));candidates.add(Path.of("/usr/local/bin/nvidia-smi"));}
        Path exe=candidates.stream().filter(p->p.isAbsolute()&&Files.isRegularFile(p)&&Files.isExecutable(p)).findFirst().orElse(null);
        if(exe==null)return nvidiaMemory;
        Process p=null;Path out=null;
        try{
            out=Files.createTempFile("dbhw-vram-",".txt");
            p=new ProcessBuilder(exe.toString(),"--query-gpu=name,memory.total","--format=csv,noheader,nounits")
                .redirectOutput(out.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(!p.waitFor(5,java.util.concurrent.TimeUnit.SECONDS)){nvidiaProbe="Timed out";return nvidiaMemory;}
            if(p.exitValue()!=0){nvidiaProbe="Driver query failed";return nvidiaMemory;}
            nvidiaMemory=Map.copyOf(parseNvidiaMemory(read(out.toString())));
            nvidiaProbe=nvidiaMemory.isEmpty()?"No unambiguous memory values":"Valid query";
        }catch(InterruptedException ex){Thread.currentThread().interrupt();nvidiaProbe="Interrupted";}
        catch(IOException|RuntimeException ex){nvidiaProbe="Query unavailable";}
        finally{
            if(p!=null&&p.isAlive()){p.destroyForcibly();try{p.waitFor(1,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}}
            if(out!=null)try{Files.deleteIfExists(out);}catch(IOException ignored){}
        }
        return nvidiaMemory;
    }
    static List<Gpu> applyNvidiaMemory(List<Gpu> devices,Map<String,Long> measured){
        List<Gpu> updated=new ArrayList<>();
        for(Gpu g:devices){
            String name=g.name().toLowerCase(Locale.ROOT);
            long matches=devices.stream().filter(x->x.name().equalsIgnoreCase(g.name())).count();
            Long vram=measured.get(name);
            if(matches==1&&vram!=null&&vram>0&&gpuRank(g)!=3&&gpuRank(g)!=1)
                updated.add(new Gpu(g.name(),g.type(),vram,g.driver(),g.source()+" / NVIDIA SMI"));
            else updated.add(g);
        }
        return updated;
    }
    static String overviewGpu(Map<String,String> m){return first(m.get("GPU 1"),m.get("vGPU 1")==null?NA:m.get("vGPU 1")+" (virtual/display adapter)",m.get("GPU"));}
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

    private final Map<String,String> windows=new LinkedHashMap<>();
    private long lastInventory,lastWindowsMetrics;
    private Map<String,String> windowsMetrics=Map.of();
    // A fixed encoded script avoids Windows command-line quoting issues; no user input is executed.
    private static Map<String,String> powershellFields(String script,int timeout,String allowed){
        Map<String,String> values=new LinkedHashMap<>();
        Process p=null;Path output=null;
        try{
            output=Files.createTempFile("dbhw-cim-",".txt");
            String encoded=Base64.getEncoder().encodeToString(script.getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
            p=new ProcessBuilder("powershell.exe","-NoLogo","-NoProfile","-NonInteractive","-EncodedCommand",encoded)
                .redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(!p.waitFor(timeout,java.util.concurrent.TimeUnit.SECONDS)){
                p.destroyForcibly();p.waitFor(1,java.util.concurrent.TimeUnit.SECONDS);
            }
            // Keep completed fields even if a later CIM provider stalls.
            for(String line:read(output.toString()).split("\\R")){
                int eq=line.indexOf('=');
                line=line.replace("\uFEFF","").trim();
                eq=line.indexOf('=');
                if(eq>0&&line.substring(0,eq).matches(allowed)){
                    String value=line.substring(eq+1).trim();
                    if(!value.isBlank())values.put(line.substring(0,eq),value);
                }
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(IOException|RuntimeException ignored){}
        finally{
            if(p!=null&&p.isAlive())p.destroyForcibly();
            if(output!=null)try{Files.deleteIfExists(output);}catch(IOException ignored){}
        }
        return values;
    }
    private long lastNativeMemory;
    private Map<String,String> nativeMemory=Map.of();
    private Map<String,String> windowsNativeMemory(){
        if(!WINDOWS)return Map.of();
        long now=System.nanoTime();
        if(lastNativeMemory!=0&&now-lastNativeMemory<java.util.concurrent.TimeUnit.SECONDS.toNanos(20))return nativeMemory;
        lastNativeMemory=now;
        String script="""
            [Console]::OutputEncoding=[System.Text.UTF8Encoding]::new($false)
            $ErrorActionPreference='Stop'
            Add-Type -AssemblyName Microsoft.VisualBasic
            $info=New-Object Microsoft.VisualBasic.Devices.ComputerInfo
            [Console]::WriteLine("native.total=$($info.TotalPhysicalMemory)")
            [Console]::WriteLine("native.available=$($info.AvailablePhysicalMemory)")
            """;
        nativeMemory=powershellFields(script,6,"native\\.(total|available)");
        return nativeMemory;
    }
    static long[] nativeMemoryPair(Map<String,String> values){
        long total=parse(values.getOrDefault("native.total","")),available=parse(values.getOrDefault("native.available",""));
        return validMemory(total,available)?new long[]{total,available}:new long[]{-1,-1};
    }
    private Map<String,String> windowsMetrics(){
        if(!WINDOWS)return Map.of();
        long now=System.nanoTime();
        if(lastWindowsMetrics!=0&&now-lastWindowsMetrics<java.util.concurrent.TimeUnit.SECONDS.toNanos(30))return windowsMetrics;
        lastWindowsMetrics=now;
        String script="""
            [Console]::OutputEncoding=[System.Text.UTF8Encoding]::new($false)
            $ErrorActionPreference='SilentlyContinue'
            $mem=Get-CimInstance -Query 'SELECT AvailableBytes FROM Win32_PerfFormattedData_PerfOS_Memory' -OperationTimeoutSec 4 | Select-Object -First 1
            if($null -ne $mem.AvailableBytes){[Console]::WriteLine("ram.available=$($mem.AvailableBytes)")}
            $os=Get-CimInstance Win32_OperatingSystem -Property TotalVisibleMemorySize,FreePhysicalMemory -OperationTimeoutSec 5 | Select-Object -First 1
            if($null -ne $os.TotalVisibleMemorySize){"ram.total=$($os.TotalVisibleMemorySize)"}
            if($null -ne $os.FreePhysicalMemory){"ram.free=$($os.FreePhysicalMemory)"}
            $i=0
            Get-CimInstance Win32_Battery -Property EstimatedChargeRemaining,BatteryStatus -OperationTimeoutSec 5 | Select-Object -First 4 | ForEach-Object {
                $i++
                if($null -ne $_.EstimatedChargeRemaining){"battery.$i=$($_.EstimatedChargeRemaining)"}
                if($null -ne $_.BatteryStatus){"status.$i=$($_.BatteryStatus)"}
            }
            """;
        windowsMetrics=powershellFields(script,12,"ram\\.(total|free|available)|(battery|status)\\.[1-4]");
        return windowsMetrics;
    }
    static boolean validMemory(long total,long available){return total>0&&available>=0&&available<=total;}
    static long windowsAvailable(long total,Map<String,String> metrics){
        long available=parse(metrics.getOrDefault("ram.available",""));
        if(validMemory(total,available))return available;
        long mt=kibibytes(parse(metrics.getOrDefault("ram.total",""))),mf=kibibytes(parse(metrics.getOrDefault("ram.free","")));
        // Only combine samples if total capacity agrees (rounding to KiB is normal).
        return validMemory(mt,mf)&&total>0&&Math.abs(mt-total)<=1024*1024?mf:-1;
    }
    static long kibibytes(long n){return n>=0&&n<=Long.MAX_VALUE/1024?n*1024:-1;}
    static String batteryStatus(long code){
        return switch((int)code){
            case 1->"Discharging";case 2->"AC connected";case 3->"Fully charged";
            case 4->"Low";case 5->"Critical";case 6,7,8,9->"Charging";
            case 11->"Partially charged";default->NA;
        };
    }
    static boolean knownDimensity700(String model,String soc){
        // MT6833 alone is shared by multiple products; require a matching known device.
        return model.trim().equalsIgnoreCase("T Phone Pro")&&soc.toUpperCase(Locale.ROOT).startsWith("MT6833");
    }
    static String cpuMarketingName(String model,String soc){
        return knownDimensity700(model,soc)?"MediaTek Dimensity 700 ("+soc+")":soc;
    }
    static double percentValue(String value){
        if(value==null||!value.endsWith("%"))return -1;
        try{double v=Double.parseDouble(value.substring(0,value.length()-1));return v>=0&&v<=100?v:-1;}catch(RuntimeException e){return -1;}
    }
    static double processPercent(Snapshot s){return percentValue(s.sections().getOrDefault("performance",Map.of()).get("Java process CPU load"));}
    static double heapPercent(Snapshot s){return percentValue(s.sections().getOrDefault("performance",Map.of()).get("Java heap load"));}
    static double temperatureValue(String value,double limit){
        if(value==null||!value.endsWith(" °C"))return -1;
        try{double v=Double.parseDouble(value.substring(0,value.length()-3));return Double.isFinite(v)&&v>=0&&v<limit?v:-1;}
        catch(NumberFormatException e){return -1;}
    }
    static double batteryPercent(Snapshot s){return percentValue(s.sections().getOrDefault("battery",Map.of()).get("Battery 1"));}
    static double batteryTemperature(Snapshot s){return temperatureValue(s.sections().getOrDefault("battery",Map.of()).get("Temperature 1"),100);}
    static double cpuTemperature(Snapshot s){return temperatureValue(s.sections().getOrDefault("temp",Map.of()).get("CPU temperature"),200);}
    static long procUptime(String value){
        try{double v=Double.parseDouble(value.trim().split("\\s+")[0]);return Double.isFinite(v)&&v>=0&&v<Long.MAX_VALUE?(long)v:-1;}
        catch(RuntimeException e){return -1;}
    }
    static long elapsedSinceBoot(long now,long boot){return boot>0&&boot<=now?now-boot:-1;}
    static long bootTimeUptime(String value,long now){
        try{
            var t=java.time.LocalDateTime.parse(value.trim(),java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss",Locale.ROOT).withResolverStyle(java.time.format.ResolverStyle.STRICT));
            return elapsedSinceBoot(now,t.toEpochSecond(java.time.ZoneOffset.UTC));
        }catch(RuntimeException e){return -1;}
    }
    private long androidUptime(){
        if(!ANDROID)return -1;
        Process p=null;Path out=null;
        try{
            Path exe=Path.of("/system/bin/uptime");
            if(!Files.isExecutable(exe))return -1;
            out=Files.createTempFile("dbhw-uptime-",".txt");
            ProcessBuilder pb=new ProcessBuilder(exe.toString(),"-s").redirectOutput(out.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD);
            pb.environment().put("TZ","UTC");pb.environment().put("LC_ALL","C");
            p=pb.start();
            if(p.waitFor(1,java.util.concurrent.TimeUnit.SECONDS)&&p.exitValue()==0)return bootTimeUptime(read(out.toString()),Instant.now().getEpochSecond());
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(IOException|RuntimeException ignored){}
        finally{
            if(p!=null&&p.isAlive())p.destroyForcibly();
            if(out!=null)try{Files.deleteIfExists(out);}catch(IOException ignored){}
        }
        return -1;
    }
    static Snapshot withHistory(Snapshot current,Collection<Snapshot> previous){
        List<Snapshot> samples=new ArrayList<>(previous);samples.add(current);
        Map<String,Map<String,String>> sections=new LinkedHashMap<>(current.sections());
        Map<String,String> p=new LinkedHashMap<>(sections.get("performance"));
        for(int seconds:new int[]{60,300}){
            Instant since=current.time().minusSeconds(seconds);
            var valid=samples.stream().filter(s->!s.time().isBefore(since)&&!s.time().isAfter(current.time())&&s.tps()>=0&&Double.isFinite(s.tps())).toList();
            double avg=valid.size()<2?-1:valid.stream().mapToDouble(Snapshot::tps).average().orElse(-1);
            put(p,"TPS sampled avg (up to "+seconds/60+" min)",dec(avg,""));
        }
        double peak=samples.stream().mapToDouble(Snapshot::mspt).filter(v->v>=0&&Double.isFinite(v)).max().orElse(-1);
        put(p,"MSPT sample peak (recent history)",dec(peak," ms"));
        sections.put("performance",Collections.unmodifiableMap(p));
        return new Snapshot(current.time(),Collections.unmodifiableMap(sections),current.cpu(),current.ram(),current.tps(),current.mspt());
    }
    static double displayTps(double measured,double target){
        return measured>=0&&Double.isFinite(measured)&&target>0&&Double.isFinite(target)?Math.min(measured,target):measured;
    }
    /** Query only selected non-identifying hardware properties, never network adapters. */
    private Map<String,String> windowsInventory(){
        if(!WINDOWS)return Map.of();
        long now=System.nanoTime();
        boolean complete=windows.containsKey("cpu.physical")&&windows.containsKey("gpu.1")&&windows.containsKey("board.model")&&windows.containsKey("device.model");
        long retry=complete?3600:120;
        if(lastInventory!=0&&now-lastInventory<java.util.concurrent.TimeUnit.SECONDS.toNanos(retry))return windows;
        lastInventory=now;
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
            $registry=Get-ItemProperty 'HKLM:\\HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0' -Name ProcessorNameString,'~MHz'
            emit 'cpu.model' $registry.ProcessorNameString
            emit 'cpu.mhz' $registry.'~MHz'
            $bios=Get-ItemProperty 'HKLM:\\HARDWARE\\DESCRIPTION\\System\\BIOS' -Name SystemManufacturer,SystemProductName,BaseBoardManufacturer,BaseBoardProduct
            emit 'board.vendor' $bios.BaseBoardManufacturer
            emit 'board.model' $bios.BaseBoardProduct
            emit 'device.vendor' $bios.SystemManufacturer
            emit 'device.model' $bios.SystemProductName
            $cpus=@(Get-CimInstance Win32_Processor -Property Name,NumberOfCores,NumberOfLogicalProcessors,MaxClockSpeed -OperationTimeoutSec 5)
            if($cpus.Count){
              emit 'cpu.model' $cpus[0].Name
              emit 'cpu.physical' (($cpus | Measure-Object NumberOfCores -Sum).Sum)
              emit 'cpu.logical' (($cpus | Measure-Object NumberOfLogicalProcessors -Sum).Sum)
              emit 'cpu.mhz' (($cpus | Measure-Object MaxClockSpeed -Maximum).Maximum)
            }
            $board=Get-CimInstance Win32_BaseBoard -Property Manufacturer,Product -OperationTimeoutSec 5 | Select-Object -First 1
            emit 'board.vendor' $board.Manufacturer
            emit 'board.model' $board.Product
            $device=Get-CimInstance Win32_ComputerSystem -Property Manufacturer,Model -OperationTimeoutSec 5 | Select-Object -First 1
            emit 'device.vendor' $device.Manufacturer
            emit 'device.model' $device.Model
            $os=Get-CimInstance Win32_OperatingSystem -Property Caption,LastBootUpTime -OperationTimeoutSec 5 | Select-Object -First 1
            emit 'os.name' $os.Caption
            if($os.LastBootUpTime){emit 'os.boot' (([DateTimeOffset]$os.LastBootUpTime).ToUnixTimeSeconds())}
            $i=0
            Get-CimInstance Win32_VideoController -Property Name,DriverVersion -OperationTimeoutSec 5 | Select-Object -First 8 | ForEach-Object {
              $i++;emit "gpu.$i" $_.Name;emit "driver.$i" $_.DriverVersion
            }
            $i=0
            Get-CimInstance Win32_DiskDrive -Property Model,Size -OperationTimeoutSec 5 | Select-Object -First 8 | ForEach-Object {
              $i++;emit "disk.$i" $_.Model;emit "size.$i" $_.Size
            }
            """;
        windows.putAll(powershellFields(script,25,"(cpu\\.(model|physical|logical|mhz)|board\\.(vendor|model)|device\\.(vendor|model)|os\\.(name|boot)|(gpu|driver|disk|size)\\.[1-8])"));
        return windows;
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
    private long lastProcTime=-1,lastProcSample;
    private double processCpuFallback(){
        long now=System.nanoTime();
        long used=-1;try{used=ProcessHandle.current().info().totalCpuDuration().map(java.time.Duration::toNanos).orElse(-1L);}catch(RuntimeException|LinkageError ignored){}
        double value=lastProcTime>=0&&used>=lastProcTime&&now>lastProcSample
            ?Math.min(100,100.0*(used-lastProcTime)/(now-lastProcSample)/Runtime.getRuntime().availableProcessors()):-1;
        lastProcTime=used;lastProcSample=now;return value;
    }
    static int cpuListCount(String list){
        if(list==null||list.isBlank())return -1;
        BitSet ids=new BitSet();
        try{for(String item:list.trim().split(",")){
            String[] a=item.trim().split("-", -1);if(a.length>2)return -1;
            int start=Integer.parseInt(a[0]),end=a.length==2?Integer.parseInt(a[1]):start;
            if(start<0||end<start||end>65535)return -1;ids.set(start,end+1);
        }}catch(RuntimeException e){return -1;}
        return ids.cardinality()>0?ids.cardinality():-1;
    }
    private long lastCpuTotal=-1,lastCpuIdle=-1;
    private double linuxCpuLoad(){
        String line=read("/proc/stat").lines().filter(s->s.startsWith("cpu ")).findFirst().orElse("");
        if(line.isBlank())return -1;
        String[] parts=line.trim().split("\\s+");long total=0,idle=0;
        if(parts.length<5)return -1;
        for(int i=1;i<Math.min(parts.length,9);i++){
            long n=parse(parts[i]);if(n<0)return -1;
            total+=n;if(i==4||i==5)idle+=n;
        }
        long dt=total-lastCpuTotal,di=idle-lastCpuIdle;
        boolean valid=lastCpuTotal>=0&&lastCpuIdle>=0&&dt>0&&di>=0&&di<=dt;
        lastCpuTotal=total;lastCpuIdle=idle;
        return valid?100.0*(dt-di)/dt:-1;
    }
    private long lastTermuxBattery;
    private Map<String,String> termuxBattery=Map.of();
    static String jsonBatteryField(String json,String key){
        // Fixed allowlist of primitive fields; reject arbitrary keys and non-JSON values.
        if(!Set.of("percentage","temperature","status").contains(key))return "";
        String pattern="\""+key+"\"\\s*:\\s*(?:\"([^\"\\\\]*)\"|(-?\\d+(?:\\.\\d+)?))\\s*[,}]";
        var m=java.util.regex.Pattern.compile(pattern).matcher(json);
        return m.find()?m.group(1)!=null?m.group(1):m.group(2):"";
    }
    private Map<String,String> termuxBatteryStatus(){
        if(!ANDROID)return Map.of();
        long now=System.nanoTime();
        if(lastTermuxBattery!=0&&now-lastTermuxBattery<java.util.concurrent.TimeUnit.SECONDS.toNanos(60))return termuxBattery;
        lastTermuxBattery=now;termuxBattery=Map.of();
        String prefix=System.getenv().getOrDefault("PREFIX","");
        if(prefix.isBlank())return termuxBattery;
        Path executable=Path.of(prefix,"bin","termux-battery-status");
        if(!Files.isExecutable(executable))return termuxBattery;
        Process p=null;Path output=null;
        try{
            output=Files.createTempFile("dbhw-battery-",".json");
            p=new ProcessBuilder(executable.toString()).redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if(p.waitFor(4,java.util.concurrent.TimeUnit.SECONDS)&&p.exitValue()==0){
                String json=read(output.toString());
                Map<String,String> fields=new LinkedHashMap<>();
                for(String key:List.of("percentage","temperature","status")){
                    String v=jsonBatteryField(json,key);if(!v.isBlank())fields.put(key,v);
                }
                termuxBattery=Map.copyOf(fields);
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(IOException|RuntimeException ignored){}
        finally{
            if(p!=null&&p.isAlive())p.destroyForcibly();
            if(output!=null)try{Files.deleteIfExists(output);}catch(IOException ignored){}
        }
        return termuxBattery;
    }
    Snapshot collect(double tps,double mspt,long serverUptime){return collect(tps,mspt,serverUptime,false);}
    Snapshot collect(double tps,double mspt,long serverUptime,boolean useTermuxBattery){
        Map<String,Map<String,String>> all=new LinkedHashMap<>();
        var bean=ManagementFactory.getOperatingSystemMXBean(); var ext=bean instanceof OperatingSystemMXBean x?x:null;
        var win=windowsInventory();
        var nativeRam=windowsNativeMemory();
        var metrics=windowsMetrics();
        Object hal=desktopHardware();
        Object processor=call(hal,"getProcessor"),identifier=call(processor,"getProcessorIdentifier");
        Object memory=call(hal,"getMemory");
        double cpu=-1,processCpu=-1;
        try{if(ext!=null)processCpu=ext.getProcessCpuLoad();}catch(RuntimeException|LinkageError ignored){}
        processCpu=processCpu>=0&&processCpu<=1?processCpu*100:-1;
        if(processCpu<0)processCpu=processCpuFallback();
        long total=-1,free=-1;
        if(ext!=null){
            try{cpu=ext.getCpuLoad();}catch(RuntimeException|LinkageError ignored){}
            try{total=ext.getTotalMemorySize();free=ext.getFreeMemorySize();}catch(RuntimeException|LinkageError ignored){}
        }
        cpu=cpu>=0&&cpu<=1?cpu*100:-1;
        double procCpu=linuxCpuLoad();
        if(cpu<0)cpu=procCpu;
        // Prefer a consistent memory source; keep JVM/container-visible limits when available.
        // MemAvailable includes reclaimable cache; prefer it on unrestricted Linux.
        String meminfo=read("/proc/meminfo");
        long procTotal=meminfoBytes(meminfo,"MemTotal"),procAvailable=meminfoBytes(meminfo,"MemAvailable");
        if(procTotal>0&&procAvailable>=0&&procAvailable<=procTotal&&(total<=0||procTotal<=total)){
            total=procTotal;free=procAvailable;
        }
        if(total<=0||free<0||free>total){
            long mt=number(call(memory,"getTotal")),mf=number(call(memory,"getAvailable"));
            if(mt>0&&mf>=0&&mf<=mt){total=mt;free=mf;}
            else if(total<=0&&mt>0)total=mt;
        }
        String ramSource=validMemory(total,free)?"JVM / OS":NA;
        if(!WINDOWS&&procTotal==total&&procAvailable==free&&validMemory(total,free))ramSource="MemAvailable";
        if(WINDOWS){
            if(total<=0)total=kibibytes(parse(metrics.getOrDefault("ram.total","")));
            long available=windowsAvailable(total,metrics);
            if(available>=0){free=available;ramSource="Windows CIM";}
            long[] nativePair=nativeMemoryPair(nativeRam);
            // Use total and available from the same API. A native host sample may
            // differ from the JVM-visible sample on constrained Windows hosts.
            if(nativePair[0]>0){total=nativePair[0];free=nativePair[1];ramSource="Windows ComputerInfo (host)";}
        }
        // On restricted Android, the JVM may report free pages, not reclaimable memory.
        // Do not label that as available or infer RAM pressure from it.
        if(!WINDOWS&&ANDROID&&!(procTotal>0&&procAvailable>=0&&procAvailable<=procTotal&&total==procTotal))free=-1;
        double ram=total>0&&free>=0&&free<=total?100.0*(total-free)/total:-1;
        var m=section(all,"cpu");
        String cpuinfo=read("/proc/cpuinfo");
        String androidModel=prop("ro.product.model");
        String soc=first(prop("ro.soc.model"),read("/sys/devices/soc0/soc_id"),field(cpuinfo,"Hardware"));
        String cpuModel=first(soc,call(identifier,"getName"),win.get("cpu.model"),field(cpuinfo,"model name","Processor"),System.getenv("PROCESSOR_IDENTIFIER"));
        put(m,"Model",cpuMarketingName(androidModel,cpuModel));
        if(knownDimensity700(androidModel,soc))put(m,"Model source","Known device / SoC match");
        put(m,"Architecture",System.getProperty("os.arch"));
        int physical=physicalCores();
        put(m,"Physical cores",physical>0?Integer.toString(physical):first(positiveNumber(call(processor,"getPhysicalProcessorCount")),win.get("cpu.physical")));
        List<String> cores=coreUsage();
        int online=cpuListCount(read("/sys/devices/system/cpu/online"));
        put(m,"Logical CPUs (OS)",!cores.isEmpty()?Integer.toString(cores.size()):first(online>0?Integer.toString(online):NA,positiveNumber(call(processor,"getLogicalProcessorCount")),win.get("cpu.logical")));
        if(online>0&&cores.isEmpty())put(m,"Logical CPU source","OS online CPU list");
        put(m,"CPUs available to JVM",Runtime.getRuntime().availableProcessors());
        long khz=maxFrequencyKHz(),mhz=parse(win.getOrDefault("cpu.mhz","")),hz=number(call(processor,"getMaxFreq"));
        put(m,WINDOWS?"Reported clock frequency":"Maximum frequency",dec(khz>0?khz/1e6:WINDOWS&&mhz>0?mhz/1e3:hz>0?hz/1e9:mhz>0?mhz/1e3:-1," GHz"));
        if(WINDOWS)put(m,"Clock source","Windows reported clock; not measured boost");
        put(m,"CPU load",pct(cpu));
        for(int i=0;i<Math.min(cores.size(),128);i++)put(m,"Core "+i,cores.get(i));
        m=section(all,"gpu");
        List<Gpu> devices=new ArrayList<>();
        // Merge CIM and OSHI by reported name instead of dropping physical adapters when one source is partial.
        List<Gpu> oshiGpus=new ArrayList<>();
        for(Object gpu:objects(call(hal,"getGraphicsCards"))){
            String name=str(call(gpu,"getName"));if(name.equals(NA)||oshiGpus.size()>=32)continue;
            long vram=number(call(gpu,"getVRam"));
            oshiGpus.add(new Gpu(name,gpuType(name,cpuModel),vram,str(call(gpu,"getVersionInfo")),"OSHI"));
        }
        Set<String> cimNames=new HashSet<>();
        for(int n=1;n<=8;n++){
            String name=str(win.get("gpu."+n));if(name.equals(NA))continue;
            cimNames.add(name.toLowerCase(Locale.ROOT));
            var matches=oshiGpus.stream().filter(g->g.name().equalsIgnoreCase(name)).toList();
            long count=win.entrySet().stream().filter(e->e.getKey().startsWith("gpu.")&&e.getValue().equalsIgnoreCase(name)).count();
            Gpu old=matches.size()==1&&count==1?matches.get(0):null;
            devices.add(new Gpu(name,gpuType(name,cpuModel),old==null?-1:old.vram(),first(win.get("driver."+n),old==null?NA:old.driver()),old==null?"Windows CIM":"Windows CIM / OSHI"));
        }
        for(Gpu g:oshiGpus)if(!cimNames.contains(g.name().toLowerCase(Locale.ROOT))&&devices.size()<32)devices.add(g);
        if(devices.isEmpty())for(Path p:paths("/sys/class/drm")){
            if(!p.getFileName().toString().matches("card[0-9]+")||devices.size()>=32)continue;
            String name=first(read(p+"/device/of_node/compatible"),read(p+"/device/of_node/name"));
            String vendor=read(p+"/device/vendor"),device=read(p+"/device/device");
            if(name.equals(NA)&&!vendor.isBlank()&&!device.isBlank())name="PCI "+vendor+":"+device;
            if(name.equals(NA))continue;
            String driver=NA;try{driver=str(Files.readSymbolicLink(Path.of(p+"/device/driver")).getFileName());}catch(IOException|RuntimeException ignored){}
            devices.add(new Gpu(name,gpuType(name,cpuModel),parse(read(p+"/device/mem_info_vram_total")),driver,"Linux sysfs"));
        }
        if(devices.isEmpty()&&knownDimensity700(androidModel,soc))
            devices.add(new Gpu("Arm Mali-G57 MC2","Integrated (inferred)",-1,NA,"Inferred from known SoC"));
        boolean nvidia=devices.stream().anyMatch(g->gpuRank(g)!=3&&(g.name().toLowerCase(Locale.ROOT).contains("nvidia")||g.name().toLowerCase(Locale.ROOT).contains("geforce")));
        if(nvidia)devices=applyNvidiaMemory(devices,nvidiaMemory());
        m.putAll(gpuFields(devices));
        if(nvidia)put(m,"NVIDIA memory probe",nvidiaProbe);
        int i=0;
        m=section(all,"ram");
        put(m,"Total physical / visible RAM",bytes(total));
        put(m,"Available RAM",bytes(free));
        put(m,"Used RAM",bytes(total>=0&&free>=0&&free<=total?total-free:-1));
        put(m,"RAM load",pct(ram));
        put(m,"Source",ram<0?NA:ramSource);
        if(WINDOWS){
            put(m,"Native memory probe",nativeMemoryPair(nativeRam)[0]>0?"Valid pair":"Unavailable / invalid pair");
            put(m,"CIM memory probe",validMemory(total,windowsAvailable(total,metrics))?"Valid":"Unavailable / incompatible");
        }
        m=section(all,"storage");i=0;
        int unknownDisks=0;
        for(int n=1;n<=8;n++)if(win.containsKey("disk."+n)){
            long size=parse(win.getOrDefault("size."+n,""));
            if(size<=0){put(m,"Storage device (capacity unknown) "+(++unknownDisks),first(win.get("disk."+n)));continue;}
            put(m,"Disk "+(++i),first(win.get("disk."+n))+" / "+bytes(size));
        }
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
        double heapLoad=rt.maxMemory()>0?100.0*(rt.totalMemory()-rt.freeMemory())/rt.maxMemory():-1;
        m=section(all,"network");
        put(m,"Connection type",WINDOWS?windowsLinkType():linuxLinkType(Path.of("/sys/class/net")));
        m=section(all,"temp");i=0;boolean cpuSensor=false;String cpuTempSource="Unavailable";
        for(Path p:paths("/sys/class/thermal")){
            if(!p.getFileName().toString().startsWith("thermal_zone"))continue;
            long v=parse(read(p+"/temp"));String type=read(p+"/type");
            if(v>0&&v<200000){
                put(m,"Sensor "+(++i)+" ("+first(type)+")",dec(v/1000.0," °C"));
                String label=type.toLowerCase(Locale.ROOT);
                if(!cpuSensor&&(label.contains("cpu")||label.contains("x86_pkg"))){
                    put(m,"CPU temperature",dec(v/1000.0," °C"));cpuSensor=true;cpuTempSource="Linux thermal zone";
                }
            }
        }
        if(!cpuSensor)for(Path p:paths("/sys/class/hwmon")){
            String chip=read(p+"/name").toLowerCase(Locale.ROOT);
            if(!Set.of("coretemp","k10temp","zenpower","cpu_thermal").contains(chip))continue;
            long v=parse(read(p+"/temp1_input"));
            if(v>0&&v<200000){put(m,"CPU temperature",dec(v/1000.0," °C"));cpuSensor=true;cpuTempSource="Linux hwmon";break;}
        }
        if(!cpuSensor){double temp=dbl(call(call(hal,"getSensors"),"getCpuTemperature"));put(m,"CPU temperature",temp>0&&temp<200?dec(temp," °C"):NA);if(temp>0&&temp<200)cpuTempSource="Desktop OSHI";}
        put(m,"CPU temperature source",cpuTempSource);
        m=section(all,"uptime");
        long now=Instant.now().getEpochSecond(),up=-1;
        String uptimeSource="Unavailable";
        if(WINDOWS){up=elapsedSinceBoot(now,parse(win.getOrDefault("os.boot","")));if(up>=0)uptimeSource="Windows CIM boot time";}
        else{
            up=procUptime(read("/proc/uptime"));
            if(up>=0)uptimeSource="/proc/uptime";
            if(up<0){
                String boot=read("/proc/stat").lines().filter(line->line.startsWith("btime ")).findFirst().orElse("");
                up=elapsedSinceBoot(now,parse(boot.startsWith("btime ")?boot.substring(6):""));
                if(up>=0)uptimeSource="/proc/stat boot time (wall-clock estimate)";
            }
            if(up<0&&ANDROID){up=androidUptime();if(up>=0)uptimeSource="Android uptime -s (wall-clock estimate)";}
        }
        put(m,"Device uptime",duration(up));put(m,"Device uptime source",uptimeSource);put(m,"Minecraft server uptime",duration(serverUptime));
        put(m,"Java process uptime",duration(ManagementFactory.getRuntimeMXBean().getUptime()/1000));
        m=section(all,"performance");put(m,"TPS (measured)",dec(tps,""));
        put(m,"MSPT (server average)",dec(mspt," ms"));put(m,"System CPU load",pct(cpu));put(m,"Java process CPU load",pct(processCpu));put(m,"RAM load",pct(ram));put(m,"Java heap load",pct(heapLoad));
        m=section(all,"battery");i=0;
        for(Path p:paths("/sys/class/power_supply")){
            if(!read(p+"/type").equalsIgnoreCase("Battery"))continue;
            long cap=parse(read(p+"/capacity"));put(m,"Battery "+(++i),pct(cap>=0&&cap<=100?cap:-1));
            put(m,"Status "+i,read(p+"/status"));
            long bt=parse(read(p+"/temp"));put(m,"Temperature "+i,bt>0&&bt<1000?dec(bt/10.0," °C"):NA);
        }
        if(i==0&&WINDOWS)for(int n=1;n<=4;n++){
            long cap=parse(metrics.getOrDefault("battery."+n,""));
            long state=parse(metrics.getOrDefault("status."+n,""));
            if((cap<0||cap>100)&&state<0)continue;
            i++;put(m,"Battery "+i,pct(cap>=0&&cap<=100?cap:-1));put(m,"Status "+i,batteryStatus(state));
        }
        if(useTermuxBattery&&ANDROID&&(i==0||m.values().stream().allMatch(NA::equals))){
            var b=termuxBatteryStatus();
            long cap=parse(b.getOrDefault("percentage",""));
            double temp=-1;try{temp=Double.parseDouble(b.getOrDefault("temperature",""));}catch(NumberFormatException ignored){}
            String status=b.getOrDefault("status","").toUpperCase(Locale.ROOT);
            if(cap>=0&&cap<=100||temp>0&&temp<100||Set.of("CHARGING","DISCHARGING","FULL","NOT_CHARGING").contains(status)){
                if(i>0){m.clear();i=0;}
                i++;put(m,"Battery "+i,pct(cap>=0&&cap<=100?cap:-1));
                put(m,"Temperature "+i,temp>0&&temp<100?dec(temp," °C"):NA);
                put(m,"Status "+i,Set.of("CHARGING","DISCHARGING","FULL","NOT_CHARGING").contains(status)?status:NA);
                put(m,"Battery source","Termux:API");
            }
        }
        if(i==0)put(m,"Battery",NA);
        if(!m.containsKey("Battery source"))put(m,"Battery source",i==0?"Unavailable":WINDOWS?"Windows CIM":"Linux sysfs");
        Map<String,Map<String,String>> frozen=new LinkedHashMap<>();all.forEach((k,v)->frozen.put(k,Collections.unmodifiableMap(v)));return new Snapshot(Instant.now(),Collections.unmodifiableMap(frozen),cpu,ram,tps,mspt);
    }
}
