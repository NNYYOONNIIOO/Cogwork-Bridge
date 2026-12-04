package com.cogwork.cogworkbridge.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ValueSettingsRenderTest {
    @Test
    void windowCoordinatesRoundTripEvenForUnevenDisplayDimensions() {
        assertGuiRoundTrip(960, 480);
        assertGuiRoundTrip(961, 481);
        assertGuiRoundTrip(541, 271);
        assertGuiRoundTrip(1080, 360);
    }

    @Test
    void cursorStaysInBounds() {
        assertEquals(0, ValueSettingsRender.toWindowCoordinate(-1, 480, 960));
        assertEquals(958, ValueSettingsRender.toWindowCoordinate(480, 480, 960));
    }

    private static void assertGuiRoundTrip(int windowExtent, int guiExtent) {
        for (int guiCoordinate = 0; guiCoordinate < guiExtent; guiCoordinate++) {
            int windowCoordinate = ValueSettingsRender.toWindowCoordinate(guiCoordinate, guiExtent, windowExtent);
            assertEquals(guiCoordinate, windowCoordinate * guiExtent / windowExtent);
        }
    }
}
