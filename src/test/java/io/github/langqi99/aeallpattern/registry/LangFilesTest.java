package io.github.langqi99.aeallpattern.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Keeps the German translation complete and its format placeholders identical to English. */
class LangFilesTest {
    private static final Path LANG = Path.of("src/main/resources/assets/aeallpattern/lang");
    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+\\$)?[sd%]");

    private static JsonObject load(String language) throws IOException {
        return JsonParser.parseString(Files.readString(LANG.resolve(language + ".json"))).getAsJsonObject();
    }

    private static Set<String> difference(Set<String> left, Set<String> right) {
        Set<String> result = new TreeSet<>(left);
        result.removeAll(right);
        return result;
    }

    private static List<String> placeholders(String value) {
        List<String> found = new ArrayList<>();
        Matcher matcher = PLACEHOLDER.matcher(value);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        found.sort(null);
        return found;
    }

    @Test
    void germanHasEveryEnglishKey() throws IOException {
        JsonObject en = load("en_us");
        JsonObject de = load("de_de");
        assertEquals(Set.of(), difference(en.keySet(), de.keySet()), "missing in de_de");
        assertEquals(Set.of(), difference(de.keySet(), en.keySet()), "orphaned in de_de");
    }

    @Test
    void placeholdersMatchEnglish() throws IOException {
        JsonObject en = load("en_us");
        JsonObject de = load("de_de");
        for (String key : en.keySet()) {
            if (de.has(key)) {
                assertEquals(placeholders(en.get(key).getAsString()),
                        placeholders(de.get(key).getAsString()), key);
            }
        }
    }

    /** German text must use AE2's own German names, or players cannot find the items in JEI/EMI. */
    @Test
    void germanUsesAe2Terminology() throws IOException {
        List<String> nonAe2Terms = List.of("Musteranbieter", "Molekularer Assembler", "Crafting-CPU",
                "Crafting-Terminal", "Certus-Quarz", "Herstellungsmuster", "Verarbeitungsmuster",
                "Handbuch öffnen", "anvisierst");
        List<String> texts = new ArrayList<>();
        load("de_de").entrySet().forEach(entry -> texts.add(entry.getKey() + ": " + entry.getValue().getAsString()));
        Path guide = Path.of("src/main/resources/assets/aeallpattern/guides/aeallpattern/guide/_de_de");
        try (var pages = Files.list(guide)) {
            for (Path page : pages.toList()) {
                texts.add(page.getFileName() + ": " + Files.readString(page));
            }
        }
        List<String> offending = new ArrayList<>();
        for (String text : texts) {
            for (String term : nonAe2Terms) {
                if (text.contains(term)) {
                    offending.add(term + " in " + text.substring(0, Math.min(80, text.length())));
                }
            }
        }
        assertEquals(List.of(), offending);
    }

    @Test
    void noEmptyValues() throws IOException {
        JsonObject de = load("de_de");
        for (String key : de.keySet()) {
            assertFalse(de.get(key).getAsString().isBlank(), key);
        }
    }
}
