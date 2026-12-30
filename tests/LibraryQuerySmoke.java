package io.openemu.mobile;
public final class LibraryQuerySmoke {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        check(LibraryQuery.matches("pokemon emerald gba","Pokémon Emerald",ConsoleSystem.GAME_BOY_ADVANCE));
        check(LibraryQuery.matches("  MARIO  snes ","Super Mario World",ConsoleSystem.SNES));
        check(!LibraryQuery.matches("mario gbc","Super Mario World",ConsoleSystem.SNES));
        check(LibraryQuery.matches("","Anything",ConsoleSystem.NES));
        check(LibraryQuery.matches("dante portable","Dante’s Inferno","PSP PlayStation Portable"));
        check(!LibraryQuery.matches("dante gba","Dante’s Inferno","PSP PlayStation Portable"));
        check(LibraryQuery.compare("Z","a",10,0,"A","b",2,3,1)<0);
        check(LibraryQuery.compare("Z","a",10,0,"A","b",2,3,2)>0);
        check(LibraryQuery.compare("A","a",0,0,"B","b",99,99,0)<0);
        check(LibraryQuery.compare("Pokémon","a",0,0,"Pokemon","b",0,0,0)<0);
        System.out.println("Global library search and sorting passed");
    }
}
