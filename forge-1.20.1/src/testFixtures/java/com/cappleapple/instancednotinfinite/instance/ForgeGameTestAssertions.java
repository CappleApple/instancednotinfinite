package com.cappleapple.instancednotinfinite.instance;

import java.util.Objects;
import net.minecraft.gametest.framework.GameTestHelper;

/** Equality assertions retained from the newer GameTest API for the Forge runtime fixtures. */
public final class ForgeGameTestAssertions {
    private ForgeGameTestAssertions() { }

    public static void equal(GameTestHelper helper, Object actual, Object expected, String message) {
        helper.assertTrue(Objects.equals(actual, expected), message + ": expected " + expected + ", got " + actual);
    }
}
