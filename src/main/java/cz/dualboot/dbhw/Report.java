package cz.dualboot.dbhw;
import java.io.*;
import java.nio.file.*;
import java.util.*;
final class Report {
    static String escape(String s){return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
    static String render(Hardware.Snapshot s,Config c,boolean pub){return render(s,c,pub,List.of(s));}
    static String render(Hardware.Snapshot s,Config c,boolean pub,List<Hardware.Snapshot> history){StringBuilder b=new StringBuilder("""
        <!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
        <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'">
        <title>DBHW | Hardware report</title>
        <style>*{box-sizing:border-box}body{margin:0;background:#10151d;color:#e5eaf2;font:15px system-ui,sans-serif}main{max-width:1120px;margin:auto;padding:32px 20px}header{border-bottom:1px solid #334155;padding-bottom:20px;margin-bottom:24px}h1{font-size:clamp(28px,5vw,42px);margin:8px 0}h2{font-size:19px;color:#7dd3fc;margin:0 0 15px;text-transform:uppercase;letter-spacing:1px}p,small,dt{color:#a7b3c6}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,310px),1fr));gap:16px}.panel{background:#192330;border:1px solid #334155;border-radius:12px;padding:20px;min-width:0}dl{margin:0}dt{font-size:13px;margin-top:12px}dd{margin:3px 0 0;overflow-wrap:anywhere;font-weight:600}.metrics{display:grid;grid-template-columns:repeat(auto-fit,minmax(130px,1fr));gap:12px;margin-bottom:20px}.metric{background:#192330;padding:16px;border-radius:10px;border:1px solid #334155}.number{font-size:26px;font-weight:700;margin:8px 0}meter{width:100%;height:13px;accent-color:#34d399}footer{margin-top:24px;color:#a7b3c6;font-size:13px}</style>
        """);if(pub&&c.live)b.append("<meta http-equiv=\"refresh\" content=\"").append(c.interval).append("\">");b.append("</head><body><main><header><small>DUALBOOT HARDWARE INFO / 0.1.0-alpha.7</small><h1>").append(escape(c.name)).append("</h1><p>Server hardware report • Minecraft 26.2 / Fabric</p><p>Sampled: ").append(escape(s.time().toString())).append(pub&&c.live?" • Auto-refresh enabled":" • Snapshot").append("</p></header>");
        if(!pub||c.publicSections.contains("performance")){b.append("<div class=\"metrics\">");metric(b,"CPU load",Hardware.pct(s.cpu()),s.cpu());metric(b,"RAM load",Hardware.pct(s.ram()),s.ram());metric(b,"TPS",Hardware.dec(s.tps(),""),-1);metric(b,"MSPT",Hardware.dec(s.mspt()," ms"),-1);b.append("</div><div class=\"grid\" style=\"margin-bottom:20px\">");trend(b,"CPU load history",history,Hardware.Snapshot::cpu,100,"%");trend(b,"RAM load history",history,Hardware.Snapshot::ram,100,"%");trend(b,"TPS history",history,Hardware.Snapshot::tps,20,"");trend(b,"MSPT history",history,Hardware.Snapshot::mspt,50," ms");trend(b,"Java heap history",history,Hardware::heapPercent,100,"%");trend(b,"Java process CPU history",history,Hardware::processPercent,100,"%");b.append("</div>");}
        boolean batteryVisible=!pub||c.publicSections.contains("battery"),tempVisible=!pub||c.publicSections.contains("temp");
        if(batteryVisible||tempVisible){
            b.append("<div class=\"grid\" style=\"margin-bottom:20px\">");
            if(batteryVisible){trend(b,"Battery 1 charge history",history,Hardware::batteryPercent,100,"%");trend(b,"Battery 1 temperature history",history,Hardware::batteryTemperature,50," °C");}
            if(tempVisible)trend(b,"CPU temperature history",history,Hardware::cpuTemperature,100," °C");
            b.append("</div>");
        }
        b.append("<div class=\"grid\">");s.sections().forEach((key,values)->{if(pub&&(!c.publicSections.contains(key)||key.equals("network")))return;b.append("<section class=\"panel\"><h2>").append(escape(key)).append("</h2><dl>");values.forEach((k,v)->b.append("<dt>").append(escape(k)).append("</dt><dd>").append(escape(v)).append("</dd>"));b.append("</dl></section>");});return b.append("</div><footer>Values reported by the host/JVM; virtualized or restricted hardware may be incomplete. N/A = unavailable. A stale timestamp means sampling stopped or publication failed.</footer></main></body></html>").toString();}
    static void trend(StringBuilder b,String title,List<Hardware.Snapshot> history,java.util.function.ToDoubleFunction<Hardware.Snapshot> getter,double minimumScale,String unit){
        double max=history.stream().mapToDouble(getter).filter(v->v>=0&&Double.isFinite(v)).max().orElse(0);
        double scale=Math.max(minimumScale,Math.ceil(max/minimumScale)*minimumScale);
        b.append("<section class=\"panel\"><h2>").append(title).append("</h2><svg role=\"img\" aria-label=\"").append(title).append("\" viewBox=\"0 0 300 110\" style=\"width:100%;height:auto\"><path d=\"M42 10H295 M42 50H295 M42 90H295\" stroke=\"#475569\" fill=\"none\"/><g fill=\"#a7b3c6\" font-size=\"9\">");
        for(int i=0;i<3;i++){double v=scale*(2-i)/2;b.append("<text x=\"0\" y=\"").append(13+i*40).append("\">").append(String.format(Locale.ROOT,"%.0f",v)).append(unit).append("</text>");}
        java.time.Instant first=history.stream().map(Hardware.Snapshot::time).min(java.time.Instant::compareTo).orElse(java.time.Instant.EPOCH);
        java.time.Instant last=history.stream().map(Hardware.Snapshot::time).max(java.time.Instant::compareTo).orElse(first);
        long span=Math.max(1,java.time.Duration.between(first,last).toMillis());
        var fmt=java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss").withZone(java.time.ZoneOffset.UTC);
        if(!history.isEmpty()){
            b.append("<text x=\"42\" y=\"104\">").append(fmt.format(first)).append("</text>");
            b.append("<text x=\"295\" y=\"104\" text-anchor=\"end\">").append(fmt.format(last)).append("</text>");
        }
        b.append("</g>");StringBuilder path=new StringBuilder();boolean fresh=true;int count=0;
        for(int i=0;i<history.size();i++){double v=getter.applyAsDouble(history.get(i));if(v<0||!Double.isFinite(v)){fresh=true;continue;}
            double x=42+253.0*java.time.Duration.between(first,history.get(i).time()).toMillis()/span,y=90-80*v/scale;
            path.append(fresh?"M":" L").append(String.format(Locale.ROOT,"%.1f %.1f",x,y));fresh=false;count++;
        }
        if(count>0)b.append("<path d=\"").append(path).append("\" stroke=\"#34d399\" stroke-width=\"2.5\" fill=\"none\"/>");
        b.append("</svg><small>").append(count==0?"No valid samples / sensor unavailable":count==1?"One valid sample; more needed for a trend":count+" valid samples, time in UTC").append("</small></section>");
    }
    static void metric(StringBuilder b,String label,String val,double pct){b.append("<div class=\"metric\"><small>").append(label).append("</small><div class=\"number\">").append(val).append("</div>");if(Double.isFinite(pct)&&pct>=0&&pct<=100)b.append("<meter min=\"0\" max=\"100\" value=\"").append(pct).append("\"></meter>");b.append("</div>");}
    static void write(Path file,String content)throws IOException{Files.createDirectories(file.getParent());Path tmp=Files.createTempFile(file.getParent(),".dbhw-",".tmp");try{Files.writeString(tmp,content);try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(tmp);}}
    static Path publicFile(Config c){return c.webRoot.resolve("dbhw/index.html");}
    static void publish(Hardware.Snapshot s,Config c,List<Hardware.Snapshot> history)throws IOException{if(!Files.isDirectory(c.webRoot))throw new IOException("Configured webRoot does not exist: "+c.webRoot);write(publicFile(c),render(s,c,true,history));}
}
