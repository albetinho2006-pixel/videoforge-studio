(() => {
  const $ = (id) => document.getElementById(id);
  const video = $("videoPreview"), fileInput = $("fileInput");
  let objectUrl = null, zoom = 100, toastTimer = null;
  function notify(message) {
    const el = $("toast"); el.textContent = message; el.classList.add("show");
    clearTimeout(toastTimer); toastTimer = setTimeout(() => el.classList.remove("show"), 2400);
  }
  function time(value) {
    if (!Number.isFinite(value)) return "00:00.00";
    const m = Math.floor(value / 60), s = value % 60;
    return `${String(m).padStart(2,"0")}:${s.toFixed(2).padStart(5,"0")}`;
  }
  function importVideo() { fileInput.click(); }
  $("importMain").addEventListener("click", importVideo);
  document.querySelector('[data-tool="media"]').addEventListener("click", importVideo);
  $("mediaTab").addEventListener("click", importVideo);
  fileInput.addEventListener("change", () => {
    const file = fileInput.files && fileInput.files[0];
    if (!file) return;
    if (!file.type.startsWith("video/")) return notify("Escolhe um ficheiro de vídeo válido.");
    if (objectUrl) URL.revokeObjectURL(objectUrl);
    objectUrl = URL.createObjectURL(file);
    video.src = objectUrl; video.hidden = false; $("emptyPreview").hidden = true;
    $("previewStatus").textContent = "Clip carregado";
    $("fileName").textContent = file.name;
    $("inspectorEmpty").hidden = true; $("clipProperties").hidden = false;
    $("projectName").textContent = file.name.replace(/\.[^.]+$/, "").slice(0, 38) || "Novo projeto";
    video.onloadedmetadata = () => {
      $("totalTime").textContent = time(video.duration);
      $("fileDuration").textContent = time(video.duration);
      $("timelineDuration").textContent = `Duração: ${time(video.duration)}`;
      $("timelineHint").textContent = " · 1 clip carregado";
      $("videoTrack").innerHTML = `<div class="clip-block" title="${escapeHtml(file.name)}">${escapeHtml(file.name)}<small>VÍDEO · ${time(video.duration)}</small></div>`;
      $("seekBar").max = Math.max(1, Math.round(video.duration * 100));
      notify("Vídeo importado localmente.");
    };
    video.onerror = () => notify("Não foi possível abrir este formato de vídeo.");
  });
  function escapeHtml(s) { return s.replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c])); }
  video.addEventListener("timeupdate", () => {
    $("currentTime").textContent = time(video.currentTime);
    $("seekBar").value = Math.round(video.currentTime * 100);
  });
  $("seekBar").addEventListener("input", e => { if (video.duration) video.currentTime = Number(e.target.value) / 100; });
  $("speedSelect").addEventListener("change", e => { video.playbackRate = Number(e.target.value); notify(`Velocidade: ${e.target.value}×`); });
  $("volumeControl").addEventListener("input", e => video.volume = Number(e.target.value) / 100);
  $("removeClip").addEventListener("click", () => {
    video.pause(); video.removeAttribute("src"); video.load();
    video.hidden = true; $("emptyPreview").hidden = false;
    $("inspectorEmpty").hidden = false; $("clipProperties").hidden = true;
    $("previewStatus").textContent = "Nenhum ficheiro"; $("videoTrack").innerHTML = '<div class="track-placeholder">A faixa de vídeo aparecerá aqui</div>';
    $("timelineHint").textContent = " · Importa media para começar"; fileInput.value = "";
    if (objectUrl) URL.revokeObjectURL(objectUrl); objectUrl = null; notify("Clip removido.");
  });
  $("themeToggle").addEventListener("click", () => {
    const next = document.body.dataset.theme === "dark" ? "light" : "dark";
    document.body.dataset.theme = next; $("themeToggle").textContent = next === "dark" ? "☼" : "☾";
    document.querySelector('meta[name="theme-color"]').content = next === "dark" ? "#10131c" : "#f1f3f8";
  });
  $("saveProject").addEventListener("click", () => notify("Guardar projeto será ativado no módulo de projetos."));
  $("exportBtn").addEventListener("click", () => notify("Exportação será ligada ao motor local na próxima fase."));
  $("zoomIn").addEventListener("click", () => { zoom = Math.min(300, zoom + 25); $("zoomLabel").textContent = `${zoom}%`; });
  $("zoomOut").addEventListener("click", () => { zoom = Math.max(50, zoom - 25); $("zoomLabel").textContent = `${zoom}%`; });
  document.querySelectorAll("[data-tool]").forEach(btn => {
    if (btn.dataset.tool === "media") return;
    btn.addEventListener("click", () => notify(`Ferramenta ${btn.querySelector("span").textContent} será implementada no módulo correspondente.`));
  });
})();
