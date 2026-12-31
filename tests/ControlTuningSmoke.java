package io.openemu.mobile;
public final class ControlTuningSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        check(ControlTuning.DEFAULT.encode().equals("100,6,75"),"default");
        ControlTuning dynamic=new ControlTuning(100,6,75,true,true,15);
        check(ControlTuning.valid(dynamic.encode())&&ControlTuning.decode(dynamic.encode()).floatingDpad&&ControlTuning.decode(dynamic.encode()).floatingStick,"floating roundtrip");
        check(dynamic.withRail(80).dpadDead==15&&dynamic.withRail(80).floatingStick,"rail preserves mode");
        check(!ControlTuning.valid("100,6,75,2,1,15"),"bad mode");
        check(!ControlTuning.decode("100,6,75").floatingDpad,"legacy fixed");
        ControlTuning thumb=new ControlTuning(100,6,75,true,true,15,1,true,true);
        check(ControlTuning.valid(thumb.encode())&&ControlTuning.decode(thumb.encode()).thumbAssist,"thumb roundtrip");
        check(thumb.withRail(80).thumbAssist&&ControlTuning.options(ControlTuning.snapshot("geom",thumb)).thumbAssist,"thumb survives rail and undo");
        check(!ControlTuning.decode("100,6,75,1,1,15,1,1").thumbAssist,"legacy haptics preserved");
        check(!ControlTuning.valid("100,6,75,1,1,15,1,1,2"),"invalid thumb flag");
        check(ControlTuning.decode("130,-1,999").encode().equals("125,0,150"),"clamp");
        check(ControlTuning.decode("invalid").encode().equals("100,6,75"),"invalid");
        check(ControlTuning.valid("50,12,0")&&!ControlTuning.valid("49,12,0"),"validation");
        check(ControlTuning.geometry(ControlTuning.snapshot("1;0,.5,.5,1",new ControlTuning(125,12,150))).equals("1;0,.5,.5,1"),"geometry");
        check(ControlTuning.options(ControlTuning.snapshot("geom",new ControlTuning(125,12,150))).railPercent==125,"undo options");
        check(ControlTuning.margin(20,12,12)==3,"margin cap");
        for(int[] dim:new int[][]{{320,480},{640,360},{800,360},{920,280},{1024,768},{2400,1080}})
        for(int rail:new int[]{50,65,80,100,125}){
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
        // Verify maximum screen growth on a normal landscape phone, all seven cores.
        for(float aspect:new float[]{160f/144,1.5f,256f/240,4f/3,480f/272}){
            for(boolean dual:new boolean[]{false,true}){
                PlayerZones old=new PlayerZones(800,360,56,100);
                int rail=PlayerZones.railForVideo(800,360,56,100,aspect,dual,Float.MAX_VALUE,candidate->true);
                PlayerZones next=new PlayerZones(800,360,56,rail);
                check(next.videoCapacity(aspect,dual)>=old.videoCapacity(aspect,dual)-.01f,"max never smaller");
                for(int p=ControlTuning.MIN_RAIL;p<=100;p++)check(next.videoCapacity(aspect,dual)+.02f>=new PlayerZones(800,360,56,p).videoCapacity(aspect,dual),"max capacity");
                check(PlayerZones.railForVideo(800,360,56,100,aspect,dual,old.videoCapacity(aspect,dual),candidate->true)==100,"no unnecessary shrink");
                PspSeparatedLayout.Rect r=PlayerZones.fit(old.left,1,old.left.width()*.6f);
                PspSeparatedLayout.Rect moved=PlayerZones.reflow(r,old.left,next.left,1);
                check(!moved.overlaps(next.center)&&moved.width()<=r.width()+.01f,"reflow keeps controls outside video");
            }
        }
        PlayerZones before=new PlayerZones(640,360,56,100);
        int compact=PlayerZones.railForVideo(640,360,56,100,PspSeparatedLayout.ASPECT,false,Float.MAX_VALUE,candidate->true);
        check(new PlayerZones(640,360,56,compact).videoCapacity(PspSeparatedLayout.ASPECT,false)>before.videoCapacity(PspSeparatedLayout.ASPECT,false)*1.20f,"PSP meaningful growth");
        // Fully occupied side lanes: video cannot expand at the expense of controls.
        PlayerZones occupied=new PlayerZones(640,360,56,100);
        int locked=PlayerZones.railForVideo(640,360,56,100,PspSeparatedLayout.ASPECT,false,Float.MAX_VALUE,
            candidate->PlayerZones.sameControl(PlayerZones.fit(occupied.left,1,Float.MAX_VALUE),PlayerZones.fit(candidate.left,1,Float.MAX_VALUE)));
        check(locked==100,"full lane stays locked");
        // Small controls near the outer edge leave useful free space.
        PspSeparatedLayout.Rect small=new PspSeparatedLayout.Rect(32,170,32,32);
        int free=PlayerZones.railForVideo(640,360,56,100,PspSeparatedLayout.ASPECT,false,Float.MAX_VALUE,
            candidate->PlayerZones.sameControl(small,PlayerZones.constrain(candidate.left,1,32,32,170)));
        PlayerZones enlarged=new PlayerZones(640,360,56,free);
        check(free<100&&enlarged.videoCapacity(PspSeparatedLayout.ASPECT,false)>occupied.videoCapacity(PspSeparatedLayout.ASPECT,false),"unused space reclaimed");
        PspSeparatedLayout.Rect near=new PspSeparatedLayout.Rect(enlarged.left.right-16,170,32,32);
        check(!PlayerZones.preservesTouchSpace(occupied,enlarged,near,true,12),"do not clip left hit margin");
        PspSeparatedLayout.Rect rightNear=new PspSeparatedLayout.Rect(enlarged.right.left+16,170,32,32);
        check(!PlayerZones.preservesTouchSpace(occupied,enlarged,rightNear,false,12),"do not clip right hit margin");
        check(PlayerZones.preservesTouchSpace(occupied,enlarged,small,true,0),"exact hit target");
        // Real retro projection, every console and handedness, multiple viewports.
        for(int[] dim:new int[][]{{320,480},{640,360},{800,360},{920,280},{1024,768},{2400,1080}})
        for(ConsoleSystem system:ConsoleSystem.values())for(boolean left:new boolean[]{false,true}){
            PlayerProfile profile=new PlayerProfile(0,100,65,0,left,true,false,false);
            PlayerZones original=new PlayerZones(dim[0],dim[1],56,100);
            GameLayout layout=GameLayout.decode(system,dim[0]>dim[1],profile,null,dim[0],dim[1]);
            SeparatedRetroLayout.seed(layout,original,profile);
            PlayerZones.RailGuard guard=candidate->{
                for(GameLayout.Element e:layout.elements)if(!e.display()&&!PlayerZones.sameControl(
                    SeparatedRetroLayout.project(layout,e,original,profile,false,true),
                    SeparatedRetroLayout.project(layout,e,candidate,profile,false,true)))return false;
                return true;
            };
            float aspect=layout.find(GameLayout.DISPLAY).ratio;boolean dual=system==ConsoleSystem.NINTENDO_DS;
            int rail=PlayerZones.railForVideo(dim[0],dim[1],56,100,aspect,dual,Float.MAX_VALUE,guard);
            PlayerZones next=new PlayerZones(dim[0],dim[1],56,rail);
            check(guard.preservesControls(next),"all projected controls preserved");
            check(next.videoCapacity(aspect,dual)+.01f>=original.videoCapacity(aspect,dual),"video never shrinks");
            SeparatedRetroLayoutSmoke.verify(layout,next,profile,true);
        }
        ControlFeedback f=new ControlFeedback();check(f.press(0,1,100,150),"press");check(f.visual(0,249)==1&&f.visual(0,250)==0,"duration");
        f.clear();f.press(0,1,100,0);check(f.visual(0,100)==0,"no persistence");
        System.out.println("Control tuning, snapshots, geometry and variable touch feedback passed");
    }
}
