package io.openemu.mobile;
public final class SeparatedRetroLayoutSmoke{
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    static void verify(GameLayout l,PlayerZones z,PlayerProfile p,boolean custom){
        for(GameLayout.Element e:l.elements){
            PspSeparatedLayout.Rect r=SeparatedRetroLayout.project(l,e,z,p,false,custom);
            check(r.left>=-.01f&&r.top>=-.01f&&r.right<=z.width+.01f&&r.bottom<=z.height+.01f,"bounds");
            check(Math.abs(r.width()/r.height()-e.ratio)<.001f,"aspect");
            if(e.display())check(SeparatedRetroLayout.input(l,z,p,custom,r.cx(),r.cy(),6)==0,"display touch excluded");
            for(GameLayout.Element other:l.elements)if(e!=other&&(e.display()||other.display())){
                PspSeparatedLayout.Rect b=SeparatedRetroLayout.project(l,other,z,p,false,custom);
                check(!r.overlaps(b),"video overlap "+l.system+" "+e.label+"/"+other.label);
            }
            if(!e.display()){
                boolean onLeft=PlayerZones.leftControl(e.id)!=p.leftHanded;
                check(onLeft?r.right<=z.rail+.01f:r.left>=z.width-z.rail-.01f,"control side");
                if(!custom&&e.id!=GameLayout.DPAD)check(SeparatedRetroLayout.input(l,z,p,false,r.cx(),r.cy(),6)==e.id,"button center "+l.system+" "+e.label);
            }
        }
    }
    public static void main(String[] args){
        for(ConsoleSystem system:ConsoleSystem.values())for(int[] dim:new int[][]{{320,480},{360,800},{640,360},{800,360},{920,280},{1024,768},{2400,1080}})
        for(boolean handed:new boolean[]{false,true})for(int size:new int[]{80,100,125}){
            PlayerProfile p=new PlayerProfile(0,size,100,0,handed,false,false,false);
            PlayerZones z=new PlayerZones(dim[0],dim[1],56);
            GameLayout l=GameLayout.decode(system,dim[0]>dim[1],p,null,dim[0],dim[1]);
            verify(l,z,p,false);
            SeparatedRetroLayout.seed(l,z,p);verify(l,z,p,true);
            for(GameLayout.Element e:l.elements){e.x=.5f;e.y=.5f;e.size=1;}
            verify(l,z,p,true);
            PspSeparatedLayout.Rect video=SeparatedRetroLayout.project(l,l.find(GameLayout.DISPLAY),z,p,true,false);
            check(video.width()>0,"hidden video");
        }
        System.out.println("Six retro systems: separate display, controls, DS touch, custom projection and handedness passed");
    }
}
