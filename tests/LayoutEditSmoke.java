package io.openemu.mobile;
public final class LayoutEditSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    static void near(float a,float b){check(Math.abs(a-b)<.001f,a+" != "+b);}
    public static void main(String[] args){
        near(LayoutEditModel.position(126,400,40,20),120);
        near(LayoutEditModel.position(126,400,40,50),128);
        near(LayoutEditModel.position(126,400,40,100),128);
        near(LayoutEditModel.position(126,400,40,200),126);
        near(LayoutEditModel.position(126.25f,400,40,0),126.25f);
        near(LayoutEditModel.position(-1,400,40,100),20);
        near(LayoutEditModel.position(999,400,40,200),380);
        check(LayoutEditModel.grid(-1)==100&&LayoutEditModel.grid(0)==0,"invalid grid fallback");
        check(LayoutEditModel.DEFAULT_GRID==100,"fine default");
        near(LayoutEditModel.align(-1,400,100),50);near(LayoutEditModel.align(0,400,100),200);near(LayoutEditModel.align(1,400,100),350);
        near(LayoutEditModel.position(20,400,400,100),200);
        near(LayoutEditModel.factor(100,150),1.5f);near(LayoutEditModel.factor(100,1000),2);near(LayoutEditModel.factor(0,100),1);near(LayoutEditModel.factor(Float.NaN,100),1);
        LayoutEditModel.History h=new LayoutEditModel.History();
        h.commit("a","b");h.commit("b","c");check(h.undo("c").equals("b"),"undo");check(h.undo("b").equals("a"),"undo twice");check(h.redo("a").equals("b"),"redo");
        h.commit("b","d");check(h.redo("d").equals("d"),"new edit clears redo");
        h.clear();h.commit("x","x");check(h.undo("x").equals("x"),"no-op");
        for(int i=0;i<30;i++)h.commit(""+i,""+(i+1));
        String current="30";for(int i=0;i<30;i++)current=h.undo(current);check(current.equals("6"),"bounded history");
        System.out.println("Shared layout grid, bounds, alignment, pinch factor and bounded undo/redo passed");
    }
}
