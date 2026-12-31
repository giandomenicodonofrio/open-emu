package io.openemu.mobile;

final class NdsCore implements EmulationCore {
    static { System.loadLibrary("openemu_nds"); }
    private static native int nativeOpenFile(String path,byte[] save);
    private static native int nativeFrame(int keys,int[] video,short[] sound);
    private static native int nativeStep(int keys,short[] sound);
    private static native boolean nativePresent(android.graphics.Bitmap bitmap);
    private static native boolean nativeCopyArgb(int[] frame);
    private static native byte[] nativeSave();
    private static native void nativeTouch(int x,int y,boolean down);
    private static native void nativeClose();
    private int produced,x,y;
    private boolean down,pendingTouch;
    private final Object touchGate=new Object();
    private void applyTouch(){
        int tx,ty;boolean pressed;
        synchronized(touchGate){tx=x;ty=y;pressed=down||pendingTouch;pendingTouch=false;}
        nativeTouch(tx,ty,pressed);
    }
    public int open(byte[] rom,byte[] save){return -1;}
    int openFile(java.io.File rom,byte[] save){resetTouch();return nativeOpenFile(rom.getAbsolutePath(),save);}
    public boolean frame(int keys,int[] video,short[] sound){applyTouch();produced=nativeFrame(keys,video,sound);return produced>=0;}
    boolean step(int keys,short[] sound){applyTouch();produced=nativeStep(keys,sound);return produced>=0;}
    boolean present(android.graphics.Bitmap bitmap,int[] fallback){
        if(nativePresent(bitmap))return true;
        if(!nativeCopyArgb(fallback))return false;
        bitmap.setPixels(fallback,0,256,0,0,256,384);return true;
    }
    public byte[] save(){return nativeSave();}
    public byte[] snapshot(){return null;}
    public boolean restore(byte[] state,int[] frame){return false;}
    public boolean supportsStates(){return false;}
    public void touch(int x,int y,boolean down){synchronized(touchGate){if(down){this.x=x;this.y=y;pendingTouch=true;}this.down=down;}}
    public void resetTouch(){synchronized(touchGate){x=y=0;down=false;pendingTouch=false;}}
    public void close(){nativeClose();}
    public int width(){return 256;}
    public int height(){return 384;}
    public int audioCount(){return 8192;}
    public int audioProduced(){return Math.max(0,produced);}
    public int sampleRate(){return 48000;}
    public long framePeriod(){return 16715116L;}
}
