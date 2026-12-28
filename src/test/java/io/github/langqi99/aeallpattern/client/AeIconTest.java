package io.github.langqi99.aeallpattern.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import appeng.client.gui.Icon;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** AE2 still names icons that its 1.21.1 texture no longer draws; they show up as a pink square. */
class AeIconTest {
    private static final int PLACEHOLDER = 0xFFFFBEAA;
    private static final Pattern USED_ICON = Pattern.compile("\\bIcon\\.([A-Z][A-Z0-9_]*)");

    @Test
    void ae2DrawsEveryIconThatOurScreensUse() throws IOException {
        BufferedImage sheet;
        try (InputStream stream = Icon.class.getResourceAsStream("/assets/ae2/textures/guis/states.png")) {
            sheet = ImageIO.read(stream);
        }
        List<String> notDrawn = usedIcons().stream()
                .map(Icon::valueOf)
                .filter(icon -> sheet.getRGB(icon.x + icon.width / 2, icon.y + icon.height / 2) == PLACEHOLDER)
                .map(Icon::name)
                .toList();
        assertEquals(List.of(), notDrawn);
    }

    private static Set<String> usedIcons() throws IOException {
        Set<String> names = new TreeSet<>();
        try (Stream<Path> sources = Files.walk(Path.of("src/main/java"))) {
            for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
                Matcher matcher = USED_ICON.matcher(Files.readString(source));
                while (matcher.find()) {
                    names.add(matcher.group(1));
                }
            }
        }
        return names;
    }
}
