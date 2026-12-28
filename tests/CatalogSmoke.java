package io.openemu.mobile;
public final class CatalogSmoke {
    public static void main(String[] args) {
        String hash="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        java.util.HashSet<String> ids=new java.util.HashSet<>();
        int enabled=0;
        for(ConsoleSystem s:ConsoleSystem.values()){
            if(!ids.add(s.id))throw new AssertionError("duplicate system id");
            if(s.enabled)enabled++;
            if(!s.isStoredRom(hash+"."+s.extension)||s.isStoredRom("../"+hash+"."+s.extension))throw new AssertionError("filename filter");
        }
        if(enabled!=5||!ConsoleSystem.GAME_BOY.enabled||ConsoleSystem.GAME_BOY.isStoredRom(hash+".gba"))throw new AssertionError("catalog mismatch");
        System.out.println("Catalog smoke test passed");
    }
}
