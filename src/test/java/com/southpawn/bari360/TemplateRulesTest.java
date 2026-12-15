package com.southpawn.bari360;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Guards the UI rules in AGENTS.md: these mistakes render fine but show wrong content or break the design system. */
class TemplateRulesTest {

    private static final Path ROOT = Path.of("src/main/resources/templates");
    // th:if/unless/case on the same element as th:replace/insert: the replace wins and the condition is silently ignored
    private static final Pattern COND_WITH_REPLACE = Pattern.compile(
            "<[^>]*(th:(if|unless|case)=\"[^\"]*\"[^>]*th:(replace|insert)=|th:(replace|insert)=\"[^\"]*\"[^>]*th:(if|unless|case)=)[^>]*>");
    private static final Pattern HEX_COLOUR = Pattern.compile("#[0-9a-fA-F]{3}\\b|#[0-9a-fA-F]{6}\\b|#[0-9a-fA-F]{8}\\b");
    private static final Pattern INLINE_STYLE = Pattern.compile("\\sstyle=\"");

    private static List<Path> templates() throws IOException {
        try (Stream<Path> s = Files.walk(ROOT)) {
            return s.filter(p -> p.toString().endsWith(".html")).toList();
        }
    }

    private static List<String> offences(Pattern p, boolean skipEntities) throws IOException {
        List<String> out = new ArrayList<>();
        for (Path t : templates()) {
            String text = Files.readString(t);
            var m = p.matcher(text);
            while (m.find()) {
                String hit = m.group();
                if (skipEntities && text.charAt(m.start() - 1) == '&') continue; // &#39; style entities
                out.add(ROOT.relativize(t) + ": " + hit.strip().substring(0, Math.min(90, hit.strip().length())));
            }
        }
        return out;
    }

    @Test
    void noConditionOnTheSameElementAsThReplace() throws IOException {
        var bad = offences(COND_WITH_REPLACE, false);
        assertTrue(bad.isEmpty(), "Wrap th:replace in an outer th:if/th:case element: " + bad);
    }

    @Test
    void noHardCodedColoursOrInlineStyles() throws IOException {
        var bad = offences(HEX_COLOUR, true);
        bad.addAll(offences(INLINE_STYLE, false));
        assertTrue(bad.isEmpty(), "Use CSS variables from bari360.css: " + bad);
    }
}
