package io.openemu.mobile;

/** System catalog, independent of installed games and native core implementation. */
enum ConsoleSystem {
    GAME_BOY("gb","Game Boy","GB",0xffb5e7a0,true,"gb"),
    GAME_BOY_COLOR("gbc","Game Boy Color","GBC",0xffe7b5f0,false,"gbc"),
    GAME_BOY_ADVANCE("gba","Game Boy Advance","GBA",0xffaabdf7,false,"gba"),
    NINTENDO_DS("nds","Nintendo DS","DS",0xffa4dce4,false,"nds"),
    NES("nes","Nintendo Entertainment System","NES",0xfff6b1a6,false,"nes"),
    SNES("snes","Super Nintendo","SNES",0xffe3c5a2,false,"sfc");
    final String id,label,shortLabel,extension;
    final int accent;
    final boolean enabled;
    ConsoleSystem(String id,String label,String shortLabel,int accent,boolean enabled,String extension){
        this.id=id;this.label=label;this.shortLabel=shortLabel;this.accent=accent;this.enabled=enabled;this.extension=extension;
    }
    boolean isStoredRom(String filename){return filename.matches("[0-9a-f]{64}\\."+extension);}
}
