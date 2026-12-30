package io.openemu.mobile;

/** Pure layout projection. Legacy geometry is never applied to the new namespace.
 * Saved drafts may adjust controls within their side, but cannot occupy video. */
final class SeparatedRetroLayout {
    private SeparatedRetroLayout(){}
    private static boolean left(GameLayout.Element e,PlayerProfile p){return PlayerZones.leftControl(e.id)!=p.leftHanded;}
    static PspSeparatedLayout.Rect screenZone(GameLayout l,GameLayout.Element e,PlayerZones z,boolean hidden){
        PspSeparatedLayout.Rect area=hidden?z.fullCenter():z.center;
        if(l.system!=ConsoleSystem.NINTENDO_DS)return area;
        // Choose arrangement that maximizes equal-sized DS screens in the center.
        float gap=Math.min(z.gap,Math.min(area.width(),area.height())*.04f);
        float side=Math.min((area.width()-gap)/2,area.height()*e.ratio);
        float stack=Math.min(area.width(),(area.height()-gap)/2*e.ratio);
        boolean second=e.id==GameLayout.TOUCH_DISPLAY;
        if(side>=stack){
            float mid=area.cx();
            return second?PlayerZones.rect(mid+gap/2,area.top,area.right,area.bottom):PlayerZones.rect(area.left,area.top,mid-gap/2,area.bottom);
        }
        float mid=area.cy();
        return second?PlayerZones.rect(area.left,mid+gap/2,area.right,area.bottom):PlayerZones.rect(area.left,area.top,area.right,mid-gap/2);
    }
    static PspSeparatedLayout.Rect defaultRect(GameLayout l,GameLayout.Element e,PlayerZones z,PlayerProfile p,boolean hidden){
        if(e.display())return PlayerZones.fit(screenZone(l,e,z,hidden),e.ratio,Float.MAX_VALUE);
        PspSeparatedLayout.Rect side=z.side(left(e,p));
        float w=side.width(),h=side.height(),cx=side.cx(),top=side.top,scale=p.size/100f;
        boolean four=l.system==ConsoleSystem.NINTENDO_DS||l.system==ConsoleSystem.SNES;
        float x=cx,y=top+h*.52f,size;
        if(e.id==GameLayout.DPAD){size=Math.min(w*.90f,h*.38f)*scale;size=Math.min(size,Math.min(w,h*.42f));}
        else if(e.id==256||e.id==512){y=top+h*.09f;size=Math.min(w*.92f,h*.23f)*scale;size=Math.min(size,Math.min(w,h*.29f));}
        else if(e.id==4||e.id==8){y=top+h*.91f;size=Math.min(w*.92f,h*.23f)*scale;size=Math.min(size,Math.min(w,h*.29f));}
        else if(four){
            float offset=Math.min(w*.32f,h*.21f);
            float horizontal=e.id==2048?-offset:e.id==1?offset:0;
            x=cx+(p.leftHanded?-horizontal:horizontal);
            if(e.id==1024)y-=offset;else if(e.id==2)y+=offset;
            size=Math.min(offset*.98f*scale,offset*1.10f);
        }else{
            float offset=Math.min(w*.18f,h*.12f);
            x=cx+(e.id==1?offset:-offset)*(p.leftHanded?-1:1);
            y+=e.id==1?-h*.13f:h*.13f;
            size=Math.min(Math.min(w*.62f,h*.22f)*scale,Math.min(w*.64f,h*.24f));
        }
        return PlayerZones.constrain(side,e.ratio,size,x,y);
    }
    static PspSeparatedLayout.Rect project(GameLayout l,GameLayout.Element e,PlayerZones z,PlayerProfile p,boolean hidden,boolean custom){
        if(!custom||hidden&&e.display())return defaultRect(l,e,z,p,hidden);
        GameLayout.Box raw=l.box(e,z.width,z.height);
        if(e.display())return PlayerZones.fit(screenZone(l,e,z,hidden),e.ratio,raw.w);
        return PlayerZones.constrain(z.side(left(e,p)),e.ratio,raw.w,raw.cx(),raw.cy());
    }
    static void seed(GameLayout l,PlayerZones z,PlayerProfile p){
        for(GameLayout.Element e:l.elements){
            PspSeparatedLayout.Rect r=defaultRect(l,e,z,p,false);
            e.x=r.cx()/z.width;e.y=r.cy()/z.height;
            e.size=r.width()/(e.display()?Math.min(z.width,z.height*e.ratio):Math.min(z.width,z.height));
        }
    }
    static int input(GameLayout l,PlayerZones z,PlayerProfile p,boolean custom,float x,float y,float margin){
        if(x<0||y<0||x>=z.width||y>=z.height||Float.isNaN(x)||Float.isNaN(y))return 0;
        GameLayout.Element best=null;PspSeparatedLayout.Rect chosen=null;
        float distance=Float.MAX_VALUE,center=Float.MAX_VALUE;
        for(GameLayout.Element e:l.elements){
            PspSeparatedLayout.Rect r=project(l,e,z,p,false,custom);
            if(e.display()){
                if(x>=r.left&&x<=r.right&&y>=r.top&&y<=r.bottom)return 0;
                continue;
            }
            PspSeparatedLayout.Rect lane=z.side(left(e,p));
            if(x<lane.left||x>lane.right||y<lane.top||y>lane.bottom)continue;
            float dx=Math.max(0,Math.max(r.left-x,x-r.right)),dy=Math.max(0,Math.max(r.top-y,y-r.bottom));
            float dist=(float)Math.hypot(dx,dy),c=(x-r.cx())*(x-r.cx())+(y-r.cy())*(y-r.cy());
            if(dist>Math.min(margin,Math.min(r.width(),r.height())*.25f))continue;
            if(dist<distance||dist==distance&&c<center){best=e;chosen=r;distance=dist;center=c;}
        }
        if(best==null)return 0;if(best.id!=GameLayout.DPAD)return best.id;
        float dx=(x-chosen.cx())/chosen.width(),dy=(y-chosen.cy())/chosen.height(),ax=Math.abs(dx),ay=Math.abs(dy);
        int mask=0;if(ax>.10f&&ax>=ay*.72f)mask|=dx<0?32:16;if(ay>.10f&&ay>=ax*.72f)mask|=dy<0?64:128;
        return mask;
    }
}
