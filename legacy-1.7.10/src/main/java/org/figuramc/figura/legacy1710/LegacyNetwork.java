package org.figuramc.figura.legacy1710;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;

public final class LegacyNetwork {
    public static final String CHANNEL_NAME = "figura";
    public static final SimpleNetworkWrapper CHANNEL =
            NetworkRegistry.INSTANCE.newSimpleChannel(CHANNEL_NAME);

    private static boolean initialized;

    private LegacyNetwork() {
    }

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }

        CHANNEL.registerMessage(
                ClientHelloHandler.class,
                ClientHelloMessage.class,
                0,
                Side.SERVER
        );
        CHANNEL.registerMessage(
                ServerHelloHandler.class,
                ServerHelloMessage.class,
                1,
                Side.CLIENT
        );

        initialized = true;
    }
}
