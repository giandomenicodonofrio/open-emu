package io.openemu.mobile;

public final class CatalogIndexPolicySmoke {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        check(CatalogIndexPolicy.normalize("  POKÉMON: Fire-Red  ").equals("pokemon fire red"));
        check(CatalogIndexPolicy.normalize("Été & Café").equals("ete cafe"));
        check(CatalogIndexPolicy.normalize("日本語").equals("日本語"));
        check(CatalogIndexPolicy.query(null).isEmpty());
        check(CatalogIndexPolicy.query("  SUPER   MARIO  ").equals("super mario"));
        check(CatalogIndexPolicy.provider("romsgames")&&CatalogIndexPolicy.provider("coolrom"));
        check(!CatalogIndexPolicy.provider(null)&&!CatalogIndexPolicy.provider("other"));
        System.out.println("Catalog index normalization fixture passed");
    }
}
