(() => {
  const $ = (id) => document.getElementById(id);
  const video = $("videoPreview"), fileInput = $("fileInput");
  let objectUrl = null, zoom = 100, toastTimer = null, autosaveTimer = null, projectId = null;
  let trimStart = 0, trimEnd = 0, splitPoints = [], waitingForReward = false, exportBusy = false, exportSpeed = 1, overlayText = "";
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
  function makeProjectId() { return "vf_" + Date.now().toString(36) + "_" + Math.random().toString(36).slice(2,8); }
  function persistProject(showMessage = false) {
    if (!video.duration || !Number.isFinite(video.duration)) return false;
    if (!projectId) projectId = makeProjectId();
    const project = { id: projectId, projectName: $("projectName").textContent || "Projeto sem título",
      fileName: $("fileName").textContent || "video", duration: video.duration,
      trimStart: trimStart, trimEnd: trimEnd, splitPoints: splitPoints.slice(),
      speed: exportSpeed, volume: video.volume, overlayText };
    try {
      if (window.VideoForgeProjects && typeof window.VideoForgeProjects.saveProject === "function") {
        const saved = window.VideoForgeProjects.saveProject(JSON.stringify(project));
        if (showMessage) { notify(saved ? "Projeto guardado neste dispositivo." : "Não foi possível guardar o projeto."); if(saved) renderProjectLibrary(); }
        return saved;
      }
      const all = JSON.parse(localStorage.getItem("videoforge-projects") || "{}");
      all[projectId] = {...project, videoUri: video.src, updatedAt: Date.now()};
      localStorage.setItem("videoforge-projects", JSON.stringify(all));
      localStorage.setItem("videoforge-active-project", projectId);
      if (showMessage) { notify("Projeto guardado neste navegador."); renderProjectLibrary(); }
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
  $("mediaTab").addEventListener("click", openProjectLibrary);
  fileInput.addEventListener("change", () => {
    const file = fileInput.files && fileInput.files[0];
    if (!file) return;
    if (!file.type.startsWith("video/")) return notify("Escolhe um ficheiro de vídeo válido.");
    if (!projectId) projectId = makeProjectId();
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
  function updateTextOverlay() {
    const preview = $("textOverlayPreview");
    preview.textContent = overlayText;
    preview.hidden = !overlayText;
    $("overlayTextInput").value = overlayText;
    const track = $("textTrack");
    track.innerHTML = overlayText ? '<div class="text-clip-block">'+escapeHtml(overlayText)+'</div>' : '<div class="track-placeholder">Faixa de texto</div>';
  }
  $("applyOverlayText").addEventListener("click", () => {
    overlayText = $("overlayTextInput").value.trim().slice(0,120);
    updateTextOverlay(); scheduleAutosave();
    notify(overlayText ? "Texto aplicado à pré-visualização e exportação." : "Texto removido.");
  });
  $("clearOverlayText").addEventListener("click", () => {
    overlayText = ""; updateTextOverlay(); scheduleAutosave(); notify("Texto removido.");
  });
  $("overlayTextInput").addEventListener("keydown", e => {
    if (e.key === "Enter") $("applyOverlayText").click();
  });

  $("removeClip").addEventListener("click", () => {
    video.pause(); video.removeAttribute("src"); video.load();
    video.hidden = true; $("emptyPreview").hidden = false;
    $("inspectorEmpty").hidden = false; $("clipProperties").hidden = true;
    $("previewStatus").textContent = "Nenhum ficheiro"; $("videoTrack").innerHTML = '<div class="track-placeholder">A faixa de vídeo aparecerá aqui</div>';
    $("timelineHint").textContent = " · Importa media para começar"; $("timelineDuration").textContent = "Duração: 00:00";
    fileInput.value = ""; trimStart = 0; trimEnd = 0; splitPoints = [];
    if (objectUrl) URL.revokeObjectURL(objectUrl); objectUrl = null;
    if (projectId && window.VideoForgeProjects && typeof window.VideoForgeProjects.deleteProject === "function") window.VideoForgeProjects.deleteProject(projectId);
    else if (projectId) { const all = JSON.parse(localStorage.getItem("videoforge-projects") || "{}"); delete all[projectId]; localStorage.setItem("videoforge-projects", JSON.stringify(all)); }
    projectId = null;
    if (window.VideoForgeProjects && typeof window.VideoForgeProjects.clearCurrentVideo === "function") window.VideoForgeProjects.clearCurrentVideo();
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
    window.VideoForgeNative.exportVideo(JSON.stringify(segments), withWatermark, exportSpeed, overlayText);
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
  function applySavedProject(saved) {
    if (!saved || !saved.videoUri) return false;
    projectId = saved.id || null;
    overlayText = typeof saved.overlayText === "string" ? saved.overlayText.slice(0,120) : "";
    updateTextOverlay();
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
      notify("Projeto aberto com sucesso.");
    };
    video.onerror = () => { notify("O vídeo original já não está disponível. Importa-o novamente para continuar."); video.hidden = true; $("emptyPreview").hidden = false; $("previewStatus").textContent = "Vídeo indisponível"; };
    video.load();
    return true;
  }
  function getProjectList() {
    try {
      if (window.VideoForgeProjects && typeof window.VideoForgeProjects.listProjects === "function")
        return JSON.parse(window.VideoForgeProjects.listProjects() || "[]");
      return Object.values(JSON.parse(localStorage.getItem("videoforge-projects") || "{}"));
    } catch (error) { return []; }
  }
  function renderProjectLibrary() {
    const list = $("projectList"), projects = getProjectList();
    if (!projects.length) { list.innerHTML = '<div class="project-empty">Ainda não existem projetos guardados. Cria um projeto e importa um vídeo para começar.</div>'; return; }
    list.innerHTML = projects.map(p => {
      const date = p.updatedAt ? new Date(Number(p.updatedAt)).toLocaleString() : "Data desconhecida";
      return '<article class="project-card"><div class="project-card-main"><b>'+escapeHtml(p.projectName || "Projeto sem título")+'</b><span>'+escapeHtml(p.fileName || "Vídeo")+'</span><small>Atualizado: '+escapeHtml(date)+'</small></div><div class="project-card-actions"><button class="outline-btn" data-open-project="'+escapeHtml(p.id)+'">Abrir</button><button class="mini-btn" data-rename-project="'+escapeHtml(p.id)+'" aria-label="Renomear projeto">✎</button><button class="mini-btn" data-delete-project="'+escapeHtml(p.id)+'" aria-label="Eliminar projeto">×</button></div></article>';
    }).join("");
    list.querySelectorAll("[data-open-project]").forEach(button => button.addEventListener("click", () => {
      const id = button.dataset.openProject;
      try {
        const raw = window.VideoForgeProjects ? window.VideoForgeProjects.loadProject(id) : JSON.stringify(getProjectList().find(p => p.id === id));
        if (!raw) return notify("Não foi possível abrir o projeto.");
        const saved = JSON.parse(raw);
        if (applySavedProject(saved)) { $("libraryDialog").hidden = true; }
      } catch (error) { notify("O projeto não pôde ser aberto."); }
    }));
    list.querySelectorAll("[data-rename-project]").forEach(button => button.addEventListener("click", () => {
      const id = button.dataset.renameProject;
      const item = getProjectList().find(p => p.id === id);
      const name = window.prompt("Novo nome do projeto:", item ? item.projectName : "");
      if (name === null) return;
      const cleanName = name.trim();
      if (!cleanName || cleanName.length > 80) return notify("O nome deve ter entre 1 e 80 caracteres.");
      let renamed = false;
      if (window.VideoForgeProjects && window.VideoForgeProjects.renameProject) renamed = window.VideoForgeProjects.renameProject(id, cleanName);
      else {
        const all = JSON.parse(localStorage.getItem("videoforge-projects") || "{}");
        if (all[id]) { all[id].projectName = cleanName; all[id].updatedAt = Date.now(); localStorage.setItem("videoforge-projects", JSON.stringify(all)); renamed = true; }
      }
      if (renamed) { if (id === projectId) $("projectName").textContent = cleanName; renderProjectLibrary(); notify("Projeto renomeado."); }
      else notify("Não foi possível renomear o projeto.");
    }));
    list.querySelectorAll("[data-delete-project]").forEach(button => button.addEventListener("click", () => {
      const id = button.dataset.deleteProject;
      if (id === projectId) { video.pause(); video.removeAttribute("src"); video.load(); video.hidden = true; $("emptyPreview").hidden = false; $("inspectorEmpty").hidden = false; $("clipProperties").hidden = true; projectId = null; if(window.VideoForgeProjects) window.VideoForgeProjects.clearCurrentVideo(); }
      if (window.VideoForgeProjects) window.VideoForgeProjects.deleteProject(id);
      else { const all = JSON.parse(localStorage.getItem("videoforge-projects") || "{}"); delete all[id]; localStorage.setItem("videoforge-projects", JSON.stringify(all)); }
      renderProjectLibrary(); notify("Projeto eliminado.");
    }));
  }
  function openProjectLibrary() { renderProjectLibrary(); $("libraryDialog").hidden = false; }
  $("closeLibrary").addEventListener("click", () => { $("libraryDialog").hidden = true; });
  $("newProject").addEventListener("click", () => {
    video.pause(); video.removeAttribute("src"); video.load(); video.hidden = true; $("emptyPreview").hidden = false;
    $("inspectorEmpty").hidden = false; $("clipProperties").hidden = true;
    $("previewStatus").textContent = "Novo projeto"; $("projectName").textContent = "Projeto sem título";
    $("fileName").textContent = "—"; $("fileInput").value = "";
    if (objectUrl) URL.revokeObjectURL(objectUrl); objectUrl = null;
    trimStart = 0; trimEnd = 0; splitPoints = []; overlayText = ""; updateTextOverlay(); exportSpeed = 1; projectId = null; overlayText = ""; updateTextOverlay();
    if (window.VideoForgeProjects) window.VideoForgeProjects.clearCurrentVideo();
    $("videoTrack").innerHTML = '<div class="track-placeholder">A faixa de vídeo aparecerá aqui</div>';
    $("timelineHint").textContent = " · Importa media para começar"; $("timelineDuration").textContent = "Duração: 00:00";
    $("libraryDialog").hidden = true; notify("Novo projeto criado. Importa um vídeo para começar.");
  });
  function restoreSavedProject() {
    const projects = getProjectList();
    if (projects.length) {
      const latest = projects[0];
      const raw = window.VideoForgeProjects ? window.VideoForgeProjects.loadProject(latest.id) : JSON.stringify(latest);
      try { if (raw) applySavedProject(JSON.parse(raw)); } catch (error) { notify("Não foi possível recuperar o último projeto."); }
    }
  }
  restoreSavedProject();
  document.querySelectorAll("[data-tool]").forEach(btn => {
    if (btn.dataset.tool === "media") return;
    btn.addEventListener("click", () => notify(`Ferramenta ${btn.querySelector("span").textContent} será implementada no módulo correspondente.`));
  });
})();