# Server tests

These tests start a real Paper server with the plugin and perform rites on it. Simulated players run inside the server, because client bots don't support these Minecraft versions yet. Their clicks go through the same server code as a real player's. The client side isn't covered: how the rite looks, and how it feels to perform.

Needs Java 25, `curl`, `jq` and ports 25597 and 25598 free (set `PORT` to start from a different one).

```sh
MINECRAFT_EULA=true ./run.sh          # Paper 26.3 and 26.4.1
MINECRAFT_EULA=true ./run.sh 26.3     # one version
RITES_ONLY='.*click.*' MINECRAFT_EULA=true ./run.sh 26.3   # scenarios whose names match
```

Setting `MINECRAFT_EULA=true` accepts the [Minecraft EULA](https://aka.ms/MinecraftEULA) for the test servers. The first run downloads them into `work/`. The versions run side by side, at ten times normal speed, and take about a minute. Each console log is in `work/<version>/console.log`.

To watch a scenario at normal speed, set `TICK_RATE=20`.
