# Buddy

**Your AI buddy in the cube world.**

Buddy is a **body-only** Minecraft companion mod. It contains no built-in LLM, no
model provider settings and no MCP server. An external brain — for example a
[niq](https://github.com/niq-run/niq) agent — drives a server-side fake player
over the **MSP (Model Sensing Protocol)**: tools in, events and task progress out.

```
external brain ── MSP/TCP ── Buddy client ── seat ── server-side fake player
```

## What it is

- A real server-side fake player: vanilla physics, pathfinding, mining, building,
  crafting, combat, containers and the permission layer.
- Body tools (including a sandboxed Lua program API) exposed over MSP.
- Event-level signals: `buddy.event`, `buddy.inbox`, `buddy.task`,
  `buddy.task.progress`, `buddy.consent`, `buddy.consent_cleared`, `buddy.seat`,
  `buddy.node`, `buddy.error`.
- Multiple buddies per client. Each has its own seat, inbox, task queue and
  event pump. A connection claims the buddies it drives; claiming one never
  blocks another.

## What it is not

- No built-in model, no API keys, no provider/persona settings, no MCP endpoint.
- Not a protocol bot: it is a real client mod, so the body is a real fake player.
- The built-in Numen brain is permanently parked in Buddy. Only MSP drives.

## Status

v0.1.0 — early. The MSP node, multi-buddy claims and event/task feedback are the
first milestone. The remaining Numen brain code is inert and will be pruned in a
later cleanup; the public surface is already MSP-only.

## Build

Requirements: JDK 21, the NeoForge 1.21.1 toolchain.

```bash
export JAVA_HOME="C:/Users/asus/dev/jdk-21.0.12.1+1"
./gradlew :buddy:neoforge:jar
```

The shipped jar is under `buddy/neoforge/build/libs/`. Numen API is bundled via
JarJar; install only that one jar.

> This checkout is configured for **NeoForge 1.21.1 only**. Fabric and the
> Litematica integration were removed for the first milestone.

## Configuration

`config/buddy/client/msp/msp_node.json`:

```json
{
  "enabled": false,
  "node_id": "buddy",
  "host": "127.0.0.1",
  "port": 8766,
  "nodes_dir": "",
  "allow_peers": [],
  "max_frame_bytes": 16777216,
  "sync_wait_ms": 4000,
  "stall_after_ms": 60000,
  "auto_cancel_ms": 0,
  "cancel_on_release": true,
  "claim_token": ""
}
```

MSP has no authentication. Keep `host` on loopback, set `claim_token` if other
local processes should not claim buddies, and never expose the port to a network
you do not trust.

## License and attribution

Buddy is a fork of [Numen (言出法随)](https://github.com/Dwinovo/minecraft-numen)
by Dwinovo. The code is licensed under **LGPL-3.0-only**; the original copyright
remains with Dwinovo. See [ATTRIBUTION.md](ATTRIBUTION.md), [NOTICE](NOTICE),
[LICENSE](LICENSE) and [licenses/](licenses/).

The original project's art assets are All Rights Reserved and are **not**
included here. All art in this repository is original placeholder art created
for Buddy. “Numen” and “言出法随” are reserved names of the original project;
Buddy is an independent fork and is not affiliated with or endorsed by it.
