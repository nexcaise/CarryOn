package tschipp.carryon.pnx;

import java.util.HashMap;
import java.util.Map;

/**
 * User-facing plugin messages. The Java edition sends all of its feedback
 * through the client render layer; on Bedrock there is no client code, so
 * feedback is sent as chat / action bar text by the server instead.
 * Two locales are bundled: English (upstream default) and Indonesian.
 */
public final class Messages {

    private static final Map<String, Map<String, String>> LOCALES = new HashMap<>();

    static {
        Map<String, String> en = new HashMap<>();
        en.put("picked-block", "\u00a7aCarrying %s\u00a77 - tap a block to place it down");
        en.put("picked-entity", "\u00a7aCarrying %s\u00a77 - tap a block to place it down");
        en.put("picked-player", "\u00a7aCarrying %s\u00a77 - tap a block to put them down");
        en.put("placed-block", "\u00a77Placed the %s");
        en.put("placed-entity", "\u00a77Placed the %s");
        en.put("placed-player", "\u00a77Put down %s");
        en.put("stacked", "\u00a77Stacked the %s on top");
        en.put("failed", "\u00a7cYou can't do that right now");
        en.put("cleared-self", "\u00a77Cleared your carried object");
        en.put("cleared-others", "\u00a77Cleared %s carried object(s)");
        en.put("placed-others", "\u00a77Placed %s carried object(s)");
        en.put("not-carrying", "\u00a7c%s is not carrying anything");
        en.put("player-not-found", "\u00a7cPlayer not found: %s");
        en.put("no-permission", "\u00a7cYou do not have permission to do that");
        en.put("usage", "\u00a77Usage: /carryon <debug|clear|place> [player]");
        en.put("debug-type", "Carrying: %s");
        en.put("debug-block", "Block: %s (%s)");
        en.put("debug-block-entity", "Block entity NBT: %s");
        en.put("debug-entity", "Entity: %s");
        en.put("debug-entity-nbt", "Entity NBT: %s");
        en.put("command-help", "\u00a77Usage: /carryon <debug|clear|place> [player]");
        en.put("cleared", "\u00a7aCleared %s Item(s)!");
        en.put("placed", "\u00a7aPlaced %s Item(s)!");
        en.put("debug-info", "\u00a77%s is carrying: %s");
        LOCALES.put("en", en);

        Map<String, String> id = new HashMap<>();
        id.put("picked-block", "\u00a7aSedang membawa %s\u00a77 - ketuk blok untuk menaruhnya");
        id.put("picked-entity", "\u00a7aSedang membawa %s\u00a77 - ketuk blok untuk menaruhnya");
        id.put("picked-player", "\u00a7aSedang membawa %s\u00a77 - ketuk blok untuk menurunkannya");
        id.put("placed-block", "\u00a77Menaruh %s");
        id.put("placed-entity", "\u00a77Menaruh %s");
        id.put("placed-player", "\u00a77Menurunkan %s");
        id.put("stacked", "\u00a77Menumpuk %s di atasnya");
        id.put("failed", "\u00a7cTidak bisa melakukan itu sekarang");
        id.put("cleared-self", "\u00a77Objek yang dibawa sudah dihapus");
        id.put("cleared-others", "\u00a77Menghapus objek yang dibawa %s pemain");
        id.put("placed-others", "\u00a77Menaruh kembali objek yang dibawa %s pemain");
        id.put("not-carrying", "\u00a7c%s tidak sedang membawa apa-apa");
        id.put("player-not-found", "\u00a7cPemain tidak ditemukan: %s");
        id.put("no-permission", "\u00a7cKamu tidak punya izin untuk itu");
        id.put("usage", "\u00a77Penggunaan: /carryon <debug|clear|place> [pemain]");
        id.put("debug-type", "Sedang membawa: %s");
        id.put("debug-block", "Blok: %s (%s)");
        id.put("debug-block-entity", "NBT block entity: %s");
        id.put("debug-entity", "Entity: %s");
        id.put("debug-entity-nbt", "NBT entity: %s");
        id.put("command-help", "\u00a77Penggunaan: /carryon <debug|clear|place> [pemain]");
        id.put("cleared", "\u00a7aMenghapus %s Item!");
        id.put("placed", "\u00a7aMenaruh %s Item!");
        id.put("debug-info", "\u00a77%s sedang membawa: %s");
        LOCALES.put("id", id);
    }

    private final Map<String, String> strings;

    public Messages(String language) {
        Map<String, String> selected = LOCALES.get(language);
        this.strings = selected != null ? selected : LOCALES.get("en");
    }

    public String get(String key, Object... args) {
        String value = strings.get(key);
        if (value == null) {
            value = LOCALES.get("en").getOrDefault(key, key);
        }
        if (args.length > 0) {
            value = String.format(value, args);
        }
        return value;
    }
}
