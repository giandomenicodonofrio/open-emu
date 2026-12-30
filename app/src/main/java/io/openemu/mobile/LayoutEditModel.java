package io.openemu.mobile;
import java.util.ArrayDeque;
/** Shared editing geometry and bounded transactional undo. No Android dependency. */
final class LayoutEditModel {
    static final int GRID=20, HISTORY=24;
    static float clamp(float x,float min,float max){return Math.max(min,Math.min(max,x));}
    static float position(float desired,float extent,float size,boolean snap){
        extent=Math.max(1,extent);size=clamp(size,0,extent);
        if(snap)desired=Math.round(desired/extent*GRID)*extent/GRID;
        return clamp(desired,size/2,extent-size/2);
    }
    static float align(int alignment,float extent,float size){
        return position(alignment<0?0:alignment>0?extent:extent/2,extent,size,false);
    }
    static float factor(float before,float after){
        if(Float.isNaN(before)||Float.isNaN(after)||Float.isInfinite(before)||Float.isInfinite(after)||before<=1||after<=1)return 1;
        return clamp(after/before,.5f,2f);
    }
    static final class History {
        private final ArrayDeque<String> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
        void clear(){undo.clear();redo.clear();}
        private static void push(ArrayDeque<String> q,String value){
            if(q.size()==HISTORY)q.removeFirst();q.addLast(value);
        }
        void commit(String before,String after){
            if(before==null||before.equals(after))return;
            push(undo,before);redo.clear();
        }
        String undo(String current){if(undo.isEmpty())return current;push(redo,current);return undo.removeLast();}
        String redo(String current){if(redo.isEmpty())return current;push(undo,current);return redo.removeLast();}
    }
}
