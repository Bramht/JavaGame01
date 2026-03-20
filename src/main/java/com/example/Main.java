
package com.example;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

public class Main {

    // ---------------------------------------------------------------------------
    // Self-contained HTML/CSS/JS for "Catch the Falling Objects"
    // ---------------------------------------------------------------------------
    private static final String HTML = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1.0"/>
<title>Catch the Falling Objects</title>
<style>
  * { margin: 0; padding: 0; box-sizing: border-box; }

  body {
    background: #0a0a1a;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    min-height: 100vh;
    font-family: 'Segoe UI', system-ui, sans-serif;
    overflow: hidden;
    user-select: none;
  }

  h1 {
    color: #e0e0ff;
    font-size: clamp(1.2rem, 3vw, 1.8rem);
    letter-spacing: 0.12em;
    text-transform: uppercase;
    margin-bottom: 10px;
    text-shadow: 0 0 18px #7b5ea7, 0 0 40px #3a2060;
  }

  #hud {
    display: flex;
    gap: 32px;
    margin-bottom: 10px;
    color: #c8b8ff;
    font-size: clamp(0.8rem, 2vw, 1rem);
    letter-spacing: 0.08em;
  }

  #hud span { opacity: 0.85; }
  #hud strong { color: #fff; font-size: 1.15em; }

  canvas {
    border-radius: 12px;
    border: 2px solid #2a1a4a;
    box-shadow: 0 0 40px #1a0a3a, 0 0 80px #0d0020;
    display: block;
    cursor: none;
    touch-action: none;
  }

  #overlay {
    position: absolute;
    inset: 0;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    background: rgba(5, 2, 18, 0.82);
    backdrop-filter: blur(6px);
    color: #e0d8ff;
    text-align: center;
    padding: 24px;
    transition: opacity 0.4s;
  }

  #overlay.hidden { opacity: 0; pointer-events: none; }

  #overlay h2 {
    font-size: clamp(1.6rem, 5vw, 2.8rem);
    margin-bottom: 12px;
    text-shadow: 0 0 24px #a070ff;
  }

  #overlay p {
    font-size: clamp(0.85rem, 2.2vw, 1.1rem);
    opacity: 0.8;
    max-width: 340px;
    line-height: 1.6;
    margin-bottom: 8px;
  }

  #overlay .final-score {
    font-size: clamp(1.1rem, 3vw, 1.6rem);
    color: #c8a0ff;
    margin: 10px 0 20px;
  }

  button {
    margin-top: 8px;
    padding: 12px 36px;
    font-size: 1rem;
    font-weight: 700;
    letter-spacing: 0.1em;
    text-transform: uppercase;
    background: linear-gradient(135deg, #6a30c8, #a060f0);
    color: #fff;
    border: none;
    border-radius: 8px;
    cursor: pointer;
    box-shadow: 0 4px 24px #6030a080;
    transition: transform 0.12s, box-shadow 0.12s;
  }

  button:hover { transform: translateY(-2px); box-shadow: 0 8px 32px #8040c0a0; }
  button:active { transform: translateY(0); }

  #lives-bar {
    display: flex;
    gap: 6px;
    margin-bottom: 10px;
  }

  .heart {
    font-size: 1.3rem;
    transition: transform 0.2s;
    filter: drop-shadow(0 0 6px #ff4488);
  }

  .heart.lost { filter: grayscale(1) opacity(0.3); transform: scale(0.8); }
</style>
</head>
<body>

<h1>&#127381; Catch the Falling Objects</h1>

<div id="hud">
  <span>Score: <strong id="score-val">0</strong></span>
  <span>Level: <strong id="level-val">1</strong></span>
  <span>Best: <strong id="best-val">0</strong></span>
</div>

<div id="lives-bar">
  <span class="heart" id="h1">&#10084;</span>
  <span class="heart" id="h2">&#10084;</span>
  <span class="heart" id="h3">&#10084;</span>
</div>

<div style="position:relative; display:inline-block;">
  <canvas id="c"></canvas>
  <div id="overlay">
    <h2 id="ov-title">Catch the Falling Objects</h2>
    <p id="ov-body">Move your mouse (or finger) to control the paddle.<br/>
    Catch the glowing orbs — don't let them hit the ground!</p>
    <div class="final-score" id="ov-score" style="display:none"></div>
    <button id="ov-btn">Play</button>
  </div>
</div>

<script>
// ─── Canvas setup ────────────────────────────────────────────────────────────
const canvas  = document.getElementById('c');
const ctx     = canvas.getContext('2d');
const overlay = document.getElementById('overlay');
const ovTitle = document.getElementById('ov-title');
const ovBody  = document.getElementById('ov-body');
const ovScore = document.getElementById('ov-score');
const ovBtn   = document.getElementById('ov-btn');
const scoreEl = document.getElementById('score-val');
const levelEl = document.getElementById('level-val');
const bestEl  = document.getElementById('best-val');
const hearts  = [document.getElementById('h1'), document.getElementById('h2'), document.getElementById('h3')];

// ─── Responsive sizing ───────────────────────────────────────────────────────
function resize() {
  const maxW = Math.min(window.innerWidth - 24, 640);
  const maxH = Math.min(window.innerHeight - 180, 520);
  canvas.width  = maxW;
  canvas.height = maxH;
}
resize();
window.addEventListener('resize', () => { resize(); if (!running) drawIdle(); });

// ─── Game state ──────────────────────────────────────────────────────────────
const PADDLE_H   = 14;
const MAX_LIVES  = 3;
const COLORS     = ['#ff6b6b','#ffd93d','#6bcb77','#4d96ff','#c77dff','#ff9f43','#00d2d3'];
const SHAPES     = ['circle','diamond','star','triangle'];

let score, best = 0, lives, level, drops, particles, combo, comboTimer;
let paddleX, running = false, animId;
let mouseX = -999;
let spawnTimer, spawnInterval;
let frameCount;

// ─── Paddle ──────────────────────────────────────────────────────────────────
function paddleW() { return Math.max(80, 140 - level * 6); }

// ─── Particle system ─────────────────────────────────────────────────────────
function spawnParticles(x, y, color, count = 14) {
  for (let i = 0; i < count; i++) {
    const angle = (Math.PI * 2 * i) / count + Math.random() * 0.4;
    const speed = 2 + Math.random() * 4;
    particles.push({
      x, y,
      vx: Math.cos(angle) * speed,
      vy: Math.sin(angle) * speed - 2,
      alpha: 1,
      radius: 3 + Math.random() * 4,
      color,
      decay: 0.025 + Math.random() * 0.02
    });
  }
}

function updateParticles() {
  for (let i = particles.length - 1; i >= 0; i--) {
    const p = particles[i];
    p.x += p.vx;
    p.y += p.vy;
    p.vy += 0.15;
    p.alpha -= p.decay;
    if (p.alpha <= 0) particles.splice(i, 1);
  }
}

function drawParticles() {
  for (const p of particles) {
    ctx.save();
    ctx.globalAlpha = p.alpha;
    ctx.beginPath();
    ctx.arc(p.x, p.y, p.radius, 0, Math.PI * 2);
    ctx.fillStyle = p.color;
    ctx.shadowColor = p.color;
    ctx.shadowBlur = 8;
    ctx.fill();
    ctx.restore();
  }
}

// ─── Drop factory ────────────────────────────────────────────────────────────
function makeDropSpeed() {
  return 1.8 + level * 0.55 + Math.random() * 1.2;
}

function makeDrop() {
  const color = COLORS[Math.floor(Math.random() * COLORS.length)];
  const shape = SHAPES[Math.floor(Math.random() * SHAPES.length)];
  const radius = 14 + Math.random() * 10;
  return {
    x: radius + Math.random() * (canvas.width - radius * 2),
    y: -radius,
    vy: makeDropSpeed(),
    radius,
    color,
    shape,
    glow: 0,
    wobble: Math.random() * Math.PI * 2,
    wobbleSpeed: 0.04 + Math.random() * 0.03,
    spin: 0,
    spinSpeed: (Math.random() - 0.5) * 0.08,
    trail: []
  };
}

// ─── Drawing helpers ─────────────────────────────────────────────────────────
function drawStar(cx, cy, r, spin) {
  const pts = 5;
  ctx.beginPath();
  for (let i = 0; i < pts * 2; i++) {
    const angle = (Math.PI / pts) * i + spin;
    const rad   = i % 2 === 0 ? r : r * 0.42;
    i === 0
      ? ctx.moveTo(cx + Math.cos(angle) * rad, cy + Math.sin(angle) * rad)
      : ctx.lineTo(cx + Math.cos(angle) * rad, cy + Math.sin(angle) * rad);
  }
  ctx.closePath();
}

function drawDiamond(cx, cy, r, spin) {
  ctx.save();
  ctx.translate(cx, cy);
  ctx.rotate(spin);
  ctx.beginPath();
  ctx.moveTo(0, -r);
  ctx.lineTo(r * 0.65, 0);
  ctx.lineTo(0, r);
  ctx.lineTo(-r * 0.65, 0);
  ctx.closePath();
  ctx.restore();
}

function drawTriangle(cx, cy, r, spin) {
  ctx.save();
  ctx.translate(cx, cy);
  ctx.rotate(spin);
  ctx.beginPath();
  ctx.moveTo(0, -r);
  ctx.lineTo(r * 0.87, r * 0.5);
  ctx.lineTo(-r * 0.87, r * 0.5);
  ctx.closePath();
  ctx.restore();
}

function drawDrop(d) {
  // Trail
  for (let i = 0; i < d.trail.length; i++) {
    const t = d.trail[i];
    const alpha = (i / d.trail.length) * 0.35;
    ctx.save();
    ctx.globalAlpha = alpha;
    ctx.beginPath();
    ctx.arc(t.x, t.y, d.radius * 0.6 * (i / d.trail.length), 0, Math.PI * 2);
    ctx.fillStyle = d.color;
    ctx.fill();
    ctx.restore();
  }

  ctx.save();
  ctx.shadowColor = d.color;
  ctx.shadowBlur  = 18 + d.glow * 10;

  const { x, y, radius: r, spin, color, shape } = d;

  if (shape === 'circle') {
    ctx.beginPath();
    ctx.arc(x, y, r, 0, Math.PI * 2);
  } else if (shape === 'star') {
    drawStar(x, y, r, spin);
  } else if (shape === 'diamond') {
    drawDiamond(x, y, r, spin);
  } else {
    drawTriangle(x, y, r, spin);
  }

  // Gradient fill
  const grad = ctx.createRadialGradient(x - r * 0.3, y - r * 0.3, r * 0.1, x, y, r);
  grad.addColorStop(0, '#ffffff88');
  grad.addColorStop(0.4, color);
  grad.addColorStop(1, color + '88');
  ctx.fillStyle = grad;
  ctx.fill();

  // Shine
  ctx.beginPath();
  ctx.arc(x - r * 0.28, y - r * 0.28, r * 0.22, 0, Math.PI * 2);
  ctx.fillStyle = 'rgba(255,255,255,0.35)';
  ctx.fill();

  ctx.restore();
}

function drawPaddle() {
  const pw = paddleW();
  const py = canvas.height - PADDLE_H - 8;
  const px = Math.max(pw / 2, Math.min(canvas.width - pw / 2, paddleX));

  ctx.save();
  ctx.shadowColor = '#a060ff';
  ctx.shadowBlur  = 22;

  const grad = ctx.createLinearGradient(px - pw / 2, py, px + pw / 2, py + PADDLE_H);
  grad.addColorStop(0, '#8040e0');
  grad.addColorStop(0.5, '#c080ff');
  grad.addColorStop(1, '#6020c0');

  ctx.beginPath();
  ctx.roundRect(px - pw / 2, py, pw, PADDLE_H, PADDLE_H / 2);
  ctx.fillStyle = grad;
  ctx.fill();

  // Glint
  ctx.beginPath();
  ctx.roundRect(px - pw / 2 + 6, py + 2, pw * 0.4, 4, 2);
  ctx.fillStyle = 'rgba(255,255,255,0.4)';
  ctx.fill();

  ctx.restore();
}

function drawBackground() {
  ctx.clearRect(0, 0, canvas.width, canvas.height);

  // Subtle grid
  ctx.save();
  ctx.strokeStyle = 'rgba(80,40,140,0.12)';
  ctx.lineWidth = 1;
  const gs = 40;
  for (let x = 0; x < canvas.width; x += gs) {
    ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, canvas.height); ctx.stroke();
  }
  for (let y = 0; y < canvas.height; y += gs) {
    ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(canvas.width, y); ctx.stroke();
  }
  ctx.restore();

  // Danger zone
  const dangerH = 6;
  const dangerY = canvas.height - dangerH;
  const dg = ctx.createLinearGradient(0, dangerY, 0, canvas.height);
  dg.addColorStop(0, 'rgba(255,60,60,0)');
  dg.addColorStop(1, 'rgba(255,60,60,0.18)');
  ctx.fillStyle = dg;
  ctx.fillRect(0, dangerY, canvas.width, dangerH);
}

// ─── Combo display ───────────────────────────────────────────────────────────
let comboPopups = [];

function showComboPopup(x, y, text, color) {
  comboPopups.push({ x, y, text, color, alpha: 1, vy: -1.5, life: 60 });
}

function updateComboPopups() {
  for (let i = comboPopups.length - 1; i >= 0; i--) {
    const p = comboPopups[i];
    p.y  += p.vy;
    p.life--;
    p.alpha = p.life / 60;
    if (p.life <= 0) comboPopups.splice(i, 1);
  }
}

function drawComboPopups() {
  for (const p of comboPopups) {
    ctx.save();
    ctx.globalAlpha = p.alpha;
    ctx.font = 'bold 18px system-ui';
    ctx.fillStyle = p.color;
    ctx.shadowColor = p.color;
    ctx.shadowBlur = 10;
    ctx.textAlign = 'center';
    ctx.fillText(p.text, p.x, p.y);
    ctx.restore();
  }
}

// ─── Spawn logic ─────────────────────────────────────────────────────────────
function scheduleSpawn() {
  spawnInterval = Math.max(500, 1600 - level * 120);
  clearTimeout(spawnTimer);
  spawnTimer = setTimeout(() => {
    if (!running) return;
    drops.push(makeDrop());
    // Occasionally spawn a second drop at higher levels
    if (level >= 4 && Math.random() < 0.3) drops.push(makeDrop());
    if (level >= 7 && Math.random() < 0.2) drops.push(makeDrop());
    scheduleSpawn();
  }, spawnInterval + Math.random() * 400);
}

// ─── Main loop ───────────────────────────────────────────────────────────────
function gameLoop() {
  if (!running) return;
  animId = requestAnimationFrame(gameLoop);
  frameCount++;

  drawBackground();

  const pw = paddleW();
  const py = canvas.height - PADDLE_H - 8;
  const px = Math.max(pw / 2, Math.min(canvas.width - pw / 2, paddleX));

  // Update drops
  for (let i = drops.length - 1; i >= 0; i--) {
    const d = drops[i];

    // Trail
    d.trail.push({ x: d.x, y: d.y });
    if (d.trail.length > 8) d.trail.shift();

    d.y += d.vy;
    d.wobble += d.wobbleSpeed;
    d.x += Math.sin(d.wobble) * 0.6;
    d.spin += d.spinSpeed;
    d.glow = (Math.sin(frameCount * 0.1 + i) + 1) / 2;

    // Catch check
    if (
      d.y + d.radius >= py &&
      d.y - d.radius <= py + PADDLE_H &&
      d.x >= px - pw / 2 - d.radius &&
      d.x <= px + pw / 2 + d.radius
    ) {
      combo++;
      comboTimer = 90;
      const pts = combo >= 3 ? combo * 2 : 1;
      score += pts;
      scoreEl.textContent = score;

      // Level up every 15 points
      const newLevel = Math.floor(score / 15) + 1;
      if (newLevel > level) {
        level = newLevel;
        levelEl.textContent = level;
        showComboPopup(canvas.width / 2, canvas.height / 2, `LEVEL ${level}!`, '#ffd93d');
      }

      spawnParticles(d.x, d.y, d.color, 16);
      if (combo >= 3) {
        showComboPopup(d.x, d.y - 20, `${combo}x COMBO! +${pts}`, d.color);
      } else {
        showComboPopup(d.x, d.y - 20, `+${pts}`, d.color);
      }
      drops.splice(i, 1);
      continue;
    }

    // Missed
    if (d.y - d.radius > canvas.height) {
      spawnParticles(d.x, canvas.height - 10, '#ff4444', 10);
      drops.splice(i, 1);
      lives--;
      combo = 0;
      updateHearts();
      if (lives <= 0) { endGame(); return; }
    }
  }

  // Combo decay
  if (comboTimer > 0) {
    comboTimer--;
    if (comboTimer === 0) combo = 0;
  }

  updateParticles();
  updateComboPopups();

  // Draw
  for (const d of drops) drawDrop(d);
  drawPaddle();
  drawParticles();
  drawComboPopups();
}

// ─── Hearts ──────────────────────────────────────────────────────────────────
function updateHearts() {
  hearts.forEach((h, i) => {
    h.classList.toggle('lost', i >= lives);
  });
}

// ─── Idle animation ──────────────────────────────────────────────────────────
let idleDrops = [], idleFrame = 0, idleAnimId;

function drawIdle() {
  cancelAnimationFrame(idleAnimId);
  idleFrame++;

  ctx.clearRect(0, 0, canvas.width, canvas.height);
  drawBackground();

  // Spawn idle drops
  if (idleFrame % 40 === 0) {
    idleDrops.push(makeDrop());
  }

  for (let i = idleDrops.length - 1; i >= 0; i--) {
    const d = idleDrops[i];
    d.y += 1.5;
    d.wobble += d.wobbleSpeed;
    d.x += Math.sin(d.wobble) * 0.5;
    d.spin += d.spinSpeed;
    d.glow = (Math.sin(idleFrame * 0.08 + i) + 1) / 2;
    d.trail.push({ x: d.x, y: d.y });
    if (d.trail.length > 8) d.trail.shift();
    if (d.y > canvas.height + 30) idleDrops.splice(i, 1);
    else drawDrop(d);
  }

  idleAnimId = requestAnimationFrame(drawIdle);
}

// ─── Game lifecycle ──────────────────────────────────────────────────────────
function startGame() {
  cancelAnimationFrame(idleAnimId);
  score      = 0;
  lives      = MAX_LIVES;
  level      = 1;
  drops      = [];
  particles  = [];
  comboPopups = [];
  combo      = 0;
  comboTimer = 0;
  frameCount = 0;
  paddleX    = canvas.width / 2;
  scoreEl.textContent = '0';
  levelEl.textContent = '1';
  updateHearts();
  overlay.classList.add('hidden');
  running = true;
  scheduleSpawn();
  gameLoop();
}

function endGame() {
  running = false;
  clearTimeout(spawnTimer);
  cancelAnimationFrame(animId);
  if (score > best) { best = score; bestEl.textContent = best; }
  ovTitle.textContent = 'Game Over';
  ovBody.textContent  = 'Better luck next time!';
  ovScore.style.display = 'block';
  ovScore.textContent = `Final Score: ${score}  •  Level: ${level}`;
  ovBtn.textContent   = 'Play Again';
  overlay.classList.remove('hidden');
  idleDrops = [];
  drawIdle();
}

// ─── Input ───────────────────────────────────────────────────────────────────
canvas.addEventListener('mousemove', e => {
  const rect = canvas.getBoundingClientRect();
  mouseX  = e.clientX - rect.left;
  paddleX = mouseX;
});

canvas.addEventListener('touchmove', e => {
  e.preventDefault();
  const rect = canvas.getBoundingClientRect();
  mouseX  = e.touches[0].clientX - rect.left;
  paddleX = mouseX;
}, { passive: false });

canvas.addEventListener('touchstart', e => {
  e.preventDefault();
  const rect = canvas.getBoundingClientRect();
  mouseX  = e.touches[0].clientX - rect.left;
  paddleX = mouseX;
}, { passive: false });

ovBtn.addEventListener('click', startGame);

// ─── Boot ────────────────────────────────────────────────────────────────────
bestEl.textContent = best;
ovTitle.textContent = 'Catch the Falling Objects';
ovBody.innerHTML    = 'Move your mouse (or finger) to control the paddle.<br/>Catch the glowing orbs — don\\'t let them hit the ground!';
ovScore.style.display = 'none';
ovBtn.textContent   = 'Play';
drawIdle();
</script>
</body>
</html>
""";

    // ---------------------------------------------------------------------------
    // Server
    // ---------------------------------------------------------------------------
    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/", exchange -> {
            byte[] body = HTML.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });

        server.setExecutor(null);
        server.start();
        System.out.println("Server started on port " + port);
    }
}

