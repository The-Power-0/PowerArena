package com.power.powerarena;

import android.graphics.*;

/** Reusable vector geometry, two flowing light bands and continuous perimeter motion.
 * The background moves independently of score and never encodes game timing. */
final class CinematicLighting {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ribbon=new Path(),edge=new Path(),segment=new Path();
    private final PathMeasure perimeter=new PathMeasure();
    private final RectF frame=new RectF(18,18,1262,702);
    private final Shader vignette=new RadialGradient(640,350,760,
        new int[]{0x00060810,0x18060810,0xa0060810},new float[]{0,.55f,1},Shader.TileMode.CLAMP);
    private final Shader blue=new LinearGradient(0,0,1280,720,
        new int[]{0x0066b9ff,0x3866b9ff,0x0066b9ff},null,Shader.TileMode.CLAMP);
    private final Shader gold=new LinearGradient(1280,0,0,720,
        new int[]{0x00ffae55,0x36ffae55,0x00ffae55},null,Shader.TileMode.CLAMP);
    CinematicLighting(){
        edge.addRoundRect(frame,28,28,Path.Direction.CW);
        perimeter.setPath(edge,true);
    }
    private static int alpha(int color,int a){return color&0xffffff|Math.max(0,Math.min(255,a))<<24;}
    void draw(Canvas c,float time,int accent,boolean lowPower,int intensity,float energy,float age){
        p.setShader(null);p.setStyle(Paint.Style.FILL);
        float event=CinematicMotion.pulse(age,2.8f)*energy;
        int layers=lowPower?1:intensity==2?3:2;
        for(int i=0;i<layers;i++){
            float wobble=CinematicMotion.wave(time,17+i*7,i*.23f)*55;
            float y=145+i*135;
            ribbon.reset();ribbon.moveTo(-170,y+120);
            ribbon.cubicTo(270,y-165+wobble,755,y+150-wobble,1460,y-80);
            ribbon.lineTo(1460,y-28);
            ribbon.cubicTo(755,y+210-wobble,270,y-88+wobble,-170,y+155);
            ribbon.close();
            p.setColor(Color.WHITE);p.setShader(i%2==0?blue:gold);p.setAlpha(145+(int)(55*event));
            c.drawPath(ribbon,p);p.setShader(null);p.setAlpha(255);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.2f);
            p.setColor(alpha(accent,20+(int)(55*event)));c.drawPath(ribbon,p);p.setStyle(Paint.Style.FILL);
        }
        p.setColor(Color.WHITE);p.setShader(vignette);c.drawRect(0,0,1280,720,p);p.setShader(null);
        p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(1.5f);p.setColor(alpha(accent,56));c.drawPath(edge,p);
        float length=perimeter.getLength();
        float travel=CinematicMotion.cycle(time,14)*length;
        int count=lowPower?1:2;
        for(int i=0;i<count;i++){
            float start=(travel+i*length*.5f)%length;
            float span=length*(.10f+.035f*event);
            segment.reset();
            perimeter.getSegment(start,Math.min(length,start+span),segment,true);
            if(start+span>length)perimeter.getSegment(0,start+span-length,segment,true);
            // Layered glow without a large blurred surface or off-screen buffer.
            if(!lowPower){p.setStrokeWidth(13);p.setColor(alpha(accent,18+(int)(40*event)));c.drawPath(segment,p);}
            p.setStrokeWidth(5);p.setColor(alpha(accent,78+(int)(85*event)));c.drawPath(segment,p);
            p.setStrokeWidth(2);p.setColor(alpha(accent,148+(int)(75*event)));c.drawPath(segment,p);
        }
        p.setStyle(Paint.Style.FILL);p.setStrokeCap(Paint.Cap.BUTT);
    }
}
