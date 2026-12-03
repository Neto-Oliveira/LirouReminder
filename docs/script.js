document.documentElement.classList.add('js');

const root = document.documentElement;
const header = document.querySelector('[data-header]');
const menuButton = document.querySelector('[data-menu-button]');
const navigation = document.querySelector('[data-navigation]');
const menuIcon = document.querySelector('[data-menu-icon]');
const closeIcon = document.querySelector('[data-close-icon]');

function setMenu(open) {
  if (!menuButton || !navigation) return;

  menuButton.setAttribute('aria-expanded', String(open));
  menuButton.setAttribute('aria-label', open ? 'Fechar menu' : 'Abrir menu');
  navigation.classList.toggle('is-open', open);
  document.body.classList.toggle('menu-open', open);

  if (menuIcon) menuIcon.hidden = open;
  if (closeIcon) closeIcon.hidden = !open;
}

if (menuButton && navigation) {
  menuButton.addEventListener('click', () => {
    setMenu(menuButton.getAttribute('aria-expanded') !== 'true');
  });

  navigation.querySelectorAll('a').forEach((link) => {
    link.addEventListener('click', () => setMenu(false));
  });

  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape' && menuButton.getAttribute('aria-expanded') === 'true') {
      setMenu(false);
      menuButton.focus();
    }
  });

  document.addEventListener('click', (event) => {
    if (
      menuButton.getAttribute('aria-expanded') === 'true' &&
      header &&
      !header.contains(event.target)
    ) {
      setMenu(false);
    }
  });

  window.addEventListener('resize', () => {
    if (window.innerWidth > 820) setMenu(false);
  });
}

function updateHeader() {
  if (header) header.classList.toggle('is-scrolled', window.scrollY > 12);
}

updateHeader();
window.addEventListener('scroll', updateHeader, { passive: true });

/* Theme switching (header + footer synced) */
const themeToggles = document.querySelectorAll('[data-theme-toggle]');
const themeColor = document.querySelector('meta[name="theme-color"]');
const systemTheme = window.matchMedia('(prefers-color-scheme: dark)');

function getStoredTheme() {
  try {
    const value = localStorage.getItem('liroureminder:theme');
    return value === 'light' || value === 'dark' ? value : null;
  } catch {
    return null;
  }
}

function applyTheme(theme, savePreference = false) {
  const isDark = theme === 'dark';
  const actionLabel = isDark ? 'Ativar modo claro' : 'Ativar modo noturno';

  root.dataset.theme = isDark ? 'dark' : 'light';
  if (themeColor) themeColor.content = isDark ? '#13102b' : '#27187e';

  themeToggles.forEach((toggle) => {
    toggle.setAttribute('aria-pressed', String(isDark));
    toggle.setAttribute('aria-label', actionLabel);
    toggle.title = actionLabel;

    const moon = toggle.querySelector('[data-theme-moon]');
    const sun = toggle.querySelector('[data-theme-sun]');
    const text = toggle.querySelector('[data-theme-text]');

    if (moon) moon.hidden = isDark;
    if (sun) sun.hidden = !isDark;
    if (text) text.textContent = isDark ? 'Modo claro' : 'Modo noturno';
  });

  if (savePreference) {
    try {
      localStorage.setItem('liroureminder:theme', isDark ? 'dark' : 'light');
    } catch {
      // A preferência permanece ativa durante esta visita.
    }
  }
}

applyTheme(root.dataset.theme === 'dark' ? 'dark' : 'light');

themeToggles.forEach((toggle) => {
  toggle.addEventListener('click', () => {
    applyTheme(root.dataset.theme === 'dark' ? 'light' : 'dark', true);
  });
});

systemTheme.addEventListener('change', (event) => {
  if (!getStoredTheme()) applyTheme(event.matches ? 'dark' : 'light');
});

/* Interactive Stories-Style Phone Mockup (v0.5.0) */
function initPhoneStories() {
  const carousel = document.querySelector('[data-phone-carousel]');
  if (!carousel) return;

  const viewport = carousel.querySelector('[data-stories-viewport]');
  const track = carousel.querySelector('[data-stories-track]');
  const slides = Array.from(carousel.querySelectorAll('.app-slide'));
  const dock = carousel.querySelector('[data-stories-dock]');
  const tabs = Array.from(carousel.querySelectorAll('[data-stories-tab]'));
  const prevBtn = carousel.querySelector('[data-stories-prev]');
  const nextBtn = carousel.querySelector('[data-stories-next]');
  const counter = carousel.querySelector('[data-stories-counter]');
  const statusEl = carousel.querySelector('[data-stories-status]');

  if (!viewport || !track || slides.length === 0) return;

  let currentIndex = 0;
  let dockTimer = null;
  let pointerId = null;
  let startX = 0;
  let startY = 0;
  let deltaX = 0;
  let isHorizontalDrag = false;

  function revealDock() {
    if (!dock) return;
    dock.classList.add('is-visible');
    window.clearTimeout(dockTimer);
    dockTimer = window.setTimeout(() => {
      if (!dock.matches(':hover') && !dock.matches(':focus-within')) {
        dock.classList.remove('is-visible');
      }
    }, 1600);
  }

  function updateCarousel(index, announce = true) {
    currentIndex = Math.max(0, Math.min(slides.length - 1, index));
    viewport.scrollLeft = 0;
    track.style.transform = `translate3d(-${currentIndex * 100}%, 0, 0)`;

    slides.forEach((slide, idx) => {
      const isHidden = idx !== currentIndex;
      slide.inert = isHidden;
      slide.setAttribute('aria-hidden', String(isHidden));
    });

    tabs.forEach((tab, idx) => {
      const active = idx === currentIndex;
      tab.classList.toggle('is-active', active);
      tab.setAttribute('aria-selected', String(active));
      tab.tabIndex = active ? 0 : -1;
    });

    if (prevBtn) prevBtn.disabled = currentIndex === 0;
    if (nextBtn) nextBtn.disabled = currentIndex === slides.length - 1;
    if (counter) counter.textContent = `${currentIndex + 1} / ${slides.length}`;

    if (announce && statusEl) {
      const name = slides[currentIndex].dataset.slideName || '';
      statusEl.textContent = `Tela ${currentIndex + 1} de ${slides.length}: ${name}`;
    }

    revealDock();
  }

  if (prevBtn) {
    prevBtn.addEventListener('click', () => updateCarousel(currentIndex - 1));
  }
  if (nextBtn) {
    nextBtn.addEventListener('click', () => updateCarousel(currentIndex + 1));
  }

  tabs.forEach((tab) => {
    tab.addEventListener('click', () => {
      const target = Number(tab.dataset.storiesTab);
      if (Number.isInteger(target)) updateCarousel(target);
    });
  });

  function handleKeyNav(event) {
    const focusInDock = Boolean(dock && dock.contains(document.activeElement));
    let targetIndex = null;

    if (event.key === 'ArrowRight') {
      targetIndex = currentIndex + 1;
    } else if (event.key === 'ArrowLeft') {
      targetIndex = currentIndex - 1;
    } else if (event.key === 'Home') {
      targetIndex = 0;
    } else if (event.key === 'End') {
      targetIndex = slides.length - 1;
    }

    if (targetIndex === null) return;
    event.preventDefault();
    updateCarousel(targetIndex);
    if (focusInDock && tabs[currentIndex]) {
      tabs[currentIndex].focus();
    }
  }

  viewport.addEventListener('keydown', handleKeyNav);
  if (dock) {
    dock.addEventListener('keydown', handleKeyNav);
    dock.addEventListener('mouseleave', revealDock);
    dock.addEventListener('focusout', revealDock);
  }

  /* Pointer/touch horizontal drag without blocking vertical scroll or inner controls */
  viewport.addEventListener('pointerdown', (event) => {
    if (event.button !== 0 && event.pointerType === 'mouse') return;
    if (event.target.closest('button, input, label, a')) {
      revealDock();
      return;
    }

    pointerId = event.pointerId;
    startX = event.clientX;
    startY = event.clientY;
    deltaX = 0;
    isHorizontalDrag = false;
    revealDock();
  });

  viewport.addEventListener('pointermove', (event) => {
    if (pointerId === null || event.pointerId !== pointerId) return;

    const dx = event.clientX - startX;
    const dy = event.clientY - startY;

    if (!isHorizontalDrag) {
      if (Math.abs(dy) > 12 && Math.abs(dy) > Math.abs(dx)) {
        pointerId = null;
        return;
      }
      if (Math.abs(dx) > 8) {
        isHorizontalDrag = true;
        viewport.classList.add('is-dragging');
        if (viewport.setPointerCapture) {
          try {
            viewport.setPointerCapture(pointerId);
          } catch {
            // Ignore capture errors on unsupported targets.
          }
        }
      } else {
        return;
      }
    }

    deltaX = dx;
    const width = viewport.clientWidth || 320;
    const atStart = currentIndex === 0 && dx > 0;
    const atEnd = currentIndex === slides.length - 1 && dx < 0;
    const dampenedDx = atStart || atEnd ? dx * 0.28 : dx;
    const percentOffset = (dampenedDx / width) * 100;
    track.style.transform = `translate3d(${-currentIndex * 100 + percentOffset}%, 0, 0)`;
  });

  function finishDrag(event) {
    if (pointerId === null || event.pointerId !== pointerId) return;

    const width = viewport.clientWidth || 320;
    const threshold = Math.min(64, width * 0.18);

    viewport.classList.remove('is-dragging');
    pointerId = null;

    if (isHorizontalDrag) {
      if (deltaX <= -threshold && currentIndex < slides.length - 1) {
        updateCarousel(currentIndex + 1);
      } else if (deltaX >= threshold && currentIndex > 0) {
        updateCarousel(currentIndex - 1);
      } else {
        updateCarousel(currentIndex, false);
      }
    }

    isHorizontalDrag = false;
    deltaX = 0;
  }

  viewport.addEventListener('pointerup', finishDrag);
  viewport.addEventListener('pointercancel', finishDrag);

  /* Slide 1: Medicação micro-interactions */
  const medTakeBtn = carousel.querySelector('[data-med-take]');
  const medTakeLabel = carousel.querySelector('[data-med-take-label]');
  const medSnoozeBtn = carousel.querySelector('[data-med-snooze]');
  const medBtnRow = medTakeBtn ? medTakeBtn.closest('.app-btn-row') : null;
  const medTime = carousel.querySelector('[data-med-time]');
  const medBadge = carousel.querySelector('[data-med-progress-badge]');
  const medStateLabel = carousel.querySelector('[data-med-state-label]');
  const medPercent = carousel.querySelector('[data-med-percent]');
  const medBar = carousel.querySelector('[data-med-bar]');

  let medTaken = false;
  let medSnoozed = false;

  if (medTakeBtn) {
    medTakeBtn.addEventListener('click', () => {
      if (medTaken) return;
      medTaken = true;
      medTakeBtn.disabled = true;
      medTakeBtn.setAttribute('aria-disabled', 'true');
      medTakeBtn.setAttribute('aria-pressed', 'true');
      medTakeBtn.classList.add('is-completed');
      if (medTakeLabel) medTakeLabel.textContent = 'Concluído';
      if (medSnoozeBtn) {
        medSnoozeBtn.disabled = true;
        medSnoozeBtn.hidden = true;
      }
      if (medBtnRow) medBtnRow.classList.add('is-completed');
      if (medBadge) medBadge.textContent = '2 de 3 doses';
      if (medStateLabel) medStateLabel.textContent = 'Concluído hoje';
      if (medPercent) medPercent.textContent = '67%';
      if (medBar) medBar.style.width = '67%';
      revealDock();
    });
  }

  if (medSnoozeBtn) {
    medSnoozeBtn.addEventListener('click', () => {
      if (medTaken) return;
      medSnoozed = !medSnoozed;
      if (medTime) medTime.textContent = medSnoozed ? '14:10' : '14:00';
      medSnoozeBtn.textContent = medSnoozed ? 'Adiado +10 min' : 'Adiar 10 min';
      revealDock();
    });
  }

  /* Slide 2: Rotina per-weekday chips + Check-in + Modo leve */
  const routineSchedule = {
    seg: {
      dayName: 'Segunda-feira',
      count: '2 atividades',
      time: '08:30',
      title: 'Planejar a semana',
      step: 'Primeiro passo: listar 3 prioridades no caderno',
      lightStep: 'Modo leve: escolher só 1 prioridade para hoje',
      nextTime: '18:00',
      nextTitle: 'Alongamento guiado',
      nextLight: 'Modo leve: 5 min de respiração'
    },
    ter: {
      dayName: 'Terça-feira',
      count: '2 atividades',
      time: '10:00',
      title: 'Revisar resumo de aula',
      step: 'Primeiro passo: abrir o arquivo da semana',
      lightStep: 'Modo leve: reler apenas os títulos em 10 min',
      nextTime: '19:00',
      nextTitle: 'Organizar mochila',
      nextLight: 'Modo leve: separar caderno e garrafa'
    },
    qua: {
      dayName: 'Quarta-feira',
      count: '2 atividades',
      time: '09:00',
      title: 'Estudar seminário',
      step: 'Primeiro passo: abrir o roteiro e ler o tópico 1',
      lightStep: 'Modo leve: revisar 1 slide por 10 minutos',
      nextTime: '16:30',
      nextTitle: 'Caminhada no parque',
      nextLight: 'Modo leve: 10 min de alongamento'
    },
    qui: {
      dayName: 'Quinta-feira',
      count: '2 atividades',
      time: '14:00',
      title: 'Lista de exercícios',
      step: 'Primeiro passo: resolver apenas a questão 1',
      lightStep: 'Modo leve: ler o enunciado e anotar dúvidas',
      nextTime: '20:30',
      nextTitle: 'Desligar telas',
      nextLight: 'Modo leve: ativar filtro noturno'
    },
    sex: {
      dayName: 'Sexta-feira',
      count: '1 atividade',
      time: '11:00',
      title: 'Fechar pendências curtas',
      step: 'Primeiro passo: responder 2 mensagens importantes',
      lightStep: 'Modo leve: responder só a mais urgente',
      nextTime: '17:00',
      nextTitle: 'Tempo livre',
      nextLight: 'Sem cobranças no fim da tarde'
    },
    sab: {
      dayName: 'Sábado',
      count: '1 atividade',
      time: '10:30',
      title: 'Arrumar mesa de estudo',
      step: 'Primeiro passo: recolher papéis soltos',
      lightStep: 'Modo leve: liberar só o espaço do teclado',
      nextTime: '15:00',
      nextTitle: 'Descanso planejado',
      nextLight: 'Dia mais leve na semana'
    },
    dom: {
      dayName: 'Domingo',
      count: '1 atividade',
      time: '17:00',
      title: 'Separar roupas e remédios',
      step: 'Primeiro passo: conferir porta-comprimidos',
      lightStep: 'Modo leve: separar apenas a dose de segunda',
      nextTime: '21:00',
      nextTitle: 'Preparar sono',
      nextLight: 'Modo leve: deixar celular longe da cama'
    }
  };

  let activeDay = 'qua';
  let lightModeOn = false;
  let checkinDone = false;

  const dayChips = Array.from(carousel.querySelectorAll('[data-day-chip]'));
  const dayTitleEl = carousel.querySelector('[data-routine-day-title]');
  const dayCountEl = carousel.querySelector('[data-routine-count]');
  const routineTimeEl = carousel.querySelector('[data-routine-time]');
  const routineTitleEl = carousel.querySelector('[data-routine-title]');
  const routineStepEl = carousel.querySelector('[data-routine-step]');
  const routineModeBadgeEl = carousel.querySelector('[data-routine-mode-badge]');
  const routineNextTimeEl = carousel.querySelector('[data-routine-next-time]');
  const routineNextTitleEl = carousel.querySelector('[data-routine-next-title]');
  const routineNextLightEl = carousel.querySelector('[data-routine-next-light]');
  const routineLightBtn = carousel.querySelector('[data-routine-light]');
  const routineCheckinBtn = carousel.querySelector('[data-routine-checkin]');
  const routineCheckinLabel = carousel.querySelector('[data-routine-checkin-label]');

  function renderRoutineDay() {
    const info = routineSchedule[activeDay] || routineSchedule.qua;
    if (dayTitleEl) dayTitleEl.textContent = info.dayName;
    if (dayCountEl) dayCountEl.textContent = info.count;
    if (routineTimeEl) routineTimeEl.textContent = info.time;
    if (routineTitleEl) routineTitleEl.textContent = info.title;
    if (routineStepEl) routineStepEl.textContent = lightModeOn ? info.lightStep : info.step;
    if (routineNextTimeEl) routineNextTimeEl.textContent = info.nextTime;
    if (routineNextTitleEl) routineNextTitleEl.textContent = info.nextTitle;
    if (routineNextLightEl) routineNextLightEl.textContent = info.nextLight;
    if (routineModeBadgeEl) {
      routineModeBadgeEl.textContent = lightModeOn
        ? 'Modo leve ativo'
        : (checkinDone ? 'Check-in confirmado' : 'Em andamento');
    }
  }

  dayChips.forEach((chip) => {
    chip.addEventListener('click', () => {
      activeDay = chip.dataset.dayChip || 'qua';
      dayChips.forEach((btn) => {
        const isCurrent = btn === chip;
        btn.classList.toggle('is-active', isCurrent);
        btn.setAttribute('aria-pressed', String(isCurrent));
      });
      renderRoutineDay();
      revealDock();
    });
  });

  if (routineLightBtn) {
    routineLightBtn.addEventListener('click', () => {
      lightModeOn = !lightModeOn;
      routineLightBtn.setAttribute('aria-pressed', String(lightModeOn));
      renderRoutineDay();
      revealDock();
    });
  }

  if (routineCheckinBtn) {
    routineCheckinBtn.addEventListener('click', () => {
      checkinDone = !checkinDone;
      routineCheckinBtn.setAttribute('aria-pressed', String(checkinDone));
      if (routineCheckinLabel) {
        routineCheckinLabel.textContent = checkinDone ? 'Ainda focado' : 'Check-in +30 min';
      }
      renderRoutineDay();
      revealDock();
    });
  }

  /* Slide 3: Avaliações checkable micro-steps */
  const evalCheckboxes = Array.from(carousel.querySelectorAll('[data-eval-step]'));
  const evalCounter = carousel.querySelector('[data-eval-counter]');
  const evalBar = carousel.querySelector('[data-eval-bar]');

  function updateEvalProgress() {
    const total = evalCheckboxes.length || 3;
    const checked = evalCheckboxes.filter((input) => input.checked).length;
    if (evalCounter) evalCounter.textContent = `${checked} de ${total} etapas`;
    if (evalBar) evalBar.style.width = `${Math.round((checked / total) * 100)}%`;
  }

  evalCheckboxes.forEach((input) => {
    input.addEventListener('change', () => {
      updateEvalProgress();
      revealDock();
    });
  });

  /* Slide 4: Histórico filterable GitHub-style heatmap */
  const historyData = {
    all: {
      days: '18 dias',
      caption: 'em que você apareceu neste mês',
      cells: [
        3, 4, 2, 4, 3, 0, 1,
        4, 3, 4, 2, 3, 1, 0,
        2, 4, 3, 1, 4, 0, 2,
        3, 4, 4, 3, 2, 1, 0,
        4, 3, 4, 0, 0, 0, 0
      ]
    },
    medication: {
      days: '16 dias',
      caption: 'com doses registradas no aparelho',
      cells: [
        4, 4, 3, 4, 4, 0, 0,
        4, 4, 4, 3, 4, 0, 0,
        3, 4, 4, 2, 4, 0, 0,
        4, 4, 4, 4, 3, 0, 0,
        4, 4, 3, 0, 0, 0, 0
      ]
    },
    routine: {
      days: '14 dias',
      caption: 'de rotina ou modo leve concluído',
      cells: [
        2, 3, 1, 3, 2, 0, 1,
        3, 2, 4, 1, 2, 1, 0,
        1, 3, 2, 1, 3, 0, 2,
        2, 3, 3, 2, 1, 1, 0,
        3, 2, 4, 0, 0, 0, 0
      ]
    }
  };

  const historyButtons = Array.from(carousel.querySelectorAll('[data-history-filter]'));
  const historyMetric = carousel.querySelector('[data-history-metric]');
  const historyCaption = carousel.querySelector('[data-history-caption]');
  const historyGrid = carousel.querySelector('[data-history-grid]');

  function renderHistory(filterKey) {
    const dataset = historyData[filterKey] || historyData.all;
    if (historyMetric) historyMetric.textContent = dataset.days;
    if (historyCaption) historyCaption.textContent = dataset.caption;
    if (historyGrid) {
      historyGrid.textContent = '';
      dataset.cells.forEach((level) => {
        const cell = document.createElement('span');
        cell.className = `hm-cell hm-l${level}`;
        historyGrid.appendChild(cell);
      });
    }
  }

  historyButtons.forEach((button) => {
    button.addEventListener('click', () => {
      const key = button.dataset.historyFilter || 'all';
      historyButtons.forEach((btn) => {
        const isCurrent = btn === button;
        btn.classList.toggle('is-active', isCurrent);
        btn.setAttribute('aria-pressed', String(isCurrent));
      });
      renderHistory(key);
      revealDock();
    });
  });

  updateCarousel(0, false);
}

initPhoneStories();

/* Interactive Module Configurator */
function initModuleConfigurator() {
  const switches = Array.from(document.querySelectorAll('[data-module-toggle]'));
  if (switches.length === 0) return;

  const headingEl = document.querySelector('[data-active-modules-heading]');
  const channelsEl = document.querySelector('[data-active-channels]');
  const emptyEl = document.querySelector('[data-preview-empty]');

  function syncConfigurator() {
    let activeCount = 0;

    switches.forEach((button) => {
      const moduleKey = button.dataset.moduleToggle;
      const isOn = button.getAttribute('aria-checked') === 'true';
      if (isOn) activeCount += 1;

      const card = document.querySelector(`[data-preview-card="${moduleKey}"]`);
      const dockDot = document.querySelector(`[data-preview-dock="${moduleKey}"]`);

      if (card) card.hidden = !isOn;
      if (dockDot) {
        dockDot.classList.toggle('is-on', isOn);
        dockDot.classList.toggle('is-off', !isOn);
      }
    });

    if (emptyEl) emptyEl.hidden = activeCount > 0;

    if (headingEl) {
      if (activeCount === 0) {
        headingEl.textContent = 'Somente Histórico ativo';
      } else if (activeCount === 1) {
        headingEl.textContent = '1 área ativa + Histórico';
      } else {
        headingEl.textContent = `${activeCount} áreas ativas + Histórico`;
      }
    }

    if (channelsEl) {
      channelsEl.textContent = activeCount === 1
        ? '1 canal de aviso'
        : `${activeCount} canais de aviso`;
    }
  }

  switches.forEach((button) => {
    button.addEventListener('click', () => {
      const nextState = button.getAttribute('aria-checked') !== 'true';
      button.setAttribute('aria-checked', String(nextState));
      syncConfigurator();
    });
  });

  syncConfigurator();
}

initModuleConfigurator();

/* GitHub Releases APK Fetcher (Preserved exact contract) */
const downloadButton = document.querySelector('[data-download-button]');
const downloadLabel = document.querySelector('[data-download-label]');
const downloadStatus = document.querySelector('[data-download-status]');
const releaseVersion = document.querySelector('[data-release-version]');
const releaseDate = document.querySelector('[data-release-date]');
const releaseNotes = document.querySelector('[data-release-notes]');
let apkDownloadUrl = null;

function formatReleaseDate(release) {
  const value = release.published_at || release.created_at;
  const timestamp = Date.parse(value || '');
  if (Number.isNaN(timestamp)) return 'Data não informada';
  return new Intl.DateTimeFormat('pt-BR', { dateStyle: 'medium' }).format(timestamp);
}

function formatFileSize(bytes) {
  if (!Number.isFinite(bytes) || bytes <= 0) return '';
  const megabytes = bytes / (1024 * 1024);
  return `${megabytes.toLocaleString('pt-BR', { maximumFractionDigits: 1 })} MB`;
}

function isValidApkUrl(value) {
  try {
    const url = new URL(value);
    return url.protocol === 'https:' && url.hostname === 'github.com';
  } catch {
    return false;
  }
}

if (downloadButton) {
  downloadButton.addEventListener('click', () => {
    if (apkDownloadUrl) window.location.assign(apkDownloadUrl);
  });
}

async function loadLatestRelease() {
  if (!downloadButton || !downloadStatus) return;

  apkDownloadUrl = null;
  downloadButton.disabled = true;
  if (downloadLabel) downloadLabel.textContent = 'APK em breve';
  downloadStatus.textContent = 'Verificando a versão mais recente...';

  try {
    const response = await fetch(
      'https://api.github.com/repos/Neto-Oliveira/LirouReminder/releases?per_page=1',
      {
        headers: { Accept: 'application/vnd.github+json' },
        cache: 'no-store'
      }
    );
    if (!response.ok) throw new Error('Release indisponível');

    const releases = await response.json();
    if (!Array.isArray(releases)) throw new Error('Resposta inválida');

    if (releases.length === 0) {
      if (releaseVersion) releaseVersion.textContent = 'Em breve';
      if (releaseDate) releaseDate.textContent = 'Aguardando versão';
      downloadStatus.textContent = 'A primeira versão do APK ainda não foi publicada.';
      return;
    }

    const release = releases[0];
    const version = release.tag_name || release.name || 'Nova versão';
    if (releaseVersion) releaseVersion.textContent = version;
    if (releaseDate) releaseDate.textContent = formatReleaseDate(release);
    if (releaseNotes && release.html_url) releaseNotes.href = release.html_url;

    const apk = Array.isArray(release.assets)
      ? release.assets.find((asset) => /\.apk$/i.test(asset.name) && isValidApkUrl(asset.browser_download_url))
      : null;

    if (!apk) {
      if (downloadLabel) downloadLabel.textContent = 'APK em breve';
      downloadStatus.textContent = `${version} está publicada, mas ainda não possui um APK para download.`;
      return;
    }

    apkDownloadUrl = apk.browser_download_url;
    downloadButton.disabled = false;
    if (downloadLabel) downloadLabel.textContent = 'Baixar APK';
    const size = formatFileSize(apk.size);
    downloadStatus.textContent = `${version} disponível para download${size ? ` · ${size}` : ''}.`;
  } catch {
    if (releaseVersion) releaseVersion.textContent = 'Consulte o GitHub';
    if (releaseDate) releaseDate.textContent = 'Verificação indisponível';
    if (downloadLabel) downloadLabel.textContent = 'APK em breve';
    downloadStatus.textContent = 'Não foi possível verificar a versão agora. Consulte as atualizações no GitHub.';
  }
}

loadLatestRelease();

document.querySelectorAll('[data-current-year]').forEach((element) => {
  element.textContent = new Date().getFullYear();
});
