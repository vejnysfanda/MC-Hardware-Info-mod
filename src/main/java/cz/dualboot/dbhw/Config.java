package cz.dualboot.dbhw;
import java.io.*;
import java.nio.file.*;
import java.net.URI;
import java.util.*;
final class Config {
    final String name; final Set<String> publicSections; final boolean publish, live, termuxBatteryApi; final Path webRoot; final URI baseUrl; final int interval;
    Config(Properties p){name=Hardware.str(p.getProperty("serverName","Your server name"));Set<String> s=new HashSet<>();for(String v:p.getProperty("publicSections","overview,cpu,gpu,ram,performance,help").split(","))s.add(v.trim().toLowerCase(Locale.ROOT));publicSections=Set.copyOf(s);publish=Boolean.parseBoolean(p.getProperty("publishHtml","false"));live=Boolean.parseBoolean(p.getProperty("liveHtml","false"));termuxBatteryApi=Boolean.parseBoolean(p.getProperty("termuxBatteryApi","false"));webRoot=Path.of(p.getProperty("webRoot","config/squaremap/web")).toAbsolutePath().normalize();URI u=null;try{String v=p.getProperty("baseUrl","").trim();if(!v.isEmpty()){u=URI.create(v.endsWith("/")?v:v+"/");if(!Set.of("http","https").contains(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null)throw new IllegalArgumentException("baseUrl must be an HTTP(S) web root URL");}}catch(RuntimeException e){throw new IllegalArgumentException("Invalid baseUrl",e);}baseUrl=u;int n=Integer.parseInt(p.getProperty("intervalSeconds","10"));interval=Math.max(5,Math.min(300,n));}
    static Config load(Path path)throws IOException{Files.createDirectories(path.getParent());if(Files.notExists(path))try(InputStream in=Config.class.getResourceAsStream("/dbhw-default.properties")){if(in==null)throw new IOException("Missing defaults");Files.copy(in,path);}Properties p=new Properties();try(var r=Files.newBufferedReader(path)){p.load(r);}return new Config(p);}
}
