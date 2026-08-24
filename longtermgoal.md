# VOIDFALL — Long-Term Goal: Standalone Client Conversion

> **Status:** Planning Phase
> **Related:** `roadmap_v2.md` (current mod implementation roadmap)
> **Target:** Transform from Fabric mod → Distributable standalone client

---

## EXECUTIVE SUMMARY

Voidfall Client currently exists as a **Fabric mod** (mod JAR loaded by Fabric Loader). The long-term vision is a **standalone client** — a custom launcher + patched Minecraft that users download and run directly, no separate Fabric installation needed.

This document outlines the strategy, technical approaches, and engineering specs. Time estimates removed per request — focus is on scope and dependencies.

---

## THREE CONVERSION APPROACHES

### Approach A: Custom Launcher + Runtime Patching (RECOMMENDED)
**How it works:**
1. User downloads **Voidfall Launcher** (Electron/Tauri/Go app)
2. Launcher downloads vanilla Minecraft + libraries from Mojang manifest
3. On launch: Launcher applies **MixinBootstrap** + injects Voidfall Client classes into classpath
4. Game starts with Voidfall Client already loaded

**Pros:**
- Legal: Distributes launcher, not modified Minecraft JARs
- Updates: Only rebuild launcher + mod JAR, not full client
- Compatibility: Works with any MC version Fabric supports
- Anti-cheat: Harder to fingerprint than rebuilt JAR

**Cons:**
- Complex launcher development
- Mixin bootstrap timing is tricky
- Must handle Microsoft auth in launcher

**Examples:** Impact Client, Meteor Client, Wurst Client

---

### Approach B: Fabric Installer Profile + Bundled Distribution
**How it works:**
1. Use Fabric's official installer to create a pre-configured profile
2. Bundle Voidfall Client mod JAR in `mods/`
3. Distribute as custom `.minecraft` folder zip or launcher that runs `java -jar fabric-installer.jar -profile voidfall`

**Pros:**
- Simplest to implement
- Zero launcher code needed
- Uses official Fabric tooling

**Cons:**
- User still sees "Fabric" branding
- Less professional feel
- Harder to monetize/brand
- Fabric installer UI shows on first run

---

### Approach C: Fork & Rebuild (Source-Level Patch)
**How it works:**
1. Fork Minecraft client source (via Yarn mappings)
2. Apply Voidfall Client changes directly to source files
3. Build custom `voidfallclient-1.21.1.jar` replacing `client.jar`
4. Distribute custom JAR + custom launcher

**Pros:**
- Maximum control — no mod loader overhead
- Can modify core classes directly (no mixin limits)
- Smallest runtime footprint
- True "client" feel

**Cons:**
- Massive maintenance burden — re-patch every MC version
- Legal risk — distributing modified `client.jar` violates Mojang EULA
- Merge conflicts with upstream
- No Fabric API — must reimplement all APIs used

---

## NAME CHANGE NOTICE

> This document was created during a project rename from "Void Client" to "Voidfall Client". "Void" refers to the original Fabric mod implementation (see `roadmap_v2.md`), while "Voidfall" refers to the new standalone client conversion project.

---

## VOID THEMED UI/UX DESIGN SYSTEM

### Visual Identity
| Attribute | Specification |
|-----------|---------------|
| **Primary Color** | `#0a0a1e` — Deep space navy |
| **Secondary Color** | `#16213e` — Midnight blue |
| **Accent Color** | `#00d4aa` — Cyan / electric teal |
| **Accent Glow** | `rgba(0, 212, 170, 0.4)` — Neon outline |
| **Text Primary** | `#f8f9fa` — Off-white |
| **Text Secondary** | `#8b9aad` — Muted cyan |
| **Error** | `#ff5f57` |
| **Success** | `#00e676` |
| **Background Blur** | `rgba(10, 10, 30, 0.7)` |
| **Border Color** | `rgba(0, 212, 170, 0.2)` |

### Typography
| Element | Font | Size | Weight |
|---------|------|------|--------|
| Display / Headers | Space Grotesk | 28-48px | 700-900 |
| Body / UI Text | Inter | 14px | 400-500 |
| Small / Caption | Inter | 12px | 400 |
| Monospace / Coords | Fira Code | 11px | 400 |

---

## LAUNCHER ENGINEERING SPEC — APPROACH A DEEP DIVE

This is the actual engineering work stripped of CSS fluff.

### 1. Version Manifest & Asset Pipeline
| Task | Detail |
|------|--------|
| Manifest fetch | Fetch `https://piston-meta.mojang.com/mc/game/version_manifest_v2.json`, parse versions, filter releases/snapshots |
| Version JSON resolve | For selected version (e.g. 1.21.1), fetch `version.json` URL, parse `downloads.client`, `libraries`, `assetIndex` |
| Library download | Download all `libraries[]` where `rules` allow (OS check), verify SHA1, store in `libraries/` |
| Asset download | Download `assetIndex` JSON, then parallel download all objects to `assets/objects/{hash[0:2]}/{hash}` with 8 concurrent workers |
| Native extraction | Extract `natives` classifiers for OS (windows/linux/osx) to `natives/{version}/` |
| Client JAR fetch | Download `downloads.client.url` to `versions/{version}/client.jar` |
| Incremental update | Check SHA1/size before re-download, delta patch if only few libs changed |

### 2. Microsoft Authentication
| Task | Detail |
|------|--------|
| OAuth flow | Open `https://login.live.com/oauth20_authorize.srf?client_id=...&scope=XboxLive.signin` in embedded webview or system browser with `http://localhost:{port}/callback` redirect |
| Token exchange | Exchange code → `access_token` via `https://login.live.com/oauth20_token.srf`, handle refresh_token rotation |
| Xbox Live auth | `POST https://user.auth.xboxlive.com/user/authenticate` with RPS ticket, get `Token` + `uhs` |
| XSTS authorization | `POST https://xsts.auth.xboxlive.com/xsts/authorize` with Xbox token, get `Token` |
| Minecraft auth | `POST https://api.minecraftservices.com/authentication/login_with_xbox` with `userHash` + `XSTSToken` → `access_token` |
| Profile fetch | `GET https://api.minecraftservices.com/minecraft/profile` → UUID, username, skins/capes |
| Token cache | Store `access_token`, `refresh_token`, `expires_at` in `launcher/accounts.json` encrypted via OS keychain (keytar on Electron), auto-refresh 5 min before expiry |
| Offline fallback | If refresh fails, show re-login prompt, don't crash |

### 3. Mixin Bootstrap & Classloading
| Task | Detail |
|------|--------|
| Fabric Loader bundling | Bundle `fabric-loader-0.16.x.jar` + `sponge-mixin` + `fabric-api` inside launcher resources |
| Classpath construction | Build classpath: `client.jar + libraries/* + fabric-loader + voidfall-client.jar + voidfall-mixins.json` — order matters (mixins first) |
| Mixin bootstrap | Launch via `org.fabricmc.loader.impl.launch.knot.KnotClient` main class with `--mixin` arg pointing to `voidfall.mixins.json`; or manual `MixinBootstrap.init()` before Minecraft main |
| Access widener | Apply `voidclient.accesswidener` via `net.fabricmc.accesswidener.AccessWidenerReader` at launch |
| Launch args | Construct `--username {name} --uuid {uuid} --accessToken {token} --version {version} --gameDir {instanceDir} --assetsDir {assets} --assetIndex {index} --userType msa --versionType release` |
| JVM args | `-Xmx2G -Xms512M -Dfabric.skipMcProvider=true` + OS-specific `-XstartOnFirstThread` for macOS |
| Process spawn | `spawn(javaPath, args, {cwd: instanceDir})`, pipe stdout/stderr to launcher log window, handle crash via exit code + `latest.log` tail |
| Instance isolation | Each profile = separate `gameDir` (`instances/{profileName}/` with `mods/`, `config/voidfall/`, `saves/`) — no cross-contamination |

### 4. Launcher UI — Functional Spec (not CSS)
| Screen | Components | Behavior |
|--------|------------|----------|
| Splash | Voidfall logo, progress bar, version text | Shows while manifest fetch + auth refresh happen (0-3s), auto-advances |
| Main | Profile selector (MC version 1.21.1/1.21.4/snapshot), instance name, RAM slider, PLAY button | RAM slider writes `launcher_profiles.json` `javaArgs`, profile selector filters manifest |
| Settings | Java path picker, RAM, JVM args editor, theme toggle, reduce-motion toggle | Java picker validates `java -version` contains `21`, fallback to bundled JRE |
| Accounts | Microsoft login button, account list, skin preview, logout | Login opens browser/webview, on callback extracts code, runs full auth chain, adds to list |
| Instances | List of instances with mod version, last played, play/edit/delete buttons | Each instance maps to `instances/{name}/` dir |
| Logs | Real-time stdout/stderr from game process, filter by level | Auto-scroll, save to `logs/launcher.log` |

### 5. Update & Distribution
| Task | Detail |
|------|--------|
| Update channel | Launcher checks `https://api.voidfall.client/updates/{channel}.json` (stable/beta/nightly) with `version`, `changelog`, `downloadUrl`, `sha256` |
| Delta patch | Use `bsdiff` or simple JAR replacement — download new `voidfall-client.jar` only (not full client), verify sha256, replace in `mods/` |
| Installer | Electron-builder (NSIS for Windows, DMG for macOS, AppImage for Linux) with code signing (Windows EV cert, Apple Developer ID) |
| JRE bundling | Bundle Temurin JRE 21 per-OS via `jlink` minimal image (modules: java.base, java.desktop, java.logging etc.) — ~45MB compressed |
| Auto-launch | Optional `launch --minimize` flag for "Play" that hides launcher after game starts |

---

## IN-GAME UI THEMING

### Voidfall Client HUD Override
| Element | Default → Voidfall Themed |
|---------|----------------------|
| Crosshair | Cyan glow border + tiny central dot |
| Hotbar | Black background + teal accent on selected slot |
| Hotbar Slot | `rgba(0, 212, 170, 0.1)` fill + white border |
| Experience Orb | Teal sparkles instead of green |
| Food Bar | Darker gradient, teal when hungry |
| Health Bar | `rgba(255, 95, 87, 0.3)` gradient + cyan overlay |
| Chat Messages | `[Void]` prefix in cyan |
| Action Bar | Centered teal text with background gradient |

### Module List UI
- Cards with `rgba(10,10,30,0.7)` + `border 1px rgba(0,212,170,0.2)` + `backdrop-filter blur(10px)` + hover `border 0.4` + `shadow 0 4px 20px rgba(0,212,170,0.1)`
- Enable: pulse teal→green, slide-in from right. Disable: fade + shrink left. Config change: shake 0.2s + border flash
- Tooltip: `rgba(0,0,0,0.85)` + `border rgba(0,212,170,0.3)` + `radius 6px` + `padding 12/8`

---

## WIDGET DESIGN LIBRARY

| Variant | Background | Text | Border | Hover |
|---------|-----------|------|--------|-------|
| Primary | `rgba(0, 212, 170, 0.2)` | `#00d4aa` | `1px solid #00d4aa` | `rgba(0,212,170,0.3)` |
| Secondary | `rgba(255,255,255,0.05)` | `#8b9aad` | `1px solid rgba(255,255,255,0.1)` | `rgba(255,255,255,0.1)` |
| Danger | `rgba(255,95,87,0.1)` | `#ff5f57` | `1px solid #ff5f57` | `rgba(255,95,87,0.2)` |
| Success | `rgba(0,230,118,0.1)` | `#00e676` | `1px solid #00e676` | `rgba(0,230,118,0.2)` |

Input: `background rgba(0,0,0,0.5)` + `border 1px rgba(255,255,255,0.1)` + focus `border #00d4aa` + `box-shadow 0 0 0 3px rgba(0,212,170,0.1)`

Animations (all respect `prefers-reduced-motion`):
- Pulse glow: `box-shadow 0 0 10px → 25px` 2s ease-in-out infinite
- Hover ripple: width 0→100% + opacity 1→0 0.6s ease-out
- Starfield/grid/hexagon: translate/rotate 15-20s linear — reduce to opacity fade when motion disabled
- Toast: slide up + fade in, auto-dismiss 3s with progress bar, hover pause

---

## ACCESSIBILITY

| Concern | Solution |
|---------|----------|
| Low vision | Minimum contrast 4.5:1 (ours: 6.2:1) |
| Motion sensitivity | `prefers-reduced-motion` disables non-essential |
| Color blindness | Icons + text alongside color |
| Keyboard nav | All elements Tab-reachable, visible focus ring |
| Screen readers | Semantic HTML, ARIA labels |

---

## IMPLEMENTATION PRIORITY

| Component | Priority | Depends On |
|-----------|----------|------------|
| Voidfall color palette + typography | High | None |
| Launcher manifest + library download pipeline | High | Launcher scaffold |
| Microsoft auth flow + token cache | High | Launcher scaffold |
| Mixin bootstrap + classpath launch | High | Auth + manifest done |
| Launcher splash + main UI | High | Design system |
| Module list theming (in-game) | Medium | Mod core UI work |
| Tooltip redesign | Medium | Module settings |
| In-game HUD override | Medium | Mod rendering |
| Instance management + JRE bundling | Medium | Launch pipeline |
| Update channel + delta patch | Medium | Distribution |
| Website landing page | Low | Launch near end |
| Accessibility (reduce motion) | Medium | All UI components |

Order: Launch pipeline first (manifest→auth→bootstrap), then UI theming once mod core stable, website last.

---

## SUCCESS CRITERIA

**Phase 1 (Launcher MVP):**
- [ ] Manifest fetch + library download + client JAR download works for 1.21.1
- [ ] Microsoft OAuth login + token refresh + profile fetch works
- [ ] Game launches via fabricated classpath with Voidfall mod injected (no manual Fabric install)
- [ ] Color palette applied consistently
- [ ] Primary animations work (pulse, hover ripple, loading)
- [ ] Reduced-motion fallback works

**Phase 2 (In-Game Theming + Distribution):**
- [ ] HUD elements styled with voidfall colors
- [ ] Module list has voidfall-themed cards/buttons
- [ ] Tooltips correct styling
- [ ] Module enable/disable has animation
- [ ] Instance isolation (multiple profiles don't share mods/config)
- [ ] Installer signed + JRE bundled + works on clean machine without Java
- [ ] Update channel delivers new mod JAR without full reinstall
- [ ] No FPS impact from UI (<1% drop)

**Phase 3 (Polish):**
- [ ] All widget variants
- [ ] Notification toasts with progress bar
- [ ] Website landing page
- [ ] Full accessibility audit passed
- [ ] User can toggle voidfall theme on/off

---

*Last updated: August 2026 — V3 removed time estimates, stripped CSS fluff, added launcher engineering specs (manifest, auth, mixin bootstrap, distribution). See `roadmap_v2.md` for mod roadmap.*
