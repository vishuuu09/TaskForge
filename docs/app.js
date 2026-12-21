/** TaskForge dashboard frontend. Polls the backend for live stats and job history. */

const API = "http://localhost:8090";

let chart = null;

async function fetchJSON(path, opts = {}) {
  const res = await fetch(API + path, opts);
  if (!res.ok) throw new Error("HTTP " + res.status);
  return res.json();
}

async function loadStats() {
  try {
    const m = await fetchJSON("/jobs/metrics");
    const byAlgo = m.byAlgorithm || {};
    document.getElementById("stat-completed").textContent = byAlgo.fcfs || 0;
    document.getElementById("stat-queue").textContent = m.queueSize ?? 0;
    document.getElementById("stat-active").textContent = m.active ?? 0;
  } catch (e) {
    console.warn("stats", e);
  }
}

async function loadJobs() {
  try {
    const jobs = await fetchJSON("/jobs");
    const body = document.getElementById("jobs-body");
    body.innerHTML = "";
    (jobs || []).slice(0, 50).forEach(j => {
      const tr = document.createElement("tr");
      tr.innerHTML = `
        <td>${(j.jobId || "").slice(0, 8)}…</td>
        <td>${j.name}</td>
        <td>${j.algorithm}</td>
        <td><span class="status ${j.status}">${j.status}</span></td>
        <td>${j.waitingTimeMs}</td>
        <td>${j.turnaroundTimeMs}</td>
        <td>${j.status === "RUNNING" ? '<button onclick="cancelJob(\'' + j.jobId + '\')">Cancel</button>' : "—"}</td>
      `;
      body.appendChild(tr);
    });
  } catch (e) {
    console.warn("jobs", e);
  }
}

async function cancelJob(id) {
  try {
    await fetch(API + "/jobs/" + id, { method: "DELETE" });
    loadJobs();
  } catch (e) { console.warn("cancel", e); }
}

async function submitJob(e) {
  e.preventDefault();
  const form = e.target;
  const payload = {
    name: form.name.value,
    durationMs: Number(form.durationMs.value),
    priority: Number(form.priority.value),
    resource: form.resource.value || null
  };
  try {
    const res = await fetch(API + "/jobs", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    });
    const msg = document.getElementById("submit-msg");
    if (res.ok) {
      const d = await res.json();
      msg.textContent = "Submitted " + d.id.slice(0, 8) + "… (" + d.algorithm + ")";
      form.reset();
      form.durationMs.value = 500;
      form.priority.value = 3;
    } else {
      const d = await res.json();
      msg.textContent = "Error: " + (d.error || "unknown");
      msg.style.color = "#dc2626";
    }
  } catch (err) {
    document.getElementById("submit-msg").textContent = "Error: " + err.message;
  }
}

async function switchAlgo(algo) {
  try {
    const res = await fetch(API + "/jobs/schedulers/" + algo, { method: "POST" });
    const msg = document.getElementById("switch-msg");
    if (res.ok) {
      document.getElementById("chip-algo").textContent = algo;
      msg.textContent = "Switched to " + algo;
    } else {
      msg.textContent = "Failed to switch";
      msg.style.color = "#dc2626";
    }
  } catch (e) { console.warn("switch", e); }
}

function initChart() {
  const ctx = document.getElementById("algoChart").getContext("2d");
  chart = new Chart(ctx, {
    type: "bar",
    data: {
      labels: ["FCFS", "SJF", "Priority", "Round Robin"],
      datasets: [{
        label: "Avg wait (ms)",
        data: [0, 0, 0, 0],
        backgroundColor: ["#2563eb", "#16a34a", "#ca8a04", "#dc2626"]
      }]
    },
    options: {
      responsive: true,
      plugins: { title: { display: true, text: "Average waiting time by algorithm" } },
      scales: { y: { beginAtZero: true } }
    }
  });
}

function updateChart(waits) {
  if (!chart) return;
  chart.data.datasets[0].data = waits;
  chart.update();
}

async function loadChart() {
  try {
    const m = await fetchJSON("/jobs/metrics");
    // Per-algorithm average wait is not exposed by /metrics yet; show placeholder zeros.
    updateChart([0, 0, 0, 0]);
  } catch (e) { console.warn("chart", e); }
}

document.getElementById("job-form").addEventListener("submit", submitJob);
document.querySelectorAll("#scheduler-buttons button").forEach(b =>
  b.addEventListener("click", () => switchAlgo(b.dataset.algo))
);

initChart();
loadStats();
loadJobs();
loadChart();
setInterval(loadStats, 2000);
setInterval(loadJobs, 2000);
setInterval(loadChart, 5000);
