package org.figuramc.figura.legacy1710;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.client.ClientCommandHandler;
import org.figuramc.figura.legacy1710.avatar.LegacyAvatarManager;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

/**
 * Local-only development command for the first avatar port milestones.
 *
 * Usage:
 *   /figura load <folder>
 *   /figura reload
 *   /figura unload
 *   /figura status
 */
public final class LegacyFiguraCommand extends CommandBase {
    public static void register() {
        ClientCommandHandler.instance.registerCommand(new LegacyFiguraCommand());
    }

    @Override
    public String getCommandName() {
        return "figura";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/figura <load <folder>|reload|unload|status>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
            return;
        }

        String action = args[0].toLowerCase();
        try {
            if ("load".equals(action)) {
                if (args.length < 2)
                    throw new CommandException("Usage: /figura load <folder>");

                String pathText = join(args, 1);
                Path supplied = Paths.get(pathText);
                File gameDirectory = net.minecraft.client.Minecraft.getMinecraft().mcDataDir;
                Path resolved = supplied.isAbsolute() ? supplied : gameDirectory.toPath().resolve(supplied);
                LegacyAvatarManager.load(resolved);
                sender.addChatMessage(new ChatComponentText(
                        "§aFigura avatar loaded: " + LegacyAvatarManager.getActivePath()));
                return;
            }

            if ("reload".equals(action)) {
                LegacyAvatarManager.reload();
                sender.addChatMessage(new ChatComponentText("§aFigura avatar reloaded."));
                return;
            }

            if ("unload".equals(action)) {
                LegacyAvatarManager.unload();
                sender.addChatMessage(new ChatComponentText("§eFigura avatar unloaded."));
                return;
            }

            if ("status".equals(action)) {
                if (LegacyAvatarManager.isLoaded()) {
                    sender.addChatMessage(new ChatComponentText(
                            "§aLoaded: " + LegacyAvatarManager.getActivePath()));
                } else {
                    sender.addChatMessage(new ChatComponentText("§eNo local Figura avatar loaded."));
                }
                return;
            }

            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
        } catch (Exception error) {
            FiguraLegacyMod.LOGGER.error("Figura client command failed", error);
            sender.addChatMessage(new ChatComponentText(
                    "§cFigura: " + (error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage())));
        }
    }

    private static String join(String[] args, int start) {
        StringBuilder builder = new StringBuilder();
        for (int i = start; i < args.length; i++) {
            if (i > start)
                builder.append(' ');
            builder.append(args[i]);
        }
        String result = builder.toString();
        if (result.length() >= 2 && result.startsWith("\"") && result.endsWith("\""))
            result = result.substring(1, result.length() - 1);
        return result;
    }
}
