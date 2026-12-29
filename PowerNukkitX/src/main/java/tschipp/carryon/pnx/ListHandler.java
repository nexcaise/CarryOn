package tschipp.carryon.pnx;

import org.powernukkitx.block.Block;
import org.powernukkitx.entity.Entity;

import java.util.ArrayList;
import java.util.List;

/**
 * Black-/whitelist matching, ported from the Java edition's ListHandler.
 * Entries are Bedrock identifiers, optionally containing {@code *} wildcards
 * (matched as ordered substrings, exactly like upstream's StringHelper), or
 * {@code #tag} block tags (checked through {@link Block#hasTag(String)}).
 * Entity {@code #tag} entries fall back to the entity's scoreboard tags,
 * as Bedrock entity-type tags are not exposed by the server API.
 */
public class ListHandler {

    private List<String> forbiddenTiles = new ArrayList<>();
    private List<String> forbiddenEntities = new ArrayList<>();
    private List<String> forbiddenStacking = new ArrayList<>();
    private List<String> allowedTiles = new ArrayList<>();
    private List<String> allowedEntities = new ArrayList<>();
    private List<String> allowedStacking = new ArrayList<>();

    public void init(CarryConfig config) {
        this.forbiddenTiles = normalize(config.forbiddenTiles);
        this.forbiddenEntities = normalize(config.forbiddenEntities);
        this.forbiddenStacking = normalize(config.forbiddenStacking);
        this.allowedTiles = normalize(config.allowedBlocks);
        this.allowedEntities = normalize(config.allowedEntities);
        this.allowedStacking = normalize(config.allowedStacking);
    }

    private static List<String> normalize(List<String> entries) {
        List<String> result = new ArrayList<>();
        if (entries == null) {
            return result;
        }
        for (String entry : entries) {
            if (entry == null) {
                continue;
            }
            String trimmed = entry.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (!trimmed.startsWith("#") && !trimmed.contains(":")) {
                trimmed = "minecraft:" + trimmed;
            }
            result.add(trimmed);
        }
        return result;
    }

    public boolean isPermitted(Block block, CarryConfig.Settings settings) {
        if (settings.useWhitelistBlocks) {
            return matchesBlock(block, allowedTiles);
        }
        return !matchesBlock(block, forbiddenTiles);
    }

    public boolean isPermitted(Entity entity, CarryConfig.Settings settings) {
        if (settings.useWhitelistEntities) {
            return matchesEntity(entity, allowedEntities);
        }
        return !matchesEntity(entity, forbiddenEntities);
    }

    public boolean isStackingPermitted(Entity entity, CarryConfig.Settings settings) {
        if (settings.useWhitelistStacking) {
            return matchesEntity(entity, allowedStacking);
        }
        return !matchesEntity(entity, forbiddenStacking);
    }

    private static boolean matchesBlock(Block block, List<String> entries) {
        String id = block.getId();
        for (String entry : entries) {
            if (entry.startsWith("#")) {
                if (block.hasTag(entry.substring(1))) {
                    return true;
                }
            } else if (matches(entry, id)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesEntity(Entity entity, List<String> entries) {
        String id = entity.getIdentifier();
        for (String entry : entries) {
            if (entry.startsWith("#")) {
                if (entity.hasTag(entry.substring(1))) {
                    return true;
                }
            } else if (matches(entry, id)) {
                return true;
            }
        }
        return false;
    }

    static boolean matches(String pattern, String id) {
        if (pattern.indexOf('*') < 0) {
            return pattern.equals(id);
        }
        String[] segments = pattern.split("\\*", -1);
        List<String> literals = new ArrayList<>();
        for (String segment : segments) {
            if (!segment.isEmpty()) {
                literals.add(segment);
            }
        }
        return matchesWildcards(id, literals.toArray(new String[0]));
    }

    /** Ordered-substring wildcard check, identical to upstream StringHelper. */
    static boolean matchesWildcards(String str, String[] wildcards) {
        for (String w : wildcards) {
            if (!str.contains(w)) {
                return false;
            }
            int i = str.indexOf(w);
            str = str.substring(i + w.length());
        }
        return true;
    }
}
