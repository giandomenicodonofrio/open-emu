package io.openemu.mobile;
final class CoreManager {
    private final EmulationCore dmg,gbc,gba,nds;
    CoreManager(EmulationCore dmg,EmulationCore gbc,EmulationCore gba,EmulationCore nds){this.dmg=dmg;this.gbc=gbc;this.gba=gba;this.nds=nds;}
    EmulationCore select(ConsoleSystem system){
        switch(system){
            case GAME_BOY:return dmg;
            case GAME_BOY_COLOR:return gbc;
            case GAME_BOY_ADVANCE:return gba;
            case NINTENDO_DS:return nds;
            default:throw new IllegalArgumentException("Core unavailable: "+system.label);
        }
    }
}
