package io.openemu.mobile;
final class CoreManager {
    private final EmulationCore dmg,gbc;
    CoreManager(EmulationCore dmg,EmulationCore gbc){this.dmg=dmg;this.gbc=gbc;}
    EmulationCore select(ConsoleSystem system){
        switch(system){
            case GAME_BOY:return dmg;
            case GAME_BOY_COLOR:return gbc;
            default:throw new IllegalArgumentException("Core unavailable: "+system.label);
        }
    }
}
