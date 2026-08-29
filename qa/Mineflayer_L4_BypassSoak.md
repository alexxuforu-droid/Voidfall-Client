# Mineflayer L4 Defensive Compatibility Soak

Validate the client, observer, and anti-cheat fixture together on localhost
(Paper 1.21.1 + GrimAC). This is for defensive compatibility testing only;
do not use it to evade anti-cheat on third-party servers.

## Setup

```powershell
# 1. Review the Minecraft EULA and set eula=true yourself in qa/paper/1.21.1/eula.txt.
#    The helper refuses to start until that explicit gate is satisfied.
powershell -ExecutionPolicy Bypass -File qa/start_paper_qa.ps1

# 2. Terminal A: launch the Void client in the dev environment.
gradlew runClient

# 3. Terminal B: connect an independent Mineflayer observer client.
node qa/mineflayer_bot.js --host 127.0.0.1 --port 25565 --username observer --duration 600
```

The server is offline-mode and bound to localhost so the observer does not
need a Microsoft account. Do not expose this fixture to a network.

## Soak checklist (10 min)

- [ ] KeepAlive and transaction traffic remains stable; no timeout kick.
- [ ] Movement remains stable with sprint and jump; no unexpected rubberband.
- [ ] Combat/render modules remain responsive when toggled from the UI.
- [ ] The observer can see the target player and record distance samples.
- [ ] TPS remains at 20.0 and disabled modules add no measurable overhead.

## Expected log

- GrimAC records no unexpected violations for ordinary local test actions.
- The client HUD remains responsive without a module-list overcount spike.
- The Mineflayer observer reports spawn and periodic distance samples.

Status: fixture provisioned 2026-08-26. Paper 1.21.1-133 is SHA-256 verified
and stable GrimAC 2.3.73 is SHA-512 verified. Paper boots successfully and
currently stops at the explicit EULA gate; the live soak remains unstarted
until that gate is accepted.
