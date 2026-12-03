# Flavor Immersed Daily → MAPS

Parent mod: `flavor_immersed_daily` / 烟火凡人心.  
This package is separate from [`../flavor-immersed-daily-argo/`](../flavor-immersed-daily-argo/): Argo is an optional add-on, not part of the parent mod.

## Scope

- Parent cooking, food, farming, animal processing and utility blocks.
- `fidworkblock:*` kitchen appliances bundled by the parent jar.
- NeoForge 1.21.1 and Forge 1.20.1 differences where the source guide marks them.
- No claim that Argo is installed. Argo-specific fishing/economy/forestry content belongs in the Argo package.

## Reading order

1. `guide:model` — namespaces, player-equivalent actions, proof rules.
2. `guide:entry` — first safe loop.
3. P0 machines: chopping board, meat mincer, pot/pressure cooker, big hook, wood basin, fridge/egg breaker.
4. P1 kitchen chain: mortar/squeezer, jar/teapot, wok/frying pan/steamer, tableware.
5. P2 developer/network/data-pack boundaries.

## Evidence

The source is the supplied 2026-11-27 source-guide. It is a static source reading, not a live gameplay test. Runtime registries and `RecipeManager` remain authoritative. Every section carries `source` and `confidence`; content that depends on a live menu or client input is marked as such.

## Not a universal API

The parent mod exposes no uniform command/HTTP/RPC. Use:

1. normal player input or an existing menu;
2. standard `Container` / `WorldlyContainer` / registered `ItemHandler` when the class actually exposes it;
3. version-specific internal Java only as a last resort, with explicit mod/version checks.
