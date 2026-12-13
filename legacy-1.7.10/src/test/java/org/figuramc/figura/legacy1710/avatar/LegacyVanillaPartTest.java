package org.figuramc.figura.legacy1710.avatar;

import org.junit.Test;

import static org.junit.Assert.*;

public class LegacyVanillaPartTest {
    @Test
    public void recognizesFiguraPlayerRigGroupNames() {
        assertEquals(LegacyVanillaPart.HEAD, LegacyVanillaPart.fromGroupName("Head"));
        assertEquals(LegacyVanillaPart.BODY, LegacyVanillaPart.fromGroupName("Body"));
        assertEquals(LegacyVanillaPart.LEFT_ARM, LegacyVanillaPart.fromGroupName("Left Arm"));
        assertEquals(LegacyVanillaPart.RIGHT_ARM, LegacyVanillaPart.fromGroupName("Right_Arm"));
        assertEquals(LegacyVanillaPart.LEFT_LEG, LegacyVanillaPart.fromGroupName("Left Leg"));
        assertEquals(LegacyVanillaPart.RIGHT_LEG, LegacyVanillaPart.fromGroupName("RightLeg"));
        assertNull(LegacyVanillaPart.fromGroupName("Cape"));
        assertNull(LegacyVanillaPart.fromGroupName(null));
    }
}
