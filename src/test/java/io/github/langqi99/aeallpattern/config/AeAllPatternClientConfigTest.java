package io.github.langqi99.aeallpattern.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.CommentedConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class AeAllPatternClientConfigTest {
    @AfterEach
    void unload() {
        AeAllPatternClientConfig.SPEC.setConfig(null);
    }

    @Test
    void missingIngredientsAreListedByDefault() {
        assertFalse(AeAllPatternClientConfig.SHORT_MISSING_MESSAGE.getDefault());
    }

    @Test
    void theButtonDoesNothingWhileTheConfigIsNotLoaded() {
        AeAllPatternClientConfig.setShortMissingMessage(true);
        assertFalse(AeAllPatternClientConfig.shortMissingMessage());
    }

    @Test
    void theChoiceIsWrittenToTheConfig() {
        CommentedConfig file = CommentedConfig.inMemory();
        AeAllPatternClientConfig.SPEC.setConfig(file);

        AeAllPatternClientConfig.setShortMissingMessage(true);
        assertTrue(AeAllPatternClientConfig.shortMissingMessage());
        assertEquals(true, file.get("craftConfirm.shortMissingMessage"));

        AeAllPatternClientConfig.setShortMissingMessage(false);
        assertFalse(AeAllPatternClientConfig.shortMissingMessage());
        assertEquals(false, file.get("craftConfirm.shortMissingMessage"));
    }
}
