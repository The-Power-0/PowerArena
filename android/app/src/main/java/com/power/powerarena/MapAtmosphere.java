package com.power.powerarena;
import android.graphics.*;
import java.util.Random;
import android.os.SystemClock;

/** Cached, original abstract landscape illustration. One small bitmap per active theme.
 * No map layouts, screenshots, game assets, positions or third-party downloads. */
final class MapAtmosphere {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path path=new Path();
    
    private final RectF tmp=new RectF();
    private MapTheme theme=MapTheme.ARENA;
    private Bitmap backdrop,previous;
    private long selectedAt;
    private Shader haze;
    void select(String map){
        MapTheme next=MapTheme.from(map);
        if(backdrop!=null&&next==theme)return;
        theme=next;previous=backdrop;selectedAt=SystemClock.uptimeMillis();
        // Do not recycle the prior bitmap while hardware display lists may still refer to it.
        backdrop=Bitmap.createBitmap(640,360,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(backdrop);
        paint.setShader(new LinearGradient(0,0,0,360,theme.top,theme.bottom,Shader.TileMode.CLAMP));
        c.drawRect(0,0,640,360,paint);paint.setShader(null);
        paint.setColor(alpha(theme.light,45));c.drawCircle(470,98,54,paint);
        Random r=new Random(917+theme.ordinal());
        switch(theme){
            case MIRAGE:case DUST: desert(c,r);break;
            case ANCIENT: jungle(c,r);break;
            case INFERNO: village(c,r);break;
            case ANUBIS: river(c,r);break;
            case NUKE:case CACHE: industrial(c,r);break;
            case VERTIGO: skyline(c,r);break;
            case OVERPASS: bridge(c,r);break;
            case TRAIN: rail(c,r);break;
            default: arena(c,r);
        }
        haze=new RadialGradient(0,0,430,new int[]{alpha(theme.light,75),alpha(theme.light,0)},null,Shader.TileMode.CLAMP);
    }
    private static int alpha(int color,int a){return color&0xffffff|a<<24;}
    private void fill(Canvas c,int color,float l,float t,float r,float b){paint.setColor(color);c.drawRect(l,t,r,b,paint);}
    private void poly(Canvas c,int color,float... xy){path.reset();path.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);path.close();paint.setColor(color);c.drawPath(path,paint);}
    private void desert(Canvas c,Random r){
        for(int layer=0;layer<3;layer++){float y=210+layer*35;path.reset();path.moveTo(0,360);path.lineTo(0,y);
            for(int x=0;x<=640;x+=40)path.lineTo(x,y+(float)Math.sin(x*.015+layer*2)*19+r.nextInt(11));path.lineTo(640,360);path.close();paint.setColor(alpha(theme.bottom,130+layer*32));c.drawPath(path,paint);}
        for(int i=0;i<7;i++){int x=i*101-12,h=35+r.nextInt(60);fill(c,0xa5221d29,x,216-h,x+65,250);
            fill(c,alpha(theme.light,50),x+7,221-h,x+58,223-h);
            for(int j=0;j<2;j++){paint.setColor(0xc2181722);tmp.set(x+12+j*24,223-h,x+28+j*24,247-h);c.drawRoundRect(tmp,8,8,paint);}}
    }
    private void jungle(Canvas c,Random r){
        for(int layer=0;layer<3;layer++)for(int i=0;i<16;i++){
            int x=r.nextInt(680)-20,y=120+layer*33+r.nextInt(90),w=13+layer*6;
            fill(c,alpha(0x071b18,100+layer*42),x,y,x+w,360);
            paint.setColor(alpha(theme.light,27+layer*8));c.drawOval(x-35,y-45,x+55,y+25,paint);
        }
        for(int j=0;j<25;j++){float x=r.nextInt(640),y=245+r.nextInt(115);poly(c,0xb308251d,x,y,x-24,y-35,x+4,y-15,x+25,y-46,x+9,y+8);}
    }
    private void village(Canvas c,Random r){
        for(int i=0;i<10;i++){int x=i*70-15,h=65+r.nextInt(74),y=275-h;
            fill(c,0xbd36232b,x,y,x+68,300);poly(c,0xd36c382c,x-6,y,x+35,y-37,x+74,y);
            for(int k=0;k<3;k++)fill(c,alpha(theme.light,65+r.nextInt(65)),x+9+k*18,y+20,x+18+k*18,y+32);}
    }
    private void river(Canvas c,Random r){
        poly(c,0xb5336c68,0,260,640,245,640,360,0,360);
        for(int i=0;i<9;i++){int x=i*78;fill(c,0xaa342b2b,x,142,x+22,272);fill(c,0xba473c35,x-5,138,x+27,147);}
        for(int i=0;i<27;i++){int x=r.nextInt(640),y=285+r.nextInt(70);fill(c,alpha(theme.light,40),x,y,x+12+r.nextInt(35),y+1);}
    }
    private void industrial(Canvas c,Random r){
        for(int j=0;j<6;j++){int x=j*115,h=55+r.nextInt(76);fill(c,0xbf15232d,x,280-h,x+100,315);
            fill(c,alpha(theme.light,70),x+4,284-h,x+96,287-h);for(int k=0;k<4;k++)fill(c,0x8c698d9d,x+12+k*20,295-h,x+22+k*20,302-h);}
        for(int i=0;i<3;i++){int x=180+i*150;poly(c,0xbf223644,x-35,285,x-18,195,x-23,95,x+23,95,x+18,195,x+35,285);}
    }
    private void skyline(Canvas c,Random r){
        for(int i=0;i<17;i++){int x=i*40,h=45+r.nextInt(130),y=290-h;fill(c,0xc0182339,x,y,x+37,360);
            for(int j=0;j<4;j++)fill(c,alpha(theme.light,50),x+5,y+14+j*19,x+31,y+17+j*19);}
    }
    private void bridge(Canvas c,Random r){
        fill(c,0xca192b32,0,170,640,192);for(int i=0;i<5;i++){int x=40+i*135;fill(c,0xca192b32,x,188,x+19,360);}
        for(int i=0;i<7;i++)poly(c,0x9a142a2b,i*110,310,i*110+32,190,i*110+64,310);
    }
    private void rail(Canvas c,Random r){
        for(int i=0;i<6;i++){int x=5+i*103;fill(c,0xc02c2833,x,205,x+94,281);fill(c,alpha(theme.light,65),x+10,213,x+84,218);}
        for(int i=0;i<7;i++)poly(c,0xa0403942,300+i*15,280,306+i*15,280,40+i*95,360,25+i*95,360);
    }
    private void arena(Canvas c,Random r){
        for(int i=0;i<8;i++){int x=i*94;poly(c,0x3820233e,x,0,x+32,0,360,360,330,360);}
    }
    void draw(Canvas c,float time,boolean lowPower){
        if(backdrop==null)select("");
        paint.setShader(null);paint.setColor(Color.WHITE);
        float f=CinematicMotion.enter((SystemClock.uptimeMillis()-selectedAt)/1000f,1.2f);
        float dx=lowPower?0:CinematicMotion.wave(time,37,0)*12,dy=lowPower?0:CinematicMotion.wave(time,51,.25f)*7;
        tmp.set(-24+dx,-16+dy,1304+dx,736+dy);
        if(previous!=null&&f<1&&!lowPower){
            paint.setAlpha(255);c.drawBitmap(previous,null,tmp,paint);
            paint.setAlpha((int)(255*f));
        }else {previous=null;paint.setAlpha(255);}
        c.drawBitmap(backdrop,null,tmp,paint);paint.setAlpha(255);
        if(!lowPower){
            // Very slow drifting light, independent of game clocks.
            c.save();c.translate(640+(float)Math.sin(time*.13)*420,230+(float)Math.cos(time*.09)*90);
            paint.setShader(haze);c.drawRect(-430,-430,430,430,paint);paint.setShader(null);c.restore();
        }
        paint.setColor(0x44060b15);c.drawRect(0,0,1280,720,paint);
    }
}
