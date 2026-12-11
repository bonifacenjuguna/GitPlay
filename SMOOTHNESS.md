# Smoothness pass

| Area | File | What changed |
|---|---|---|
| Tab switching | `ui/home/TabHost.kt` (new), `HomeShell.kt` | Tabs stay composed after first use; switching is a GPU fade+slide. Other tabs are pre-composed one at a time ~1.2 s after launch. |
| Glass cards | `ui/components/LiquidGlass.kt` | Ambient light is painted once into a small bitmap (was: 3 gradient shaders rebuilt per card per frame). Cards no longer re-record on every scroll pixel. Shader skips edge maths for interior pixels. |
| Screen transitions | `ui/GitPlayNav.kt` | Outgoing screen only slides (no alpha layer); incoming fades 150 ms. Double-tap guard stops duplicate screens. |
| Stats | `data/UsageStats.kt` | JSON save moved off the main thread (was a hitch every ~5 s). |
| README | `ui/components/Markdown.kt` | Long READMEs parsed off the UI thread. |
| Nav bar / drawer | `FloatingNavBar.kt`, `HomeShell.kt` | Marked `exact = true`: glass over live content keeps pixel-accurate backdrop. |
| Nav bar lens | `FloatingNavBar.kt`, `LiquidGlass.kt` | One spring drives the lens (was two edge springs); stretch from remaining distance; drag-to-scrub; tab content switches one frame after the lens starts moving; `liquidGlass` gained a `depth` parameter (default unchanged) so small lenses refract shallowly. |

| Nav bar (v2) | `FloatingNavBar.kt`, `HomeShell.kt` | Removed the live backdrop: the whole screen was being recorded and drawn a second time every frame, then blurred and refracted twice (bar and lens). The bar and lens are now plain paint; the lens moves and stretches in a graphics layer (no per-frame layout). Spring stiffer (420). Drawer glass uses the static ambient field. |
