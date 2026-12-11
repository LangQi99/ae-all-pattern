package io.github.langqi99.aeallpattern.util;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * In a production Forge launch Minecraft members carry SRG names ({@code BlockEntity#getLevel} is
 * {@code m_58904_}), so a name-based reflective lookup of a Minecraft member fails there while
 * still working with Mojang names in dev. Minecraft members must be called typed, which the build
 * reobfuscates correctly.
 */
class MinecraftReflectionScanTest {
    private static final String MEMBERS =
            "getLevel|getBlockPos|isRemoved|setChanged|getBlockState|level|worldPosition|remove";

    private static final Pattern REFLECTIVE_CALL = Pattern.compile(
            "(?:[\\w$]*(?:invoke|field)|getMethod|getDeclaredMethod|getDeclaredField|getField)"
                    + "\\s*\\([^;]*?\"(?:" + MEMBERS + ")\"");

    @Test
    void noReflectiveCallsByMinecraftMemberName() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : (Iterable<Path>) files.filter(path -> path.toString().endsWith(".java"))::iterator) {
                String source = Files.readString(file);
                Matcher matcher = REFLECTIVE_CALL.matcher(source);
                while (matcher.find()) {
                    int line = 1 + (int) source.substring(0, matcher.start()).chars().filter(c -> c == '\n').count();
                    offenders.add(file.toString().replace('\\', '/') + ":" + line + "  "
                            + matcher.group().replaceAll("\\s+", " "));
                }
            }
        }
        assertTrue(offenders.isEmpty(),
                "Minecraft members must not be looked up by name (SRG names in production):\n"
                        + String.join("\n", offenders));
    }
}
