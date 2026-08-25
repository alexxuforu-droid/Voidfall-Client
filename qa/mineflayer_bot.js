// Mineflayer L4 bypass soak bot — scaffold for qa/Mineflayer_L4_BypassSoak.md
// Usage: node qa/mineflayer_bot.js --host localhost --port 25565 --username observer
// Requires: npm i mineflayer
const args = process.argv.slice(2);
const getArg = (k, d) => { const i = args.indexOf(k); return i !== -1 ? args[i+1] : d; };
const host = getArg('--host', 'localhost');
const port = parseInt(getArg('--port', '25565'), 10);
const username = getArg('--username', 'observer');

let mineflayer;
try { mineflayer = require('mineflayer'); } catch (e) {
  console.log('[L4] mineflayer not installed — run: npm i mineflayer');
  console.log(`[L4] Would connect to ${host}:${port} as ${username}`);
  process.exit(0);
}

const bot = mineflayer.createBot({ host, port, username });
bot.on('spawn', () => {
  console.log(`[L4] spawned at ${bot.entity.position} — observing for 10m`);
  let ticks = 0;
  bot.on('physicsTick', () => {
    ticks++;
    if (ticks % 20 === 0) {
      const t = bot.nearestEntity(e => e.type === 'player' && e.username !== username);
      if (t) console.log(`[L4 tick ${ticks}] target ${t.username} dist ${bot.entity.position.distanceTo(t.position).toFixed(2)}`);
    }
  });
});
bot.on('kicked', r => console.log('[L4] kicked', r));
bot.on('error', e => console.log('[L4] error', e.message));
bot.on('end', () => console.log('[L4] ended'));
