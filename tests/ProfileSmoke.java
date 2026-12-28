package io.openemu.mobile;

public final class ProfileSmoke {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static boolean overlaps(float[] a,float[] b){
        return b!=null&&a[0]<b[0]+b[2]&&a[0]+a[2]>b[0]&&a[1]<b[1]+b[3]&&a[1]+a[3]>b[1];
    }
    public static void main(String[] args){
        PlayerProfile invalid=new PlayerProfile(-1,500,0,99,true,true,true,true);
        check(invalid.theme==0&&invalid.size==125&&invalid.opacity==45&&invalid.filter==4,"bounds");
        check(invalid.mapController(1|1024|64)==(2|2048|64),"mapping");
        check(invalid.mapController(3|3072)==(3|3072),"combo");
        check(PlayerProfile.defaults().mapController(4095)==4095,"default mapping");
        check(PlayerProfile.defaults().blend(0xff123456,0xffabcdef)==0xff123456,"opaque color");
        check(new PlayerProfile(0,100,50,0,false,false,false,false).blend(0xff000000,0xffffffff)==0xff808080,"blend");
        for(ConsoleSystem system:ConsoleSystem.values())
        for(float[] dimensions:new float[][]{{320,440},{360,640},{412,800},{480,700},{600,700},{640,320},{800,360},{920,280}})
        for(boolean mirror:new boolean[]{false,true})
        for(int size:new int[]{80,100,125}){
            ConsoleSkin base=ConsoleSkin.mobile(system,dimensions[0],dimensions[1]);
            ConsoleSkin p=base.customized(new PlayerProfile(2,size,70,0,mirror,true,false,false));
            String id=system+" "+dimensions[0]+" "+dimensions[1]+" "+mirror+" "+size;
            check(p.screen==base.screen&&p.second==base.second,id+" display invariant");
            float center=base.dpad[0]+base.dpad[2]/2;
            check(Math.abs(p.dpad[0]+p.dpad[2]/2-(mirror?p.w-center:center))<.001,id+" dpad center");
            check(p.input(p.dpad[0]+p.dpad[2]/2,p.dpad[1]+p.dpad[3]*.1f)==64,id+" up");
            check(!overlaps(p.dpad,p.screen)&&!overlaps(p.dpad,p.second),id+" dpad LCD overlap");
            for(ConsoleSkin.Control k:p.controls){
                check(k.x>=0&&k.y>=0&&k.x+k.w<=p.w&&k.y+k.h<=p.h,id+" bounds "+k.label);
                check(p.input(k.x+k.w/2,k.y+k.h/2)==k.bit,id+" input "+k.label);
                check(!overlaps(ConsoleSkin.r(k.x,k.y,k.w,k.h),p.second)&&!overlaps(ConsoleSkin.r(k.x,k.y,k.w,k.h),p.screen),id+" LCD overlap");
            }
            if(p.second!=null){
                float x=p.second[0]+p.second[2]/2,y=p.second[1]+p.second[3]/2;
                check(p.input(x,y)==0&&p.touchX(x)==128&&p.touchY(y)==96,id+" DS stylus");
            }
        }
        System.out.println("Player profiles, layouts, opacity and controller mapping passed");
    }
}
