package io.openemu.mobile;

/** Frontend contract for future system adapters. Only the DMG adapter is implemented. */
interface EmulationCore {
    int open(byte[] rom,byte[] cartridgeSave);
    boolean frame(int keys,int[] video,short[] audio);
    byte[] save();
    byte[] snapshot();
    boolean restore(byte[] state,int[] video);
    void close();
    int width();
    int height();
    int audioCount();
    default int audioProduced(){return audioCount();}
    int sampleRate();
    long framePeriod();
}
