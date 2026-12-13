package org.figuramc.figura.legacy1710;

public class CommonProxy {
    public void preInit() {
        // Dedicated-server-safe initialization belongs here.
    }

    public void onServerHello(ServerHelloMessage message) {
        // The server proxy intentionally does not touch client classes.
    }
}
