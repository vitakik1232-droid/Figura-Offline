package org.figuramc.figura.utils;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class EntityUtilsOfflineUuidTest {

    private static UUID offlineUuid() {
        return UUID.nameUUIDFromBytes("OfflinePlayer:FiguraCI".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void offlineUuidIsAcceptedWhenFsbIsConnected() {
        UUID id = offlineUuid();
        assertEquals(3, id.version());
        assertFalse(EntityUtils.checkInvalidPlayer(id, true));
    }

    @Test
    public void offlineUuidRemainsInvalidForGlobalBackend() {
        UUID id = offlineUuid();
        assertEquals(3, id.version());
        assertTrue(EntityUtils.checkInvalidPlayer(id, false));
    }
}
