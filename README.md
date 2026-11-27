# FloodgateXBOXLookup

FloodgateXBOXLookup is a Geyser extension that lets you whitelist a Minecraft Bedrock player by Xbox Gamertag before their first Geyser login. Use the same Floodgate command you already use.

```text
/fwhitelist add Example Player
```

The extension checks Geyser first. If Geyser resolves the Gamertag, it uses that XUID. Otherwise, it checks PlayerDB or OpenXBL and requires an exact Gamertag match. The extension uses Floodgate's API to convert the XUID to a UUID and hands it to Floodgate to save.

## Installation

1. Run Geyser-Spigot 2.12.1 or newer and Floodgate-Spigot on the same Paper server that owns the whitelist. Set Geyser's `auth-type` to `floodgate`. [Floodgate setup](https://geysermc.org/wiki/floodgate/setup/)
2. Get `floodgatexboxlookup-1.2.2.jar` from a GitHub release or [build the JAR from source](DEVELOPMENT.md#build). Place it in `plugins/Geyser-Spigot/extensions/`. [Geyser extension installation](https://geysermc.org/wiki/geyser/extensions/#installing-extensions)
3. Restart the server. Look for `Enabled extension FloodgateXBOXLookup` in the startup log, then run `/fwhitelist add <Gamertag>` as an operator. Enable the server whitelist to enforce it on login.

Server-console testing covered Paper **1.21.11** and **26.3**. Use the Java version required by your Paper build. On older Minecraft versions, follow Geyser's ViaVersion instructions. [Geyser supported versions](https://geysermc.org/wiki/geyser/supported-versions/)

## Commands and permissions

Enter the full Xbox Gamertag, including spaces and any `#1234` suffix. In the server console, omit the leading slash.

| Command | Permission |
| --- | --- |
| `/fwhitelist add <Gamertag>` | `floodgate.command.fwhitelist` or `floodgatexboxlookup.add` |
| `/fwhitelist add <Floodgate UUID>` | `floodgate.command.fwhitelist` |
| `/fwhitelist remove <player>` | `floodgate.command.fwhitelist` |

After a successful add by Gamertag, the reply shows the XUID, Floodgate UUID, and lookup provider. [Floodgate command documentation](https://geysermc.org/wiki/floodgate/features/#whitelist-command)

## Optional OpenXBL API key

PlayerDB is the default fallback and requires no API key. Even your first lookup can return `429` if Xbox Live is already throttling PlayerDB's upstream requests. PlayerDB can still serve cached profiles while uncached Gamertags hit that limit. [PlayerDB API](https://playerdb.co/) · [Xbox rate limits](https://learn.microsoft.com/en-us/gaming/gdk/docs/services/develop/best-practices/live-fine-grained-rate-limiting)

A free OpenXBL key gives you another provider when Geyser cannot resolve a Gamertag and PlayerDB is throttled. With the key configured, the extension uses OpenXBL as its fallback. OpenXBL has its own request limits. [OpenXBL API keys](https://xbl.io/) · [OpenXBL limits](https://xbl.io/pricing)

After the first startup, edit `plugins/Geyser-Spigot/extensions/floodgatexboxlookup/config.yml`.

```yaml
openxbl-api-key: 'YOUR_OPENXBL_API_KEY'
```

Save the file and restart the server. Leave the setting blank to use PlayerDB. The extension sends the Gamertag to Geyser and, if needed, to the configured fallback. Keep the API key in your server's configuration. [Geyser XUID API](https://geysermc.org/wiki/api/api.geysermc.org/global-api-web-api-xbox-controller-get-xuid-v-2/)

## Troubleshooting

| What you see | What to check |
| --- | --- |
| The extension is missing from the startup log | Check the JAR location and confirm Geyser-Spigot and Floodgate-Spigot are loaded on the same Paper server. |
| PlayerDB is rate limited | Try again later or configure OpenXBL. OpenXBL also has request limits. |
| OpenXBL denied the lookup | Check the API key in `config.yml` and restart after making changes. |
| No exact Xbox Gamertag match | Check the spelling, spacing, and any numeric suffix. If you already have the Floodgate UUID, add it directly with `/fwhitelist add <UUID>`. |
| A UUID entry shows the name `unknown` | Floodgate may use this label when adding by UUID. Compare the saved UUID with the command reply. |
| A linked player is still rejected | If Floodgate logs them in under their linked Java UUID, add the Java account to the whitelist. |

For a bug report, include your Paper, Geyser, Floodgate, and extension versions, the command you ran, and its response. Leave API keys out of the report.

[Changelog](CHANGELOG.md) · [Build and development](DEVELOPMENT.md)
