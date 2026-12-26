package com.cogwork.cogworkbridge.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValueSettingsRenderTest {
    @Test
    void windowCoordinatesRoundTripEvenForUnevenDisplayDimensions() {
        assertGuiRoundTrip(960, 480);
        assertGuiRoundTrip(961, 481);
        assertGuiRoundTrip(541, 271);
        assertGuiRoundTrip(1080, 360);
    }

    static final class RemappedMouse {
        public static void addMoveEvent(double x, double y) { }
    }

    @Test
    void detectsGlfwCallbackWithoutDependingOnPackageName() {
        assertFalse(ValueSettingsRender.usesGlfwCursor(org.lwjgl.input.Mouse.class));
        assertTrue(ValueSettingsRender.usesGlfwCursor(RemappedMouse.class));
    }

    @Test
    void bothDirectionRowsRoundTripThroughNativeAndGlfwMouseEvents() {
        for (int height : new int[] {540, 541, 1080, 1081}) {
            for (int scale = 1; scale <= 4; scale++) {
                int guiHeight = (height + scale - 1) / scale;
                int top = (guiHeight - 22) / 2;
                for (int y : new int[] {top + 5, top + 16}) {
                    int nativeY = ValueSettingsRender.cursorWindowY(y, guiHeight, height, false);
                    int glfwY = ValueSettingsRender.cursorWindowY(y, guiHeight, height, true);
                    assertEquals(y, guiHeight - 1 - nativeY * guiHeight / height);
                    assertEquals(y, guiHeight - 1 - (height - glfwY) * guiHeight / height);
                }
            }
        }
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
