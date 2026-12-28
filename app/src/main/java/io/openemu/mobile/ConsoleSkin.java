package io.openemu.mobile;

/** Coordinates are in design units; the renderer preserves the aspect ratio. */
final class ConsoleSkin {
    static final class Control {
        final String label; final int bit; final float x,y,w,h; final boolean round; final int color;
        Control(String label,int bit,float x,float y,float w,float h,boolean round,int color){
            this.label=label;this.bit=bit;this.x=x;this.y=y;this.w=w;this.h=h;this.round=round;this.color=color;
        }
    }
    final String name; final float w,h; final int shell,edge,ink,bezel,display;
    final float[] screen,second,dpad;
    final Control[] controls;
    ConsoleSkin(String name,float w,float h,int shell,int edge,int ink,int bezel,int display,float[] screen,float[] second,float[] dpad,Control... controls){
        this.name=name;this.w=w;this.h=h;this.shell=shell;this.edge=edge;this.ink=ink;this.bezel=bezel;this.display=display;this.screen=screen;this.second=second;this.dpad=dpad;this.controls=controls;
    }
    static Control c(String s,int b,float x,float y,float w,float h,boolean round,int color){return new Control(s,b,x,y,w,h,round,color);}
    static float[] r(float x,float y,float w,float h){return new float[]{x,y,w,h};}
    private static final int DARK=0xff30323b, RED=0xffa52f59, GRAY=0xff777982, LIGHT=0xffe6e4df;
    static ConsoleSkin of(ConsoleSystem s){
        switch(s){
            case GAME_BOY_COLOR:
                return new ConsoleSkin("COLOR",320,510,0xff7963b5,0xff55458a,0xfff1eafa,0xff27232e,0xffc7d1c1,r(62,65,196,176),null,r(29,298,114,114),
                    c("B",2,173,354,51,51,true,DARK),c("A",1,234,319,51,51,true,DARK),c("SELECT",4,96,435,58,18,true,GRAY),c("START",8,166,435,58,18,true,GRAY));
            case GAME_BOY_ADVANCE:
                return new ConsoleSkin("ADVANCE",420,260,0xff575a9b,0xff383c78,0xffeeeeff,0xff242530,0xffbac7b8,r(113,44,194,129),null,r(13,91,92,92),
                    c("L",256,18,8,90,25,true,GRAY),c("R",512,312,8,90,25,true,GRAY),c("B",2,320,139,41,41,true,LIGHT),c("A",1,367,110,41,41,true,LIGHT),c("SELECT",4,143,214,58,15,true,GRAY),c("START",8,218,214,58,15,true,GRAY));
            case NINTENDO_DS:
                return new ConsoleSkin("DUAL SCREEN",320,540,0xffccd1d9,0xff9aa2b0,0xff424a58,0xff353942,0xffcbd4db,r(55,30,210,157.5f),r(55,220,210,157.5f),r(12,397,94,94),
                    c("L",256,8,192,42,18,true,GRAY),c("R",512,270,192,42,18,true,GRAY),c("X",1024,247,390,32,32,true,DARK),c("Y",2048,211,426,32,32,true,DARK),c("A",1,283,426,32,32,true,DARK),c("B",2,247,462,32,32,true,DARK),c("SELECT",4,118,496,45,14,true,GRAY),c("START",8,174,496,45,14,true,GRAY));
            case NES:
                return new ConsoleSkin("8-BIT",360,410,0xffd0cfc7,0xff96958c,0xff383a3f,0xff34343b,0xffacb9aa,r(35,25,290,217.5f),null,r(17,269,106,106),
                    c("B",2,236,300,49,49,true,0xffba4545),c("A",1,296,300,49,49,true,0xffba4545),c("SELECT",4,130,350,48,13,true,DARK),c("START",8,183,350,48,13,true,DARK));
            case SNES:
                return new ConsoleSkin("16-BIT",360,430,0xffd0d1d8,0xffa3a4b0,0xff3d414c,0xff3e414d,0xffb7c8b7,r(35,25,290,217.5f),null,r(16,282,105,105),
                    c("L",256,18,251,78,18,true,GRAY),c("R",512,264,251,78,18,true,GRAY),c("X",1024,284,273,36,36,true,0xff7562b0),c("Y",2048,243,314,36,36,true,0xff7562b0),c("A",1,325,314,30,36,true,0xff9a87ca),c("B",2,284,355,36,36,true,0xff9a87ca),c("SELECT",4,130,385,48,13,true,DARK),c("START",8,184,385,48,13,true,DARK));
            case GAME_BOY: default:
                return new ConsoleSkin("DOT MATRIX",320,510,0xffd4d0c7,0xff9e9b96,0xff4d4a61,0xff494a59,0xffa7be78,r(59,64,202,181.8f),null,r(25,294,120,120),
                    c("B",2,174,355,55,55,true,RED),c("A",1,239,317,55,55,true,RED),c("SELECT",4,88,441,60,17,true,GRAY),c("START",8,163,441,60,17,true,GRAY));
        }
    }
    // Mobile layout: retain native LCD ratio but adapt shell height to available space.
    // Width is in normalized units, not device pixels; touch and drawing share geometry.
    static ConsoleSkin mobileGameBoy(float availableWidth,float availableHeight){
        return mobileHandheld(ConsoleSystem.GAME_BOY,availableWidth,availableHeight);
    }
    static ConsoleSkin mobileHandheld(ConsoleSystem system,float availableWidth,float availableHeight){
        ConsoleSkin base=of(system);
        if(availableWidth<=0||availableHeight<=0)return base;
        float h=Math.max(440,Math.min(700,320*availableHeight/availableWidth));
        float sw=Math.min(292,(h-180)/.9f),sh=sw*.9f;
        float screenBottom=14+sh;
        float controlTop=screenBottom+20,controlBottom=h-52;
        float band=controlBottom-controlTop;
        float dsize=Math.min(132,Math.max(92,band));
        float dy=controlTop+(band-dsize)/2;
        float button=Math.min(70,Math.max(58,band*.62f));
        float center=controlTop+band/2;
        float stagger=Math.min(18,Math.max(0,(band-button)/2));
        return new ConsoleSkin(base.name,320,h,base.shell,base.edge,base.ink,base.bezel,base.display,
            r((320-sw)/2,14,sw,sh),null,r(14,dy,dsize,dsize),
            c("B",2,163,center-button/2+stagger,button,button,true,base.controls[0].color),
            c("A",1,239,center-button/2-stagger,button,button,true,base.controls[1].color),
            c("SELECT",4,74,h-43,76,24,true,GRAY),
            c("START",8,166,h-43,76,24,true,GRAY));
    }
    static ConsoleSkin mobileAdvance(float width,float height){
        ConsoleSkin b=of(ConsoleSystem.GAME_BOY_ADVANCE);
        if(width<=0||height<=0)return b;
        if(width>height){
            float h=Math.max(210,Math.min(330,560*height/width));
            float sh=h-40,sw=Math.min(340,sh*1.5f);sh=sw/1.5f;
            float y=(h-sh)/2,ds=Math.min(92,h-90);
            return new ConsoleSkin(b.name,560,h,b.shell,b.edge,b.ink,b.bezel,b.display,
                r((560-sw)/2,y,sw,sh),null,r(10,(h-ds)/2,ds,ds),
                c("L",256,10,7,88,24,true,GRAY),c("R",512,462,7,88,24,true,GRAY),
                c("B",2,455,h/2+5,43,43,true,DARK),c("A",1,507,h/2-36,43,43,true,DARK),
                c("SELECT",4,12,h-37,88,25,true,GRAY),c("START",8,460,h-37,88,25,true,GRAY));
        }
        float h=Math.max(410,Math.min(680,320*height/width)),sh=292/1.5f;
        float top=14+sh+52,bottom=h-55,band=bottom-top;
        float dsize=Math.min(132,Math.max(80,band)),dy=top+(band-dsize)/2;
        float button=Math.min(66,Math.max(48,band*.62f)),center=top+band/2,stagger=Math.min(15,Math.max(0,(band-button)/2));
        return new ConsoleSkin(b.name,320,h,b.shell,b.edge,b.ink,b.bezel,b.display,
            r(14,14,292,sh),null,r(14,dy,dsize,dsize),
            c("L",256,14,14+sh+10,100,26,true,GRAY),c("R",512,206,14+sh+10,100,26,true,GRAY),
            c("B",2,166,center-button/2+stagger,button,button,true,DARK),c("A",1,242,center-button/2-stagger,button,button,true,DARK),
            c("SELECT",4,74,h-43,76,24,true,GRAY),c("START",8,166,h-43,76,24,true,GRAY));
    }
    static ConsoleSkin mobileDs(float width,float height){
        ConsoleSkin b=of(ConsoleSystem.NINTENDO_DS);
        if(width<=0||height<=0)return b;
        if(width>height){
            // Landscape: side-by-side LCDs, controls outside the touch surface.
            float h=Math.max(210,Math.min(330,720*height/width));
            float sw=Math.min(232,(h-20)/.75f),sh=sw*.75f;
            float y=(h-sh)/2,cy=h/2,ds=94;
            return new ConsoleSkin(b.name,720,h,b.shell,b.edge,b.ink,b.bezel,b.display,
                r(236-sw/2,y,sw,sh),r(484-sw/2,y,sw,sh),r(12,cy-ds/2,ds,ds),
                c("L",256,10,7,96,24,true,GRAY),c("R",512,614,7,96,24,true,GRAY),
                c("X",1024,648,cy-52,32,32,true,DARK),c("Y",2048,612,cy-16,32,32,true,DARK),
                c("A",1,684,cy-16,32,32,true,DARK),c("B",2,648,cy+20,32,32,true,DARK),
                c("SELECT",4,10,h-31,96,23,true,GRAY),c("START",8,614,h-31,96,23,true,GRAY));
        }
        float h=Math.max(560,Math.min(700,320*height/width));
        float sw=Math.min(292,(h-190)/1.5f),sh=sw*.75f,x=(320-sw)/2;
        float secondY=14+sh+12,controls=secondY+sh+12;
        float dsize=Math.min(100,h-controls-58),dy=controls+30;
        float by=dy+(dsize-32)/2;
        return new ConsoleSkin(b.name,320,h,b.shell,b.edge,b.ink,b.bezel,b.display,
            r(x,14,sw,sh),r(x,secondY,sw,sh),r(12,dy,dsize,dsize),
            c("L",256,12,controls,90,22,true,GRAY),c("R",512,218,controls,90,22,true,GRAY),
            c("X",1024,246,by-34,32,32,true,DARK),c("Y",2048,210,by,32,32,true,DARK),
            c("A",1,282,by,32,32,true,DARK),c("B",2,246,by+34,32,32,true,DARK),
            c("SELECT",4,105,h-27,50,18,true,GRAY),c("START",8,165,h-27,50,18,true,GRAY));
    }
    static ConsoleSkin mobileNes(float width,float height){
        ConsoleSkin b=of(ConsoleSystem.NES);
        if(width<=0||height<=0)return b;
        int red=0xffba4545;
        if(width>height){
            float h=Math.max(210,Math.min(340,560*height/width));
            float sw=Math.min(320,(h-20)*256/240),sh=sw*240/256;
            return new ConsoleSkin(b.name,560,h,b.shell,b.edge,b.ink,b.bezel,b.display,
                r((560-sw)/2,(h-sh)/2,sw,sh),null,r(14,(h-100)/2,100,100),
                c("B",2,442,h/2+6,44,44,true,red),c("A",1,500,h/2-32,44,44,true,red),
                c("SELECT",4,15,h-34,96,23,true,DARK),c("START",8,449,h-34,96,23,true,DARK));
        }
        float h=Math.max(460,Math.min(700,320*height/width));
        float sw=Math.min(292,(h-182)*256/240),sh=sw*240/256;
        float top=14+sh+18,bottom=h-52,band=bottom-top;
        float ds=Math.min(126,Math.max(92,band)),cy=top+band/2;
        return new ConsoleSkin(b.name,320,h,b.shell,b.edge,b.ink,b.bezel,b.display,
            r((320-sw)/2,14,sw,sh),null,r(14,cy-ds/2,ds,ds),
            c("B",2,164,cy-30,60,60,true,red),c("A",1,242,cy-30,60,60,true,red),
            c("SELECT",4,74,h-43,76,24,true,DARK),c("START",8,166,h-43,76,24,true,DARK));
    }
    static ConsoleSkin mobileSnes(float width,float height){
        ConsoleSkin b=of(ConsoleSystem.SNES);
        if(width<=0||height<=0)return b;
        int purple=0xff7562b0,lilac=0xff9a87ca;
        if(width>height){
            float h=Math.max(210,Math.min(340,600*height/width));
            float sw=Math.min(300,(h-20)*512/480),sh=sw*480/512,cy=h/2;
            return new ConsoleSkin(b.name,600,h,b.shell,b.edge,b.ink,b.bezel,b.display,
                r((600-sw)/2,(h-sh)/2,sw,sh),null,r(14,cy-50,100,100),
                c("L",256,12,7,100,24,true,GRAY),c("R",512,488,7,100,24,true,GRAY),
                c("X",1024,520,cy-58,38,38,true,purple),c("Y",2048,478,cy-16,38,38,true,purple),
                c("A",1,562,cy-16,36,38,true,lilac),c("B",2,520,cy+26,38,38,true,lilac),
                c("SELECT",4,12,h-31,100,23,true,DARK),c("START",8,488,h-31,100,23,true,DARK));
        }
        float h=Math.max(500,Math.min(700,320*height/width));
        float sw=Math.min(292,(h-222)*512/480),sh=sw*480/512;
        float top=14+sh+44,bottom=h-48,cy=(top+bottom)/2,ds=Math.min(112,bottom-top);
        return new ConsoleSkin(b.name,320,h,b.shell,b.edge,b.ink,b.bezel,b.display,
            r((320-sw)/2,14,sw,sh),null,r(14,cy-ds/2,ds,ds),
            c("L",256,14,14+sh+9,100,24,true,GRAY),c("R",512,206,14+sh+9,100,24,true,GRAY),
            c("X",1024,232,cy-56,36,36,true,purple),c("Y",2048,192,cy-16,36,36,true,purple),
            c("A",1,272,cy-16,36,36,true,lilac),c("B",2,232,cy+24,36,36,true,lilac),
            c("SELECT",4,74,h-40,76,23,true,DARK),c("START",8,166,h-40,76,23,true,DARK));
    }
    static ConsoleSkin mobile(ConsoleSystem system,float w,float h){
        switch(system){
            case GAME_BOY_ADVANCE:return mobileAdvance(w,h);
            case NINTENDO_DS:return mobileDs(w,h);
            case NES:return mobileNes(w,h);
            case SNES:return mobileSnes(w,h);
            default:return mobileHandheld(system,w,h);
        }
    }
    private static boolean intersects(float[] a,float[] b){
        return b!=null&&a[0]<b[0]+b[2]&&a[0]+a[2]>b[0]&&a[1]<b[1]+b[3]&&a[1]+a[3]>b[1];
    }
    private static float[] mirror(float[] a,float width,boolean mirror){
        return r(mirror?width-a[0]-a[2]:a[0],a[1],a[2],a[3]);
    }
    private static float[] resized(float[] a,float factor){
        float w=a[2]*factor,h=a[3]*factor;
        return r(a[0]+(a[2]-w)/2,a[1]+(a[3]-h)/2,w,h);
    }
    private boolean fits(float[] a,float[][] boxes,int index){
        if(a[0]<2||a[1]<2||a[0]+a[2]>w-2||a[1]+a[3]>h-2||intersects(a,screen)||intersects(a,second))return false;
        for(int i=0;i<boxes.length;i++)if(i!=index&&intersects(a,boxes[i]))return false;
        return true;
    }
    ConsoleSkin customized(PlayerProfile profile){
        int body=shell,border=edge,writing=ink,frame=bezel,buttonColor=0;
        switch(profile.theme){
            case PlayerProfile.GRAPHITE:body=0xff252b35;border=0xff121820;writing=0xffdce2ed;frame=0xff10151c;buttonColor=0xff485566;break;
            case PlayerProfile.OCEAN:body=0xff305777;border=0xff20394f;writing=0xffe6f4ff;frame=0xff152638;buttonColor=0xff315f89;break;
            case PlayerProfile.PEARL:body=0xffe9e9ee;border=0xffa8afbb;writing=0xff333c4c;frame=0xff454b58;buttonColor=0xff656e84;break;
        }
        float[][] boxes=new float[controls.length+1][];
        boxes[0]=mirror(dpad,w,profile.leftHanded);
        for(int i=0;i<controls.length;i++){Control c=controls[i];boxes[i+1]=mirror(r(c.x,c.y,c.w,c.h),w,profile.leftHanded);}
        float factor=profile.size/100f;
        for(int i=0;i<boxes.length;i++){
            float[] base=boxes[i],candidate=resized(base,factor);
            if(factor<=1||fits(candidate,boxes,i))boxes[i]=candidate;
            else{
                // Enlarge only as far as the available safe area allows.
                float lo=1,hi=factor;
                for(int step=0;step<12;step++){float mid=(lo+hi)/2;if(fits(resized(base,mid),boxes,i))lo=mid;else hi=mid;}
                boxes[i]=resized(base,lo);
            }
        }
        Control[] out=new Control[controls.length];
        for(int i=0;i<controls.length;i++){Control c=controls[i];float[] b=boxes[i+1];out[i]=new Control(c.label,c.bit,b[0],b[1],b[2],b[3],c.round,buttonColor==0?c.color:buttonColor);}
        return new ConsoleSkin(name,w,h,body,border,writing,frame,display,screen,second,boxes[0],out);
    }
    boolean onTouchScreen(float x,float y){
        return second!=null&&x>=second[0]&&x<second[0]+second[2]&&y>=second[1]&&y<second[1]+second[3];
    }
    int touchX(float x){return Math.max(0,Math.min(255,(int)((x-second[0])*256/second[2])));}
    int touchY(float y){return Math.max(0,Math.min(191,(int)((y-second[1])*192/second[3])));}
    int input(float x,float y){
        // No physical button can consume a touch on the lower LCD.
        if(onTouchScreen(x,y))return 0;
        float dx=(x-dpad[0])/dpad[2]-.5f,dy=(y-dpad[1])/dpad[3]-.5f;
        if(Math.abs(dx)<=.5f&&Math.abs(dy)<=.5f){
            int mask=0;float ax=Math.abs(dx),ay=Math.abs(dy);
            if(ax>.12f&&ax>=ay*.78f)mask|=dx<0?32:16;
            if(ay>.12f&&ay>=ax*.78f)mask|=dy<0?64:128;
            return mask;
        }
        // Visible button bounds win over a neighbor's expanded hit target.
        for(Control c:controls)if(x>=c.x&&x<=c.x+c.w&&y>=c.y&&y<=c.y+c.h)return c.bit;
        float best=Float.MAX_VALUE;int nearest=0;
        for(Control c:controls){
            float padX=Math.max(3,(42-c.w)/2),padY=Math.max(3,(42-c.h)/2);
            if(x>=c.x-padX&&x<=c.x+c.w+padX&&y>=c.y-padY&&y<=c.y+c.h+padY){
                float dx2=x-c.x-c.w/2,dy2=y-c.y-c.h/2,d=dx2*dx2+dy2*dy2;
                if(d<best){best=d;nearest=c.bit;}
            }
        }
        return nearest;
    }
}
