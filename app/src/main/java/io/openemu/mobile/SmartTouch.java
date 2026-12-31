package io.openemu.mobile;
import java.util.HashMap;

/** Stateful hit testing shared by touch players. One digital target per pointer. */
final class SmartTouch {
    static final int NONE=0, DPAD=-2, STICK=-3;
    static final class Target {
        final int id;
        final PspSeparatedLayout.Rect box;
        Target(int id,PspSeparatedLayout.Rect box){this.id=id;this.box=box;}
        float size(){return Math.min(box.width(),box.height());}
        float distance(float x,float y){
            if(id==STICK)return Math.max(0,(float)Math.hypot(x-box.cx(),y-box.cy())-box.width()/2);
            float dx=Math.max(0,Math.max(box.left-x,x-box.right));
            float dy=Math.max(0,Math.max(box.top-y,y-box.bottom));
            return (float)Math.hypot(dx,dy);
        }
        float center(float x,float y){return (float)Math.hypot(x-box.cx(),y-box.cy());}
    }
    private static final class Finger {
        final int lane;
        int target, directions;
        boolean floating;
        float originX,originY,contact;
        PspSeparatedLayout.Rect visual;
        Finger(int lane){this.lane=lane;}
    }
    private final HashMap<Integer,Finger> fingers=new HashMap<>();
    private static boolean inside(PspSeparatedLayout.Rect r,float x,float y){
        return x>=r.left&&x<r.right&&y>=r.top&&y<r.bottom;
    }
    private static int lane(PlayerZones z,float x,float y){
        if(Float.isNaN(x)||Float.isNaN(y)||x<0||y<0||x>=z.width||y>=z.height)return 0;
        if(x>=z.width-z.pause&&y<z.pause)return 0;
        return inside(z.left,x,y)?-1:inside(z.right,x,y)?1:0;
    }
    private static boolean belongs(Target t,PlayerZones z,int side){
        return lane(z,t.box.cx(),t.box.cy())==side;
    }
    static float acquire(Target t,float margin,float density){
        if(margin<=0)return 0;
        return Math.min(t.size()*.60f,margin+Math.min(8*density,t.size()*.25f));
    }
    static float retain(Target t,float margin,float density){
        if(margin<=0)return 0;
        return acquire(t,margin,density)+Math.min(8*density,t.size()*.30f);
    }
    // Conservative circular proxy from the contact ellipse's minor diameter.
    // Only face buttons receive assistance; system/shoulder/directional controls do not.
    static float contactRadius(float minor,float major,float density){
        if(Float.isNaN(minor)||Float.isInfinite(minor)||Float.isNaN(major)||Float.isInfinite(major)||minor<=0||major<minor||density<=0||Float.isNaN(density)||Float.isInfinite(density))return 0;
        return Math.min(6*density,minor*.25f);
    }
    private static boolean face(int id){return id==1||id==2||id==1024||id==2048;}
    private static float extra(Target t,float contact,float margin){
        return margin>0&&face(t.id)?Math.min(contact,t.size()*.20f):0;
    }
    private static Target assisted(Target[] targets,PlayerZones z,int side,float x,float y,float margin,float density,float contact){
        if(contact<=0||margin<=0)return null;
        Target best=null;float first=Float.MAX_VALUE,second=Float.MAX_VALUE;
        for(Target t:targets){
            if(!belongs(t,z,side)||!face(t.id))continue;
            float distance=t.distance(x,y);
            if(distance>acquire(t,margin,density)+extra(t,contact,margin))continue;
            if(distance<first){second=first;first=distance;best=t;}else second=Math.min(second,distance);
        }
        // Ambiguous near-misses remain neutral, not arbitrary double presses.
        return second-first>=2*density?best:null;
    }
    static float maximumReach(Target target,ControlTuning tuning,float density){
        float margin=tuning.hitDp*density;
        return retain(target,margin,density)+extra(target,tuning.thumbAssist?6*density:0,margin);
    }
    private static Target find(Target[] targets,int id){
        for(Target t:targets)if(t.id==id)return t;return null;
    }
    private static Target pick(Target[] targets,PlayerZones z,int side,float x,float y,float margin,float density,boolean stick,boolean pad){
        Target best=null;float dist=Float.MAX_VALUE,center=Float.MAX_VALUE;
        for(Target t:targets){
            if(!belongs(t,z,side)||(!stick&&t.id==STICK)||(!pad&&t.id==DPAD))continue;
            float d=t.distance(x,y),c=t.center(x,y);
            if(d>acquire(t,margin,density))continue;
            if(d<dist||(d==dist&&c<center)){best=t;dist=d;center=c;}
        }
        return best;
    }
    int begin(int pointer,Target[] targets,PlayerZones z,float x,float y,float margin,float density){return begin(pointer,targets,z,x,y,margin,density,ControlTuning.DEFAULT);}
    int begin(int pointer,Target[] targets,PlayerZones z,float x,float y,float margin,float density,ControlTuning tuning){
        return begin(pointer,targets,z,x,y,margin,density,tuning,0,0);
    }
    int begin(int pointer,Target[] targets,PlayerZones z,float x,float y,float margin,float density,ControlTuning tuning,float minor,float major){
        int side=lane(z,x,y);Finger finger=new Finger(side);fingers.put(pointer,finger);
        finger.contact=tuning.thumbAssist?contactRadius(minor,major,density):0;
        if(side==0)return NONE;
        Target best=pick(targets,z,side,x,y,margin,density,true,true);
        if(best==null)best=assisted(targets,z,side,x,y,margin,density,finger.contact);
        finger.target=best==null?NONE:best.id;
        if(best!=null&&(best.id==DPAD&&tuning.floatingDpad||best.id==STICK&&tuning.floatingStick)){
            for(Finger other:fingers.values())if(other!=finger&&other.target==best.id&&other.floating){finger.target=NONE;return NONE;}
            finger.floating=true;finger.originX=x;finger.originY=y;
            PspSeparatedLayout.Rect area=side<0?z.left:z.right;
            PspSeparatedLayout.Rect moved=PlayerZones.constrain(area,best.box.width()/best.box.height(),best.box.width(),x,y);
            // Avoid covering other controls; keep original visible base if the shifted one collides.
            for(Target other:targets)if(other!=best&&moved.overlaps(other.box)){moved=best.box;break;}
            for(Finger other:fingers.values())if(other!=finger&&other.visual!=null&&moved.overlaps(other.visual)){moved=best.box;break;}
            finger.visual=moved;
        }
        return finger.target;
    }
    int move(int pointer,Target[] targets,PlayerZones z,float x,float y,float margin,float density){return move(pointer,targets,z,x,y,margin,density,ControlTuning.DEFAULT);}
    int move(int pointer,Target[] targets,PlayerZones z,float x,float y,float margin,float density,ControlTuning tuning){
        Finger f=fingers.get(pointer);
        if(f==null||f.lane==0||f.target==STICK)return NONE;
        if(f.floating&&f.target==DPAD){
            if(lane(z,x,y)!=f.lane){f.directions=0;return NONE;}
            Target pad=find(targets,DPAD);if(pad==null)return NONE;
            f.directions=directions((x-f.originX)/pad.box.width(),(y-f.originY)/pad.box.height(),f.directions,tuning.dpadDead/100f);return f.directions;
        }
        if(lane(z,x,y)!=f.lane){f.target=NONE;f.directions=0;return NONE;}
        Target old=find(targets,f.target),candidate=pick(targets,z,f.lane,x,y,margin,density,false,!tuning.floatingDpad);
        float contact=tuning.thumbAssist?f.contact:0;
        Target selected=candidate;
        if(old!=null&&belongs(old,z,f.lane)&&old.distance(x,y)<=retain(old,margin,density)+extra(old,contact,margin)){
            selected=old;
            if(candidate!=null&&candidate.id!=old.id){
                float a=old.distance(x,y),b=candidate.distance(x,y);
                float hysteresis=margin>0?Math.min(4*density,old.size()*.15f):0;
                if((b==0&&a>0)||(a>0&&b+hysteresis<a)||
                   (a==0&&b==0&&candidate.center(x,y)+hysteresis<old.center(x,y)))selected=candidate;
            }
        }
        if(selected==null)selected=assisted(targets,z,f.lane,x,y,margin,density,contact);
        int id=selected==null?NONE:selected.id;
        if(id!=f.target)f.directions=0;
        f.target=id;
        if(id!=DPAD)return id;
        float dx=(x-selected.box.cx())/selected.box.width(),dy=(y-selected.box.cy())/selected.box.height();
        f.directions=directions(dx,dy,f.directions,tuning.dpadDead/100f);
        return f.directions;
    }
    static int directions(float dx,float dy,int prior){return directions(dx,dy,prior,.10f);}
    static int directions(float dx,float dy,int prior,float dead){
        float ax=Math.abs(dx),ay=Math.abs(dy);
        int horizontal=dx<0?32:16,vertical=dy<0?64:128,mask=0;
        boolean hadX=(prior&horizontal)!=0,hadY=(prior&vertical)!=0;
        if(ax>(hadX?dead*.65f:dead)&&ax>=ay*(hadX?.58f:.72f))mask|=horizontal;
        if(ay>(hadY?dead*.65f:dead)&&ay>=ax*(hadY?.58f:.72f))mask|=vertical;
        return mask;
    }
    PspSeparatedLayout.Rect visualBox(int id){for(Finger f:fingers.values())if(f.floating&&f.target==id)return f.visual;return null;}
    float originX(int pointer,float fallback){Finger f=fingers.get(pointer);return f!=null&&f.floating?f.originX:fallback;}
    float originY(int pointer,float fallback){Finger f=fingers.get(pointer);return f!=null&&f.floating?f.originY:fallback;}
    void release(int pointer){fingers.remove(pointer);}
    void clear(){fingers.clear();}
}
