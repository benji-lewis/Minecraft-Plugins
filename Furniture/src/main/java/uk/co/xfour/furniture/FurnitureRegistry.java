package uk.co.xfour.furniture;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure utility helpers for furniture keys, limits and command arguments.
 */
public final class FurnitureRegistry {
    /**
     * The largest amount a single {@code /furniture give} invocation may hand out (one full inventory).
     */
    public static final int MAX_GIVE_AMOUNT = 36 * 64;

    private static final Pattern ITEM_KEY_PATTERN = Pattern.compile("[a-z0-9._-]+");

    private FurnitureRegistry() {
    }

    /**
     * Normalises the configured maximum items per module.
     *
     * @param limit the configured limit
     * @return the normalised limit between 4 and 48
     */
    public static int normaliseLimit(int limit) {
        if (limit < 4) {
            return 4;
        }
        if (limit > 48) {
            return 48;
        }
        return limit;
    }

    /**
     * Checks whether a configured furniture key can be used in namespaced keys (recipes and stored data).
     *
     * @param key the configured item key
     * @return true if the key is non-empty and only contains {@code a-z}, {@code 0-9}, {@code .}, {@code _}
     *     and {@code -}
     */
    public static boolean isValidItemKey(String key) {
        return key != null && ITEM_KEY_PATTERN.matcher(key).matches();
    }

    /**
     * Applies the per-module item limit to a configured item list, dropping blank entries and duplicates.
     *
     * @param items the configured item keys, in configuration order
     * @param limit the already normalised maximum number of items
     * @return the item keys that should be loaded, in configuration order
     */
    public static List<String> limitItems(List<String> items, int limit) {
        Set<String> unique = new LinkedHashSet<>();
        for (String item : items) {
            if (item == null || item.isBlank()) {
                continue;
            }
            if (unique.size() >= limit) {
                break;
            }
            unique.add(item.trim());
        }
        return new ArrayList<>(unique);
    }

    /**
     * Converts a furniture key such as {@code oak-armchair} into a display name such as {@code Oak Armchair}.
     *
     * @param key the furniture key
     * @return the human-readable display name
     */
    public static String toDisplayName(String key) {
        StringBuilder builder = new StringBuilder();
        for (String part : key.split("[-_.]")) {
            if (part.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(part.substring(0, 1).toUpperCase(Locale.ROOT)).append(part.substring(1));
        }
        return builder.toString();
    }

    /**
     * Builds the chunk data key name used to remember which furniture item occupies a block.
     *
     * @param x the block x coordinate
     * @param y the block y coordinate
     * @param z the block z coordinate
     * @return the key name, unique per block position
     */
    public static String blockKeyName(int x, int y, int z) {
        return "furniture-block-" + x + "-" + y + "-" + z;
    }

    /**
     * Parses the amount argument of the give command.
     *
     * @param argument the raw argument
     * @return the amount, or -1 if the argument is not a whole number between 1 and {@link #MAX_GIVE_AMOUNT}
     */
    public static int parseGiveAmount(String argument) {
        try {
            int amount = Integer.parseInt(argument.trim());
            return amount >= 1 && amount <= MAX_GIVE_AMOUNT ? amount : -1;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    /**
     * Splits an amount into stack sizes no larger than the maximum stack size.
     *
     * @param amount the total number of items
     * @param maxStackSize the maximum stack size of the item
     * @return the stack sizes, summing to the amount
     */
    public static List<Integer> splitIntoStacks(int amount, int maxStackSize) {
        List<Integer> stacks = new ArrayList<>();
        int size = Math.max(1, maxStackSize);
        int remaining = amount;
        while (remaining > 0) {
            int stack = Math.min(size, remaining);
            stacks.add(stack);
            remaining -= stack;
        }
        return stacks;
    }
}
