# Win Visuals

Клиентский Fabric-мод для Minecraft 1.21.1 (только косметика, ничего не влияет на геймплей):

- **Трейлы**: лента, орбита, искры, комета или дождь за игроком при движении/элитрах.
- **Цвета**: радуга, один цвет, пульс и градиенты fire / ice / toxic / gold / void / ocean.
- **Эффекты ударов**: burst, shockwave, crit storm, soul steal и explosion в точке попадания.
- **Эффекты прыжка и приземления**: расширяющиеся кольца и облачко пыли.
- **Kill-эффекты**: луч, восхождение, вспышка или риппл после убийства цели ближнего боя.
- **Target-маркер**: короткий клиентский маркер последней атакованной цели без ESP/сквозь стены.

## Сборка

Нужны JDK 21 и доступ к maven.fabricmc.net.

```
gradle wrapper --gradle-version 8.10
./gradlew build
```

Готовый jar: `build/libs/win-visuals-1.0.0.jar`. Положить в папку `mods` вместе с Fabric API.

## Настройка

Меню настроек открывается на **Right Shift** (клавиша меняется в настройках управления; повторное нажатие закрывает). Вкладки: Общее, Цвета, Трейлы, Удары, Прыжки, Убийства, Цель. Всё сохраняется в `config/winvisuals.json`:
`colorMode` (RAINBOW / SOLID / PULSE / FIRE / ICE / TOXIC / GOLD / VOID / OCEAN), `color`, `colorSpeed`, `particleSize`,
`trails`, `trailMode` (RIBBON / ORBIT / SPARK / COMET / RAIN), `trailDensity`, `trailOnlySprint`, `trailElytra`,
`hitEffects`, `hitMode` (BURST / SHOCKWAVE / CRIT_STORM / SOUL_STEAL / EXPLOSION), `hitParticles`,
`jumpEffects`, `landingEffects`, `killEffects`, `killMode` (RAY / ASCEND / BURST / RIPPLE), `killParticles`,
`targetEffects`, `targetMode` (MARK / RING / BEAM), `targetSeconds`, `showOthers` и т.д.

## Вшивание в лаунчер

После сборки положить jar в `ZalithLauncher/src/main/assets/winvisuals/win-visuals.jar`. Паки WinLaunch (Optimization и PvP) для Minecraft 1.21.1 будут включать его автоматически вместе с Fabric API.
