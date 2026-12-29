package biz.craftline.server.feature.businesstype.domain.model;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Optional alternate names used only for catalog search. */
public final class CatalogSearchNames {
    public static final int MAX_NAMES = 20;
    public static final int MAX_LENGTH = 80;

    private CatalogSearchNames() {}

    /** Null stays null so an omitted update keeps the stored names. */
    public static List<String> clean(List<String> raw) {
        if (raw == null) return null;
        LinkedHashMap<String, String> unique = new LinkedHashMap<>();
        for (String value : raw) {
            if (value == null) continue;
            String name = value.trim().replaceAll("\\s+", " ");
            if (name.isEmpty()) continue;
            if (name.length() > MAX_LENGTH) {
                throw new IllegalArgumentException("Each search name can be at most 80 characters");
            }
            unique.putIfAbsent(name.toLowerCase(Locale.ROOT), name);
        }
        if (unique.size() > MAX_NAMES) {
            throw new IllegalArgumentException("Use at most 20 search names");
        }
        return List.copyOf(unique.values());
    }

    public static List<String> orEmpty(List<String> names) {
        return names == null ? List.of() : names;
    }

    public static boolean matches(String keyword, String... fields) {
        return matches(keyword, fields == null ? List.of() : List.of(fields));
    }

    public static boolean matches(String keyword, Iterable<String> fields) {
        String query = normalize(keyword);
        if (query.isEmpty()) return true;
        StringBuilder haystack = new StringBuilder();
        if (fields != null) {
            for (String field : fields) {
                if (field != null && !field.isBlank()) haystack.append(' ').append(field);
            }
        }
        String text = normalize(haystack.toString());
        for (String token : query.split(" ")) {
            if (!text.contains(token)) return false;
        }
        return true;
    }

    public static String normalize(String value) {
        if (value == null) return "";
        String folded = Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        return folded.replaceAll("[^\\p{L}\\p{N}\\p{M}]+", " ").trim().replaceAll("\\s+", " ");
    }

    public static List<String> fields(String... values) {
        List<String> fields = new ArrayList<>();
        if (values != null) {
            for (String value : values) if (value != null) fields.add(value);
        }
        return fields;
    }
}
