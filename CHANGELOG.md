# Changelog

## 1.2.2

- Renamed the Geyser extension to **FloodgateXBOXLookup**.
- Added automatic configuration migration from GeyserXBOXAdd installations.
- Added the `floodgatexboxlookup.add` permission for Gamertag adds. Existing `geyserxboxadd.add` grants also work.

For upgrades, replace the old JAR and leave its configuration file in place. See the [upgrade instructions](README.md#upgrading-from-geyserxboxadd).

## 1.2.1 · GeyserXBOXAdd

- Made `/fwhitelist` the single command for the enhanced add workflow.

## 1.2.0 · GeyserXBOXAdd

- Converted the Paper plugin into a Geyser extension for Paper servers running Geyser-Spigot and Floodgate-Spigot together.

## 1.1.0 · GeyserXBOXAdd

- Extended `/fwhitelist add` to check Geyser first and use an Xbox profile lookup when needed.

## 1.0.0 · GeyserXBOXAdd

- Added Xbox Gamertag lookup and Floodgate UUID whitelisting for players who had yet to join.
