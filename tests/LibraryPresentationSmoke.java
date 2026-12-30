package io.openemu.mobile;
public final class LibraryPresentationSmoke {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        check(LibraryPresentation.columns(280,true)==2,"320dp phone");
        check(LibraryPresentation.columns(220,true)==1,"narrow screen");
        check(LibraryPresentation.columns(560,true)==4,"tablet");
        check(LibraryPresentation.columns(2000,true)==5,"maximum columns");
        check(LibraryPresentation.columns(560,false)==1,"list");
        check(LibraryPresentation.nextLimit(48)==96,"page size");
        check(LibraryPresentation.nextLimit(Integer.MAX_VALUE)==Integer.MAX_VALUE,"overflow");
        check(LibraryPresentation.count(48,70,100,false).equals("48 of 70 matching games"),"paged count");
        check(LibraryPresentation.count(5,5,20,true).equals("5 of 20 favorites"),"filtered count");
        check(LibraryPresentation.count(5,5,5,false).equals("5 games"),"all count");
        System.out.println("Library adaptive columns, pagination and counts passed");
    }
}
