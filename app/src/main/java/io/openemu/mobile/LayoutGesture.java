package io.openemu.mobile;
import android.view.MotionEvent;
/** Shared pointer-ID drag and pinch. Each gesture is one undo transaction. */
final class LayoutGesture {
    interface Target {
        boolean select(float x,float y);
        float centerX();float centerY();
        void move(float x,float y);
        void resize(float factor);
        String snapshot();
        void commit(String before);
    }
    private final Target target;
    private int drag=-1,a=-1,b=-1;
    private float offsetX,offsetY,span;
    private String before;
    LayoutGesture(Target target){this.target=target;}
    void finish(){if(before!=null)target.commit(before);before=null;drag=a=b=-1;span=0;}
    private void capture(MotionEvent e,int index){
        drag=e.getPointerId(index);offsetX=target.centerX()-e.getX(index);offsetY=target.centerY()-e.getY(index);
    }
    private static float distance(MotionEvent e,int a,int b){return (float)Math.hypot(e.getX(a)-e.getX(b),e.getY(a)-e.getY(b));}
    boolean handle(MotionEvent e){
        int action=e.getActionMasked(),i=e.getActionIndex();
        switch(action){
            case MotionEvent.ACTION_DOWN:
                finish();
                if(target.select(e.getX(i),e.getY(i))){before=target.snapshot();capture(e,i);}break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if(before!=null&&drag>=0&&e.getPointerCount()==2){
                    a=e.getPointerId(0);b=e.getPointerId(1);span=distance(e,0,1);drag=-1;
                }break;
            case MotionEvent.ACTION_MOVE:
                if(before==null)break;
                int ai=e.findPointerIndex(a),bi=e.findPointerIndex(b);
                if(ai>=0&&bi>=0){
                    float next=distance(e,ai,bi);if(next>1&&span>1)target.resize(LayoutEditModel.factor(span,next));span=next;
                }else if(drag>=0){
                    int index=e.findPointerIndex(drag);if(index>=0)target.move(e.getX(index)+offsetX,e.getY(index)+offsetY);
                }break;
            case MotionEvent.ACTION_POINTER_UP:
                if(before!=null&&(e.getPointerId(i)==a||e.getPointerId(i)==b||e.getPointerId(i)==drag)){
                    int keep=-1;
                    for(int k=0;k<e.getPointerCount();k++)if(k!=i&&(e.getPointerId(k)==a||e.getPointerId(k)==b)){keep=k;break;}
                    a=b=-1;drag=-1;
                    if(keep>=0)capture(e,keep);else finish();
                }break;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:finish();break;
        }
        return true;
    }
}
