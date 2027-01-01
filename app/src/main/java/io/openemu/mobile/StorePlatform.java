package io.openemu.mobile;

import java.net.URI;
import java.util.Locale;

/** Open Emu platform identities, independent of provider availability.
 * CoolROM path segments are candidates, not verified live endpoints. */
enum StorePlatform {
    GB("gb","Game Boy","gb"),
    GBC("gbc","Game Boy Color","gbc"),
    GBA("gba","Game Boy Advance","gba"),
    DS("nds","Nintendo DS","nds"),
    NES("nes","Nintendo Entertainment System","nes"),
    SNES("snes","Super Nintendo","snes"),
    PSP("psp","PlayStation Portable","psp"),
    PS2("ps2","PlayStation 2","ps2");

    final String id,label,slug;
    StorePlatform(String id,String label,String slug){this.id=id;this.label=label;this.slug=slug;}
    URI catalog(){return URI.create("https://coolrom.com/it/roms/"+slug+"/");}
    static StorePlatform fromId(String id){
        if(id!=null)for(StorePlatform p:values())if(p.id.equalsIgnoreCase(id)||p.name().equalsIgnoreCase(id))return p;
        return PS2;
    }
    boolean matchesSlug(String candidate){return slug.equals(candidate.toLowerCase(Locale.ROOT));}
}
