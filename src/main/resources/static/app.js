const $ = (id) => document.getElementById(id);
const esc = (s) => String(s ?? "").replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);
const dur = (s) => (s == null ? "–" : s >= 60 ? `${Math.floor(s / 60)}m ${s % 60}s` : `${s}s`);
const mins = (m) => (m == null ? "–" : m >= 60 ? `${(m / 60).toFixed(1)}h` : `${Math.round(m)}m`);
const GRADE = { A: "var(--ok)", B: "var(--ok)", C: "var(--warn)", D: "var(--bad)", F: "var(--bad)" };
const api = (p, o) => fetch(p, o).then((r) => (r.ok ? r.json() : Promise.reject(new Error(r.status))));

function spark(trend) {
  const max = Math.max(1, ...trend.map((d) => d.success + d.failure));
  return `<div class="spark">${trend.map((d) => {
    const h = ((d.success + d.failure) / max) * 30 + 2;
    const c = d.failure === 0 ? (d.success ? "var(--ok)" : "var(--line)") : d.success === 0 ? "var(--bad)" : "var(--warn)";
    return `<div title="${d.day}: ${d.success} ok, ${d.failure} failed" style="height:${h}px;background:${c}"></div>`;
  }).join("")}</div>`;
}

async function load() {
  try {
    const [s, wf, fails, alerts, cfg] = await Promise.all([api("api/summary"), api("api/workflows"), api("api/failures"), api("api/alerts"), api("api/config")]);
    $("src").textContent = `source: ${cfg.source} · ${cfg.repos.length} repos`;
    $("rate").textContent = Math.round(s.successRate * 1000) / 10 + "%";
    $("p50").textContent = dur(s.medianDurationSeconds);
    $("mttr").textContent = mins(s.mttrMinutes);
    $("flaky").textContent = s.flakyCommits;
    $("red").textContent = s.red;
    $("runs").textContent = s.runs;
    $("last").textContent = s.lastSync ? "last sync " + new Date(s.lastSync).toLocaleTimeString() : "";
    $("wf").innerHTML = wf.map((w) => `<tr>
      <td><span class="grade" style="background:${GRADE[w.grade]}">${w.grade}</span></td>
      <td><b>${esc(w.workflow)}</b><br><small>${esc(w.repo)}</small></td>
      <td class="r">${Math.round(w.successRate * 100)}%<br><small>${w.failures}/${w.runs} failed</small></td>
      <td class="r">${dur(w.p50Seconds)} / ${dur(w.p95Seconds)}</td><td class="r">${mins(w.mttrMinutes)}</td><td class="r">${w.flakyCommits}</td>
      <td>${w.redSince ? `<span class="chip bad">red ${mins((Date.now() - new Date(w.redSince)) / 60000)}</span>` : '<span class="chip ok">green</span>'}</td>
      <td>${spark(w.trend)}</td></tr>`).join("") || '<tr><td colspan="8" class="empty">No runs yet. Click "Sync now".</td></tr>';
    $("fails").innerHTML = fails.map((f) => `<tr><td>${new Date(f.createdAt).toLocaleString()}</td><td>${esc(f.repo)}</td><td>${esc(f.workflow)}</td>
      <td><code>${esc(f.branch)}</code></td><td>${f.url ? `<a href="${esc(f.url)}" target="_blank" rel="noopener">open</a>` : ""}</td></tr>`).join("")
      || '<tr><td class="empty">No failures in the last 7 days.</td></tr>';
    $("alerts").innerHTML = alerts.map((a) => `<p><span class="chip bad">${new Date(a.createdAt).toLocaleString()}</span> ${esc(a.message)} <small>(${esc(a.delivery)})</small></p>`).join("")
      || '<p class="empty">No alerts.</p>';
    $("err").textContent = "";
  } catch (e) { $("err").textContent = e.message; }
}
$("sync").onclick = () => api("api/sync", { method: "POST" }).then((r) => { if (r.errors.length) $("err").textContent = r.errors.join("; "); load(); });
load();
setInterval(load, 60000);
