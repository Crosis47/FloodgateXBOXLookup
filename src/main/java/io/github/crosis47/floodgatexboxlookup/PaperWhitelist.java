package io.github.crosis47.floodgatexboxlookup;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.CommandException;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.floodgate.api.FloodgateApi;

final class PaperWhitelist {
    private static final String PERMISSION = "floodgatexboxlookup.add";
    private static final String LEGACY_PERMISSION = "geyserxboxadd.add";
    private static final String FLOODGATE_PERMISSION = "floodgate.command.fwhitelist";
    private static final String FLOODGATE_WHITELIST = "floodgate:fwhitelist";
    private static final Pattern GAMERTAG = Pattern.compile(
            "[\\p{L}\\p{M}\\p{N} ]+(?:#[0-9]{1,5})?");
    private static final Pattern FLOODGATE_UUID = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private final JavaPlugin host;
    private final XboxLookup xboxLookup;
    private volatile boolean closed;

    private PaperWhitelist(JavaPlugin host, String apiKey) {
        this.host = host;
        this.xboxLookup = new XboxLookup(apiKey);
    }

    static PaperWhitelist create(Path dataFolder) throws IOException {
        PluginManager plugins = Bukkit.getPluginManager();
        if (!(plugins.getPlugin("Geyser-Spigot") instanceof JavaPlugin geyser)
                || !plugins.isPluginEnabled("floodgate")) {
            throw new IllegalStateException("install Floodgate-Spigot alongside Geyser-Spigot on this Paper server.");
        }

        Files.createDirectories(dataFolder);
        Path configFile = dataFolder.resolve("config.yml");
        if (Files.notExists(configFile)) {
            Path previousExtension = dataFolder.resolveSibling("geyserxboxadd").resolve("config.yml");
            Path previousPlugin = geyser.getDataFolder().toPath().resolveSibling("GeyserXBOXAdd").resolve("config.yml");
            if (Files.isRegularFile(previousExtension)) {
                Files.copy(previousExtension, configFile);
            } else if (Files.isRegularFile(previousPlugin)) {
                Files.copy(previousPlugin, configFile);
            } else {
                try (InputStream defaults = PaperWhitelist.class.getResourceAsStream("/floodgatexboxlookup-defaults.yml")) {
                    if (defaults == null) {
                        throw new IOException("default extension config.yml is missing.");
                    }
                    Files.copy(defaults, configFile);
                }
            }
        }
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.load(configFile.toFile());
        } catch (InvalidConfigurationException malformed) {
            throw new IOException("check the YAML in " + configFile, malformed);
        }
        return new PaperWhitelist(geyser, config.getString("openxbl-api-key", "").strip());
    }

    void extendFloodgateCommand() {
        PluginManager plugins = host.getServer().getPluginManager();
        if (plugins.getPermission(PERMISSION) == null) {
            plugins.addPermission(new Permission(PERMISSION, PermissionDefault.FALSE));
        }
        if (plugins.getPermission(LEGACY_PERMISSION) == null) {
            plugins.addPermission(new Permission(LEGACY_PERMISSION, PermissionDefault.OP));
        }
        host.registerCommand("fwhitelist", "Manage the Bedrock player whitelist.", new BasicCommand() {
            @Override
            public void execute(CommandSourceStack source, String[] args) {
                handleFloodgateWhitelist(source.getSender(), args);
            }

            @Override
            public boolean canUse(CommandSender sender) {
                return canAdd(sender);
            }

            @Override
            public Collection<String> suggest(CommandSourceStack source, String[] args) {
                if (args.length > 1) {
                    return List.of();
                }
                List<String> actions = source.getSender().hasPermission(FLOODGATE_PERMISSION)
                        ? List.of("add", "remove") : List.of("add");
                String partial = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
                return actions.stream().filter(action -> action.startsWith(partial)).toList();
            }
        });
    }

    void close() {
        closed = true;
        xboxLookup.close();
    }

    private void handleFloodgateWhitelist(CommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("Usage: /fwhitelist add <Xbox Gamertag or UUID> or /fwhitelist remove <player>");
            return;
        }
        if (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("a")) {
            String target = unquote(String.join(" ", List.of(args).subList(1, args.length)).strip());
            if (!FLOODGATE_UUID.matcher(target).matches()) {
                String prefix = FloodgateApi.getInstance().getPlayerPrefix();
                if (!prefix.isEmpty() && target.startsWith(prefix)) {
                    target = target.substring(prefix.length());
                }
                addGamertag(sender, target);
                return;
            }
        }
        host.getServer().dispatchCommand(sender, FLOODGATE_WHITELIST + " " + String.join(" ", args));
    }

    private static String unquote(String target) {
        if (target.length() >= 2 && target.startsWith("\"") && target.endsWith("\"")) {
            return target.substring(1, target.length() - 1);
        }
        return target;
    }

    private void addGamertag(CommandSender sender, String gamertag) {
        if (!canAdd(sender)) {
            sender.sendMessage("You do not have permission to add Xbox players.");
            return;
        }
        if (closed) {
            sender.sendMessage("FloodgateXBOXLookup is shutting down.");
            return;
        }
        if (gamertag.isEmpty()) {
            sender.sendMessage("Usage: /fwhitelist add <Xbox Gamertag or UUID>");
            return;
        }
        if (gamertag.length() > 40 || !GAMERTAG.matcher(gamertag).matches()) {
            sender.sendMessage("Enter an Xbox Gamertag as shown on the Xbox profile, including any #suffix.");
            return;
        }

        sender.sendMessage("Looking up Xbox Gamertag " + gamertag + "...");
        xboxLookup.find(gamertag).whenComplete((result, error) -> {
            try {
                host.getServer().getScheduler().runTask(host, () -> {
                    if (!closed) {
                        finishLookup(sender, gamertag, result, error);
                    }
                });
            } catch (IllegalPluginAccessException ignored) {
                // The plugin was disabled before the lookup finished.
            }
        });
    }

    private static boolean canAdd(CommandSender sender) {
        return sender.hasPermission(FLOODGATE_PERMISSION)
                || sender.hasPermission(PERMISSION)
                || sender.hasPermission(LEGACY_PERMISSION);
    }

    private void finishLookup(CommandSender sender, String gamertag, XboxLookup.Result result, Throwable error) {
        if (!canAdd(sender)) {
            sender.sendMessage("You do not have permission to add Xbox players.");
            return;
        }
        if (error != null) {
            Throwable cause = error.getCause() == null ? error : error.getCause();
            String detail = cause instanceof XboxLookup.LookupException
                    ? cause.getMessage() : "Xbox lookup could not be completed. Try again shortly.";
            sender.sendMessage(detail);
            return;
        }
        if (result == null) {
            sender.sendMessage("No exact Xbox Gamertag match for " + gamertag + ". Check the spelling and any #suffix.");
            return;
        }

        long xuid = result.xuid();
        UUID uuid = FloodgateApi.getInstance().createJavaPlayerId(xuid);
        Server server = host.getServer();
        String identity = gamertag + " (XUID " + Long.toUnsignedString(xuid) + ", Floodgate UUID " + uuid
                + ", resolved by " + result.source() + ")";
        if (server.getOfflinePlayer(uuid).isWhitelisted()) {
            sender.sendMessage("Already whitelisted " + identity + ".");
            return;
        }
        try {
            if (!server.dispatchCommand(server.getConsoleSender(), FLOODGATE_WHITELIST + " add " + uuid)) {
                sender.sendMessage("Floodgate's fwhitelist command is unavailable.");
                return;
            }
        } catch (CommandException errorDuringDispatch) {
            host.getLogger().log(Level.WARNING, "Floodgate failed to process fwhitelist add " + uuid, errorDuringDispatch);
            sender.sendMessage("Floodgate could not whitelist " + identity + ".");
            return;
        }

        if (server.getOfflinePlayer(uuid).isWhitelisted()) {
            sender.sendMessage("Whitelisted " + identity + ".");
            return;
        }
        // Floodgate can schedule the whitelist write after command dispatch returns.
        server.getScheduler().runTaskLater(host, () -> {
            if (server.getOfflinePlayer(uuid).isWhitelisted()) {
                sender.sendMessage("Whitelisted " + identity + ".");
            } else {
                sender.sendMessage("Could not confirm that Floodgate whitelisted " + identity + ". Check the server log.");
            }
        }, 20L);
    }
}

