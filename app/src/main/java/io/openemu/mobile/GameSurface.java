package io.openemu.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Full-viewport video and minimal translucent controls; layout is editable in place. */
final class GameSurface extends View {
    interface Input {void changed(int mask);}
    interface Stylus {void changed(int x,int y,boolean down);void cancelled();}
    final ConsoleSystem system;
    private final Bitmap frame;
    private final Input input;
    private final SharedPreferences prefs;
    private final String gameId;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG),pixel=new Paint();
    private final Rect src=new Rect();
    private final RectF dst=new RectF();
    private final ColorMatrixColorFilter gray=new ColorMatrixColorFilter(new float[]{.299f,.587f,.114f,0,0,.299f,.587f,.114f,0,0,.299f,.587f,.114f,0,0,0,0,0,1,0});
    private final ColorMatrixColorFilter amber=new ColorMatrixColorFilter(new float[]{.45f,.65f,.15f,0,8,.25f,.55f,.08f,0,0,.04f,.12f,.14f,0,0,0,0,0,1,0});
    private PlayerProfile profile;
    private GameLayout layout;
    private boolean running,editing,hidden,custom;
    private ControlTuning tuning=ControlTuning.DEFAULT;
    private boolean preview;
    private PlayerZones zones;
    private PlayerZones zones(){int w=getWidth(),h=getHeight();if(zones==null||zones.width!=w||zones.height!=h)zones=new PlayerZones(w,h,56*getResources().getDisplayMetrics().density,tuning.railPercent);return zones;}
    private String before;
    private int keys,stylusId=-1;
    private GameLayout.Element selected;
    private int grid=LayoutEditModel.DEFAULT_GRID;
    private final ControlFeedback feedback=new ControlFeedback();
    private final TouchHaptics touchHaptics=new TouchHaptics();
    private final SmartTouch smartTouch=new SmartTouch();
    private SmartTouch.Target[] cachedTargets;
    private SmartTouch.Target[] targets(){
        if(cachedTargets==null){
            PlayerZones z=zones();java.util.ArrayList<SmartTouch.Target> list=new java.util.ArrayList<>();
            for(GameLayout.Element item:layout.elements)if(!item.display())list.add(new SmartTouch.Target(item.id,SeparatedRetroLayout.project(layout,item,z,profile,false,custom)));
            cachedTargets=list.toArray(new SmartTouch.Target[0]);
        }
        return cachedTargets;
    }
    private final LayoutEditModel.History history=new LayoutEditModel.History();
    private final LayoutGesture gesture=new LayoutGesture(new LayoutGesture.Target(){
        public boolean select(float x,float y){return selectAt(x,y);}
        public float centerX(){return box(selected).cx();}
        public float centerY(){return box(selected).cy();}
        public void move(float x,float y){moveSelected(x,y);}
        public void resize(float factor){resizeRaw(factor);}
        public String snapshot(){return draft();}
        public void commit(String old){history.commit(old,draft());}
    });
    private Stylus stylus;
    GameSurface(Context context,ConsoleSystem system,Bitmap frame,PlayerProfile profile,SharedPreferences prefs,String gameId,Input input){
        super(context);this.system=system;this.frame=frame;this.profile=profile;this.prefs=prefs;this.gameId=gameId;this.input=input;
        hidden=prefs.getBoolean("hide_controls_"+system.id,false);
        setBackgroundColor(0xff000000);setClickable(true);
        setContentDescription("Game display and touch controls. Player menu at upper right.");
        setProfile(profile);
    }
    void setStylus(Stylus s){stylus=s;}
    private boolean landscape(){return getWidth()>getHeight();}
    private LayoutProfileStore store(){return new LayoutProfileStore(prefs,new LayoutProfile(system.id,gameId,landscape()),"separated_");}
    boolean gameProfileAvailable(){return store().supportsGame();}
    boolean customLayout(){return store().hasOverride();}
    private void loadLayout(){LayoutProfileStore source=store();String data=source.load();custom=data!=null&&!data.isEmpty();layout=GameLayout.decode(system,landscape(),profile,data,getWidth(),getHeight());grid=source.grid();tuning=source.tuning();zones=null;}
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){
        super.onSizeChanged(w,h,ow,oh);
        zones=null;boolean land=w>h;
        if(layout==null||layout.landscape!=land){
            gesture.finish();history.clear();loadLayout();
            if(editing){if(!custom)SeparatedRetroLayout.seed(layout,zones(),profile);before=layout.encode();selected=layout.find(GameLayout.DISPLAY);}
        }
        reset();invalidate();
    }
    void setProfile(PlayerProfile next){
        profile=next;pixel.setFilterBitmap(next.filter==PlayerProfile.SMOOTH);
        pixel.setColorFilter(next.filter==PlayerProfile.GRAY?gray:next.filter==PlayerProfile.AMBER?amber:null);
        reset();invalidate();
    }
    void setRunning(boolean b){running=b;invalidate();}
    boolean controlsHidden(){return hidden;}
    void toggleControls(){hidden=!hidden;prefs.edit().putBoolean("hide_controls_"+system.id,hidden).apply();reset();}
    boolean isEditing(){return editing;}
    void beginEdit(){
        if(layout==null)return;
        if(!custom)SeparatedRetroLayout.seed(layout,zones(),profile);
        before=layout.encode();history.clear();editing=true;selected=layout.find(GameLayout.DISPLAY);reset();
    }
    void finishEdit(LayoutProfile.Scope scope){
        if(!editing)return;
        gesture.finish();LayoutProfileStore source=store();
        source.save(scope,layout.encode(),grid,tuning);
        loadLayout();
        editing=false;preview=false;selected=null;before=null;history.clear();reset();
    }
    void resetLayout(){
        if(!editing)return;
        gesture.finish();String old=draft();layout=GameLayout.decode(system,landscape(),profile,null,getWidth(),getHeight());SeparatedRetroLayout.seed(layout,zones(),profile);selected=layout.find(GameLayout.DISPLAY);history.commit(old,draft());invalidate();
    }
    String[] elementNames(){
        if(layout==null)return new String[0];
        String[] n=new String[layout.elements.size()];for(int i=0;i<n.length;i++)n[i]=layout.elements.get(i).label;return n;
    }
    void selectElement(int i){if(editing&&i>=0&&i<layout.elements.size()){selected=layout.elements.get(i);invalidate();}}
    private void resizeRaw(float factor){
        if(selected==null||(Float.isNaN(factor)||Float.isInfinite(factor))||factor<=0)return;PlayerZones z=zones();GameLayout.Box b=box(selected);
        boolean display=selected.display();
        if(display&&factor>1){
            float requested=b.w*factor;
            final PlayerZones original=z;
            int rail=PlayerZones.railForVideo(z.width,z.height,z.pause,tuning.railPercent,selected.ratio,system==ConsoleSystem.NINTENDO_DS,requested,candidate->{
                for(GameLayout.Element item:layout.elements)if(!item.display()){
                    PspSeparatedLayout.Rect before=SeparatedRetroLayout.project(layout,item,original,profile,false,true);
                    PspSeparatedLayout.Rect after=SeparatedRetroLayout.project(layout,item,candidate,profile,false,true);
                    if(!PlayerZones.sameControl(before,after))return false;
                    boolean left=PlayerZones.leftControl(item.id)!=profile.leftHanded;
                    float reach=SmartTouch.maximumReach(new SmartTouch.Target(item.id,before),tuning,getResources().getDisplayMetrics().density);
                    if(!PlayerZones.preservesTouchSpace(original,candidate,before,left,reach))return false;
                    if(item.id==GameLayout.DPAD&&tuning.floatingDpad)return false;
                }
                return true;
            });
            if(rail!=tuning.railPercent){tuning=tuning.withRail(rail);zones=null;z=zones();}
        }
        PspSeparatedLayout.Rect lane=display?SeparatedRetroLayout.screenZone(layout,selected,z,false):z.side(PlayerZones.leftControl(selected.id)!=profile.leftHanded);
        float base=display?Math.min(z.width,z.height*selected.ratio):Math.min(z.width,z.height);
        float width=PlayerZones.resizedWidth(lane,selected.ratio,b.w,factor,base,display?.15f:.07f,display?1:.65f);
        selected.size=width/base;if(!display)placeSelected(b.cx(),b.cy(),0);invalidate();
    }
    void resizeSelected(float factor){if(editing&&selected!=null){gesture.finish();String old=draft();resizeRaw(factor);history.commit(old,draft());}}
    private String draft(){return ControlTuning.snapshot(layout.encode(),tuning);}
    ControlTuning tuning(){return tuning;}
    private void reflow(ControlTuning value){
        PlayerZones from=zones(),to=new PlayerZones(from.width,from.height,from.pause,value.railPercent);
        if(value.railPercent!=tuning.railPercent){
            for(GameLayout.Element e:layout.elements){
                GameLayout.Box b=box(e);
                if(e.display()){
                    float before=PlayerZones.fit(SeparatedRetroLayout.screenZone(layout,e,from,false),e.ratio,Float.MAX_VALUE).width();
                    float after=PlayerZones.fit(SeparatedRetroLayout.screenZone(layout,e,to,false),e.ratio,Float.MAX_VALUE).width();
                    e.size=Math.min(1,b.w/Math.max(.001f,before)*after/Math.min(to.width,to.height*e.ratio));
                }else{
                    boolean left=PlayerZones.leftControl(e.id)!=profile.leftHanded;
                    PspSeparatedLayout.Rect r=PlayerZones.reflow(new PspSeparatedLayout.Rect(b.cx(),b.cy(),b.w,b.h),from.side(left),to.side(left),e.ratio);
                    e.x=r.cx()/to.width;e.y=r.cy()/to.height;e.size=r.width()/Math.min(to.width,to.height);
                }
            }
        }
        tuning=value;zones=to;
    }
    void maximizeVideo(){
        if(!editing)return;gesture.finish();String old=draft();selected=layout.find(GameLayout.DISPLAY);resizeRaw(100f);
        if(system==ConsoleSystem.NINTENDO_DS){GameLayout.Element first=selected;selected=layout.find(GameLayout.TOUCH_DISPLAY);resizeRaw(100f);selected=first;}
        history.commit(old,draft());invalidate();
    }
    void tuning(ControlTuning value){if(!editing)return;gesture.finish();String old=draft();reflow(value);history.commit(old,draft());invalidate();}
    boolean preview(){return preview;}
    void preview(boolean enabled){preview=enabled;invalidate();}
    void nudge(int dx,int dy){if(!editing||selected==null||selected.display())return;gesture.finish();String old=draft();GameLayout.Box b=box(selected);float d=getResources().getDisplayMetrics().density;placeSelected(b.cx()+dx*d,b.cy()+dy*d,0);history.commit(old,draft());}
    int grid(){return grid;}
    void grid(int divisions){gesture.finish();grid=LayoutEditModel.grid(divisions);invalidate();}
    private void moveSelected(float x,float y){placeSelected(x,y,grid);}
    private void placeSelected(float x,float y,int divisions){
        if(selected==null||selected.display())return;
        PlayerZones z=zones();GameLayout.Box b=box(selected);
        float sx=LayoutEditModel.position(x,z.width,b.w,divisions),sy=LayoutEditModel.position(y,z.height,b.h,divisions);
        PspSeparatedLayout.Rect r=PlayerZones.constrain(z.side(PlayerZones.leftControl(selected.id)!=profile.leftHanded),selected.ratio,b.w,sx,sy);
        selected.x=r.cx()/z.width;selected.y=r.cy()/z.height;invalidate();
    }
    void alignSelected(int axis,int alignment){
        if(!editing||selected==null)return;gesture.finish();String old=draft();GameLayout.Box b=box(selected);
        if(selected.display())return;PspSeparatedLayout.Rect lane=zones().side(PlayerZones.leftControl(selected.id)!=profile.leftHanded);
        float x=axis==1?b.cx():lane.left+LayoutEditModel.align(alignment,lane.width(),b.w),y=axis==0?b.cy():lane.top+LayoutEditModel.align(alignment,lane.height(),b.h);
        placeSelected(x,y,0);history.commit(old,draft());invalidate();
    }
    void undoLayout(boolean redo){if(!editing)return;gesture.finish();int id=selected==null?GameLayout.DISPLAY:selected.id;String data=redo?history.redo(draft()):history.undo(draft());tuning=ControlTuning.options(data);zones=null;layout=GameLayout.decode(system,landscape(),profile,ControlTuning.geometry(data),getWidth(),getHeight());selected=layout.find(id);invalidate();}
    void reset(){cachedTargets=null;touchHaptics.reset();smartTouch.clear();feedback.clear();keys=0;stylusId=-1;gesture.finish();input.changed(0);if(stylus!=null)stylus.cancelled();invalidate();}
    private void rect(Canvas c,float x,float y,float w,float h,float rad,int color){
        p.setColor(color);p.setStyle(Paint.Style.FILL);dst.set(x,y,x+w,y+h);c.drawRoundRect(dst,rad,rad,p);
    }
    private void label(Canvas c,String text,float x,float y,float size,int color){
        p.setColor(color);p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(size);c.drawText(text,x,y-(p.ascent()+p.descent())/2,p);
    }
    private GameLayout.Box box(GameLayout.Element e){PspSeparatedLayout.Rect r=SeparatedRetroLayout.project(layout,e,zones(),profile,hidden&&!editing,custom||editing);return new GameLayout.Box(r.left,r.top,r.width(),r.height());}
    private void video(Canvas c,GameLayout.Element e){
        GameLayout.Box b=box(e);
        int height=system==ConsoleSystem.NINTENDO_DS?frame.getHeight()/2:frame.getHeight();
        int top=e.id==GameLayout.TOUCH_DISPLAY?height:0;
        src.set(0,top,frame.getWidth(),top+height);dst.set(b.left,b.top,b.left+b.w,b.top+b.h);
        c.drawBitmap(frame,src,dst,pixel);
        if(profile.filter==PlayerProfile.SCANLINES&&b.h/height>=2){
            p.setColor(0x28000000);float step=b.h/height;
            for(int i=0;i<height;i++)c.drawRect(b.left,b.top+(i+.72f)*step,b.left+b.w,b.top+(i+1)*step,p);
        }
    }
    private int color(boolean pressed){
        return ControlAppearance.fill(pressed,editing?85:profile.opacity);
    }
    private void controlOutline(Canvas c,float x,float y,float w,float h,float radius,boolean pressed){
        dst.set(x,y,x+w,y+h);p.setColor(ControlAppearance.stroke(pressed,editing?85:profile.opacity));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(getResources().getDisplayMetrics().density);c.drawRoundRect(dst,radius,radius,p);p.setStyle(Paint.Style.FILL);
    }
    private void control(Canvas c,GameLayout.Element e,int visualKeys){
        GameLayout.Box b=box(e);
        if(!editing&&e.id==GameLayout.DPAD){PspSeparatedLayout.Rect floating=smartTouch.visualBox(e.id);if(floating!=null)b=new GameLayout.Box(floating.left,floating.top,floating.width(),floating.height());}
        float x=b.left,y=b.top,w=b.w,h=b.h;
        if(e.id==GameLayout.DPAD){
            rect(c,x+w/3,y,w/3,h,w*.075f,color(false));rect(c,x,y+h/3,w,h/3,w*.075f,color(false));
            if((visualKeys&64)!=0)rect(c,x+w/3,y,w/3,h/3,w*.06f,color(true));
            if((visualKeys&128)!=0)rect(c,x+w/3,y+2*h/3,w/3,h/3,w*.06f,color(true));
            if((visualKeys&32)!=0)rect(c,x,y+h/3,w/3,h/3,w*.06f,color(true));
            if((visualKeys&16)!=0)rect(c,x+2*w/3,y+h/3,w/3,h/3,w*.06f,color(true));
            label(c,"▲",x+w/2,y+h/6,w*.12f,ControlAppearance.label((visualKeys&64)!=0));label(c,"▼",x+w/2,y+5*h/6,w*.12f,ControlAppearance.label((visualKeys&128)!=0));
            label(c,"◀",x+w/6,y+h/2,w*.12f,ControlAppearance.label((visualKeys&32)!=0));label(c,"▶",x+5*w/6,y+h/2,w*.12f,ControlAppearance.label((visualKeys&16)!=0));
        }else{
            boolean pressed=(visualKeys&e.id)!=0;float radius=Math.min(w,h)*.32f;
            rect(c,x,y,w,h,radius,color(pressed));controlOutline(c,x,y,w,h,radius,pressed);
            label(c,e.label,b.cx(),b.cy(),Math.min(h*.43f,w/(e.label.length()+.3f)),ControlAppearance.label(pressed));
        }
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);if(layout==null)return;
        c.drawColor(0xff000000);
        if(!hidden||editing){PlayerZones z=zones();p.setColor(DesignTokens.BACKGROUND);p.setStyle(Paint.Style.FILL);c.drawRect(0,0,z.rail,getHeight(),p);c.drawRect(getWidth()-z.rail,0,getWidth(),getHeight(),p);}
        for(GameLayout.Element e:layout.elements)if(e.display())video(c,e);
        int visualKeys=editing?0:feedback.visual(keys,android.os.SystemClock.uptimeMillis());
        if(!hidden||editing)for(GameLayout.Element e:layout.elements)if(!e.display())control(c,e,visualKeys);
        if(editing){
            GameLayout.Box selectedBox=selected==null?null:box(selected);
            LayoutEditorChrome.grid(c,p,getWidth(),getHeight(),grid,selectedBox==null?-1:selectedBox.cx(),selectedBox==null?-1:selectedBox.cy());
            for(GameLayout.Element e:layout.elements){
                GameLayout.Box b=box(e);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(e==selected?3:1);
                p.setColor(e==selected?0xff94c5ff:0x99ffffff);
                c.drawRect(b.left,b.top,b.left+b.w,b.top+b.h,p);p.setStyle(Paint.Style.FILL);
                if(e.display())label(c,e.label,b.cx(),b.top+Math.min(20,b.h/3),14,0xffe6f0ff);
                else if(preview)LayoutEditorChrome.hitGuide(c,p,new PspSeparatedLayout.Rect(b.cx(),b.cy(),b.w,b.h),zones().side(PlayerZones.leftControl(e.id)!=profile.leftHanded),tuning.hitDp*getResources().getDisplayMetrics().density,getResources().getDisplayMetrics().density,false);
            }
        }else if(!running){
            float d=getResources().getDisplayMetrics().density;
            rect(c,getWidth()/2-46*d,8*d,92*d,28*d,14*d,0xb3222b37);
            label(c,"Paused",getWidth()/2,22*d,12*d,0xfff4f6fb);
        }
    }
    private boolean selectAt(float x,float y){
        if(layout==null)return false;
        GameLayout.Element hit=null;for(GameLayout.Element item:layout.elements)if(!item.display()&&box(item).has(x,y)){hit=item;break;}
        if(hit==null&&selected!=null&&box(selected).has(x,y))hit=selected;
        if(hit==null)for(int j=layout.elements.size()-1;j>=0;j--){GameLayout.Element item=layout.elements.get(j);if(item.display()&&box(item).has(x,y)){hit=item;break;}}
        if(hit==null)return false;
        selected=hit;invalidate();return true;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(layout==null)return false;if(editing)return gesture.handle(e);
        int action=e.getActionMasked(),index=e.getActionIndex();
        int skip=action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP?index:-1;
        if(action==MotionEvent.ACTION_CANCEL||!running){reset();return true;}
        GameLayout.Element touch=layout.find(GameLayout.TOUCH_DISPLAY);
        if(stylus!=null&&touch!=null){
            GameLayout.Box b=box(touch);
            if((action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN)&&stylusId<0){
                float x=e.getX(index),y=e.getY(index);
                if(b.has(x,y))stylusId=e.getPointerId(index);
            }
            int i=e.findPointerIndex(stylusId);
            if(i<0||i==skip){if(stylusId>=0)stylus.changed(0,0,false);stylusId=-1;}
            else stylus.changed(Math.max(0,Math.min(255,(int)((e.getX(i)-b.left)*256/b.w))),Math.max(0,Math.min(191,(int)((e.getY(i)-b.top)*192/b.h))),true);
        }
        int mask=0;
        if(action==MotionEvent.ACTION_DOWN){smartTouch.clear();requestUnbufferedDispatch(e);}
        if(skip>=0)smartTouch.release(e.getPointerId(skip));
        if(!hidden){
            PlayerZones z=zones();float density=getResources().getDisplayMetrics().density,margin=tuning.hitDp*density;
            SmartTouch.Target[] targets=targets();
            if((action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN)&&e.getPointerId(index)!=stylusId)
                smartTouch.begin(e.getPointerId(index),targets,z,e.getX(index),e.getY(index),margin,density,tuning,
                    e.getToolType(index)==MotionEvent.TOOL_TYPE_FINGER?e.getTouchMinor(index):0,
                    e.getToolType(index)==MotionEvent.TOOL_TYPE_FINGER?e.getTouchMajor(index):0);
            for(int i=0;i<e.getPointerCount();i++)if(i!=skip&&e.getPointerId(i)!=stylusId)
                mask|=smartTouch.move(e.getPointerId(i),targets,z,e.getX(i),e.getY(i),margin,density,tuning);
        }
        if((mask&48)==48)mask&=~48;if((mask&192)==192)mask&=~192;
        if(mask!=keys){long now=android.os.SystemClock.uptimeMillis();int previous=keys;boolean pressed=feedback.press(previous,mask,now,tuning.flashMs);keys=mask;input.changed(mask);invalidate();
            if(pressed)postInvalidateDelayed(tuning.flashMs+1);
            TouchHapticUi.play(this,touchHaptics.event(profile.haptics,tuning.hapticMode,tuning.hapticRelease,previous,mask,false,false,action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN,skip>=0,now));}
        if(tuning.floatingDpad)invalidate();
        if(action==MotionEvent.ACTION_UP)performClick();return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override protected void onDetachedFromWindow(){reset();super.onDetachedFromWindow();}
}
