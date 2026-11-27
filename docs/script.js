document.documentElement.classList.add('js');

const root = document.documentElement;
const menuButton = document.querySelector('[data-menu-button]');
const navigation = document.querySelector('[data-navigation]');
const menuIcon = document.querySelector('[data-menu-icon]');
const closeIcon = document.querySelector('[data-close-icon]');
const header = document.querySelector('[data-header]');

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
      !header.contains(event.target)
    ) {
      setMenu(false);
    }
  });

  window.addEventListener('resize', () => {
    if (window.innerWidth > 800) setMenu(false);
  });
}

function updateHeader() {
  if (header) header.classList.toggle('is-scrolled', window.scrollY > 12);
}

updateHeader();
window.addEventListener('scroll', updateHeader, { passive: true });

const themeToggle = document.querySelector('[data-theme-toggle]');
const themeMoon = document.querySelector('[data-theme-moon]');
const themeSun = document.querySelector('[data-theme-sun]');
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
  if (themeColor) themeColor.content = isDark ? '#100b2d' : '#27187e';

  if (themeToggle) {
    themeToggle.setAttribute('aria-pressed', String(isDark));
    themeToggle.setAttribute('aria-label', actionLabel);
    themeToggle.title = actionLabel;
  }
  if (themeMoon) themeMoon.hidden = isDark;
  if (themeSun) themeSun.hidden = !isDark;

  if (savePreference) {
    try {
      localStorage.setItem('liroureminder:theme', isDark ? 'dark' : 'light');
    } catch {
      // A preferência permanece ativa durante esta visita.
    }
  }
}

applyTheme(root.dataset.theme === 'dark' ? 'dark' : 'light');

if (themeToggle) {
  themeToggle.addEventListener('click', () => {
    applyTheme(root.dataset.theme === 'dark' ? 'light' : 'dark', true);
  });
}

systemTheme.addEventListener('change', (event) => {
  if (!getStoredTheme()) applyTheme(event.matches ? 'dark' : 'light');
});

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
  if (!downloadButton || !downloadStatus || !releaseVersion || !releaseDate) return;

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
      releaseVersion.textContent = 'Em breve';
      releaseDate.textContent = 'Aguardando versão';
      downloadStatus.textContent = 'A primeira versão do APK ainda não foi publicada.';
      return;
    }

    const release = releases[0];
    const version = release.tag_name || release.name || 'Nova versão';
    releaseVersion.textContent = version;
    releaseDate.textContent = formatReleaseDate(release);
    if (releaseNotes && release.html_url) releaseNotes.href = release.html_url;

    const apk = Array.isArray(release.assets)
      ? release.assets.find((asset) => /\.apk$/i.test(asset.name) && isValidApkUrl(asset.browser_download_url))
      : null;

    if (!apk) {
      downloadLabel.textContent = 'APK indisponível';
      downloadStatus.textContent = `${version} está publicada, mas ainda não possui um APK para download.`;
      return;
    }

    apkDownloadUrl = apk.browser_download_url;
    downloadButton.disabled = false;
    downloadLabel.textContent = 'Baixar APK';
    const size = formatFileSize(apk.size);
    downloadStatus.textContent = `${version} disponível para download${size ? ` · ${size}` : ''}.`;
  } catch {
    releaseVersion.textContent = 'Consulte o GitHub';
    releaseDate.textContent = 'Verificação indisponível';
    downloadLabel.textContent = 'APK indisponível';
    downloadStatus.textContent = 'Não foi possível verificar a versão agora. Consulte as atualizações no GitHub.';
  }
}

loadLatestRelease();

document.querySelectorAll('[data-current-year]').forEach((element) => {
  element.textContent = new Date().getFullYear();
});
