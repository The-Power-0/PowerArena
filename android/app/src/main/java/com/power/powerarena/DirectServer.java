package com.power.powerarena;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Small bounded HTTP/1.1 listener; no raw state endpoint or public administration. */
final class DirectServer implements AutoCloseable {
    private final DirectConfig config;
    final DirectEngine engine;
    final boolean testing;
    final TestScene testScene=new TestScene();
    private final String host;
    private final int port;
    private final ThreadPoolExecutor workers=new ThreadPoolExecutor(2,2,15,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(4),r->{Thread t=new Thread(r,"arena-http");t.setDaemon(true);return t;});
    private final Set<Socket> active=Collections.synchronizedSet(new HashSet<>());
    private volatile boolean closed;
    private volatile ServerSocket listener;
    private volatile String setupKey="";
    private volatile SoundLibrary soundLibrary;
    private volatile SoundCallback audioEvent=s->{};
    private volatile SoundCallback previewEvent=s->{};
    interface SoundCallback { void accept(String event); }
    private final SoundEvents soundEvents=new SoundEvents();
    void sound(SoundLibrary library,SoundCallback audio,SoundCallback preview){
        soundLibrary=library;audioEvent=audio;previewEvent=preview;
    }
    volatile String status="STARTING";
    private volatile Runnable changed=()->{};
    void onChange(Runnable listener){changed=listener==null?()->{}:listener;}
    private void signal(){if(!closed)changed.run();}
    DirectServer(DirectConfig cfg,String host,int port,DirectEngine.Clock clock){
        this(cfg,host,port,clock,false);
    }
    DirectServer(DirectConfig cfg,String host,int port,DirectEngine.Clock clock,boolean testing){
        this.config=cfg;this.host=host;this.port=port;this.testing=testing;engine=new DirectEngine(cfg,clock);
    }
    void start(){Thread t=new Thread(this::listen,"arena-listener");t.setDaemon(true);t.start();}
    void setup(String key){setupKey=key==null?"":key;}
    int boundPort(){ServerSocket s=listener;return s!=null?s.getLocalPort():-1;}
    private void listen(){
        try(ServerSocket s=new ServerSocket()){
            listener=s;s.setReuseAddress(true);if(closed)return;
            s.bind(new InetSocketAddress(InetAddress.getByName(host),port),8);
            status="LISTENING";signal();
            while(!closed){
                Socket c=s.accept();c.setSoTimeout(1500);
                synchronized(active){
                    if(closed){c.close();break;}
                    active.add(c);
                }
                try{workers.execute(()->handle(c));}catch(RejectedExecutionException e){active.remove(c);c.close();}
            }
        }catch(IOException e){if(!closed)status="LISTENER ERROR";}finally{if(!closed){status="LISTENER ERROR";signal();}}
    }
    @Override public void close(){
        closed=true;setupKey="";changed=()->{};
        ServerSocket s=listener;if(s!=null)try{s.close();}catch(IOException ignored){}
        synchronized(active){for(Socket c:active)try{c.close();}catch(IOException ignored){}active.clear();}
        workers.shutdownNow();
    }
    private static String line(InputStream in,int max,long deadline)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        while(b.size()<max){
            if(System.nanoTime()>deadline)throw new IOException("deadline");
            int ch=in.read();if(ch<0)throw new EOFException();
            if(ch=='\r'){if(in.read()!='\n')throw new IOException("line");return b.toString("US-ASCII");}
            if(ch<32&&ch!='\t'||ch>126)throw new IOException("line");
            b.write(ch);
        }
        throw new IOException("line too long");
    }
    private void handle(Socket c){
        try(Socket sock=c){
            if(closed)return;
            InputStream in=new BufferedInputStream(sock.getInputStream());
            OutputStream out=sock.getOutputStream();
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
            String[] req=line(in,2048,deadline).split(" ",-1);
            if(req.length!=3||!(req[2].equals("HTTP/1.1")||req[2].equals("HTTP/1.0"))){reply(out,400,null,null);return;}
            Map<String,String> headers=new HashMap<>();
            int bytes=0;
            for(int i=0;;i++){
                String h=line(in,4096,deadline);bytes+=h.length();
                if(bytes>8192||i>32){reply(out,400,null,null);return;}
                if(h.isEmpty())break;
                int x=h.indexOf(':');if(x<=0){reply(out,400,null,null);return;}
                String k=h.substring(0,x).toLowerCase(Locale.ROOT);
                if(headers.put(k,h.substring(x+1).trim())!=null){reply(out,400,null,null);return;}
            }
            if(headers.containsKey("transfer-encoding")){reply(out,400,null,null);return;}
            if(req[1].startsWith("/setup/")&&req[1].contains("/sound")){
                serveSound(sock,in,out,req,headers);return;
            }
            if(req[0].equals("GET")){
                String key=setupKey;
                if(key.isEmpty()||!req[1].startsWith("/setup/")){reply(out,404,null,null);return;}
                String[] path=req[1].split("/",-1);
                if(path.length<3||!DirectConfig.equal(key,path[2])){reply(out,404,null,null);return;}
                if(path.length==3){
                    String html="<!doctype html><html><head><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\"><title>PowerArena setup</title></head>"+
                        "<body style=\"font:18px system-ui;background:#101827;color:#e7effb;padding:32px\"><h1>PowerArena setup</h1>"+
                        "<p>Download only the file for this PC. Put it in CS2's game/csgo/cfg folder, then restart CS2. Leave other GSI files untouched.</p>"+
                        "<p><a style=\"color:#83c7ff\" href=\""+key+"/primary\">Primary PC configuration</a></p>"+
                        "<p><a style=\"color:#83c7ff\" href=\""+key+"/secondary\">Secondary PC configuration</a></p>"+
                        "<p><a style=\"color:#83c7ff\" href=\""+key+"/sound\">Sound Studio</a></p>"+
                        "<p><a style=\"color:#83c7ff\" href=\""+key+"/diagnostics\">Receiver diagnostics (sanitized)</a></p></body></html>";
                    reply(out,200,"text/html; charset=utf-8",html);return;
                }
                if(path.length==4){
                    if(path[3].equals("diagnostics")){reply(out,200,"text/plain; charset=utf-8",engine.diagnosticReport());return;}
                    int slot=path[3].equals("primary")?0:path[3].equals("secondary")?1:-1;
                    if(slot>=0){reply(out,200,"application/octet-stream",config.cfg(host,slot));return;}
                }
                reply(out,404,null,null);return;
            }
            String prefix=testing?"/test/":"/gsi/";
            int slot=req[1].equals(prefix+"primary")?0:req[1].equals(prefix+"secondary")?1:-1;
            if(!req[0].equals("POST")||slot<0){reply(out,404,null,null);return;}
            String size=headers.get("content-length");
            if(size==null||!size.matches("[0-9]{1,6}")){reply(out,400,null,null);return;}
            int len=Integer.parseInt(size);if(len<1||len>32768){reply(out,413,null,null);return;}
            if("100-continue".equalsIgnoreCase(headers.get("expect"))){out.write("HTTP/1.1 100 Continue\r\n\r\n".getBytes(StandardCharsets.US_ASCII));out.flush();}
            byte[] body=new byte[len];int off=0;
            while(off<len){
                if(System.nanoTime()>deadline)throw new IOException("deadline");
                int n=in.read(body,off,len-off);if(n<0)throw new EOFException();off+=n;
            }
            JSONObject payload;
            try{payload=new JSONObject(new String(body,StandardCharsets.UTF_8));}
            catch(Exception e){reply(out,400,null,null);return;}
            if(closed)return;
            if(testing){
                if(!DirectConfig.equal(config.tokens[slot],payload.optString("token",""))){reply(out,403,null,null);return;}
                boolean accepted=testScene.accept(payload,config);if(accepted)signal();reply(out,accepted?200:400,null,null);
            }else {
                boolean accepted;
                synchronized(engine){
                    accepted=engine.ingest(slot,payload);
                    if(accepted&&soundLibrary!=null){
                        ArenaState state=engine.snapshot();int mvp=engine.mvpSlot();
                        if(mvp>=0&&!soundLibrary.present(mvp==0?"mvp_primary":"mvp_secondary"))mvp=-1;
                        String event=soundEvents.next(state,mvp);
                        if(event!=null&&setupKey.isEmpty())audioEvent.accept(event);
                    }
                }
                if(accepted)signal();reply(out,accepted?200:403,null,null);
            }
        }catch(IOException|RuntimeException ignored){}finally{active.remove(c);}
    }
    private void serveSound(Socket sock,InputStream in,OutputStream out,String[] req,Map<String,String> headers)throws IOException{
        String key=setupKey;
        String[] path=req[1].split("/",-1);
        SoundLibrary lib=soundLibrary;
        if(lib==null||key.isEmpty()||path.length<4||!DirectConfig.equal(key,path[2])||!path[3].equals("sound")){
            reply(out,404,null,null);return;
        }
        if(req[0].equals("GET")){
            if(path.length==4){reply(out,200,"text/html; charset=utf-8",SoundStudio.page());return;}
            if(path.length==5&&path[4].equals("inventory")){reply(out,200,"application/json",lib.inventory());return;}
        }
        if(!req[0].equals("POST")||path.length<5||!"1".equals(headers.get("x-powerarena-local"))){
            reply(out,403,null,null);return;
        }
        String size=headers.get("content-length");
        if(size==null||!size.matches("[0-9]{1,8}")){reply(out,400,null,null);return;}
        int len=Integer.parseInt(size);
        String action=path[4];
        int limit=action.equals("pack")?SoundLibrary.PACK_LIMIT:action.equals("upload")?SoundLibrary.FILE_LIMIT:0;
        if(len>limit){reply(out,413,null,null);return;}
        if("100-continue".equalsIgnoreCase(headers.get("expect"))){out.write("HTTP/1.1 100 Continue\r\n\r\n".getBytes(StandardCharsets.US_ASCII));out.flush();}
        sock.setSoTimeout(3000);long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
        byte[] body=new byte[len];
        for(int offset=0;offset<len;){
            if(System.nanoTime()>until)throw new IOException("deadline");
            int n=in.read(body,offset,len-offset);if(n<0)throw new EOFException();offset+=n;
        }
        if(closed||!DirectConfig.equal(key,setupKey)){reply(out,403,null,null);return;}
        try{
            if(action.equals("pack")&&path.length==5)lib.importPack(new ByteArrayInputStream(body));
            else if(action.equals("upload")&&path.length==7)lib.upload(path[5],path[6],body);
            else if(action.equals("remove")&&path.length==6)lib.remove(path[5]);
            else if(action.equals("preview")&&path.length==6&&lib.present(path[5]))previewEvent.accept(path[5]);
            else{reply(out,400,"text/plain","Unknown audio action or missing sound");return;}
            reply(out,200,"text/plain","OK");
        }catch(IOException e){reply(out,400,"text/plain","Invalid audio, pack or storage error");}
    }
    private static void reply(OutputStream out,int code,String type,String body)throws IOException{
        String reason=code==200?"OK":code==400?"Bad Request":code==403?"Forbidden":code==413?"Payload Too Large":"Not Found";
        byte[] data=body==null?new byte[0]:body.getBytes(StandardCharsets.UTF_8);
        String headers="HTTP/1.1 "+code+" "+reason+"\r\nContent-Length: "+data.length+"\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\n";
        if(type!=null)headers+="Content-Type: "+type+"\r\n";
        if("application/octet-stream".equals(type))headers+="Content-Disposition: attachment; filename=\"gamestate_integration_powerarena.cfg\"\r\n";
        out.write((headers+"\r\n").getBytes(StandardCharsets.US_ASCII));out.write(data);out.flush();
    }
    static String lanIp(){
        try{
            List<NetworkInterface> nets=Collections.list(NetworkInterface.getNetworkInterfaces());
            Collections.sort(nets,(a,b)->Integer.compare(priority(a.getName()),priority(b.getName())));
            for(NetworkInterface net:nets){
                if(!net.isUp()||net.isLoopback()||net.isVirtual())continue;
                for(InetAddress addr:Collections.list(net.getInetAddresses()))
                    if(addr instanceof Inet4Address&&addr.isSiteLocalAddress())return addr.getHostAddress();
            }
        }catch(Exception ignored){}
        return "";
    }
    private static int priority(String s){return s.startsWith("eth")?0:s.startsWith("wlan")?1:2;}
}

