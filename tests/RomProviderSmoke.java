package io.openemu.mobile;

import java.io.*;
import java.nio.file.Files;
import java.util.List;

public final class RomProviderSmoke {
    static void check(boolean b){if(!b)throw new AssertionError();}
    static void deleteTree(File f){File[] children=f.listFiles();if(children!=null)for(File c:children)deleteTree(c);f.delete();}
    public static void main(String[] args)throws Exception{
        // Synthetic fixture reproducing the category link shapes observed in
        // the Italian homepage snapshot on 2027-01-01, not the site's content.
        String home="<a href='/it/emulators/gba/'>Emulator</a>"
            +"<a href='/it/roms/ps2/'>PS2</a><a href='/it/roms/psp/'>PSP</a>"
            +"<a href='/it/roms/ps2/'>Duplicate</a><a href='/it/roms/dc/'>Unsupported system</a>"
            +"<a href='https://example.org/it/roms/gb/'>Foreign</a>"
            +"<script><a href='/it/roms/gba/'>Script</a></script>"
            +"<a href='/it/roms/nds/123/example.php'>Not a category</a>";
        CoolRomDiscovery discovered=CoolRomDiscovery.parse(home);
        check(discovered.roms.size()==2&&discovered.roms.containsKey(StorePlatform.PSP)&&discovered.roms.containsKey(StorePlatform.PS2));
        check(discovered.emulators.contains(StorePlatform.GBA)&&!discovered.roms.containsKey(StorePlatform.GBA));
        try{CoolRomDiscovery.parse("<html>challenge</html>");throw new AssertionError();}catch(IOException expected){}
        CoolRomProvider p=new CoolRomProvider();
        List<RomProvider.Entry> e=p.parse("<a href='/it/roms/ps2/101/Example.php'>Example &amp; demo</a>"
            +"<a href='/roms/ps2/101/Other.php'>Duplicate</a><a href='https://evil.example/roms/ps2/102/Evil.php'>Bad</a>"
            +"<a href='/roms/psp/102/Other.php'>Other system</a><script><a href='/roms/ps2/103/Hidden.php'>Hidden</a></script>");
        check(e.size()==1&&e.get(0).id.equals("101")&&e.get(0).title.equals("Example & demo"));
        try{p.parse("<html>challenge</html>");throw new AssertionError();}catch(IOException expected){}
        for(StorePlatform system:StorePlatform.values()){
            CoolRomProvider multi=new CoolRomProvider(system);
            String html="<a href='/it/roms/"+system.slug+"/101/Example.php'>Example</a>";
            String foreign=system==StorePlatform.PS2?"gb":"ps2";
            html+="<a href='/roms/"+foreign+"/101/Foreign.php'>Foreign</a>";
            List<RomProvider.Entry> games=multi.parse(html);
            check(games.size()==1&&games.get(0).platform.equals(system.name()));
            check(multi.catalogUrl().equals(system.catalog().toString()));
            try{multi.parse("<a href='/roms/"+foreign+"/101/Foreign.php'>Foreign</a>");throw new AssertionError();}
            catch(IOException expected){}
            File cacheDir=Files.createTempDirectory("coolrom-cache").toFile();
            File cache=new File(cacheDir,system.id+".html");
            try{
                multi.cache(cache,html);
                try{multi.cache(cache,"<html>blocked</html>");throw new AssertionError();}catch(IOException expected){}
                try(InputStream in=new FileInputStream(cache)){check(multi.parse(CoolRomProvider.read(in)).size()==1);}
            }finally{cache.delete();cacheDir.delete();}
        }
        String romsGamesHome="";
        for(StorePlatform system:StorePlatform.values()){
            RomsGamesProvider rg=new RomsGamesProvider(system);
            romsGamesHome+="<a href='"+rg.catalogUrl()+"'>"+system.label+"</a>";
            String uri=RomsGamesProvider.HOME+RomsGamesProvider.slug(system)+"-rom-demo/";
            String html="<a href='"+uri+"'><img src='https://example.org/demo.jpeg' alt='Demo &amp; test'><div>Demo</div></a>";
            List<RomProvider.Entry> games=rg.parse(html);
            check(games.size()==1&&games.get(0).title.equals("Demo & test")&&games.get(0).platform.equals(system.name()));
            check(games.get(0).artworkUrl.equals("https://example.org/demo.jpeg"));
            check(rg.detailTitle("<h1 itemprop='name'>Demo</h1>",uri).equals("Demo"));
            check(rg.nextPage("<a href='"+rg.catalogUrl()+"?page=2&amp;sort=popularity'>Next <i></i></a>").endsWith("?page=2&sort=popularity"));
            try{rg.parse("<a href='https://evil.example/"+RomsGamesProvider.slug(system)+"-rom-demo/'><img alt='Bad'></a>");throw new AssertionError();}catch(IOException expected){}
        }
        check(RomsGamesProvider.discover(romsGamesHome).size()==8);
        check(ProviderRegistry.defaultId(StorePlatform.GBA).equals(ProviderRegistry.ROMS));
        check(ProviderRegistry.defaultId(StorePlatform.PS2).equals(ProviderRegistry.COOL));
        RomsGamesProvider gbaProvider=new RomsGamesProvider(StorePlatform.GBA);
        String detailPage=RomsGamesProvider.HOME+"gameboy-advance-rom-demo/";
        StoreGameMetadata meta=StoreGameMetadata.parseRomsGames("<h1 itemprop='name'>Demo</h1>"+
            "<span class='rating-total-display'>3.83 <span>|</span> 14,495</span>"+
            "<div><img src='https://www.romsgames.net/image/usa-flag.png'>United States (English)</div><div>5.19 MB</div>"+
            "<button>Ignore</button><div>99 GB</div>",gbaProvider,detailPage);
        check(meta.title.equals("Demo")&&meta.locale.equals("United States (English)")&&meta.size.equals("5.19 MB")&&meta.rating.equals("3.83")&&meta.votes.equals("14,495"));
        StoreGameMetadata empty=StoreGameMetadata.parseRomsGames("<h1 itemprop='name'>Demo</h1>",gbaProvider,detailPage);
        check(empty.size.isEmpty()&&empty.rating.isEmpty());
        String cover="https://cache.downloadroms.io/static/465a276ce69d99c8a0993c72972149086d369d28/image.jpeg";
        check(StoreArtworkPolicy.accepts("romsgames",cover));
        check(!StoreArtworkPolicy.accepts("coolrom",cover));
        for(String invalid:new String[]{cover+"?token=x",cover+"#x",cover.replace("https:","http:"),
                cover.replace("cache.downloadroms.io","cache.downloadroms.io.evil.example"),cover.replace("image.jpeg","image.zip"),
                cover.replace("cache.downloadroms.io","user@cache.downloadroms.io"),cover.replace("image.jpeg","%69mage.jpeg")})
            check(!StoreArtworkPolicy.accepts("romsgames",invalid));
        String pngCover="https://cache.downloadroms.io/static/88950ce61d8a0221b9edcb815706230fed1e9015/image.png";
        check(StoreArtworkPolicy.accepts("romsgames",pngCover)&&StoreArtworkPolicy.mime(pngCover).equals("image/png")&&StoreArtworkPolicy.suffix(pngCover).equals(".png"));
        check(StoreArtworkPolicy.dimensions(512,512)&&!StoreArtworkPolicy.dimensions(4096,4096)&&!StoreArtworkPolicy.dimensions(0,32));
        check(StoreArtworkPolicy.key(cover).matches("[0-9a-f]{64}"));
        String detail="https://coolrom.com/roms/ps2/101/Example.php";
        List<String> links=CoolRomProvider.publicDiscLinks("<a href='/files/demo.iso'>Disc</a>"
            +"<a href='https://elsewhere.example/demo.chd'>Other origin</a>"
            +"<a href='/download.php?id=101'>Unknown endpoint</a>"
            +"<a href='/files/demo.chd?token=x'>Token</a>"
            +"<script><a href='/files/hidden.iso'>Hidden</a></script>",detail);
        check(links.size()==1&&links.get(0).equals("https://coolrom.com/files/demo.iso"));
        check(!CoolRomAccess.allowed("User-agent: *\nDisallow: /roms/\n","/roms/ps2/"));
        check(CoolRomAccess.allowed("User-agent: *\nDisallow: /\nAllow: /it/roms/ps2/\n","/it/roms/ps2/"));
        check(CoolRomAccess.allowed("User-agent: *\nDisallow: /\nUser-agent: OpenEmu\nAllow: /\n","/roms/ps2/"));
        check(!CoolRomAccess.allowed("User-agent: *\nDisallow: /*.php$\n","/roms/ps2/101/Example.php"));
        try{CoolRomAccess.allowed("<html>challenge</html>","/roms/ps2/");throw new AssertionError();}catch(IOException expected){}
        String hash="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        check(AuthorizedRomDownload.validate("https://example.org/demo.iso",hash).equals("iso"));
        for(String url:new String[]{"http://example.org/demo.iso","https://example.org/demo.exe","https://user@example.org/demo.chd"}){
            try{AuthorizedRomDownload.validate(url,hash);throw new AssertionError();}catch(IOException expected){}
        }
        String row="Demo\tPS2\thttps://example.org/demo.iso\t"+hash+"\tHomebrew license";
        String feed=AuthorizedRomFeed.HEADER+"\n"+row+"\n"+row+"\n";
        check(AuthorizedRomFeed.parse(feed).size()==1);
        for(String invalid:new String[]{feed.replace("https:","http:"),feed.replace("\tPS2\t","\tUNKNOWN\t"),feed.replace(hash,"bad")}){
            try{AuthorizedRomFeed.parse(invalid);throw new AssertionError();}catch(IOException expected){}
        }
        String[] extensions={"gb","gbc","gba","nds","nes","sfc","cso","chd"};
        StringBuilder all=new StringBuilder(AuthorizedRomFeed.HEADER+"\n");
        int idx=0;
        for(StorePlatform system:StorePlatform.values()){
            String ext=extensions[idx++];
            check(UniversalRomDownload.validate(system,"https://example.org/demo."+ext,hash).equals(ext));
            all.append("Demo\t").append(system.name()).append("\thttps://example.org/demo.").append(ext).append("\t").append(hash).append("\tHomebrew license\n");
        }
        check(AuthorizedRomFeed.parse(all.toString()).size()==8);
        check(UniversalRomDownload.limit(StorePlatform.PSP,"iso")==4L*1024*1024*1024);
        check(UniversalRomDownload.limit(StorePlatform.PS2,"chd")==AuthorizedRomDownload.LIMIT);
        check(UniversalRomDownload.limit(StorePlatform.GBA,"zip")==StagedRom.ARCHIVE_LIMIT);
        try{UniversalRomDownload.validate(StorePlatform.GBA,"https://example.org/demo.iso",hash);throw new AssertionError();}catch(IOException expected){}
        File dir=Files.createTempDirectory("rom-feed").toFile();
        File stored=new File(dir,"feed.tsv");
        try{
            AuthorizedRomFeed.persist(stored,feed);
            try(InputStream in=new FileInputStream(stored)){check(AuthorizedRomFeed.parse(AuthorizedRomFeed.read(in)).size()==1);}
        }finally{stored.delete();dir.delete();}
        File f=Files.createTempFile("disc",".iso").toFile();
        try{
            try(RandomAccessFile r=new RandomAccessFile(f,"rw")){r.setLength(17*2048);r.seek(16*2048);r.write(new byte[]{1,67,68,48,48,49,1});}
            AuthorizedRomDownload.verifyHeader(f,"iso");
            try{AuthorizedRomDownload.verifyHeader(f,"chd");throw new AssertionError();}catch(IOException expected){}
        }finally{f.delete();}
        File root=Files.createTempDirectory("store-import").toFile();
        try{
            byte[] gba=new byte[1024];gba[0xb2]=(byte)0x96;
            int checksum=0;for(int i=0xa0;i<=0xbc;i++)checksum-=gba[i]&255;
            gba[0xbd]=(byte)(checksum-0x19);
            File folder=UniversalRomDownload.folder(root,StorePlatform.GBA);check(folder.mkdirs());
            File tmp=new File(folder,"fixture.tmp");
            try(java.util.zip.ZipOutputStream zip=new java.util.zip.ZipOutputStream(new FileOutputStream(tmp))){
                zip.putNextEntry(new java.util.zip.ZipEntry("../synthetic.gba"));zip.write(gba);zip.closeEntry();
            }
            File archive=new File(folder,AuthorizedRomDownload.hash(tmp)+".zip");check(tmp.renameTo(archive));
            UniversalRomDownload.screen(StorePlatform.GBA,archive,"zip");
            try{UniversalRomDownload.screen(StorePlatform.GB,archive,"zip");throw new AssertionError();}catch(IOException expected){}
            check(UniversalRomDownload.count(root)==1);
            File installed=UniversalRomDownload.installCartridge(root,StorePlatform.GBA,archive);
            check(installed.getParentFile().equals(new File(root,"roms/gba")));
            check(installed.length()==gba.length&&archive.isFile());
            File raw=new File(folder,AuthorizedRomDownload.hash(installed)+".gba");
            try(FileOutputStream out=new FileOutputStream(raw)){out.write(gba);}
            check(UniversalRomDownload.installCartridge(root,StorePlatform.GBA,raw).equals(installed));
            Thread.currentThread().interrupt();
            try{StagedRom.read(new ByteArrayInputStream(gba),"demo.gba",folder);throw new AssertionError();}
            catch(InterruptedIOException expected){}finally{Thread.interrupted();}
            check(UniversalRomDownload.installCartridge(root,StorePlatform.GBA,archive).equals(installed));
            check(!new File(root,"synthetic.gba").exists());
            try(FileOutputStream out=new FileOutputStream(archive)){out.write(gba);}
            try{UniversalRomDownload.installCartridge(root,StorePlatform.GBA,archive);throw new AssertionError();}catch(IOException expected){}
        }finally{deleteTree(root);}
        System.out.println("ROM catalog/authorized download fixture passed");
    }
}
