# Development

## Build

Install a JDK 21 or newer and Apache Maven. Run the build from the project root.

```sh
mvn -B -ntp clean verify
```

The output is `target/floodgatexboxlookup-1.2.2.jar`. The build targets Java 21 bytecode and resolves the Paper, Geyser, and Floodgate APIs from their Maven repositories. Those APIs are provided by the server at runtime.

The JAR uses `extension.yml` as its descriptor. Maven inserts the project version from `pom.xml` during packaging. The default server configuration comes from `src/main/resources/floodgatexboxlookup-defaults.yml`.

## Command flow

Geyser loads `FloodgateXboxLookupExtension`, which extends the local Paper server's `fwhitelist` command. `PaperWhitelist` handles Gamertag adds and forwards removals and explicit UUID adds to Floodgate.

`XboxLookup` resolves the Gamertag asynchronously. After lookup, the extension checks the sender's permission again and dispatches Floodgate's UUID add on the server thread. Floodgate writes the actual whitelist entry.

## Local verification

Use a separate Paper server directory with Geyser-Spigot, Floodgate-Spigot, and the whitelist enabled. Install the JAR in `plugins/Geyser-Spigot/extensions/`. Use a Geyser-compatible Paper and Java combination, with ViaVersion when required.

- Add a Gamertag Geyser can resolve and check that the command reports Geyser as the provider.
- Add a Gamertag Geyser cannot resolve, check that the configured fallback supplies the XUID, and confirm that the UUID is saved in `whitelist.json`.
- Repeat an add and confirm the matching UUID appears once. Check that an unresolved Gamertag leaves the whitelist as it was.
- Exercise `/fwhitelist remove <UUID>` and `/fwhitelist add <UUID>` with test entries.
- For an upgrade test, leave a previous configuration in place and confirm the extension copies it when the new config is absent.

Paper 1.21.11 and 26.3 were tested from the server console with Geyser-Spigot 2.12.1 and Floodgate-Spigot 2.2.5. Saved whitelist entries were verified on both versions. An authenticated OpenXBL lookup and a first join from a Bedrock client still need live verification.
