package io.openemu.mobile;

import java.util.ArrayList;
import java.util.Locale;

/** Orientation-specific normalized layout; no Android dependencies. */
final class GameLayout {
    static final int DISPLAY=0, TOUCH_DISPLAY=-1, DPAD=-2;
    static final class Element {
        final int id; final String label; final float ratio;
        float x,y,size; // center in viewport fractions; size relative to max fit or short edge
        Element(int id,String label,float ratio,float x,float y,float size){
            this.id=id;this.label=label;this.ratio=ratio;this.x=x;this.y=y;this.size=size;
        }
        boolean display(){return id==DISPLAY||id==TOUCH_DISPLAY;}
    }
    static final class Box {
        final float left,top,w,h;
        Box(float left,float top,float w,float h){this.left=left;this.top=top;this.w=w;this.h=h;}
        float cx(){return left+w/2;} float cy(){return top+h/2;}
        boolean has(float x,float y){return x>=left&&x<=left+w&&y>=top&&y<=top+h;}
    }
    final ArrayList<Element> elements=new ArrayList<>();
    final ConsoleSystem system;
    final boolean landscape;
    private GameLayout(ConsoleSystem s,boolean landscape){system=s;this.landscape=landscape;}
    private void add(int id,String label,float ratio,float x,float y,float size){elements.add(new Element(id,label,ratio,x,y,size));}
    static GameLayout defaults(ConsoleSystem s,boolean land,PlayerProfile p){
        GameLayout l=new GameLayout(s,land);
        boolean ds=s==ConsoleSystem.NINTENDO_DS;
        boolean four=ds||s==ConsoleSystem.SNES;
        boolean shoulders=four||s==ConsoleSystem.GAME_BOY_ADVANCE;
        float ratio=ds?4f/3:s==ConsoleSystem.GAME_BOY_ADVANCE?1.5f:(s==ConsoleSystem.GAME_BOY||s==ConsoleSystem.GAME_BOY_COLOR)?160f/144:256f/240;
        if(ds){
            if(land){l.add(DISPLAY,"Top screen",ratio,.30f,.38f,.90f);l.add(TOUCH_DISPLAY,"Touch screen",ratio,.70f,.38f,.90f);}
            else{l.add(DISPLAY,"Top screen",ratio,.5f,.19f,.96f);l.add(TOUCH_DISPLAY,"Touch screen",ratio,.5f,.55f,.96f);}
        }else l.add(DISPLAY,"Game screen",ratio,.5f,land?.5f:.33f,1f);
        float y=land?(ds?.84f:.73f):ds?.87f:.77f;
        float pad=land?.33f:ds?.25f:.31f;
        l.add(DPAD,"D-pad",1,ds&&land?.10f:.17f,y,pad);
        if(four){
            float cx=ds&&land?.94f:.80f;
            float left=ds&&land?.82f:.68f,right=ds&&land?.99f:.92f;
            l.add(1024,"X",1,cx,y-(land?.16f:.055f),.105f);
            l.add(2048,"Y",1,left,y,.105f);
            l.add(1,"A",1,right,y,.105f);
            l.add(2,"B",1,cx,y+(land?.16f:.055f),.105f);
        }else{
            l.add(2,"B",1,.72f,y+.025f,.17f);
            l.add(1,"A",1,.90f,y-(land?.11f:.035f),.17f);
        }
        if(shoulders){
            float sy=land?(ds?.08f:.20f):ds?.78f:.59f;
            float sx=ds&&land?.06f:.16f,sz=ds&&land?.14f:.20f;
            l.add(256,"L",2.4f,sx,sy,sz);l.add(512,"R",2.4f,1-sx,sy,sz);
        }
        l.add(4,"SELECT",2.5f,.40f,.955f,.18f);
        l.add(8,"START",2.5f,.60f,.955f,.18f);
        for(Element e:l.elements)if(!e.display()){
            if(p.leftHanded)e.x=1-e.x;
            e.size*=p.size/100f;
        }
        return l;
    }
    Element find(int id){for(Element e:elements)if(e.id==id)return e;return null;}
    static float clamp(float x,float low,float high){return Math.max(low,Math.min(high,x));}
    Box box(Element e,float width,float height){
        width=Math.max(1,width);height=Math.max(1,height);
        float maxW=Math.min(width,height*e.ratio);
        // Dual screens default to fitting in half the viewport, but can be enlarged to full size.
        float w=e.display()?maxW*clamp(e.size,.15f,1):Math.min(maxW,Math.min(width,height)*clamp(e.size,.07f,.65f));
        float h=w/e.ratio;
        float cx=clamp(e.x*width,w/2,width-w/2),cy=clamp(e.y*height,h/2,height-h/2);
        return new Box(cx-w/2,cy-h/2,w,h);
    }
    void move(Element e,float x,float y,float width,float height){
        e.x=clamp(x/Math.max(1,width),0,1);e.y=clamp(y/Math.max(1,height),0,1);
        Box b=box(e,width,height);e.x=b.cx()/Math.max(1,width);e.y=b.cy()/Math.max(1,height);
    }
    void resize(Element e,float multiplier,float width,float height){
        e.size=clamp(e.size*multiplier,e.display()?.15f:.07f,e.display()?1f:.65f);
        move(e,e.x*width,e.y*height,width,height);
    }
    void fitDualDefaults(float w,float h){
        if(system!=ConsoleSystem.NINTENDO_DS)return;
        float max=Math.min(w,h*4f/3);
        float fit=landscape?Math.min(w*.38f,h*.70f*4f/3):Math.min(w*.98f,h*.34f*4f/3);
        for(Element e:elements)if(e.display())e.size=clamp(fit/Math.max(1,max),.15f,1);
    }
    Element controlAt(float x,float y,float w,float h){
        Element best=null;float score=Float.MAX_VALUE;
        for(Element e:elements)if(!e.display()){
            Box b=box(e,w,h);
            if(b.has(x,y)){
                float dx=(x-b.cx())/b.w,dy=(y-b.cy())/b.h,d=dx*dx+dy*dy;
                if(d<score){score=d;best=e;}
            }
        }
        return best;
    }
    int input(float x,float y,float w,float h){
        Element e=controlAt(x,y,w,h);if(e==null)return 0;
        if(e.id!=DPAD)return e.id;
        Box b=box(e,w,h);
        float dx=(x-b.cx())/b.w,dy=(y-b.cy())/b.h,ax=Math.abs(dx),ay=Math.abs(dy);
        int mask=0;
        if(ax>.10f&&ax>=ay*.72f)mask|=dx<0?32:16;
        if(ay>.10f&&ay>=ax*.72f)mask|=dy<0?64:128;
        return mask;
    }
    String encode(){
        StringBuilder s=new StringBuilder("1");
        for(Element e:elements)s.append(String.format(Locale.ROOT,";%d,%.6f,%.6f,%.6f",e.id,e.x,e.y,e.size));
        return s.toString();
    }
    static GameLayout decode(ConsoleSystem system,boolean land,PlayerProfile profile,String data,float w,float h){
        GameLayout l=defaults(system,land,profile);l.fitDualDefaults(w,h);
        if(data==null||data.length()>2048)return l;
        try{
            String[] rows=data.split(";");
            if(!rows[0].equals("1")||rows.length!=l.elements.size()+1)throw new IllegalArgumentException();
            java.util.HashSet<Integer> seen=new java.util.HashSet<>();
            for(int i=1;i<rows.length;i++){
                String[] r=rows[i].split(",");if(r.length!=4)throw new IllegalArgumentException();
                Element e=l.find(Integer.parseInt(r[0]));if(e==null||!seen.add(e.id))throw new IllegalArgumentException();
                float x=Float.parseFloat(r[1]),y=Float.parseFloat(r[2]),size=Float.parseFloat(r[3]);
                if(Float.isNaN(x)||Float.isNaN(y)||Float.isNaN(size)||Float.isInfinite(x)||Float.isInfinite(y)||Float.isInfinite(size))throw new IllegalArgumentException();
                e.x=clamp(x,0,1);e.y=clamp(y,0,1);e.size=clamp(size,e.display()?.15f:.07f,e.display()?1:.65f);
            }
            return l;
        }catch(RuntimeException invalid){GameLayout reset=defaults(system,land,profile);reset.fitDualDefaults(w,h);return reset;}
    }
}
