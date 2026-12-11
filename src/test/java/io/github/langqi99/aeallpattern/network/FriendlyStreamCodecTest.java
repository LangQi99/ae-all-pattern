package io.github.langqi99.aeallpattern.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class FriendlyStreamCodecTest {
    private static final FriendlyStreamCodec<String> CODEC = FriendlyStreamCodec.of(
            (buffer, value) -> {
                if (value.equals("bad")) {
                    throw new IllegalArgumentException("cannot encode");
                }
                buffer.writeUtf(value);
            },
            buffer -> buffer.readUtf());

    @Test
    void allValuesEncode() {
        assertTrue(CODEC.encodesAll(List.of("a", "b", "c")));
        assertTrue(CODEC.encodesAll(List.of()));
    }

    @Test
    void oneLaterValueThatFailsMakesTheWholeBatchFail() {
        // An upload sends nothing unless every page encodes, so a failing later page can never
        // leave earlier pages stranded on the server.
        assertFalse(CODEC.encodesAll(List.of("a", "b", "bad")));
    }
}
