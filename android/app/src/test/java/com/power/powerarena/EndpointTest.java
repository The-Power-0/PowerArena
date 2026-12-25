package com.power.powerarena;
import org.junit.Test;
import static org.junit.Assert.*;
public class EndpointTest {
 @Test public void privateAddresses(){
   assertEquals("http://10.0.0.27:8787",Endpoint.normalize("10.0.0.27"));
   assertEquals("http://192.168.0.4:9000",Endpoint.normalize("http://192.168.0.4:9000/"));
   assertEquals("http://172.31.1.5:8787",Endpoint.normalize("172.31.1.5"));
 }
 @Test public void rejectUnsafe(){
   for(String s:new String[]{"https://10.0.0.1","8.8.8.8","example.com","127.0.0.1","172.32.0.1","10.0.0.1/path","10.0.0.1?x=1","http://u:p@10.0.0.1","10.0.0.255","10.0.0.1:0","10.0.0.1:65536"}){
     try{Endpoint.normalize(s);fail(s);}catch(IllegalArgumentException expected){}
   }
 }
}
