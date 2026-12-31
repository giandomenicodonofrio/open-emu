package io.openemu.mobile;
public final class ControlTuningSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        check(ControlTuning.DEFAULT.encode().equals("100,6,75"),"default");
        check(ControlTuning.decode("130,-1,999").encode().equals("125,0,150"),"clamp");
        check(ControlTuning.decode("invalid").encode().equals("100,6,75"),"invalid");
        check(ControlTuning.valid("80,12,0")&&!ControlTuning.valid("79,12,0"),"validation");
        check(ControlTuning.geometry(ControlTuning.snapshot("1;0,.5,.5,1",new ControlTuning(125,12,150))).equals("1;0,.5,.5,1"),"geometry");
        check(ControlTuning.options(ControlTuning.snapshot("geom",new ControlTuning(125,12,150))).railPercent==125,"undo options");
        check(ControlTuning.margin(20,12,12)==3,"margin cap");
        for(int[] dim:new int[][]{{320,480},{640,360},{800,360},{920,280},{1024,768},{2400,1080}})
        for(int rail:new int[]{80,100,125}){
            PlayerZones z=new PlayerZones(dim[0],dim[1],56,rail);
            check(!z.center.overlaps(z.left)&&!z.center.overlaps(z.right),"zone separation");
            float fit=PlayerZones.resizedWidth(z.left,1,100,100,Math.min(z.width,z.height),.07f,.65f);
            float shrink=PlayerZones.resizedWidth(z.left,1,fit,.98f,Math.min(z.width,z.height),.07f,.65f);
            check(shrink<=fit&&Math.abs(shrink-fit*.98f)<.01f,"immediate shrink after fit");
            PspSeparatedLayout.Rect[] p=PspSeparatedLayout.calculate(dim[0],dim[1],56,false,rail);
            for(int i=1;i<p.length;i++){
                check(!p[0].overlaps(p[i]),"PSP video overlap");
                for(int j=1;j<i;j++)check(!p[i].overlaps(p[j]),"PSP controls overlap");
            }
            for(ConsoleSystem system:ConsoleSystem.values()){
                PlayerProfile profile=PlayerProfile.defaults();GameLayout l=GameLayout.decode(system,dim[0]>dim[1],profile,null,dim[0],dim[1]);
                SeparatedRetroLayoutSmoke.verify(l,z,profile,false);
            }
        }
        ControlFeedback f=new ControlFeedback();check(f.press(0,1,100,150),"press");check(f.visual(0,249)==1&&f.visual(0,250)==0,"duration");
        f.clear();f.press(0,1,100,0);check(f.visual(0,100)==0,"no persistence");
        System.out.println("Control tuning, snapshots, geometry and variable touch feedback passed");
    }
}
