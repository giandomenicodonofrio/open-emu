package io.openemu.mobile;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** A scalable console surface. Preview faces never deliver input to a core. */
final class ConsoleFace extends View {
    interface Input { void changed(int mask); }
    interface Stylus { void changed(int x,int y,boolean down); void cancelled(); }
    private Stylus stylus;
    private int stylusId=-1;
    void setStylus(Stylus stylus){this.stylus=stylus;}
    private ConsoleSkin skin;
    private final ConsoleSkin initialSkin;
    private PlayerProfile profile=PlayerProfile.defaults();
    private final boolean mobileLayout;
    private final ConsoleSystem mobileSystem;
    private final ColorMatrixColorFilter grayFilter=new ColorMatrixColorFilter(new float[]{.299f,.587f,.114f,0,0,.299f,.587f,.114f,0,0,.299f,.587f,.114f,0,0,0,0,0,1,0});
    private final ColorMatrixColorFilter amberFilter=new ColorMatrixColorFilter(new float[]{.45f,.65f,.15f,0,8,.25f,.55f,.08f,0,0,.04f,.12f,.14f,0,0,0,0,0,1,0});
    private final Bitmap frame;
    private final Input input;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pixel=new Paint();
    private float scale=1,ox,oy;
    private int keys,style;
    private boolean running;
    ConsoleFace(Context context,ConsoleSkin skin,Bitmap frame,Input input){
        super(context);this.skin=skin;this.initialSkin=skin;this.frame=frame;this.input=input;
        mobileSystem="16-BIT".equals(skin.name)?ConsoleSystem.SNES:"8-BIT".equals(skin.name)?ConsoleSystem.NES:"DUAL SCREEN".equals(skin.name)?ConsoleSystem.NINTENDO_DS:"ADVANCE".equals(skin.name)?ConsoleSystem.GAME_BOY_ADVANCE:"COLOR".equals(skin.name)?ConsoleSystem.GAME_BOY_COLOR:ConsoleSystem.GAME_BOY;
        mobileLayout=input!=null&&("DOT MATRIX".equals(skin.name)||"COLOR".equals(skin.name)||"ADVANCE".equals(skin.name)||"DUAL SCREEN".equals(skin.name)||"8-BIT".equals(skin.name)||"16-BIT".equals(skin.name));
        pixel.setFilterBitmap(false);pixel.setAntiAlias(false);
        setContentDescription(skin.name+(input==null?" console preview":" console controls; use external controller for accessible input"));
        setClickable(input!=null);
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        rebuildSkin(w,h);
    }
    void setRunning(boolean running){this.running=running;invalidate();}
    void setProfile(PlayerProfile next){
        profile=next;style=next.filter;pixel.setFilterBitmap(style==PlayerProfile.SMOOTH);
        rebuildSkin(getWidth(),getHeight());
    }
    private void rebuildSkin(int w,int h){
        skin=(mobileLayout&&w>0&&h>0?ConsoleSkin.mobile(mobileSystem,w,h):initialSkin).customized(profile);
        updateTransform(w,h);reset();invalidate();
    }
    private int controlColor(int color){return profile.blend(color,skin.shell);}
    void reset(){keys=0;stylusId=-1;if(input!=null)input.changed(0);if(stylus!=null)stylus.cancelled();invalidate();}
    private void rr(Canvas c,float x,float y,float w,float h,float rad,int color){
        p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawRoundRect(new RectF(x,y,x+w,y+h),rad,rad,p);
    }
    private void circle(Canvas c,float x,float y,float r,int color){p.setColor(color);c.drawCircle(x,y,r,p);}
    private void label(Canvas c,String s,float x,float y,float size,int color,boolean bold){
        p.setColor(color);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(bold?Typeface.create("sans-serif-medium",Typeface.NORMAL):Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(size);c.drawText(s,x,y,p);
    }
    private void display(Canvas c,float[] r,boolean live){
        if(mobileLayout)rr(c,r[0]-6,r[1]-6,r[2]+12,r[3]+12,8,skin.bezel);
        else rr(c,r[0]-12,r[1]-13,r[2]+24,r[3]+30,12,skin.bezel);
        rr(c,r[0],r[1],r[2],r[3],2,skin.display);
        if(live&&frame!=null){
            int sourceHeight=skin.second!=null?frame.getHeight()/2:frame.getHeight();
            int top=skin.second!=null&&r==skin.second?sourceHeight:0;
            float ratio=Math.min(r[2]/frame.getWidth(),r[3]/sourceHeight);
            float w=frame.getWidth()*ratio,h=sourceHeight*ratio,x=r[0]+(r[2]-w)/2,y=r[1]+(r[3]-h)/2;
            if(style==1)pixel.setColorFilter(grayFilter);
            else if(style==2)pixel.setColorFilter(amberFilter);
            else pixel.setColorFilter(null);
            c.drawBitmap(frame,new Rect(0,top,frame.getWidth(),top+sourceHeight),new RectF(x,y,x+w,y+h),pixel);
            if(style==PlayerProfile.SCANLINES){
                // Overlay faint horizontal lines only when there is enough physical resolution.
                float step=h/sourceHeight;
                if(step*scale>=2){
                    p.setColor(0x28000000);p.setStyle(Paint.Style.FILL);
                    for(int i=0;i<sourceHeight;i++)c.drawRect(x,y+(i+.72f)*step,x+w,y+(i+1)*step,p);
                }
            }
        }else{
            label(c,"OPEN EMU",r[0]+r[2]/2,r[1]+r[3]/2-3,Math.min(18,r[2]/8),0xff3c4c43,true);
            label(c,"CORE PREVIEW",r[0]+r[2]/2,r[1]+r[3]/2+15,9,0xff3c4c43,false);
        }
    }
    private void updateTransform(int width,int height){
        scale=Math.min(width/skin.w,height/skin.h);
        ox=(width-skin.w*scale)/2;oy=(height-skin.h*scale)/2;
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        updateTransform(getWidth(),getHeight());
        if(scale<=0)return;
        c.save();c.translate(ox,oy);c.scale(scale,scale);
        rr(c,0,0,skin.w,skin.h,mobileLayout?16:28,skin.edge);
        rr(c,2,1,skin.w-4,skin.h-4,mobileLayout?14:25,skin.shell);
        display(c,skin.screen,input!=null);
        if(skin.second!=null)display(c,skin.second,input!=null);
        if(mobileLayout&&mobileSystem!=ConsoleSystem.GAME_BOY_ADVANCE&&mobileSystem!=ConsoleSystem.NINTENDO_DS&&mobileSystem!=ConsoleSystem.NES&&mobileSystem!=ConsoleSystem.SNES){
            float y=skin.screen[1]+skin.screen[3]+12;
            circle(c,18,y,3,running?0xffeb6352:0xff77737b);
            label(c,"OPEN EMU  /  "+skin.name,160,y+3,8,skin.ink,true);
        }else if(skin.h>450&&skin.second==null){
            circle(c,28,76,4,running?0xffeb6352:0xff77737b);
            label(c,"POWER",28,91,7,skin.ink,false);
            label(c,"OPEN EMU  /  "+skin.name,skin.w/2,skin.screen[1]+skin.screen[3]+35,11,skin.ink,true);
        }
        float[] d=skin.dpad;float x=d[0],y=d[1],w=d[2],h=d[3];
        rr(c,x+w/3,y,w/3,h,5,controlColor(0xff30323b));rr(c,x,y+h/3,w,h/3,5,controlColor(0xff30323b));
        int pressed=controlColor(0xff69766c);
        if((keys&64)!=0)rr(c,x+w/3,y,w/3,h/3,4,pressed);
        if((keys&128)!=0)rr(c,x+w/3,y+h*2/3,w/3,h/3,4,pressed);
        if((keys&32)!=0)rr(c,x,y+h/3,w/3,h/3,4,pressed);
        if((keys&16)!=0)rr(c,x+w*2/3,y+h/3,w/3,h/3,4,pressed);
        circle(c,x+w/2,y+h/2,w/10,controlColor(0xff24262e));
        for(ConsoleSkin.Control k:skin.controls){
            boolean down=(keys&k.bit)!=0;float offset=down?2:0;
            rr(c,k.x,k.y+3,k.w,k.h,k.round?Math.min(k.w,k.h)/2:5,controlColor(skin.edge));
            rr(c,k.x,k.y+offset,k.w,k.h,k.round?Math.min(k.w,k.h)/2:5,down?pressed:controlColor(k.color));
            boolean small=k.h<28;
            if(mobileLayout&&small)label(c,k.label,k.x+k.w/2,k.y+k.h/2+3,9,0xfff8f6f2,true);
            else label(c,k.label,k.x+k.w/2,small?k.y+k.h+11:k.y+k.h/2+5,small?8:18,small?skin.ink:0xfff8f6f2,true);
        }
        if(!mobileLayout&&skin.h>450&&skin.second==null){
            for(int i=0;i<5;i++)rr(c,skin.w-60+i*8,skin.h-44,3,24,2,skin.edge);
        }
        c.restore();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(input==null||scale<=0)return false;
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN&&getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
        int action=e.getActionMasked(),skip=action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP?e.getActionIndex():-1;
        int mask=0;
        if(stylus!=null&&skin.second!=null){
            if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN){
                int i=e.getActionIndex();float x=(e.getX(i)-ox)/scale,y=(e.getY(i)-oy)/scale;
                if(stylusId<0&&skin.onTouchScreen(x,y))stylusId=e.getPointerId(i);
            }
            int i=e.findPointerIndex(stylusId);
            if(action==MotionEvent.ACTION_CANCEL){stylusId=-1;stylus.cancelled();}
            else if(i<0||i==skip){stylusId=-1;stylus.changed(0,0,false);}
            else{
                float x=(e.getX(i)-ox)/scale,y=(e.getY(i)-oy)/scale;
                stylus.changed(skin.touchX(x),skin.touchY(y),true);
            }
        }
        if(action!=MotionEvent.ACTION_CANCEL){
            for(int i=0;i<e.getPointerCount();i++){
                if(i==skip||e.getPointerId(i)==stylusId)continue;
                mask|=skin.input((e.getX(i)-ox)/scale,(e.getY(i)-oy)/scale);
            }
        }
        // Opposite directions at the same time are neutral.
        if((mask&48)==48)mask&=~48;if((mask&192)==192)mask&=~192;
        if(mask!=keys){if(running&&profile.haptics&&(mask&~keys)!=0)performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);keys=mask;input.changed(mask);invalidate();}
        if(action==MotionEvent.ACTION_UP)performClick();
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override protected void onDetachedFromWindow(){reset();super.onDetachedFromWindow();}
}
