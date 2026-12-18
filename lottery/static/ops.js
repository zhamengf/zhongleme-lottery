(() => {
  const app = document.getElementById("ops-app");
  if (!app) return;

  const game = app.dataset.game;
  const $ = (id) => document.getElementById(id);
  const esc = (s) => String(s).replace(/[&<>]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;" }[c]));

  let page = 1;
  let total = 0;
  const size = 30;
  let editingIssue = null;

  function showMsg(text, kind) {
    $("ops-msg").innerHTML = text ? `<div class="flash ${kind}">${esc(text)}</div>` : "";
  }

  function balls(nums, cls) {
    return nums.map((n) => `<span class="ball ${cls}">${esc(n)}</span>`).join("");
  }

  async function load() {
    const q = $("ops-q").value.trim();
    const res = await fetch(`/api/ops/${game}/rows?q=${encodeURIComponent(q)}&page=${page}&size=${size}`);
    const data = await res.json();
    if (!res.ok) throw new Error(data.error || res.statusText);
    total = data.total;
    const pages = Math.max(1, Math.ceil(total / size));
    $("ops-page-stat").textContent = `${page}/${pages} · ${total}`;
    $("ops-prev").disabled = page <= 1;
    $("ops-next").disabled = page >= pages;
    $("ops-tbody").innerHTML = data.items.length
      ? data.items
          .map(
            (it) => `<tr data-issue="${esc(it.issue)}">
              <td>${esc(it.issue)}</td>
              <td>${esc(it.date)}</td>
              <td><div class="balls">${balls(it.main, "red")}</div></td>
              <td><div class="balls">${balls(it.special, "blue")}</div></td>
              <td class="ops-row-actions">
                <button type="button" class="btn ghost small-btn" data-edit="${esc(it.issue)}">改</button>
                <button type="button" class="btn ghost small-btn danger-btn" data-del="${esc(it.issue)}">删</button>
              </td>
            </tr>`
          )
          .join("")
      : `<tr><td colspan="5" class="muted">无记录</td></tr>`;

    window.__opsItems = Object.fromEntries(data.items.map((it) => [it.issue, it]));
  }

  function openEditor(item) {
    editingIssue = item ? item.issue : null;
    $("ops-editor").hidden = false;
    $("ops-editor-title").textContent = item ? `编辑 ${item.issue}` : "新增";
    $("ops-issue").value = item ? item.issue : "";
    $("ops-issue").readOnly = !!item;
    $("ops-date").value = item ? item.date : "";
    $("ops-main").value = item ? item.main.join(" ") : "";
    $("ops-special").value = item ? item.special.join(" ") : "";
  }

  function closeEditor() {
    editingIssue = null;
    $("ops-editor").hidden = true;
  }

  $("ops-search").addEventListener("click", () => {
    page = 1;
    load().catch((e) => showMsg(e.message, "error"));
  });
  $("ops-q").addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      page = 1;
      load().catch((err) => showMsg(err.message, "error"));
    }
  });
  $("ops-prev").addEventListener("click", () => {
    if (page > 1) {
      page -= 1;
      load().catch((e) => showMsg(e.message, "error"));
    }
  });
  $("ops-next").addEventListener("click", () => {
    page += 1;
    load().catch((e) => showMsg(e.message, "error"));
  });
  $("ops-add").addEventListener("click", () => openEditor(null));
  $("ops-cancel").addEventListener("click", closeEditor);

  $("ops-tbody").addEventListener("click", async (e) => {
    const edit = e.target.closest("[data-edit]");
    const del = e.target.closest("[data-del]");
    if (edit) {
      const it = window.__opsItems?.[edit.dataset.edit];
      if (it) openEditor(it);
      return;
    }
    if (!del) return;
    const issue = del.dataset.del;
    if (!confirm(`删除期号 ${issue}？`)) return;
    try {
      const res = await fetch(`/api/ops/${game}/row/${encodeURIComponent(issue)}`, { method: "DELETE" });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || res.statusText);
      showMsg(`已删除 ${issue}`, "ok");
      closeEditor();
      await load();
    } catch (err) {
      showMsg(err.message, "error");
    }
  });

  $("ops-save").addEventListener("click", async () => {
    try {
      const res = await fetch(`/api/ops/${game}/upsert`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          issue: $("ops-issue").value.trim(),
          date: $("ops-date").value.trim(),
          main: $("ops-main").value.trim(),
          special: $("ops-special").value.trim(),
        }),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || res.statusText);
      showMsg(data.created ? "已新增" : "已保存", "ok");
      closeEditor();
      page = 1;
      await load();
    } catch (err) {
      showMsg(err.message, "error");
    }
  });

  $("ops-sync").addEventListener("click", async () => {
    const btn = $("ops-sync");
    btn.disabled = true;
    showMsg("正在网络更新…", "ok");
    try {
      const res = await fetch(`/api/ops/${game}/sync`, { method: "POST" });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || res.statusText);
      showMsg(data.message || "同步完成", "ok");
      page = 1;
      await load();
    } catch (err) {
      showMsg(err.message, "error");
    } finally {
      btn.disabled = false;
    }
  });

  let llmProviders = [];

  function applyProviderUi(providerId, { fillUrl = false, fillModel = false } = {}) {
    const p = llmProviders.find((x) => x.id === providerId);
    const list = $("llm-model-list");
    list.innerHTML = "";
    (p?.models || []).forEach((m) => {
      const opt = document.createElement("option");
      opt.value = m;
      list.appendChild(opt);
    });
    $("llm-hint").textContent = p?.hint || "";
    $("llm-api-key").placeholder = p?.need_key === false ? "Ollama 可留空" : "保存后显示脱敏";
    if (fillUrl && p?.base_url) $("llm-base-url").value = p.base_url;
    if (fillModel && p?.default_model) $("llm-model").value = p.default_model;
  }

  async function loadLlm() {
    const res = await fetch("/api/ops/llm");
    const data = await res.json();
    if (!res.ok) throw new Error(data.error || res.statusText);
    llmProviders = data.providers || [];
    $("llm-provider").value = data.provider || "deepseek";
    applyProviderUi(data.provider || "deepseek");
    $("llm-base-url").value = data.base_url || "";
    $("llm-model").value = data.model || "";
    $("llm-temperature").value = data.temperature ?? 0.4;
    $("llm-api-key").value = "";
    if (data.api_key_masked) $("llm-api-key").placeholder = data.api_key_masked;
    const st = $("llm-status");
    if (data.configured) {
      st.textContent = "已配置";
      st.className = "status-pill ok";
    } else {
      st.textContent = "未配置";
      st.className = "status-pill";
    }
  }

  function llmBody() {
    const body = {
      provider: $("llm-provider").value,
      base_url: $("llm-base-url").value.trim(),
      model: $("llm-model").value.trim(),
      temperature: $("llm-temperature").value,
    };
    const key = $("llm-api-key").value.trim();
    if (key) body.api_key = key;
    return body;
  }

  $("llm-provider").addEventListener("change", () => {
    applyProviderUi($("llm-provider").value, { fillUrl: true, fillModel: true });
  });

  $("llm-save").addEventListener("click", async () => {
    try {
      const res = await fetch("/api/ops/llm", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(llmBody()),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || res.statusText);
      showMsg("大模型配置已保存", "ok");
      await loadLlm();
    } catch (err) {
      showMsg(err.message, "error");
    }
  });

  $("llm-test").addEventListener("click", async () => {
    const btn = $("llm-test");
    btn.disabled = true;
    showMsg("正在测试连接…", "ok");
    try {
      const saveRes = await fetch("/api/ops/llm", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(llmBody()),
      });
      const saveData = await saveRes.json();
      if (!saveRes.ok) throw new Error(saveData.error || saveRes.statusText);
      const res = await fetch("/api/ops/llm/test", { method: "POST" });
      const data = await res.json();
      if (!res.ok || data.ok === false) throw new Error(data.error || res.statusText);
      showMsg(`连接成功 · ${data.provider || ""} · ${data.model}`, "ok");
      await loadLlm();
    } catch (err) {
      showMsg(err.message, "error");
    } finally {
      btn.disabled = false;
    }
  });

  load().catch((e) => showMsg(e.message, "error"));
  loadLlm().catch((e) => showMsg(e.message, "error"));
})();
