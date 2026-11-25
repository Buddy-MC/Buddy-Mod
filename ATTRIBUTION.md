# Attribution

Buddy would not exist without the work below. Thank you.

## Numen (言出法随) by Dwinovo

- **Project:** Numen / 言出法随
- **Author:** Dwinovo and the Numen contributors
- **Upstream:** https://github.com/Dwinovo/minecraft-numen
- **License:** LGPL-3.0-only (see `LICENSE`, `COPYING`, `licenses/GPL-3.0.txt`)

Buddy is a fork of Numen's 1.21.1 NeoForge source. The companion body, the
server-side fake player, the seat protocol, the tool layer, pathfinding,
building, the permission layer and the Lua program API are Dwinovo's work.
Buddy keeps the original copyright notices and the LGPL-3.0 license; the
corresponding source is this repository.

What Buddy changed:

- Mod identity, Java packages, resource namespaces, configuration root and
  network channels were renamed from Numen to Buddy (`com.buddymc.buddy`,
  `buddy`, `buddy_api`, `config/buddy/`).
- The built-in LLM brain is permanently parked. The public interface is the
  **MSP** node: tools in, events and task feedback out. There is no MCP server,
  no model provider configuration and no API key handling.
- Added the MSP node, per-buddy claims, event push, task heartbeats, stalled
  detection, cancellation and liveness signals.
- Removed the upstream art and branding. All art in this repository is original
  placeholder art created for Buddy.

**Buddy is an independent fork. It is not affiliated with, sponsored by or
endorsed by the Numen project or Dwinovo.** The names “Numen” and “言出法随”,
and the original project's branding, are reserved by their owner and are not
used as Buddy's product name or branding.

## Third-party components

The build depends on third-party libraries and optional mod APIs. Their licenses
and notices are preserved in:

- `licenses/THIRD-PARTY.txt`
- `licenses/third-party/` (license texts and NOTICE files)

This includes, among others, the Lua 5.2 virtual machine, Nimbus OAuth (for the
MCP client code retained internally), commonmark, and the compile-time
integrations with JEI, Curios, FTB Quests, KubeJS, Touhou Little Maid and
Yes Steve Model. Those projects remain under their own licenses; Buddy does not
relicense them.

The retained internal model catalog includes a snapshot of model metadata from
[models.dev](https://models.dev), used under its own license. The built-in brain
is parked in Buddy, so this data is inert; it is kept only because the retained
catalog code compiles against it.

The retained pathfinding benchmark task downloads the upstream Numen pathfinding
benchmark dataset from
[`Dwinovo/numen-pathfinding-benchmark`](https://github.com/Dwinovo/numen-pathfinding-benchmark).
It is not used by Buddy's normal build or runtime; the reference is kept so the
benchmark remains reproducible with attribution.

The original Numen art assets were All Rights Reserved and are not included.
Any third-party icon art that may have been present upstream was replaced by
Buddy's own placeholders.

## Thank you

Thank you to Dwinovo and everyone who built Numen, and to the Minecraft modding
community whose libraries and documentation make projects like this possible.
