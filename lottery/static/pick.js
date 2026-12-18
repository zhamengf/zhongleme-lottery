(() => {
  const app = document.getElementById("pick-app");
  if (!app) return;

  const game = app.dataset.game;
  const zones = {
    main: { max: +app.dataset.mainMax, need: +app.dataset.mainCount, fixed: new Set(), excluded: new Set() },
    special: { max: +app.dataset.specialMax, need: +app.dataset.specialCount, fixed: new Set(), excluded: new Set() },
  };
  let mode = "fixed";
  let lastTickets = [];
  let selected = [];
  let selectedSeq = 0;

  const $ = (id) => document.getElementById(id);
  const esc = (s) => String(s).replace(/[&<>]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;" }[c]));

  function pad(n) {
    return String(n).padStart(2, "0");
  }

  function ticketKey(t) {
    return `${t.main.join("-")}|${t.special.join("-")}`;
  }

  function selectedKeys() {
    return new Set(selected.map((t) => t.key));
  }

  function renderZone(name) {
    const z = zones[name];
    const grid = $(`grid-${name}`);
    grid.innerHTML = "";
    for (let n = 1; n <= z.max; n++) {
      const b = document.createElement("button");
      b.type = "button";
      b.className = "num-btn";
      b.textContent = pad(n);
      b.dataset.n = n;
      b.setAttribute("aria-label", `${pad(n)}`);
      grid.appendChild(b);
    }
    grid.addEventListener("click", (e) => {
      const btn = e.target.closest(".num-btn");
      if (!btn) return;
      toggle(name, +btn.dataset.n);
    });
    paint(name);
  }

  function toggle(name, n) {
    const z = zones[name];
    const set = z[mode];
    const other = z[mode === "fixed" ? "excluded" : "fixed"];
    if (set.has(n)) {
      set.delete(n);
    } else {
      if (mode === "fixed" && z.fixed.size >= z.need) return;
      other.delete(n);
      set.add(n);
    }
    paint(name);
  }

  function paint(name) {
    const z = zones[name];
    $(`grid-${name}`).querySelectorAll(".num-btn").forEach((b) => {
      const n = +b.dataset.n;
      b.classList.toggle("fixed", z.fixed.has(n));
      b.classList.toggle("excluded", z.excluded.has(n));
    });
    const parts = [];
    if (z.fixed.size) parts.push(`固定 ${z.fixed.size}/${z.need}`);
    if (z.excluded.size) parts.push(`排除 ${z.excluded.size}`);
    $(`stat-${name}`).textContent = parts.join(" · ");
  }

  function bindSeg(id, onPick) {
    const seg = $(id);
    seg.addEventListener("click", (e) => {
      const btn = e.target.closest("button");
      if (!btn) return;
      seg.querySelectorAll("button").forEach((b) => b.classList.remove("active"));
      btn.classList.add("active");
      onPick(btn);
    });
  }

  function segValue(id) {
    const a = $(id).querySelector("button.active");
    return a ? a.dataset.v : "";
  }

  bindSeg("mode-seg", (b) => (mode = b.dataset.mode));
  bindSeg("seg-consecutive", () => {});
  bindSeg("seg-strategy", () => {});

  $("btn-balance").addEventListener("click", () => {
    const root = $("pick-app");
    const fill = (id, key) => {
      $(id).value = root.dataset[key];
    };
    fill("odd_min", "oddMin");
    fill("odd_max", "oddMax");
    fill("big_min", "bigMin");
    fill("big_max", "bigMax");
    fill("sum_min", "sumMin");
    fill("sum_max", "sumMax");
    fill("repeat_min", "repeatMin");
    fill("repeat_max", "repeatMax");
  });

  $("btn-clear").addEventListener("click", () => {
    for (const name of ["main", "special"]) {
      zones[name].fixed.clear();
      zones[name].excluded.clear();
      paint(name);
    }
  });

  function val(id) {
    const v = $(id).value;
    return v === "" ? null : v;
  }

  function payload(mode) {
    return {
      mode,
      count: val("p-count"),
      loops: val("p-loops"),
      main_fixed: [...zones.main.fixed],
      main_excluded: [...zones.main.excluded],
      special_fixed: [...zones.special.fixed],
      special_excluded: [...zones.special.excluded],
      odd_min: val("odd_min"), odd_max: val("odd_max"),
      big_min: val("big_min"), big_max: val("big_max"),
      sum_min: val("sum_min"), sum_max: val("sum_max"),
      repeat_min: val("repeat_min"), repeat_max: val("repeat_max"),
      consecutive: segValue("seg-consecutive"),
      strategy: segValue("seg-strategy"),
      window: $("p-window").value,
      avoid_history: $("p-avoid").checked,
    };
  }

  const MODE_LABEL = {
    free: "自由随机",
    rules: "分析规则",
    ai: "内置算法",
    llm: "AI选号",
  };

  function showMsg(text, kind) {
    $("pick-msg").innerHTML = text ? `<div class="flash ${kind}">${esc(text)}</div>` : "";
  }

  function ballsHtml(t) {
    const conf = t.confidence != null
      ? `<span class="ticket-conf" title="预测置信度">${Number(t.confidence).toFixed(1)}</span>`
      : "";
    const algo = t.algo_name ? `<span class="ticket-algo">${esc(t.algo_name)}</span>` : "";
    const reason = t.reason ? `<span class="ticket-reason" title="${esc(t.reason)}">${esc(t.reason)}</span>` : "";
    return `<div class="balls">
      ${t.main.map((n) => `<span class="ball red">${n}</span>`).join("")}
      <span class="ticket-sep"></span>
      ${t.special.map((n) => `<span class="ball blue">${n}</span>`).join("")}
    </div>
    <div class="ticket-meta">和 ${t.sum} · 奇 ${t.odd} · 大 ${t.big}${algo}${conf}${reason}</div>`;
  }

  function renderTickets() {
    const keys = selectedKeys();
    $("ticket-list").innerHTML = lastTickets.length
      ? lastTickets
          .map((t, i) => {
            const key = ticketKey(t);
            const inSel = keys.has(key);
            return `<li class="ticket ${inSel ? "in-selected" : ""}" data-i="${i}">
              ${ballsHtml(t)}
              <button type="button" class="btn ghost small-btn ticket-action" data-add="${i}" ${inSel ? "disabled" : ""}>
                ${inSel ? "已选" : "加入"}
              </button>
            </li>`;
          })
          .join("")
      : `<li class="ticket empty">暂无结果</li>`;
    $("btn-add-all").disabled = !lastTickets.length || lastTickets.every((t) => keys.has(ticketKey(t)));
  }

  function renderSelected() {
    $("selected-list").innerHTML = selected.length
      ? selected
          .map(
            (t) => `<li class="ticket" data-id="${t.id}">
              ${ballsHtml(t)}
              <button type="button" class="ticket-del" data-del="${t.id}" aria-label="删除" title="删除">×</button>
            </li>`
          )
          .join("")
      : `<li class="ticket empty">从本次结果加入</li>`;
    $("selected-stat").textContent = selected.length ? `${selected.length} 注` : "";
    $("btn-copy").disabled = !selected.length;
    $("btn-clear-selected").disabled = !selected.length;
  }

  function addTicket(t) {
    const key = ticketKey(t);
    if (selected.some((s) => s.key === key)) return false;
    selected.push({
      id: ++selectedSeq,
      key,
      main: t.main.slice(),
      special: t.special.slice(),
      sum: t.sum,
      odd: t.odd,
      big: t.big,
      confidence: t.confidence,
      algo_name: t.algo_name,
      reason: t.reason,
    });
    return true;
  }

  function syncSelectedUi() {
    renderSelected();
    renderTickets();
  }

  $("ticket-list").addEventListener("click", (e) => {
    const btn = e.target.closest("[data-add]");
    if (!btn) return;
    const t = lastTickets[+btn.dataset.add];
    if (!t) return;
    if (addTicket(t)) syncSelectedUi();
  });

  $("btn-add-all").addEventListener("click", () => {
    let n = 0;
    for (const t of lastTickets) if (addTicket(t)) n += 1;
    if (n) syncSelectedUi();
  });

  $("selected-list").addEventListener("click", (e) => {
    const btn = e.target.closest("[data-del]");
    if (!btn) return;
    const id = +btn.dataset.del;
    selected = selected.filter((t) => t.id !== id);
    syncSelectedUi();
  });

  $("btn-clear-selected").addEventListener("click", () => {
    selected = [];
    syncSelectedUi();
  });

  async function runPick(mode) {
    const buttons = [$("btn-free"), $("btn-rules"), $("btn-ai"), $("btn-llm")].filter(Boolean);
    buttons.forEach((b) => { b.disabled = true; });
    showMsg("", "");
    try {
      const url = mode === "llm" ? `/api/pick/${game}/llm` : `/api/pick/${game}`;
      const body = payload(mode);
      if (mode === "llm") delete body.loops;
      const res = await fetch(url, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(body),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || res.statusText);
      lastTickets = data.tickets;
      const title = data.loops
        ? `${MODE_LABEL[mode] || mode} · 循环 ${data.loops} 次`
        : (MODE_LABEL[mode] || mode);
      $("result-stat").textContent = `${title} · ${data.generated}/${data.requested} 注`;
      renderTickets();
      const warns = (data.warnings || []).slice();
      if (data.summary) warns.push(data.summary);
      if (warns.length) showMsg(warns.join("；"), data.warnings?.length ? "error" : "ok");
      else showMsg("", "");
    } catch (err) {
      lastTickets = [];
      $("result-stat").textContent = "";
      renderTickets();
      showMsg(err.message, "error");
    } finally {
      buttons.forEach((b) => { b.disabled = false; });
    }
  }

  $("btn-free").addEventListener("click", () => runPick("free"));
  $("btn-rules").addEventListener("click", () => runPick("rules"));
  $("btn-ai").addEventListener("click", () => runPick("ai"));
  $("btn-llm").addEventListener("click", () => runPick("llm"));

  $("btn-copy").addEventListener("click", async () => {
    const text = selected
      .map((t) => `${t.main.join(" ")} + ${t.special.join(" ")}`)
      .join("\n");
    try {
      await navigator.clipboard.writeText(text);
    } catch (_) {
      showMsg("复制失败，请手动选择", "error");
    }
  });

  renderZone("main");
  renderZone("special");
  renderTickets();
  renderSelected();
})();
