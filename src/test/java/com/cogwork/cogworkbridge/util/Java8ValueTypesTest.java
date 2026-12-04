package com.cogwork.cogworkbridge.util;

import com.cogwork.cogworkbridge.content.contraptions.glue.GridPos;
import com.cogwork.cogworkbridge.content.contraptions.transform.ContraptionTransform.Point;
import com.cogwork.cogworkbridge.content.kinetics.sequencer.SequencerInstruction;
import com.cogwork.cogworkbridge.kinetic.KineticGeometry;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Java8ValueTypesTest {
    @Test
    void gridPositionsKeepComponentEqualityAndHashing() {
        GridPos key = new GridPos(1, -2, 3);
        Map<GridPos, String> byPosition = new HashMap<>();
        byPosition.put(key, "glued");
        assertEquals("glued", byPosition.get(new GridPos(1, -2, 3)));
        assertEquals(31 * (31 * 1 - 2) + 3, key.hashCode());
        assertNotEquals(key, new GridPos(1, -2, 4));
        assertEquals("GridPos[x=1, y=-2, z=3]", key.toString());
    }

    @Test
    void floatingPointComponentsMatchRecordEquality() {
        Point positive = new Point(0D, Double.NaN, 1D);
        Point negative = new Point(-0D, Double.NaN, 1D);
        Point alternateNaN = new Point(0D, Double.longBitsToDouble(0x7FF0000000000010L), 1D);
        assertNotEquals(positive, negative);
        assertEquals(positive, alternateNaN);
        assertEquals(positive.hashCode(), alternateNaN.hashCode());
    }

    @Test
    void kineticBlockCopiesItsFacesAndDoesNotExposeMutableState() {
        EnumSet<KineticGeometry.Face> faces = EnumSet.of(KineticGeometry.Face.POSITIVE_X);
        KineticGeometry.Block block = new KineticGeometry.Block(KineticGeometry.Axis.X, KineticGeometry.Kind.SHAFT, faces);
        faces.clear();
        assertTrue(block.hasShaft(KineticGeometry.Face.POSITIVE_X));
        assertThrows(UnsupportedOperationException.class, () -> block.shaftFaces().clear());
        assertEquals(KineticGeometry.Block.directional(KineticGeometry.Axis.X, KineticGeometry.Kind.SHAFT,
                KineticGeometry.Face.POSITIVE_X), block);
    }

    @Test
    void sequencerCanonicalConstructorStillNormalizesInputs() {
        assertEquals(new SequencerInstruction(SequencerInstruction.Type.END, 0, 1),
                new SequencerInstruction(null, 50, 3));
        assertEquals(360, new SequencerInstruction(SequencerInstruction.Type.TURN_ANGLE, 400, -2).value());
        assertEquals(-2, new SequencerInstruction(SequencerInstruction.Type.TURN_ANGLE, 180, -2).speed());
    }

    @Test
    void streamReplacementPreservesOrderNullsAndUnmodifiableResult() {
        List<String> result = Stream.of("first", null, "last").collect(MoreCollectors.toUnmodifiableList());
        assertEquals(Arrays.asList("first", null, "last"), result);
        assertThrows(UnsupportedOperationException.class, () -> result.set(0, "changed"));
    }

    @Test
    void blankDetectionUsesCharacterWhitespaceNotTrimOrSpaceCharacters() {
        assertTrue(StringChecks.isBlank(""));
        assertTrue(StringChecks.isBlank("\t\u2003\n"));
        assertFalse(StringChecks.isBlank("\u00A0"));
        assertFalse(StringChecks.isBlank("\u2003named"));
    }
}
