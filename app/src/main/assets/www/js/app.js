(() => {
  const $ = (id) => document.getElementById(id);
  const video = $("videoPreview"), fileInput = $("fileInput");
  let objectUrl = null, zoom = 100, toastTimer = null, autosaveTimer = null;
  let trimStart = 0, trimEnd = 0, splitPoints = [], waitingForReward = false, exportBusy = false, exportSpeed = 1;
  function notify(message) {
    const el = $("toast"); el.textContent = message; el.classList.add("show");
    clearTimeout(toastTimer); toastTimer = setTimeout(() => el.classList.remove("show"), 2400);
  }
  function time(value) {
    if (!Number.isFinite(value)) return "00:00.00";
    const m = Math.floor(value / 60), s = value % 60;
    return `${String(m).padStart(2,"0")}:${s.toFixed(2).padStart(5,"0")}`;
  }
  function escapeHtml(s) { return s.replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c])); }
  function persistProject(showMessage = false) {
    if (!video.duration || !Number.isFinite(video.duration)) return false;
    const project = { projectName: $("projectName").textContent || "Projeto sem título",
      fileName: $("fileName").textContent || "video", duration: video.duration,
      trimStart: trimStart, trimEnd: trimEnd, splitPoints: splitPoints.slice(),
      speed: exportSpeed, volume: video.volume };
    try {
      if (window.VideoForgeProjects && typeof window.VideoForgeProjects.saveProject === "function") {
        const saved = window.VideoForgeProjects.saveProject(JSON.stringify(project));
        if (showMessage) notify(saved ? "Projeto guardado neste dispositivo." : "Não foi possível guardar o projeto.");
        return saved;
      }
      localStorage.setItem("videoforge-project", JSON.stringify(project));
      if (showMessage) notify("Projeto guardado neste navegador.");
      return true;
    } catch (error) { if (showMessage) notify("Não foi possível guardar o projeto."); return false; }
  }
  function scheduleAutosave() { clearTimeout(autosaveTimer); autosaveTimer = setTimeout(() => persistProject(false), 500); }
  function updateEditUI() {
    $("trimStartValue").textContent = time(trimStart);
    $("trimEndValue").textContent = time(trimEnd);
    const points = splitPoints.filter(p => p > trimStart && p < trimEnd).sort((a,b)=>a-b);
    $("splitList").textContent = points.length ? "Divisões: " + points.map(time).join(" · ") : "Sem divisões";
    const bounds = [trimStart, ...points, trimEnd];
    const duration = Math.max(0.001, trimEnd - trimStart);
    $("videoTrack").innerHTML = bounds.slice(0,-1).map((start,i) => {
      const width = Math.max(3, ((bounds[i+1]-start)/duration)*100);
      return `<div class="clip-block" style="width:${width}%;min-width:0" title="Segmento ${i+1}">${i===0?"CLIP":"SEGMENTO "+(i+1)}<small>${time(start)} – ${time(bounds[i+1])}</small></div>`;
    }).join("");
    $("timelineHint").textContent = ` · ${points.length+1} segmento(s)`;
    $("timelineDuration").textContent = "Duração editada: " + time(duration);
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
      trimStart = 0; trimEnd = video.duration; splitPoints = [];
      $("totalTime").textContent = time(video.duration);
      $("fileDuration").textContent = time(video.duration);
      $("seekBar").max = Math.max(1, Math.round(video.duration * 100));
      updateEditUI();
      scheduleAutosave();
      notify("Vídeo importado. Já podes marcar cortes e divisões.");
    };
    video.onerror = () => notify("Não foi possível abrir este formato de vídeo.");
  });
  video.addEventListener("timeupdate", () => {
    $("currentTime").textContent = time(video.currentTime);
    $("seekBar").value = Math.round(video.currentTime * 100);
    if (trimEnd > trimStart && video.currentTime >= trimEnd) {
      video.pause();
      video.currentTime = trimEnd;
    }
  });
  video.addEventListener("play", () => {
    if (video.currentTime < trimStart || video.currentTime >= trimEnd) video.currentTime = trimStart;
  });
  $("seekBar").addEventListener("input", e => {
    if (video.duration) video.currentTime = Math.min(trimEnd, Math.max(trimStart, Number(e.target.value) / 100));
  });
  $("setTrimStart").addEventListener("click", () => {
    if (!video.duration) return;
    if (video.currentTime >= trimEnd) return notify("O início tem de ficar antes do fim.");
    trimStart = video.currentTime;
    splitPoints = splitPoints.filter(p => p > trimStart && p < trimEnd);
    updateEditUI(); scheduleAutosave(); notify("Início do corte atualizado.");
  });
  $("setTrimEnd").addEventListener("click", () => {
    if (!video.duration) return;
    if (video.currentTime <= trimStart) return notify("O fim tem de ficar depois do início.");
    trimEnd = video.currentTime;
    splitPoints = splitPoints.filter(p => p > trimStart && p < trimEnd);
    updateEditUI(); scheduleAutosave(); notify("Fim do corte atualizado.");
  });
  $("splitClip").addEventListener("click", () => {
    if (!video.duration) return;
    const p = video.currentTime;
    if (p <= trimStart || p >= trimEnd) return notify("Coloca o cursor dentro do intervalo editado.");
    if (splitPoints.some(x => Math.abs(x-p)<0.05)) return notify("Já existe uma divisão neste ponto.");
    splitPoints.push(p); updateEditUI(); scheduleAutosave(); notify("Divisão adicionada à timeline.");
  });
  $("speedSelect").addEventListener("change", e => { exportSpeed = Number(e.target.value); video.playbackRate = exportSpeed; scheduleAutosave(); notify(`Velocidade: ${e.target.value}×`); });
  $("volumeControl").addEventListener("input", e => { video.volume = Number(e.target.value) / 100; scheduleAutosave(); });
  $("removeClip").addEventListener("click", () => {
    video.pause(); video.removeAttribute("src"); video.load();
    video.hidden = true; $("emptyPreview").hidden = false;
    $("inspectorEmpty").hidden = false; $("clipProperties").hidden = true;
    $("previewStatus").textContent = "Nenhum ficheiro"; $("videoTrack").innerHTML = '<div class="track-placeholder">A faixa de vídeo aparecerá aqui</div>';
    $("timelineHint").textContent = " · Importa media para começar"; $("timelineDuration").textContent = "Duração: 00:00";
    fileInput.value = ""; trimStart = 0; trimEnd = 0; splitPoints = [];
    if (objectUrl) URL.revokeObjectURL(objectUrl); objectUrl = null;
    if (window.VideoForgeProjects && typeof window.VideoForgeProjects.clearProject === "function") window.VideoForgeProjects.clearProject();
    else localStorage.removeItem("videoforge-project");
    notify("Clip removido e projeto limpo.");
  });
  $("themeToggle").addEventListener("click", () => {
    const next = document.body.dataset.theme === "dark" ? "light" : "dark";
    document.body.dataset.theme = next; $("themeToggle").textContent = next === "dark" ? "☼" : "☾";
    document.querySelector('meta[name="theme-color"]').content = next === "dark" ? "#10131c" : "#f1f3f8";
  });
  $("saveProject").addEventListener("click", () => { if (!video.duration) return notify("Importa um vídeo antes de guardar o projeto."); persistProject(true); });
  const exportDialog = $("exportDialog");
  function openExportDialog() {
    if (exportBusy) return notify("A exportação já está em curso.");
    if (!video.duration || !Number.isFinite(video.duration)) return notify("Importa um vídeo antes de exportar.");
    exportDialog.hidden = false;
  }
  function startNativeExport(withWatermark) {
    exportBusy = true;
    if (!window.VideoForgeNative || typeof window.VideoForgeNative.exportVideo !== "function") {
      exportBusy = false;
      return notify("A exportação nativa só está disponível na aplicação Android.");
    }
    $("exportNote").textContent = "Escolhe onde guardar o MP4. O processamento acontece neste dispositivo.";
    const points = splitPoints.filter(p => p > trimStart && p < trimEnd).sort((a,b) => a-b);
    const bounds = [trimStart, ...points, trimEnd];
    const segments = bounds.slice(0, -1).map((start, i) => ({ start, end: bounds[i + 1] }));
    window.VideoForgeNative.exportVideo(JSON.stringify(segments), withWatermark, exportSpeed);
  }
  $("exportBtn").addEventListener("click", openExportDialog);
  $("closeExport").addEventListener("click", () => { exportDialog.hidden = true; });
  $("exportWithWatermark").addEventListener("click", () => {
    exportDialog.hidden = true;
    startNativeExport(true);
  });
  $("exportWithoutWatermark").addEventListener("click", () => {
    if (!window.VideoForgeAds || typeof window.VideoForgeAds.requestNoWatermarkReward !== "function") {
      return notify("O anúncio recompensado não está disponível nesta versão.");
    }
    waitingForReward = true;
    exportBusy = true;
    $("exportNote").textContent = "A aguardar a confirmação do anúncio recompensado…";
    exportDialog.hidden = true;
    window.VideoForgeAds.requestNoWatermarkReward();
  });
  window.VideoForgeAdsResult = (earned) => {
    if (!waitingForReward) return;
    waitingForReward = false;
    if (earned === true) {
      notify("Recompensa confirmada. A preparar exportação sem marca de água.");
      startNativeExport(false);
    } else {
      exportBusy = false;
      notify("Anúncio não concluído ou recompensa indisponível. Podes exportar com marca de água gratuitamente.");
    }
  };
  window.VideoForgeExportResult = (success, message) => {
    exportBusy = false;
    notify(message || (success ? "Exportação concluída." : "A exportação falhou."));
  };
  $("zoomIn").addEventListener("click", () => { zoom = Math.min(300, zoom + 25); $("zoomLabel").textContent = `${zoom}%`; });
  $("zoomOut").addEventListener("click", () => { zoom = Math.max(50, zoom - 25); $("zoomLabel").textContent = `${zoom}%`; });
  function restoreSavedProject() {
    let saved = null;
    try {
      const raw = window.VideoForgeProjects && typeof window.VideoForgeProjects.loadProject === "function"
        ? window.VideoForgeProjects.loadProject() : localStorage.getItem("videoforge-project");
      if (raw) saved = JSON.parse(raw);
    } catch (error) { saved = null; }
    if (!saved || !saved.videoUri) return;
    video.src = saved.videoUri; video.hidden = false; $("emptyPreview").hidden = true;
    $("inspectorEmpty").hidden = true; $("clipProperties").hidden = false;
    $("previewStatus").textContent = "Projeto recuperado";
    $("fileName").textContent = saved.fileName || "Vídeo guardado";
    $("projectName").textContent = saved.projectName || "Projeto recuperado";
    video.onloadedmetadata = () => {
      trimStart = Math.max(0, Math.min(Number(saved.trimStart) || 0, video.duration));
      trimEnd = Math.max(trimStart, Math.min(Number(saved.trimEnd) || video.duration, video.duration));
      if (trimEnd <= trimStart) { trimStart = 0; trimEnd = video.duration; }
      splitPoints = Array.isArray(saved.splitPoints) ? saved.splitPoints.map(Number).filter(p => Number.isFinite(p) && p > trimStart && p < trimEnd) : [];
      exportSpeed = Number(saved.speed) || 1;
      if (![0.5, 0.75, 1, 1.25, 1.5, 2].includes(exportSpeed)) exportSpeed = 1;
      video.playbackRate = exportSpeed; $("speedSelect").value = String(exportSpeed);
      video.volume = Number.isFinite(Number(saved.volume)) ? Math.max(0, Math.min(1, Number(saved.volume))) : 1;
      $("volumeControl").value = Math.round(video.volume * 100);
      $("totalTime").textContent = time(video.duration); $("fileDuration").textContent = time(video.duration);
      $("seekBar").max = Math.max(1, Math.round(video.duration * 100)); updateEditUI();
      notify("Projeto anterior recuperado.");
    };
    video.onerror = () => { notify("O vídeo original já não está disponível. Importa-o novamente para continuar."); video.hidden = true; $("emptyPreview").hidden = false; $("previewStatus").textContent = "Vídeo indisponível"; };
    video.load();
  }
  restoreSavedProject();
  document.querySelectorAll("[data-tool]").forEach(btn => {
    if (btn.dataset.tool === "media") return;
    btn.addEventListener("click", () => notify(`Ferramenta ${btn.querySelector("span").textContent} será implementada no módulo correspondente.`));
  });
})();