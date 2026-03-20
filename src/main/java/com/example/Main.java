
package com.example;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.Headers;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class Main {
    private static final String HTML = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Catch the Falling Objects</title>
  <style>
    *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }

    body {
      background: #0f0f1a;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      min-height: 100vh;
      font-family: 'Segoe UI', system-ui, sans-serif;
      color: #e2e8f0;
      overflow: hidden;
      user-select: none;
    }

    h1 {
      font-size: 1.75rem;
      font-weight: 700;
      letter-spacing: 0.05em;
      margin-bottom: 0.5rem;
      background: linear-gradient(90deg, #a78bfa, #38bdf8, #34d399);
      -webkit-background-clip: text;
      -webkit-text-fill-color: transparent;
      background-clip: text;
    }

    #hud {
      display: flex;
      gap: 2.5rem;
      margin-bottom: 0.75rem;
      font-size: 1rem;
      font-weight: 600;
      color: #94a3b8;
    }

    #hud span { color: #e2e8f0; }

    #arena-wrap {
      position: relative;
      border-radius: 1rem;
      padding: 3px;
      background: linear-gradient(135deg, #a78bfa44, #38bdf844, #34d39944);
      box-shadow: 0 0 40px #a78bfa33, 0 0 80px #38bdf822;
    }

    #arena {
      display: block;
      border-radius: 0.85rem;
      background: #13131f;
      cursor: none;
    }

    #overlay {
      position: absolute;
      inset: 0;
      border-radius: 0.85rem;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      gap: 1rem;
      background: #13131fcc;
      backdrop-filter: blur(4px);
    }

    #overlay h2 {
      font-size: 2rem;
      font-weight: 800;
      background: linear-gradient(90deg, #f472b6, #fb923c);
      -webkit-background-clip: text;
      -webkit-text-fill-color: transparent;
      background-clip: text;
    }

    #overlay p { color: #94a3b8; font-size: 1rem; }

    #overlay .final-score {
      font-size: 1.25rem;
      font-weight: 700;
      color: #e2e8f0;
    }

    button {
      margin-top: 0.5rem;
      padding: 0.65rem 2rem;
      border: none;
      border-radius: 9999px;
      font-size: 1rem;
      font-weight: 700;
      cursor: pointer;
      background: linear-gradient(90deg, #a78bfa, #38bdf8);
      color: #0f0f1a;
      transition: transform 0.15s, box-shadow 0.15s;
      box-shadow: 0 0 20px #a78bfa55;
    }

    button:hover {
      transform: scale(1.06);
      box-shadow: 0 0 30px #a78bfa88;
    }

    #tip {
      margin-top: 0.5rem;
      font-size: 0.78rem;
      color: #475569;
    }
  </style>
</head>
<body>
  <h1>&#9670; Catch the Falling Objects</h1>

  <div id="hud">
    Score: <span id="score-val">0</span>
    &nbsp;&nbsp;|&nbsp;&nbsp;
    Level: <span id="level-val">1</span>
    &nbsp;&nbsp;|&nbsp;&nbsp;
    Lives: <span id="lives-val">&#10084;&#10084;&#10084;</span>
  </div>

  <div id="arena-wrap">
    <canvas id="arena" width="560" height="480"></canvas>
    <div id="overlay">
      <h2>Catch the Falling Objects</h2>
      <p>Move your mouse to control the paddle</p>
      <button id="start-btn">Start Game</button>
    </div>
  </div>

  <p id="tip">Tip: catch the glowing &#11088; for bonus points!</p>

<script>
(function () {
  const canvas  = document.getElementById('arena');
  const ctx     = canvas.getContext('2d');
  const overlay = document.getElementById('overlay');
  const startBtn = document.getElementById('start-btn');
  const scoreEl = document.getElementById('score-val');
  const levelEl = document.getElementById('level-val');
  const livesEl = document.getElementById('lives-val');

  const W = canvas.width;
  const H = canvas.height;

  // ── Paddle ──────────────────────────────────────────────────────────────
  const PADDLE_W = 90, PADDLE_H = 12, PADDLE_Y = H - 28;
  let paddleX = W / 2 - PADDLE_W / 2;

  canvas.addEventListener('mousemove', e => {
    const rect = canvas.getBoundingClientRect();
    paddleX = Math.max(0, Math.min(W - PADDLE_W, e.clientX - rect.left - PADDLE_W / 2));
  });

  // Touch support
  canvas.addEventListener('touchmove', e => {
    e.preventDefault();
    const rect = canvas.getBoundingClientRect();
    paddleX = Math.max(0, Math.min(W - PADDLE_W, e.touches[0].clientX - rect.left - PADDLE_W / 2));
  }, { passive: false });

  // ── Game state ───────────────────────────────────────────────────────────
  let objects = [], particles = [], score = 0, lives = 3, level = 1;
  let frameCount = 0, spawnInterval = 60, baseSpeed = 2.2;
  let running = false, rafId = null;

  const COLORS = [
    ['#a78bfa', '#7c3aed'],
    ['#38bdf8', '#0284c7'],
    ['#34d399', '#059669'],
    ['#fb923c', '#ea580c'],
    ['#f472b6', '#db2777'],
    ['#facc15', '#ca8a04'],
  ];

  // ── Spawn ────────────────────────────────────────────────────────────────
  function spawnObject() {
    const isStar = Math.random() < 0.12;
    const size   = isStar ? 22 : 14 + Math.random() * 18;
    const ci     = Math.floor(Math.random() * COLORS.length);
    objects.push({
      x:      Math.random() * (W - size),
      y:      -size,
      size,
      speed:  baseSpeed + Math.random() * 1.4 * level,
      color:  COLORS[ci][0],
      shadow: COLORS[ci][1],
      isStar,
      angle:  0,
      spin:   (Math.random() - 0.5) * 0.08,
    });
  }

  // ── Particles ────────────────────────────────────────────────────────────
  function burst(x, y, color, count) {
    for (let i = 0; i < count; i++) {
      const angle = Math.random() * Math.PI * 2;
      const speed = 1.5 + Math.random() * 3.5;
      particles.push({
        x, y,
        vx: Math.cos(angle) * speed,
        vy: Math.sin(angle) * speed,
        life: 1,
        decay: 0.03 + Math.random() * 0.03,
        size: 3 + Math.random() * 4,
        color,
      });
    }
  }

  // ── Draw helpers ─────────────────────────────────────────────────────────
  function drawRoundRect(x, y, w, h, r, fill, glow) {
    ctx.save();
    ctx.shadowColor = glow;
    ctx.shadowBlur  = 18;
    ctx.fillStyle   = fill;
    ctx.beginPath();
    ctx.roundRect(x, y, w, h, r);
    ctx.fill();
    ctx.restore();
  }

  function drawStar(x, y, r, color, glow) {
    ctx.save();
    ctx.shadowColor = glow;
    ctx.shadowBlur  = 24;
    ctx.fillStyle   = color;
    ctx.beginPath();
    for (let i = 0; i < 5; i++) {
      const a  = (i * 4 * Math.PI) / 5 - Math.PI / 2;
      const ai = a + (2 * Math.PI) / 10;
      if (i === 0) ctx.moveTo(x + r * Math.cos(a), y + r * Math.sin(a));
      else         ctx.lineTo(x + r * Math.cos(a), y + r * Math.sin(a));
      ctx.lineTo(x + (r * 0.42) * Math.cos(ai), y + (r * 0.42) * Math.sin(ai));
    }
    ctx.closePath();
    ctx.fill();
    ctx.restore();
  }

  // ── Update & draw ────────────────────────────────────────────────────────
  function update() {
    frameCount++;

    // Level up every 300 frames
    level = 1 + Math.floor(frameCount / 300);
    spawnInterval = Math.max(18, 60 - level * 5);
    baseSpeed     = 2.2 + level * 0.3;

    if (frameCount % spawnInterval === 0) spawnObject();

    // Objects
    for (let i = objects.length - 1; i >= 0; i--) {
      const o = objects[i];
      o.y     += o.speed;
      o.angle += o.spin;

      // Caught?
      if (
        o.y + o.size >= PADDLE_Y &&
        o.y          <= PADDLE_Y + PADDLE_H &&
        o.x + o.size >= paddleX &&
        o.x          <= paddleX + PADDLE_W
      ) {
        const pts = o.isStar ? 10 : 1;
        score += pts;
        burst(o.x + o.size / 2, o.y + o.size / 2, o.color, o.isStar ? 20 : 10);
        objects.splice(i, 1);
        continue;
      }

      // Missed
      if (o.y > H) {
        lives--;
        burst(o.x + o.size / 2, H - 10, '#f87171', 8);
        objects.splice(i, 1);
        if (lives <= 0) { endGame(); return; }
      }
    }

    // Particles
    for (let i = particles.length - 1; i >= 0; i--) {
      const p = particles[i];
      p.x   += p.vx;
      p.y   += p.vy;
      p.vy  += 0.12;
      p.life -= p.decay;
      if (p.life <= 0) particles.splice(i, 1);
    }
  }

  function draw() {
    // Background
    ctx.clearRect(0, 0, W, H);
    ctx.fillStyle = '#13131f';
    ctx.fillRect(0, 0, W, H);

    // Grid lines (subtle)
    ctx.strokeStyle = '#ffffff08';
    ctx.lineWidth   = 1;
    for (let x = 0; x < W; x += 40) {
      ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, H); ctx.stroke();
    }
    for (let y = 0; y < H; y += 40) {
      ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(W, y); ctx.stroke();
    }

    // Particles
    for (const p of particles) {
      ctx.save();
      ctx.globalAlpha = p.life;
      ctx.fillStyle   = p.color;
      ctx.shadowColor = p.color;
      ctx.shadowBlur  = 8;
      ctx.beginPath();
      ctx.arc(p.x, p.y, p.size, 0, Math.PI * 2);
      ctx.fill();
      ctx.restore();
    }

    // Falling objects
    for (const o of objects) {
      ctx.save();
      ctx.translate(o.x + o.size / 2, o.y + o.size / 2);
      ctx.rotate(o.angle);
      if (o.isStar) {
        drawStar(0, 0, o.size, o.color, o.shadow);
      } else {
        drawRoundRect(-o.size / 2, -o.size / 2, o.size, o.size, 4, o.color, o.shadow);
      }
      ctx.restore();
    }

    // Paddle
    const grad = ctx.createLinearGradient(paddleX, 0, paddleX + PADDLE_W, 0);
    grad.addColorStop(0,   '#a78bfa');
    grad.addColorStop(0.5, '#38bdf8');
    grad.addColorStop(1,   '#34d399');
    ctx.save();
    ctx.shadowColor = '#38bdf8';
    ctx.shadowBlur  = 20;
    ctx.fillStyle   = grad;
    ctx.beginPath();
    ctx.roundRect(paddleX, PADDLE_Y, PADDLE_W, PADDLE_H, 6);
    ctx.fill();
    ctx.restore();

    // HUD update
    scoreEl.textContent = score;
    levelEl.textContent = level;
    livesEl.textContent = '❤️'.repeat(Math.max(0, lives));
  }

  function loop() {
    if (!running) return;
    update();
    draw();
    rafId = requestAnimationFrame(loop);
  }

  // ── Game lifecycle ───────────────────────────────────────────────────────
  function startGame() {
    objects      = [];
    particles    = [];
    score        = 0;
    lives        = 3;
    level        = 1;
    frameCount   = 0;
    baseSpeed    = 2.2;
    spawnInterval = 60;
    paddleX      = W / 2 - PADDLE_W / 2;
    running      = true;
    overlay.style.display = 'none';
    loop();
  }

  function endGame() {
    running = false;
    cancelAnimationFrame(rafId);
    overlay.innerHTML = `
      <h2>Game Over</h2>
      <p class="final-score">Final Score: ${score} &nbsp;|&nbsp; Level: ${level}</p>
      <p>Better luck next time!</p>
      <button id="start-btn">Play Again</button>
    `;
    overlay.style.display = 'flex';
    document.getElementById('start-btn').addEventListener('click', startGame);
  }

  startBtn.addEventListener('click', startGame);

  // Initial idle draw
  (function idleDraw() {
    ctx.fillStyle = '#13131f';
    ctx.fillRect(0, 0, W, H);
    ctx.strokeStyle = '#ffffff08';
    ctx.lineWidth = 1;
    for (let x = 0; x < W; x += 40) {
      ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, H); ctx.stroke();
    }
    for (let y = 0; y < H; y += 40) {
      ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(W, y); ctx.stroke();
    }
  })();
})();
</script>
</body>
</html>
""";

    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/", exchange -> {
            byte[] bytes = HTML.getBytes(StandardCharsets.UTF_8);
            Headers headers = exchange.getResponseHeaders();
            headers.set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        server.start();
        System.out.println("Running on port " + port);
    }
}

