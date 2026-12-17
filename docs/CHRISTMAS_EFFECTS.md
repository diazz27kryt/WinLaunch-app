# WinVisuals Christmas effects — integration notes

Branch: `winvisuals-christmas-effects`. No GUI class was edited. Everything is client side and cosmetic, **all modules are off by default**.

## Classes (package `ru.winlaunch.visuals.christmas`)
| Class | Job |
|---|---|
| `XmasConfig` | Settings, stored in `VisualsConfig.xmas` (same JSON file). `fx` = map `moduleId -> Opt`; missing entries (old configs) are created with defaults. `quality` 0 Low / 1 Balanced / 2 High. |
| `XmasModules` | Registry for the menu: `ALL` (id, group, EN/RU name, list of setting keys), `get/set/getColor/setColor/setQuality`. |
| `XmasFx` | Particles: snowfall, snowflakes, aurora, magic, auras, snow trail, hit effects, kill effects, frost screen (HUD). |
| `XmasEsp` | Target ESP styles (Christmas Box, Snow Outline, Frost Glow, Christmas Glow). |
| `XmasCosmetics` | Render layer: Snow Crown, Christmas Tree, Santa Hat, Scarf. |

## Modules (ids)
- ESP: `esp_box`, `esp_snow`, `esp_frost`, `esp_glow`
- Hits: `hit_snow`, `hit_ice`, `hit_xmas`, `hit_hearts`, `hit_stars`, `hit_crystal`, `hit_confetti`
- Auras: `aura_frozen`, `aura_xmas`, `aura_galaxy`, `aura_royal`, `aura_storm`
- Cosmetics: `cos_crown`, `cos_tree`, `cos_hat`, `cos_scarf`, `cos_trail` (snow trail)
- Kills: `kill_snow`, `kill_crystal`, `kill_star`, `kill_confetti`, `kill_statue`
- Particles: `fx_snowfall`, `fx_snowflakes`, `fx_aurora`, `fx_frost`, `fx_magic`

Setting keys: `on`, `color` (hex, empty = default palette), `size`, `speed`, `intensity`, `opacity`, `count`, `lifetime`, `radius`, `rotation`, `thickness`, `glow`. Each module lists the ones it uses in `Module.settings()`.

## Hook points (one line each, in existing non-GUI files)
- `WinVisuals.onTick` → `XmasFx.tick(level, mc)`; HUD callback → `XmasFx.hud(gui, client)`; layer registration → `new XmasCosmetics(avatar)`.
- `HitEffects.hit` → `XmasFx.hit(level, target)`; `CombatTracker` kill detection → `XmasFx.kill(level, e)`; `TargetEsp.render` → `XmasEsp.render(pt)`.
- `VisualsConfig`: field `xmas` + `xmas.sanitize()` in `sanitize()`.

## Adding it to the menu (for the GUI session)
In `gui/Modules.java` add the six groups as categories (or put them into `render`/`style`), then for each `XmasModules.Module m` in `XmasModules.ALL` register one module:
- name/description: `m.nameEn()` / `m.nameRu()` (or add lang keys `winvisuals.gui.mod.<id>`),
- toggle: getter `XmasModules.get(id,"on")>=0.5f`, setter `XmasModules.set(id,"on",v?1:0)`,
- for every other key in `m.settings()`: a slider (`XmasModules.get/set`; ranges: size 0.3–3, speed 0.2–3, intensity 0.1–2, opacity 0.1–1, count 1–60, lifetime 0.3–2.5, radius 0.5–2.5, rotation 0.1–4, thickness 0.5–4, glow 0–2) or, for `color`, a colour picker bound to `XmasModules.getColor/setColor`.
- a Low/Balanced/High selector bound to `XmasModules.setQuality(0|1|2)`.
Group titles: `XmasModules.GROUPS`, `GROUP_NAMES_EN`, `GROUP_NAMES_RU`.

## Performance
Nothing runs while no module is on (`XmasConfig.any()`). Particles go through `GlowParticle` (global `maxParticles`, distance and PerfGovernor limits) and an extra per-tick budget (70 / 160 for kills, × quality 0.4 / 1 / 1.6). Kill effects and statue shells have bounded lifetimes. Cosmetics are a few dozen quads. Auras/trail for other players only within 40 blocks and only if "show others" is on.
