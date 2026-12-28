package io.openemu.mobile;

final class SameBoyCore implements EmulationCore {
    static { System.loadLibrary("openemu"); }
    private static native int nativeOpen(byte[] rom,byte[] save);
    private static native int nativeFrame(int keys,int[] video,short[] sound);
    private static native byte[] nativeSave();
    private static native byte[] nativeSnapshot();
    private static native boolean nativeRestore(byte[] state,int[] frame);
    private static native void nativeClose();
    private int produced;
    public int open(byte[] rom,byte[] save){return nativeOpen(rom,save);}
    public boolean frame(int keys,int[] video,short[] sound){produced=nativeFrame(keys,video,sound);return produced>=0;}
    public byte[] save(){return nativeSave();}
    public byte[] snapshot(){return nativeSnapshot();}
    public boolean restore(byte[] state,int[] frame){return nativeRestore(state,frame);}
    public void close(){nativeClose();}
    public int width(){return 160;}
    public int height(){return 144;}
    public int audioCount(){return 4096;}
    public int audioProduced(){return Math.max(0,produced);}
    public int sampleRate(){return 32768;}
    public long framePeriod(){return 16742706L;}
}
