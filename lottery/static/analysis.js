(() => {
  const root = document.getElementById("analysis-root");
  const explainPanel = document.getElementById("explain-panel");
  if (!root) return;

  let game = root.dataset.game;
  let moduleId = root.dataset.module;
  let windowId = root.dataset.window;
  const charts = [];

  function destroyCharts() {
    while (charts.length) {
      const c = charts.pop();
      try {
        c.destroy();
      } catch (_) {}
    }
  }

  function setUrl() {
    const url = new URL(window.location.href);
    url.searchParams.set("module", moduleId);
    url.searchParams.set("window", windowId);
    history.replaceState({}, "", url);
  }

  function esc(s) {
    return String(s ?? "")
      .replaceAll("&", "&amp;")
      .replaceAll("<", "&lt;")
      .replaceAll(">", "&gt;");
  }

  function gridClass(n) {
    if (n <= 1) return "cols-1";
    if (n === 2) return "cols-2";
    if (n === 3) return "cols-3";
    return "cols-4";
  }

  function renderExplain(data) {
    if (!explainPanel) return;
    const explain = data.explain || {};
    const blocks = [
      ["做什么", explain.summary],
      ["为什么分析", explain.why],
      ["通常怎么用", explain.how],
      ["怎么读图", explain.read],
      ["实用提示", explain.tip],
      ["注意", explain.caveat],
    ].filter(([, text]) => text);

    explainPanel.innerHTML = `
      <div class="group-label">说明</div>
      <div class="explain-body">
        <h3>${esc(data.module_title)}</h3>
        ${blocks
          .map(
            ([label, text]) => `
          <div class="block">
            <span class="label">${esc(label)}</span>
            <p>${esc(text)}</p>
          </div>`
          )
          .join("")}
      </div>
    `;
  }

  function renderTrend(trend) {
    if (!trend || !(trend.rows || []).length) return "";
    const groups = trend.groups || [];
    const groupHead = groups
      .map(
        (g) =>
          `<th class="trend-group ${esc(g.kind)}" colspan="${g.columns.length}">${esc(g.title)}</th>`
      )
      .join("");
    const colHead = groups
      .map((g) =>
        g.columns
          .map((c, i) => {
            const edge = g.kind === "main" && i === g.columns.length - 1 ? " edge" : "";
            return `<th class="${esc(g.kind)}${edge}">${esc(c)}</th>`;
          })
          .join("")
      )
      .join("");
    const body = trend.rows
      .map((row) => {
        let i = 0;
        const cells = groups
          .map((g) =>
            g.columns
              .map((_, col) => {
                const cell = row.cells[i++] || {};
                const edge = g.kind === "main" && col === g.columns.length - 1 ? " edge" : "";
                if (cell.h) {
                  return `<td class="${esc(g.kind)}${edge}"><span class="trend-hit ${esc(g.kind)}">${esc(cell.t)}</span></td>`;
                }
                return `<td class="${esc(g.kind)}${edge}"><span class="trend-miss">${esc(cell.t)}</span></td>`;
              })
              .join("")
          )
          .join("");
        return `<tr><th class="issue">${esc(row.issue)}</th>${cells}</tr>`;
      })
      .join("");
    return `
      <div class="card trend-card">
        <div class="card-head"><h3>${esc(trend.title)}</h3>${zoomButton()}</div>
        <div class="trend-scroll">
          <div class="trend-sheet">
          <table class="trend-table">
            <thead>
              <tr><th class="issue" rowspan="2">期号</th>${groupHead}</tr>
              <tr>${colHead}</tr>
            </thead>
            <tbody>${body}</tbody>
          </table>
          <svg class="trend-lines" aria-hidden="true"></svg>
          </div>
        </div>
      </div>`;
  }

  let trendObserver = null;

  function drawTrendLines() {
    const sheet = document.querySelector(".trend-sheet");
    const table = document.querySelector(".trend-table");
    const svg = document.querySelector(".trend-lines");
    if (!sheet || !table || !svg) return;
    const head = table.querySelector("thead");
    const headRow = table.querySelector("thead tr");
    if (headRow) table.style.setProperty("--trend-head-1", `${headRow.getBoundingClientRect().height}px`);
    const top = head ? head.offsetHeight : 0;
    const width = table.offsetWidth;
    const height = Math.max(0, table.offsetHeight - top);
    svg.setAttribute("width", String(width));
    svg.setAttribute("height", String(height));
    svg.style.top = `${top}px`;
    const origin = sheet.getBoundingClientRect();
    const center = (el) => {
      const r = el.getBoundingClientRect();
      return [r.left + r.width / 2 - origin.left, r.top + r.height / 2 - origin.top - top];
    };
    const trim = (a, b, pad) => {
      const dx = b[0] - a[0];
      const dy = b[1] - a[1];
      const len = Math.hypot(dx, dy) || 1;
      if (len <= pad * 2 + 0.5) return null;
      const ux = dx / len;
      const uy = dy / len;
      return [a[0] + ux * pad, a[1] + uy * pad, b[0] - ux * pad, b[1] - uy * pad];
    };
    const rows = [...table.querySelectorAll("tbody tr")];
    const colors = { main: "#EC5B56", special: "#255A41" };
    const lines = [];
    for (const kind of ["main", "special"]) {
      const series = rows.map((tr) => [...tr.querySelectorAll(`.trend-hit.${kind}`)].map(center));
      for (let i = 0; i < series.length - 1; i += 1) {
        const n = Math.min(series[i].length, series[i + 1].length);
        for (let k = 0; k < n; k += 1) {
          const seg = trim(series[i][k], series[i + 1][k], 10);
          if (!seg) continue;
          lines.push(
            `<line x1="${seg[0].toFixed(1)}" y1="${seg[1].toFixed(1)}" x2="${seg[2].toFixed(1)}" y2="${seg[3].toFixed(1)}" stroke="${colors[kind]}" stroke-width="1.25" stroke-linecap="round" opacity="0.8"/>`
          );
        }
      }
    }
    svg.innerHTML = lines.join("");
  }

  const ZOOM_ICON =
    '<svg viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path fill="currentColor" d="M4 9V4h5v2H6v3H4zm10-5h5v5h-2V6h-3V4zM4 15h2v3h3v2H4v-5zm13 3v-3h2v5h-5v-2h3z"/></svg>';
  const CLOSE_ICON =
    '<svg viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path fill="currentColor" d="M6.4 5 12 10.6 17.6 5 19 6.4 13.4 12 19 17.6 17.6 19 12 13.4 6.4 19 5 17.6 10.6 12 5 6.4z"/></svg>';

  function zoomButton() {
    return `<button type="button" class="zoom-btn" aria-label="全屏">${ZOOM_ICON}</button>`;
  }

  let fsCard = null;
  let fsBackdrop = null;
  let fsHome = null;

  function resizeCardChart(card) {
    if (!card) return;
    const canvas = card.querySelector("canvas");
    const chart = canvas && charts.find((c) => c.canvas === canvas);
    if (!chart) return;
    requestAnimationFrame(() => requestAnimationFrame(() => chart.resize()));
  }

  function closeFullscreen() {
    if (!fsCard && !fsBackdrop) return;
    const card = fsCard;
    if (card) {
      card.classList.remove("is-fs");
      if (fsHome && fsHome.parent) fsHome.parent.insertBefore(card, fsHome.next);
      fitTrendWidth();
      const btn = card.querySelector(".zoom-btn");
      if (btn) {
        btn.setAttribute("aria-label", "全屏");
        btn.innerHTML = ZOOM_ICON;
      }
    }
    fsCard = null;
    fsHome = null;
    if (fsBackdrop) {
      fsBackdrop.remove();
      fsBackdrop = null;
    }
    document.body.classList.remove("fs-open");
    resizeCardChart(card);
    if (card && card.classList.contains("trend-card")) requestAnimationFrame(() => drawTrendLines());
  }

  function openFullscreen(card) {
    closeFullscreen();
    fsHome = { parent: card.parentNode, next: card.nextSibling };
    document.body.appendChild(card);
    fsCard = card;
    card.classList.add("is-fs");
    const btn = card.querySelector(".zoom-btn");
    if (btn) {
      btn.setAttribute("aria-label", "退出全屏");
      btn.innerHTML = CLOSE_ICON;
    }
    fsBackdrop = document.createElement("button");
    fsBackdrop.type = "button";
    fsBackdrop.className = "fs-backdrop";
    fsBackdrop.setAttribute("aria-label", "退出全屏");
    fsBackdrop.addEventListener("click", closeFullscreen);
    document.body.appendChild(fsBackdrop);
    document.body.classList.add("fs-open");
    resizeCardChart(card);
    if (card.classList.contains("trend-card")) requestAnimationFrame(() => drawTrendLines());
  }

  function bindZoom() {
    root.querySelectorAll(".zoom-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const card = btn.closest(".chart-card, .trend-card");
        if (!card) return;
        if (card.classList.contains("is-fs")) closeFullscreen();
        else openFullscreen(card);
      });
    });
  }

  function fitTrendWidth() {
    const table = document.querySelector(".trend-table");
    if (!table) return;
    const card = table.closest(".trend-card");
    if (!card || !card.classList.contains("is-fs")) {
      table.style.removeProperty("--trend-cell");
      return;
    }
    const scroll = card.querySelector(".trend-scroll");
    const cols = table.querySelectorAll("thead tr:nth-child(2) th").length;
    const issue = table.querySelector("thead th.issue");
    if (!scroll || !cols || !issue) return;
    const issueW = issue.getBoundingClientRect().width;
    const apply = () => {
      const cell = Math.max(22, (scroll.clientWidth - issueW) / cols);
      table.style.setProperty("--trend-cell", `${cell}px`);
    };
    apply();
    apply();
  }

  function bindTrendLines() {
    if (trendObserver) {
      trendObserver.disconnect();
      trendObserver = null;
    }
    const sheet = document.querySelector(".trend-sheet");
    if (!sheet) return;
    const watch = () => {
      fitTrendWidth();
      drawTrendLines();
    };
    watch();
    trendObserver = new ResizeObserver(watch);
    const scroll = sheet.closest(".trend-scroll");
    trendObserver.observe(scroll || sheet);
  }

  function render(data) {
    closeFullscreen();
    destroyCharts();
    renderExplain(data);

    const chartList = data.charts || [];
    const tableList = data.tables || [];
    const chartsHtml = chartList
      .map(
        (c) => `
        <div class="card chart-card">
          <div class="card-head"><h3>${esc(c.title)}</h3>${zoomButton()}</div>
          <div class="chart-box"><canvas id="c-${esc(c.id)}"></canvas></div>
        </div>`
      )
      .join("");
    const tablesHtml = tableList
      .map((t) => {
        const head = (t.columns || []).map((h) => `<th>${esc(h)}</th>`).join("");
        const body = (t.rows || [])
          .map((r) => `<tr>${r.map((cell) => `<td>${esc(cell)}</td>`).join("")}</tr>`)
          .join("");
        return `
          <div class="card table-card">
            <div class="card-head"><h2>${esc(t.title)}</h2></div>
            <div class="table-scroll">
              <table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table>
            </div>
          </div>`;
      })
      .join("");
    const insights = (data.insights || []).filter(Boolean);

    const trendHtml = renderTrend(data.trend);
    root.innerHTML = `
      ${trendHtml}
      <div class="chart-grid ${gridClass(chartList.length)}">${
        chartsHtml || (trendHtml ? "" : '<div class="card muted">本模块无图表</div>')
      }</div>
      <div class="table-grid ${gridClass(tableList.length)}">${tablesHtml}</div>
      ${
        insights.length
          ? `<div class="insights"><ul>${insights.map((x) => `<li>${esc(x)}</li>`).join("")}</ul></div>`
          : ""
      }
    `;

    for (const spec of chartList) {
      const canvas = document.getElementById(`c-${spec.id}`);
      if (!canvas || !spec.chart || !window.Chart) continue;
      const cfg = spec.chart;
      const chart = new Chart(canvas, {
        type: cfg.type || "bar",
        data: {
          labels: cfg.labels || [],
          datasets: (cfg.datasets || []).map((ds) => ({
            ...ds,
            borderWidth: cfg.type === "line" ? 2 : 0,
            pointRadius: cfg.type === "line" ? 2 : 0,
          })),
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          plugins: {
            legend: { display: (cfg.datasets || []).length > 1 },
          },
          scales: {
            x: { ticks: { autoSkip: true, maxTicksLimit: 24, maxRotation: 0 } },
            y: { beginAtZero: true },
          },
        },
      });
      charts.push(chart);
    }
    bindTrendLines();
    bindZoom();
  }

  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") closeFullscreen();
  });

  async function load(force = false) {
    root.innerHTML = `<div class="loading">加载中…</div>`;
    if (explainPanel) {
      explainPanel.innerHTML = `<div class="group-label">说明</div><div class="explain-body muted">加载中…</div>`;
    }
    setUrl();
    const qs = new URLSearchParams({ module: moduleId, window: windowId });
    if (force) qs.set("force", "1");
    try {
      const res = await fetch(`/api/analysis/${game}?${qs.toString()}`);
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || res.statusText);
      render(data);
    } catch (err) {
      root.innerHTML = `<div class="error-box">加载失败：${esc(err.message)}</div>`;
    }
  }

  const seg = document.getElementById("window-seg");
  if (seg) {
    seg.querySelectorAll("button[data-window]").forEach((btn) => {
      btn.addEventListener("click", () => {
        windowId = btn.dataset.window;
        seg.querySelectorAll("button").forEach((b) => b.classList.remove("active"));
        btn.classList.add("active");
        document.querySelectorAll(".side-menu a[data-module]").forEach((a) => {
          const u = new URL(a.href, window.location.origin);
          u.searchParams.set("window", windowId);
          a.href = u.pathname + u.search;
        });
        load(false);
      });
    });
  }

  const refreshBtn = document.getElementById("btn-refresh");
  if (refreshBtn) refreshBtn.addEventListener("click", () => load(true));

  const menu = document.querySelector(".side-menu");
  if (menu) {
    menu.addEventListener("click", (e) => {
      const a = e.target.closest("a[data-module]");
      if (!a) return;
      e.preventDefault();
      const keep = menu.scrollTop;
      const next = a.dataset.module;
      if (next && next !== moduleId) {
        moduleId = next;
        menu.querySelectorAll("a[data-module]").forEach((x) => x.classList.toggle("active", x === a));
        load(false);
      }
      const restore = () => {
        menu.scrollTop = keep;
      };
      restore();
      requestAnimationFrame(restore);
    });
  }

  load(false);
})();
