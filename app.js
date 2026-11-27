const STORE_KEY = "agy_mobile_studio_v1";

const TEMPLATES = [
  { label: "💡 ไอเดียเรื่องใหม่", text: "ไอเดียเรื่องใหม่" },
  { label: "🎬 ทำเรื่องนี้", text: "ทำเรื่องนี้" },
  { label: "🔍 ตรวจงาน", text: "ตรวจงานแพ็กล่าสุดให้ครบทุกจุด" },
  { label: "🎥 HyperFrames", text: "/hyperframes" },
  { label: "🛍️ Affiliate 30 วิ", text: "ทำคลิป Motion Infographic Affiliate 30 วิ โหมด NO VIDEO" },
  { label: "🖥️ /status vm", text: "/status vm" },
  { label: "🚀 /dashboard", text: "/dashboard" },
  { label: "📂 /episodes", text: "/episodes" },
];

const DEFAULT_EPISODES = [
  {
    id: "ep04",
    num: "04",
    title: "เรือเก็บกระทงตีสี่",
    en: "THE 4 AM KRATHONG BOAT",
    done: false,
    dash: "https://shc08032545.github.io/shortfilm-dashboard/ep04_krathong_boat.html",
    drive: "https://drive.google.com/drive/folders/1pZ8vGs36EDluAg4pZLfkBKjm6C6DZwGJ",
  },
  {
    id: "ep01",
    num: "01",
    title: "คืนสี่องศาหน้าเกต",
    en: "FOUR DEGREES AT THE GATE",
    done: true,
    dash: "https://shc08032545.github.io/shortfilm-dashboard/ep01_four_degrees.html",
    drive: "https://drive.google.com/drive/folders/1kSX8DFD3Og0D1QBZhGtn0zKQmBf_hWXE",
  },
  {
    id: "ep02",
    num: "02",
    title: "คืนเฝ้าลานข้าว",
    en: "NIGHT WATCH AT THE RICE YARD",
    done: true,
    dash: "https://shc08032545.github.io/shortfilm-dashboard/ep02_night_watch_rice.html",
    drive: "https://drive.google.com/drive/folders/1N869TWFx7qMWqWaisbccaOjmPb7moWEZ",
  },
  {
    id: "ep03",
    num: "03",
    title: "มือถือใต้เบาะ",
    en: "THE PHONE UNDER THE SEAT",
    done: true,
    dash: "https://shc08032545.github.io/shortfilm-dashboard/ep03_phone_under_seat.html",
    drive: "https://drive.google.com/drive/folders/1cZlbcO_zwxX9bGkf-qrqifssHdWdY6h9",
  },
];

const PINNED_PRIVATE_REPOS = [
  {
    name: "thai-shortfilm-studio",
    private: true,
    desc: "Thai AI Short-Film Drama Production Pack Generator (15 scenes × 10s)",
    url: "https://github.com/shc08032545/thai-shortfilm-studio",
  },
  {
    name: "agy-telegram-bridge",
    private: true,
    desc: "Zero-dependency Telegram Bot Bridge for Antigravity CLI (agy)",
    url: "https://github.com/shc08032545/agy-telegram-bridge",
  },
];

function loadState() {
  try {
    const raw = JSON.parse(localStorage.getItem(STORE_KEY) || "{}");
    return {
      theme: raw.theme || "dark",
      history: Array.isArray(raw.history) ? raw.history : [],
      epDone: raw.epDone || {},
      tgUser: raw.tgUser || "TermuxAgyclibot",
      tgToken: raw.tgToken || "",
      tgChatId: raw.tgChatId || "",
    };
  } catch {
    return { theme: "dark", history: [], epDone: {}, tgUser: "TermuxAgyclibot", tgToken: "", tgChatId: "" };
  }
}

let state = loadState();
const saveState = () => {
  try {
    localStorage.setItem(STORE_KEY, JSON.stringify(state));
  } catch {}
};

const esc = (s) =>
  String(s ?? "").replace(/[&<>"]/g, (m) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[m]));

function toast(msg) {
  const el = document.getElementById("toast");
  el.textContent = msg;
  el.classList.add("show");
  clearTimeout(el._tid);
  el._tid = setTimeout(() => el.classList.remove("show"), 2000);
}

async function copyText(text) {
  try {
    await navigator.clipboard.writeText(text);
    return true;
  } catch {
    const ta = document.createElement("textarea");
    ta.value = text;
    document.body.appendChild(ta);
    ta.select();
    document.execCommand("copy");
    ta.remove();
    return true;
  }
}

function applyTheme() {
  const isLight = state.theme === "light";
  document.body.classList.toggle("light", isLight);
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute("content", isLight ? "#f7f4ee" : "#0e1116");
  const lbl = document.getElementById("theme-label");
  if (lbl) lbl.textContent = isLight ? "โหมดสว่าง (Parchment)" : "โหมดมืด (Obsidian)";
}

function switchView(name) {
  document.querySelectorAll(".view").forEach((v) => v.classList.toggle("active", v.id === `view-${name}`));
  document.querySelectorAll(".nav-btn").forEach((b) => b.classList.toggle("active", b.dataset.view === name));
}

function addHistory(text) {
  const clean = text.trim();
  if (!clean) return;
  const now = new Date().toLocaleTimeString("th-TH", { hour: "2-digit", minute: "2-digit" });
  state.history = [{ text: clean, time: now }, ...state.history.filter((x) => x.text !== clean)].slice(0, 8);
  saveState();
  renderHistory();
}

function renderTemplates() {
  const wrap = document.getElementById("template-chips");
  wrap.innerHTML = TEMPLATES.map(
    (t, i) => `<button class="chip" type="button" data-idx="${i}">${esc(t.label)}</button>`
  ).join("");
  wrap.querySelectorAll(".chip").forEach((btn) => {
    btn.onclick = () => {
      const inp = document.getElementById("prompt-input");
      inp.value = TEMPLATES[Number(btn.dataset.idx)].text;
      inp.focus();
    };
  });
}

function renderHistory() {
  const panel = document.getElementById("history-panel");
  if (!state.history.length) {
    panel.innerHTML = `<div class="row-sub">ยังไม่มีประวัติคำสั่ง — พิมพ์หรือเลือกแม่แบบด้านบนเพื่อเริ่มต้น</div>`;
    return;
  }
  panel.innerHTML = state.history
    .map(
      (h, i) => `
      <button class="history-item" type="button" data-i="${i}">
        <span class="history-text">${esc(h.text)}</span>
        <span class="history-time">${esc(h.time)}</span>
      </button>`
    )
    .join("");
  panel.querySelectorAll(".history-item").forEach((b) => {
    b.onclick = () => {
      document.getElementById("prompt-input").value = state.history[Number(b.dataset.i)].text;
      toast("ดึงคำสั่งลงช่องพิมพ์แล้ว");
    };
  });
}

function isEpDone(ep) {
  return typeof state.epDone[ep.id] === "boolean" ? state.epDone[ep.id] : ep.done;
}

function renderEpisodes() {
  const list = document.getElementById("episode-list");
  const doneCount = DEFAULT_EPISODES.filter(isEpDone).length;
  const pct = Math.round((doneCount / DEFAULT_EPISODES.length) * 100);
  document.getElementById("ep-progress-text").textContent = `ผลิตแล้ว ${doneCount} / ${DEFAULT_EPISODES.length} ตอน (${pct}%)`;
  document.getElementById("ep-progress-fill").style.width = `${pct}%`;

  const sorted = [...DEFAULT_EPISODES].sort((a, b) => Number(isEpDone(a)) - Number(isEpDone(b)));
  list.innerHTML = sorted
    .map((ep) => {
      const done = isEpDone(ep);
      return `
      <div class="row">
        <div class="row-main">
          <div class="row-title">EP ${ep.num} • ${esc(ep.title)}</div>
          <div class="row-sub">${esc(ep.en)}</div>
        </div>
        <div style="display:flex;align-items:center;gap:6px;flex-shrink:0">
          <button class="tag ${done ? "ok" : "todo"}" data-toggle-ep="${ep.id}" type="button" style="border:none;cursor:pointer">
            ${done ? "✓ ทำแล้ว" : "รอผลิต"}
          </button>
          <a class="btn sm" href="${ep.dash}" target="_blank" rel="noopener">เปิด ↗</a>
        </div>
      </div>`;
    })
    .join("");

  list.querySelectorAll("[data-toggle-ep]").forEach((btn) => {
    btn.onclick = () => {
      const id = btn.dataset.toggleEp;
      const ep = DEFAULT_EPISODES.find((x) => x.id === id);
      state.epDone[id] = !isEpDone(ep);
      saveState();
      renderEpisodes();
    };
  });
}

async function renderRepos() {
  const el = document.getElementById("repo-list");
  el.innerHTML = `<div class="row-sub">กำลังโหลดรายการ Repo ล่าสุด...</div>`;
  let pub = [];
  try {
    const r = await fetch("https://api.github.com/users/shc08032545/repos?sort=updated&per_page=8");
    if (r.ok) {
      const data = await r.json();
      pub = data.map((x) => ({
        name: x.name,
        private: false,
        desc: x.description || "GitHub repository",
        url: x.html_url,
      }));
    }
  } catch {}

  const merged = [...PINNED_PRIVATE_REPOS, ...pub.filter((p) => !PINNED_PRIVATE_REPOS.some((k) => k.name === p.name))];
  el.innerHTML = merged
    .map(
      (repo) => `
      <div class="row">
        <div class="row-main">
          <div class="row-title">${repo.private ? "🔒 " : ""}${esc(repo.name)}</div>
          <div class="row-sub">${esc(repo.desc)}</div>
        </div>
        <a class="btn sm" href="${repo.url}" target="_blank" rel="noopener">GitHub ↗</a>
      </div>`
    )
    .join("");
}

function syncTgLink() {
  const user = (state.tgUser || "TermuxAgyclibot").replace(/^@/, "");
  const link = document.getElementById("link-tg-bot");
  link.href = `https://t.me/${encodeURIComponent(user)}`;
  link.querySelector(".launch-meta").textContent = `@${user}`;
  const sub = document.getElementById("status-sub");
  sub.textContent = state.tgToken && state.tgChatId ? `Direct Telegram พร้อมส่ง • @${user}` : "Studio Companion • PWA";
}

async function sendDirectTelegram(text) {
  if (!state.tgToken || !state.tgChatId) {
    await copyText(text);
    const user = (state.tgUser || "TermuxAgyclibot").replace(/^@/, "");
    toast("คัดลอกแล้ว — กำลังเปิด Telegram");
    window.open(`https://t.me/${encodeURIComponent(user)}`, "_blank", "noopener");
    return;
  }
  try {
    const res = await fetch(`https://api.telegram.org/bot${encodeURIComponent(state.tgToken)}/sendMessage`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ chat_id: state.tgChatId, text }),
    });
    const data = await res.json();
    if (!data.ok) throw new Error(data.description || "Telegram API error");
    toast("ส่งข้อความเข้า Telegram แล้ว");
  } catch (err) {
    toast(`ส่งไม่สำเร็จ: ${err.message}`);
  }
}

// Event bindings
document.querySelectorAll(".nav-btn").forEach((b) => (b.onclick = () => switchView(b.dataset.view)));

const toggleTheme = () => {
  state.theme = state.theme === "light" ? "dark" : "light";
  saveState();
  applyTheme();
};
document.getElementById("btn-theme").onclick = toggleTheme;
document.getElementById("btn-theme-settings").onclick = toggleTheme;

document.getElementById("btn-clear-prompt").onclick = () => {
  document.getElementById("prompt-input").value = "";
  document.getElementById("prompt-input").focus();
};

document.getElementById("btn-clear-history").onclick = () => {
  state.history = [];
  saveState();
  renderHistory();
  toast("ล้างประวัติคำสั่งแล้ว");
};

document.getElementById("btn-copy-open").onclick = async () => {
  const text = document.getElementById("prompt-input").value.trim();
  if (text) {
    await copyText(text);
    addHistory(text);
    toast("คัดลอกคำสั่งแล้ว — เปิด Antigravity Web");
  }
  window.open("https://antigravity.google.com", "_blank", "noopener");
};

document.getElementById("btn-send-tg").onclick = async () => {
  const text = document.getElementById("prompt-input").value.trim();
  if (!text) {
    toast("กรุณาพิมพ์คำสั่งก่อนส่ง");
    return;
  }
  addHistory(text);
  await sendDirectTelegram(text);
};

document.querySelectorAll("[data-quick]").forEach((btn) => {
  btn.onclick = () => {
    document.getElementById("prompt-input").value = btn.dataset.quick;
    switchView("home");
    toast("ใส่คำสั่งใน Prompt Pad แล้ว");
  };
});

document.getElementById("btn-refresh-gh").onclick = () => renderRepos();

// Settings
document.getElementById("inp-bot-user").value = state.tgUser;
document.getElementById("inp-bot-token").value = state.tgToken;
document.getElementById("inp-chat-id").value = state.tgChatId;

document.getElementById("btn-save-tg").onclick = () => {
  state.tgUser = document.getElementById("inp-bot-user").value.trim().replace(/^@/, "") || "TermuxAgyclibot";
  state.tgToken = document.getElementById("inp-bot-token").value.trim();
  state.tgChatId = document.getElementById("inp-chat-id").value.trim();
  saveState();
  syncTgLink();
  toast("บันทึกการตั้งค่าในเครื่องนี้แล้ว");
};

document.getElementById("btn-test-tg").onclick = () => sendDirectTelegram("ทดสอบการเชื่อมต่อจาก Antigravity Mobile Web App");

document.getElementById("btn-clear-tg").onclick = () => {
  state.tgToken = "";
  document.getElementById("inp-bot-token").value = "";
  saveState();
  syncTgLink();
  toast("ล้าง Bot Token ออกจากเครื่องแล้ว");
};

// PWA Install prompt
let deferredPrompt = null;
const btnTop = document.getElementById("btn-install-top");
const btnInstall = document.getElementById("btn-install");

window.addEventListener("beforeinstallprompt", (e) => {
  e.preventDefault();
  deferredPrompt = e;
  btnTop.style.display = "inline-flex";
});

async function triggerInstall() {
  if (!deferredPrompt) {
    toast("เปิดเมนูเบราว์เซอร์แล้วเลือก Add to Home Screen");
    return;
  }
  deferredPrompt.prompt();
  await deferredPrompt.userChoice;
  deferredPrompt = null;
  btnTop.style.display = "none";
}
btnTop.onclick = triggerInstall;
btnInstall.onclick = triggerInstall;

if ("serviceWorker" in navigator) {
  navigator.serviceWorker.register("./sw.js").catch(() => {});
}

applyTheme();
syncTgLink();
renderTemplates();
renderHistory();
renderEpisodes();
renderRepos();
