// Mineflayer L4 observer for a real local server.
// Usage: node qa/mineflayer_bot.js --host localhost --port 25565 --username observer --duration 600
const args = process.argv.slice(2);
const getArg = (key, fallback) => {
  const index = args.indexOf(key);
  return index >= 0 && args[index + 1] ? args[index + 1] : fallback;
};

const host = getArg('--host', 'localhost');
const port = Number.parseInt(getArg('--port', '25565'), 10);
const username = getArg('--username', 'observer');
const durationSeconds = Math.max(1, Number.parseInt(getArg('--duration', '600'), 10));

let mineflayer;
try {
  mineflayer = require('mineflayer');
} catch (error) {
  console.error('[L4] mineflayer is not installed: run npm install in qa/');
  process.exitCode = 2;
}

if (mineflayer) {
  let finished = false;
  let ticks = 0;
  let observedTargets = 0;

  const finish = (code, message) => {
    if (finished) return;
    finished = true;
    if (message) console.log(message);
    process.exitCode = code;
    if (bot && bot.quit) bot.quit('Voidfall L4 observer finished');
  };

  const bot = mineflayer.createBot({ host, port, username });
  const timer = setTimeout(() => finish(0, `[L4] ${durationSeconds}s soak completed; ticks=${ticks}, targets=${observedTargets}`), durationSeconds * 1000);

  bot.on('login', () => console.log(`[L4] logged in to ${host}:${port} as ${username}`));
  bot.on('spawn', () => {
    console.log(`[L4] spawned at ${bot.entity.position}; observing for ${durationSeconds}s`);
  });
  bot.on('physicsTick', () => {
    if (finished || !bot.entity) return;
    ticks++;
    if (ticks % 20 !== 0) return;
    const target = bot.nearestEntity(entity => entity.type === 'player' && entity.username !== username);
    if (target) {
      observedTargets++;
      const distance = bot.entity.position.distanceTo(target.position).toFixed(2);
      console.log(`[L4 tick ${ticks}] target=${target.username} distance=${distance} velocity=${bot.entity.velocity}`);
    }
  });
  bot.on('kicked', reason => {
    clearTimeout(timer);
    console.error('[L4] kicked:', reason);
    finish(1);
  });
  bot.on('error', error => {
    clearTimeout(timer);
    console.error('[L4] error:', error.message);
    finish(1);
  });
  bot.on('end', () => {
    clearTimeout(timer);
    if (!finished) finish(1, '[L4] connection ended before soak completed');
    else console.log('[L4] ended');
  });
}
