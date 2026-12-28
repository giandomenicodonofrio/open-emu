package io.openemu.mobile;
final class CoreManager {
    private final EmulationCore dmg,gbc,gba,nds,nes;
    CoreManager(EmulationCore dmg,EmulationCore gbc,EmulationCore gba,EmulationCore nds,EmulationCore nes){this.dmg=dmg;this.gbc=gbc;this.gba=gba;this.nds=nds;this.nes=nes;}
    EmulationCore select(ConsoleSystem system){
        switch(system){
            case GAME_BOY:return dmg;
            case GAME_BOY_COLOR:return gbc;
            case GAME_BOY_ADVANCE:return gba;
            case NINTENDO_DS:return nds;
            case NES:return nes;
            default:throw new IllegalArgumentException("Core unavailable: "+system.label);
        }
    }
}
