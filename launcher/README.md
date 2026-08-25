# VOIDFALL LAUNCHER (Approach D — longtermgoal.md)

Native launcher, **zero Go dependencies** (stdlib only). Downloads vanilla
1.21.1 from Mojang's manifest, constructs the classpath, and launches
`KnotClient` directly — no Fabric installer UI, no Fabric branding
(`-Dfabric.loader.brand=Voidfall`).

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
- Menu `1` attempts online auth via the authlib wrapper (compile it against
  authlib: `javac -cp authlib.jar AuthHelper.java`); falls back to offline mode
  if unavailable.
- Menu `2` is explicit offline play.
- Credentials come from env `VF_EMAIL` / `VF_PASS` — never argv.

## AI toggle (LLM screen parity)
- Menu `3` writes `instances/default/config/voidfall/llm.json`
  `{enabled:true, model:"qwen2.5:1.5b", endpoint:"http://localhost:11434"}`
- Menu `4` disables — the mod runs with zero LLM overhead.

## Palette
True black background, cyan `#00D4AA` accents, neutral gray text — THE BLACK
LOCK applies to the launcher too. No navy anywhere.
