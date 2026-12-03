# Coverage map — Flavor Immersed Daily

Source: supplied 2026-11-27 source guide for the **parent** mod.  
This is not the Argo package; Argo is optional and lives at [`../flavor-immersed-daily-argo/`](../flavor-immersed-daily-argo/).

## Priority

```text
P0  interaction model, entry, chopping board, meat mincer, pot/pressure,
    big hook, wood basin, fridge/egg breaker, farming, task template
P1  mortar/squeezer, jar/teapot, wok/frying/steamer, tableware,
    special plants, data pack/recipes
P2  developer API, network payloads, decorations
```

## Sections

| Section | Guide topic | Priority | Deep dive |
|---|---|---|---|
| `guide:entry` | first safe loop | P0 | — |
| `guide:model` | namespaces, proof, Neo/Forge | P0 | — |
| `guide:choppingboard` | §2 chopping board | P0 | `proc:choppingboard` |
| `guide:meatmincer` | §3 meat mincer | P0 | `proc:meatmincer` |
| `guide:mortar-squeezing` | §4 mortar/squeezer | P1 | `proc:mortar-squeezing` |
| `guide:jar-teapot` | §5 jar/teapot | P1 | `proc:jar-teapot` |
| `guide:pot-pressure` | §6 cooking GUI | P0 | `proc:pot-pressure` |
| `guide:wok-frying-steam` | §7 wok/pan/steamer | P1 | `proc:wok-frying-steam` |
| `guide:bighook` | §8 big hook | P0 | `proc:bighook` |
| `guide:woodbasin` | §9 wood basin | P0 | `proc:woodbasin` |
| `guide:fridge-eggbreaker` | §10 fridge/egg breaker | P0 | `proc:eggbreaker`, `proc:fridge` |
| `guide:tableware` | §11 tableware/chopsticks | P1 | — |
| `guide:farming` | §12 crops/fruit/appraisal | P0 | `proc:crop-harvest` |
| `guide:special-plants` | §12 trellis/grape/banana/cinnamon | P1 | — |
| `guide:developer` | §13 integration boundaries | P2 | — |
| `guide:network` | §14 payloads | P2 | — |
| `guide:data-recipes` | §15 data packs/recipes/troubleshooting | P1 | — |
| `guide:task-template` | §16 downstream task template | P0 | — |

## Knowledge files

- [`knowledge/registry.json`](knowledge/registry.json) — IDs named in the guide; runtime registry is authoritative.
- [`knowledge/methods.json`](knowledge/methods.json) — method anchors from Appendix A; not a call-chain proof.
- [`knowledge/facts.json`](knowledge/facts.json) — namespaces, appliances, slots, heating, recipe types.
- [`knowledge/occurrence.json`](knowledge/occurrence.json) — intentionally empty: the guide has no distribution data.

## Gaps

- The guide is a static source reading, not a live gameplay report.
- Neo empty-hand routing for wood basin/steamer is explicitly marked uncertain in the source.
- Max item counts, exact recipe lists and live world state must come from the runtime.
- Argo-only systems are outside this package.
