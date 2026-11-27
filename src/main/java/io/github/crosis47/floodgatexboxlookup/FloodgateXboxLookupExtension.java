package io.github.crosis47.floodgatexboxlookup;

import java.io.IOException;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCommandsEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserShutdownEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.util.PlatformType;

public final class FloodgateXboxLookupExtension implements Extension {
    private PaperWhitelist whitelist;

    @Subscribe
    public void onDefineCommands(GeyserDefineCommandsEvent event) {
        if (!PlatformType.SPIGOT.equals(geyserApi().platformType())) {
            logger().warning("FloodgateXBOXLookup requires Geyser-Spigot and Floodgate-Spigot on the server that owns the whitelist.");
            return;
        }

        try {
            Class.forName("io.papermc.paper.command.brigadier.BasicCommand");
            whitelist = PaperWhitelist.create(dataFolder());
        } catch (ClassNotFoundException | IOException | IllegalStateException error) {
            logger().error("Could not initialize FloodgateXBOXLookup: " + error.getMessage());
            return;
        }

        whitelist.extendFloodgateCommand();
    }

    @Subscribe
    public void onShutdown(GeyserShutdownEvent event) {
        if (whitelist != null) {
            whitelist.close();
        }
    }
}
