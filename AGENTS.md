# AGENTS.md — Buddy

Buddy is a **body-only** fork of Numen. An external brain drives it over **MSP**.
Read `ATTRIBUTION.md` and keep the LGPL notices intact.

## Ground rules

- Target: Minecraft 1.21.1 NeoForge. Fabric and Litematica are removed for v1.
- The public surface is MSP only. Do not add a built-in LLM, model provider UI,
  MCP server, or API-key handling. The internal Numen agent loop stays inert.
- The built-in brain must remain parked (`ClientServices` driving predicate is
  constant `true`). Do not reintroduce internal runs.
- Every buddy has its own seat, inbox, task FIFO and event tap. Claims are
  per-buddy; do not add a global lock.
- Keep the MSP wire format byte-compatible with `msp-ts` / `msp-py`: 4-byte
  big-endian frames, the 8-field signal envelope, HELLO/ACK, dedupe by node-id
  order, PING/PONG, shared-directory presence.
- Task feedback is mandatory: started/progress/done/failed/cancelled/stalled,
  heartbeat, elapsed time, queryable task id.
- Code is LGPL-3.0-only. Keep copyright notices and `NOTICE`/`ATTRIBUTION.md`.
- Do not add upstream Numen art, names or branding.

## Build

```bash
export JAVA_HOME="C:/Users/asus/dev/jdk-21.0.12.1+1"
# 语言文件与方块标签是数据生成的产物,已随仓库入库(src/generated),普通打包不需要先跑;
# 只有改了 ModLanguageData 的文案或标签表之后才重跑,否则包里会是旧文案。
./gradlew --no-daemon :buddy-api:neoforge:runData :buddy:neoforge:runData
./gradlew --no-daemon :buddy:neoforge:jar
```

Install only `buddy/neoforge/build/libs/buddy-neoforge-1.21.1-*.jar`; Buddy API
is bundled via JarJar.
