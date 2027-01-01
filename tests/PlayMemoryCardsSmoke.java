package io.openemu.mobile;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public final class PlayMemoryCardsSmoke {
    static void check(boolean b){if(!b)throw new AssertionError();}
    interface Action{void run()throws IOException;}
    static void rejects(Action a)throws IOException{try{a.run();throw new AssertionError("Expected refusal");}catch(IOException expected){}}
    static byte[] archive(String prefix,String name,String text)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(bytes)){
            z.putNextEntry(new ZipEntry(prefix));z.closeEntry();
            z.putNextEntry(new ZipEntry(prefix+name));z.write(text.getBytes("UTF-8"));z.closeEntry();
        }
        return bytes.toByteArray();
    }
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("play-cards").toFile();
        try{
            PlayMemoryCards cards=new PlayMemoryCards(root);
            File vfs=new File(root,"ps2-play/Play Data Files/vfs");
            File current=new File(vfs,"mc0"),previous=new File(vfs,"mc0.previous");
            String prefix="openemu-play-card-v1/mc0/";
            cards.restoreCard(0,new ByteArrayInputStream(archive(prefix,"GAME/save","one")));
            check(Files.readString(new File(current,"GAME/save").toPath()).equals("one"));
            ByteArrayOutputStream exported=new ByteArrayOutputStream();cards.exportCard(0,false,exported);
            rejects(()->cards.restoreCard(1,new ByteArrayInputStream(exported.toByteArray())));
            byte[] truncated=Arrays.copyOf(exported.toByteArray(),exported.size()-22);
            rejects(()->cards.restoreCard(0,new ByteArrayInputStream(truncated)));
            rejects(()->cards.restoreCard(0,new ByteArrayInputStream(archive(prefix,"../escape","bad"))));
            check(!previous.exists()&&new File(current,"GAME/save").isFile());
            cards.restoreCard(0,new ByteArrayInputStream(archive(prefix,"GAME/save","two")));
            check(Files.readString(new File(previous,"GAME/save").toPath()).equals("one"));
            check(Files.readString(new File(current,"GAME/save").toPath()).equals("two"));
            rejects(()->cards.restoreCard(0,new ByteArrayInputStream(exported.toByteArray())));
            ByteArrayOutputStream old=new ByteArrayOutputStream();cards.exportCard(0,true,old);
            cards.clearPrevious(0);check(!previous.exists());
            cards.restoreCard(0,new ByteArrayInputStream(old.toByteArray()));
            check(Files.readString(new File(current,"GAME/save").toPath()).equals("one"));
            File displaced=new File(vfs,"test-displaced");
            check(current.renameTo(displaced));cards.recover();
            check(!previous.exists()&&Files.readString(new File(current,"GAME/save").toPath()).equals("two"));
            check(!new File(root,"ps2-diagnostic").exists());
            System.out.println("Play virtual memory cards fixture passed");
        }finally{
            try(java.util.stream.Stream<Path> paths=Files.walk(root.toPath())){
                for(Path f:(Iterable<Path>)paths.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(f);
            }
        }
    }
}
