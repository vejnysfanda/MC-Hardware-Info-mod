package cz.dualboot.dbhw;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.MinecraftServer;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DBHW implements ModInitializer {
    private static final Logger LOG=LoggerFactory.getLogger("DBHW");
    private static final Path DIR=FabricLoader.getInstance().getConfigDir().resolve("dbhw");
    private volatile Config config=new Config(new Properties());
    private volatile Hardware.Snapshot snapshot;
    private volatile double tps=-1,mspt=-1;
    private volatile long started;
    private long ticks,lastTickSample;
    private volatile ScheduledExecutorService worker;
    private Hardware hardware;
    private final Deque<Hardware.Snapshot> history=new ArrayDeque<>();
    private volatile boolean publicActive=false;
    private long lastCollect;
    private static final List<String> COMMANDS=new ArrayList<>(Hardware.SECTIONS);
    static {COMMANDS.addAll(List.of("vgpu","status","version","debug","all","html","help","reload"));}
    @Override public void onInitialize(){
        try{config=Config.load(DIR.resolve("config.properties"));}catch(Exception e){LOG.error("DBHW configuration invalid; using safe defaults",e);}
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,environment)->{
            var root=Commands.literal("hw").executes(ctx->run(ctx.getSource(),"overview"));
            root.then(Commands.argument("section",StringArgumentType.word()).suggests((ctx,b)->{String q=b.getRemaining().toLowerCase(Locale.ROOT);for(String s:COMMANDS)if(s.startsWith(q)&&allowed(ctx.getSource(),s))b.suggest(s);return b.buildFuture();}).executes(ctx->run(ctx.getSource(),StringArgumentType.getString(ctx,"section").toLowerCase(Locale.ROOT))));
            dispatcher.register(root);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(this::start);
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server->stop());
    }
    private boolean op(CommandSourceStack s){return Commands.<CommandSourceStack>hasPermission(Commands.LEVEL_GAMEMASTERS).test(s);}
    private boolean allowed(CommandSourceStack s,String key){String section=switch(key){case "vgpu"->"gpu";case "status"->"performance";case "version"->"help";default->key;};return op(s)||(!Set.of("all","html","reload","debug").contains(key)&&config.publicSections.contains(section));}
    private void start(MinecraftServer server){started=System.nanoTime();lastTickSample=started;ticks=0;lastCollect=0;publicActive=false; history.clear(); snapshot=null;tps=-1;mspt=-1;worker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"DBHW hardware sampler");t.setDaemon(true);return t;});worker.scheduleWithFixedDelay(()->{try{long now=System.nanoTime();if(lastCollect!=0&&now-lastCollect<TimeUnit.SECONDS.toNanos(config.interval))return;lastCollect=now;sample();Config c=config;if(publicActive&&c.publish&&c.live)Report.publish(snapshot,c,List.copyOf(history));}catch(Exception|LinkageError e){LOG.warn("DBHW sampling/publication failed",e);}},0,1,TimeUnit.SECONDS);}
    private void stop(){var w=worker;worker=null;if(w!=null)w.shutdownNow();}
    private void tick(MinecraftServer s){ticks++;long now=System.nanoTime();long delta=now-lastTickSample;if(delta>=TimeUnit.SECONDS.toNanos(5)){double measured=ticks*1e9/delta;Object manager=Hardware.call(s,"tickRateManager");double target=Hardware.dbl(Hardware.call(manager,"tickrate"));if(target<=0)target=20;boolean sprint=Boolean.TRUE.equals(Hardware.call(manager,"isSprinting"));tps=sprint?measured:Hardware.displayTps(measured,target);ticks=0;lastTickSample=now;Object v=Hardware.call(s,"getAverageTickTimeNanos");double n=Hardware.dbl(v);mspt=n<0?-1:n/1e6;}}
    private void sample(){if(hardware==null)hardware=new Hardware();while(history.size()>=60)history.removeFirst();snapshot=Hardware.withHistory(hardware.collect(tps,mspt,Math.max(0,(System.nanoTime()-started)/1_000_000_000L),config.termuxBatteryApi),history);history.addLast(snapshot);}
    private static void send(CommandSourceStack s,String text){s.sendSuccess(()->Component.literal(text),false);}
    private static void header(CommandSourceStack s,String text){s.sendSuccess(()->Component.literal("━━ "+text+" ━━").withStyle(ChatFormatting.AQUA,ChatFormatting.BOLD),false);}
    private static void line(CommandSourceStack s,String key,String value){s.sendSuccess(()->Component.literal(key+": ").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(ChatFormatting.WHITE)),false);}
    private int run(CommandSourceStack s,String key){if(!key.equals("overview")&&!COMMANDS.contains(key)){s.sendFailure(Component.literal("Unknown section. Use /hw help"));return 0;}if(!allowed(s,key)){s.sendFailure(Component.literal("You do not have permission for this hardware section."));return 0;}
        if(key.equals("help")){header(s,"DBHW commands");if(allowed(s,"overview"))send(s,"/hw - overview");for(String cmd:COMMANDS)if(allowed(s,cmd))send(s,"/hw "+cmd);return 1;}
        if(key.equals("reload")){try{Config next=Config.load(DIR.resolve("config.properties"));Config old=config;config=next;publicActive=false;var w=worker;if(w!=null)w.execute(()->{try{publicActive=false;if(old.publish)Files.deleteIfExists(Report.publicFile(old));}catch(Exception e){LOG.warn("Could not remove previous public report",e);}});send(s,"DBHW configuration reloaded. Run /hw html again to publish.");return 1;}catch(Exception e){s.sendFailure(Component.literal("DBHW reload failed; previous settings retained."));LOG.warn("DBHW reload failed",e);return 0;}}
        if(key.equals("html"))return html(s);
        if(key.equals("version")){header(s,"HW Info / VERSION");line(s,"Version",FabricLoader.getInstance().getModContainer("dbhw").map(m->m.getMetadata().getVersion().getFriendlyString()).orElse("0.1.0-alpha.7"));line(s,"Minecraft target","26.2");line(s,"Platform",System.getProperty("os.name")+" / "+System.getProperty("os.arch"));return 1;}
        Hardware.Snapshot snap=snapshot;if(snap==null){send(s,"DBHW is collecting its first hardware sample. Try again shortly.");return 0;}
        header(s,config.name+" / "+key.toUpperCase(Locale.ROOT));
        if(key.equals("overview")){for(String k:List.of("device","cpu","gpu","ram","os","performance")){if(!allowed(s,k))continue;var m=snap.sections().get(k);switch(k){case "device"->line(s,"Device",m.getOrDefault("Model",Hardware.NA));case "cpu"->line(s,"CPU",m.getOrDefault("Model",Hardware.NA));case "gpu"->line(s,"GPU",Hardware.overviewGpu(m));case "ram"->line(s,"RAM",m.getOrDefault("Total physical / visible RAM",Hardware.NA));case "os"->line(s,"OS",m.getOrDefault("Operating system",Hardware.NA));case "performance"->{line(s,"TPS",Hardware.dec(snap.tps(),""));line(s,"MSPT",Hardware.dec(snap.mspt()," ms"));}}}}
        else if(key.equals("vgpu"))Hardware.virtualGpuFields(snap.sections().get("gpu")).forEach((a,b)->line(s,a,b));
        else if(key.equals("status"))snap.sections().get("performance").forEach((a,b)->line(s,a,b));
        else if(key.equals("debug")){
            line(s,"Platform",snap.sections().get("os").getOrDefault("Operating system",Hardware.NA));
            line(s,"Collector mode",Hardware.platformMode());
            line(s,"RAM source",snap.sections().get("ram").getOrDefault("Source",Hardware.NA));
            for(String probe:List.of("Native memory probe","CIM memory probe")){
                String value=snap.sections().get("ram").get(probe);if(value!=null)line(s,probe,value);
            }
            String nv=snap.sections().get("gpu").get("NVIDIA memory probe");if(nv!=null)line(s,"NVIDIA memory probe",nv);
            line(s,"Termux battery API enabled",Boolean.toString(config.termuxBatteryApi));
            line(s,"Battery source",snap.sections().get("battery").getOrDefault("Battery source","Unavailable"));
            line(s,"CPU temperature source",snap.sections().get("temp").getOrDefault("CPU temperature source","Unavailable"));
            line(s,"Device uptime source",snap.sections().get("uptime").getOrDefault("Device uptime source","Unavailable"));
            line(s,"Sampling interval",config.interval+" s");
            int missing=0;
            for(var section:snap.sections().entrySet())for(var value:section.getValue().entrySet())if(value.getValue().equals(Hardware.NA)){
                if(section.getKey().equals("device")&&value.getKey().equals("SoC")&&snap.sections().get("os").getOrDefault("Operating system","").toLowerCase(Locale.ROOT).contains("windows")){
                    line(s,"device / SoC","Not reported separately on this platform");continue;
                }
                missing++;if(missing<=60)line(s,section.getKey()+" / "+value.getKey(),"Unavailable (unsupported, restricted or probe failed)");
            }
            line(s,"Unavailable fields",Integer.toString(missing));
            send(s,"N/A does not identify a specific failure; no permissions are bypassed.");
        }
        else if(key.equals("all")){snap.sections().forEach((k,v)->{header(s,k.toUpperCase(Locale.ROOT));v.forEach((a,b)->line(s,a,b));});}
        else snap.sections().get(key).forEach((a,b)->line(s,a,b));
        line(s,"Sample",snap.time().toString());return 1;
    }
    private int html(CommandSourceStack s){var w=worker;if(w==null){s.sendFailure(Component.literal("DBHW sampler is not running."));return 0;}MinecraftServer server=s.getServer();send(s,"DBHW is generating your report...");w.execute(()->{try{sample();Hardware.Snapshot snap=snapshot;Config c=config;Path file=DIR.resolve("report.html");Report.write(file,Report.render(snap,c,false,List.copyOf(history)));String error=null;if(c.publish){try{Report.publish(snap,c,List.copyOf(history));publicActive=true;}catch(Exception e){error=e.getMessage();LOG.warn("DBHW public report failed",e);}}String failure=error;boolean shared=c.publish&&error==null;server.execute(()->{send(s,"Private report saved: config/dbhw/report.html (server filesystem)");if(failure!=null){s.sendFailure(Component.literal("Public report failed; see server log."));}else if(shared&&c.baseUrl!=null){var url=c.baseUrl.resolve("dbhw/index.html");s.sendSuccess(()->Component.literal("Open public hardware report").withStyle(style->style.withColor(ChatFormatting.AQUA).withUnderlined(true).withClickEvent(new ClickEvent.OpenUrl(url))),false);}else if(shared)send(s,"Public report written to webRoot/dbhw/index.html. Set baseUrl for a clickable link.");else send(s,"Public web sharing is disabled in config.properties.");});}catch(Exception|LinkageError e){LOG.warn("DBHW report failed",e);server.execute(()->s.sendFailure(Component.literal("DBHW report failed; see server log.")));}});return 1;}
}
