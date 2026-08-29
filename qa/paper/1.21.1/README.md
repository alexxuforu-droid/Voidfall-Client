# Voidfall Paper QA fixture

This directory contains the pinned Paper 1.21.1 build used by the local
Mineflayer smoke/soak harness. The jar is downloaded from PaperMC's supported
Fill downloads service and verified against the published SHA-256 before use.

The fixture binds to `127.0.0.1:25565` and uses `online-mode=false` only so a
local observer can connect without a Microsoft account. Do not expose it to a
network or reuse this configuration as a production server.

The fixture also includes stable GrimAC 2.3.73 for local defensive compatibility
testing. Its published SHA-512 is recorded in `../grimac.json`; the plugin is
not intended to help evade anti-cheat on third-party servers.

Paper requires accepting its EULA before it will remain running. Review the
Minecraft EULA yourself, then create `eula.txt` containing `eula=true` in this
directory. The launcher does not create or accept that file automatically.
