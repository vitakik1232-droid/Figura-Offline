package org.figuramc.figura.mixin.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * CI-only connection hook. It is inert in normal releases and lets the FSB
 * integration workflow exercise the real Minecraft login/handshake path.
 */
@Mixin(TitleScreen.class)
public abstract class CITestQuickConnectMixin {
    @Unique
    private static boolean figura$ciConnectStarted;

    @Inject(method = "init", at = @At("TAIL"))
    private void figura$connectToLocalFsbForCi(CallbackInfo ci) {
        String flag = System.getProperty("figura.ciAutoConnect", "false");
        System.out.println("[Figura-CI] TitleScreen.init reached; ciAutoConnect=" + flag);
        if (!Boolean.parseBoolean(flag) || figura$ciConnectStarted)
            return;

        figura$ciConnectStarted = true;
        Minecraft minecraft = Minecraft.getInstance();
        ServerData server = new ServerData(
                "Figura FSB CI",
                "127.0.0.1:25565",
                ServerData.Type.OTHER
        );
        System.out.println("[Figura-CI] Starting direct ConnectScreen to 127.0.0.1:25565");
        ConnectScreen.startConnecting(
                (Screen) (Object) this,
                minecraft,
                new ServerAddress("127.0.0.1", 25565),
                server,
                false,
                null
        );
    }
}
