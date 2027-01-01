package io.openemu.mobile;

import java.io.IOException;
import java.util.List;

/** A provider parses an explicitly supplied catalog snapshot, not a download endpoint. */
interface RomProvider {
    String id();
    String catalogUrl();
    List<Entry> parse(String html) throws IOException;
    final class Entry {
        final String id, title, platform, sourceUrl, artworkUrl;
        Entry(String id,String title,String platform,String sourceUrl) {
            this(id,title,platform,sourceUrl,"");
        }
        Entry(String id,String title,String platform,String sourceUrl,String artworkUrl) {
            this.id=id; this.title=title; this.platform=platform; this.sourceUrl=sourceUrl; this.artworkUrl=artworkUrl;
        }
    }
}
