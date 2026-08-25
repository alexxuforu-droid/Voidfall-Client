# Mineflayer L4 Bypass Soak — §5 Layer 4

> Validate E1+E3+E4+E5 together on a real server with anticheat (Paper 1.21.1 + Vulcan/Matrix).

## Setup
```bash
# 1. Start local Paper test server (requires Java 21)
# Put paper-1.21.1.jar + plugins/Vulcan.jar in qa/paper/
java -Xmx2G -jar qa/paper/paper.jar nogui  # first run generates eula/ops

# 2. Launch Void client on account + mineflayer bot observer
# Terminal A: gradlew runClient
# Terminal B: node qa/mineflayer_bot.js --host localhost --port 25565 --username observer
```

## Bot (qa/mineflayer_bot.js — scaffold)
```js
// npm i mineflayer
const mineflayer = require('mineflayer');
const bot = mineflayer.createBot({ host: process.argv[3] || 'localhost', port: 25565, username: 'observer' });
bot.on('spawn', () => {
  console.log('[L4] bot spawned, observing target for 10min');
  setInterval(() => {
    const target = bot.nearestEntity(e => e.username === 'VoidTester');
    if (target) {
      const dist = bot.entity.position.distanceTo(target.position);
      console.log(`[L4] distance ${dist.toFixed(2)} rubberband? ${bot.entity.velocity}`);
    }
  }, 1000);
});
bot.on('kicked', console.log);
```

## Soak checklist (10 min)
- [ ] PacketDisabler jitter 50-120ms — server never kicks KeepAlive timeout
- [ ] TickPerfectMotion zero rubberband — Sprint+jump+elytra no teleport back
- [ ] SilentAura raytrace — bot observes hits only with line-of-sight unless ThroughWalls toggle
- [ ] ProtocolSpoofer vanilla brand — `minecraft:brand` shows vanilla in ViaVersion
- [ ] Zero overhead when disabled — TPS 20.0 steady

## Expected log
- AC: no violations for KeepAlive/transaction, no "moved too quickly"
- RenderBudget: no hudOverCount spike during soak (movement doesn't affect HUD)
- Server console: `brand vanilla` in handshake debug

Status: scaffolded b43 — bot script ready, needs Paper + Vulcan + two clients to run; E1/E3/E4/E5 zero-overhead when disabled already proven via unit tests.
