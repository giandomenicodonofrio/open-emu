package io.openemu.mobile;
final class CoreManager {
    private final EmulationCore dmg,gbc,gba;
    CoreManager(EmulationCore dmg,EmulationCore gbc,EmulationCore gba){this.dmg=dmg;this.gbc=gbc;this.gba=gba;}
    EmulationCore select(ConsoleSystem system){
        switch(system){
            case GAME_BOY:return dmg;
            case GAME_BOY_COLOR:return gbc;
            case GAME_BOY_ADVANCE:return gba;
            default:throw new IllegalArgumentException("Core unavailable: "+system.label);
        }
    }
}
