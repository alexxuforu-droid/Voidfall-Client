# VOIDFALL LAUNCHER (Approach D — longtermgoal.md)

Native launcher, **zero Go dependencies** (stdlib only). Downloads vanilla
1.21.1 from Mojang's manifest, constructs the classpath, and launches
`KnotClient` directly — no Fabric installer UI, no Fabric branding
(`-Dfabric.loader.brand=Voidfall`).

The launcher is single-instance, opens the UI through the operating system's
default browser, and never creates a private Chrome/Edge profile. The selected
client jar is SHA-256 checked and atomically staged into the isolated instance
so a stale same-size jar cannot silently win.

## Layout
```
versions/1.21.1/client.jar      <- downloaded
libraries/...                   <- downloaded
assets/objects/...              <- downloaded
instances/default/              <- isolated game dir (mods/, config/, saves/)
launcher/libs/                  <- YOU place fabric-loader-0.16.5.jar + fabric-api jar here
authlib-wrapper/AuthHelper.java <- MS auth via Mojang authlib (env VF_EMAIL/VF_PASS)
```

## Build & run
```
cd launcher
go build -o voidfall-launcher.exe .
./voidfall-launcher.exe
```

## Auth
- The UI uses Microsoft's device-code OAuth flow, then Xbox Live/XSTS and
  Minecraft Services profile validation.
- Offline accounts remain explicit and separate from Microsoft accounts.
- Refresh tokens are stored in launcher data and are never logged or placed in
  command-line arguments.

## AI toggle (LLM screen parity)
- The UI writes `instances/default/config/voidfall/llm.json` and can request
  Ollama/model installation when missing.
- The `NO GPU` toggle adds CPU-only Ollama configuration for supported installs.

## Palette
True black background, cyan `#00D4AA` accents, neutral gray text — THE BLACK
LOCK applies to the launcher too. No navy anywhere.
