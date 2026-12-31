/**
 * PrismPlay Cloudflare Worker — Deep-Link Router & Digital Asset Links Server
 *
 * Handles:
 *   - /.well-known/assetlinks.json  (and /assetlinks.json)
 *   - /                              (PrismPlay landing page)
 *   - /open, /open/<route>
 *   - /PrismPlay/open, /PrismPlay/open/<route>
 *   - /prismplay/open, /prismplay/open/<route>
 *   - Case-insensitive matching for all supported prefixes & routes
 *   - Safe static asset passthrough for non-dotfile assets in ./docs
 *   - Clean HTML 400 / 404 / 405 / 500 error pages with accurate HTTP status codes
 */

export const APP_PACKAGE = "com.aistudio.apexplayer.vqxlyt";
export const CUSTOM_SCHEME = "prismplay";
export const APP_LINK_HOST = "prismplay.arctixapis.workers.dev";
export const GITHUB_REPO = "Arctixgh/PrismPlay";
export const RELEASES_LATEST_URL = `https://github.com/${GITHUB_REPO}/releases/latest`;
export const RELEASES_API_URL = `https://api.github.com/repos/${GITHUB_REPO}/releases/latest`;
export const RELEASE_SHA256_FINGERPRINT =
  "71:A7:5C:FE:E3:C5:5A:B3:E1:53:7D:C4:BD:76:63:09:E0:A0:2D:7E:08:09:C6:55:23:62:E5:E5:63:04:6F:10";

const ALLOWED_MEDIA_SCHEMES = new Set(["http:", "https:", "rtsp:", "rtsps:"]);
const SUPPORTED_PREFIXES = ["/prismplay/open", "/open"];

const ROUTE_META = Object.freeze({
  play: { label: "Play Media", description: "Launch and stream this video or audio link directly in PrismPlay.", requiresMedia: true },
  stream: { label: "Live Stream", description: "Open this HLS, DASH, or RTSP stream with PrismPlay's adaptive player.", requiresMedia: true },
  watch: { label: "Watch Video", description: "Watch this video link in PrismPlay with gesture and subtitle controls.", requiresMedia: true },
  open: { label: "Open Link", description: "Open this media link directly in PrismPlay for Android.", requiresMedia: true },
  queue: { label: "Add to Queue", description: "Append this media item to your PrismPlay playback queue.", requiresMedia: true },
  playlist: { label: "Import Playlist", description: "Import this M3U/M3U8 playlist into PrismPlay.", requiresMedia: true },
  iptv: { label: "Open IPTV", description: "Load this IPTV playlist and EPG feed in PrismPlay.", requiresMedia: true },
  m3u: { label: "Import M3U", description: "Import this M3U channel list into PrismPlay.", requiresMedia: true },
  subtitle: { label: "Attach Subtitle", description: "Attach this subtitle file to the active video in PrismPlay.", requiresMedia: true },
  subtitles: { label: "Attach Subtitles", description: "Attach this subtitle track to your PrismPlay playback session.", requiresMedia: true },
  sub: { label: "Attach Subtitle", description: "Load this external subtitle track inside PrismPlay.", requiresMedia: true },
  history: { label: "Open PrismPlay", description: "Resume recent playback and explore your media library in PrismPlay.", requiresMedia: false },
  settings: { label: "App Settings", description: "Jump directly to PrismPlay's playback, theme, and streaming settings.", requiresMedia: false },
});

const EMBEDDED_ASSET_LINKS = Object.freeze([
  {
    relation: ["delegate_permission/common.handle_all_urls"],
    target: {
      namespace: "android_app",
      package_name: APP_PACKAGE,
      sha256_cert_fingerprints: [RELEASE_SHA256_FINGERPRINT],
    },
  },
]);

const STATIC_DENYLIST = new Set(["/_headers", "/_config.yml", "/.nojekyll", "/404.html"]);

const BLOCKED_AUTO_LAUNCH_PARAM = "no_auto";

export function escapeHtml(value) {
  return String(value ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}

function generateNonce() {
  const bytes = new Uint8Array(16);
  crypto.getRandomValues(bytes);
  let out = "";
  for (let i = 0; i < bytes.length; i += 1) {
    out += bytes[i].toString(16).padStart(2, "0");
  }
  return out;
}

function baseSecurityHeaders(nonce, isHtml = true) {
  const headers = new Headers();
  headers.set("X-Content-Type-Options", "nosniff");
  headers.set("X-Frame-Options", "DENY");
  headers.set("Referrer-Policy", "strict-origin-when-cross-origin");
  if (isHtml) {
    headers.set("Content-Type", "text/html; charset=utf-8");
    const scriptDirective = nonce ? `'nonce-${nonce}'` : "'none'";
    headers.set(
      "Content-Security-Policy",
      `default-src 'none'; style-src 'unsafe-inline'; script-src ${scriptDirective}; img-src 'self' data:; base-uri 'none'; frame-ancestors 'none'; form-action 'none'`
    );
  }
  return headers;
}

function respond(body, status, headers, isHead) {
  return new Response(isHead ? null : body, { status, headers });
}

function isAndroidUserAgent(userAgent) {
  return /android/i.test(userAgent || "");
}

function validateSafeExternalUrl(rawValue, requireGithubRelease = false) {
  if (!rawValue || typeof rawValue !== "string") return null;
  const trimmed = rawValue.trim();
  if (!trimmed || trimmed.length > 2048) return null;
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }
  if (!ALLOWED_MEDIA_SCHEMES.has(parsed.protocol.toLowerCase())) {
    return null;
  }
  if (requireGithubRelease) {
    if (
      parsed.protocol !== "https:" ||
      parsed.hostname !== "github.com" ||
      !parsed.pathname.toLowerCase().startsWith(`/${GITHUB_REPO.toLowerCase()}/releases/`)
    ) {
      return null;
    }
  }
  return parsed;
}

/**
 * Removes only `no_auto=1` while preserving every other query parameter,
 * encoding, duplicate key, and parameter ordering verbatim.
 */
export function stripNoAutoParam(rawSearch) {
  if (!rawSearch || rawSearch === "?") return "";
  const query = rawSearch.startsWith("?") ? rawSearch.slice(1) : rawSearch;
  if (!query) return "";
  const parts = query.split("&").filter((segment) => {
    if (!segment) return false;
    const eqIndex = segment.indexOf("=");
    const rawKey = eqIndex === -1 ? segment : segment.slice(0, eqIndex);
    try {
      return decodeURIComponent(rawKey).toLowerCase() !== BLOCKED_AUTO_LAUNCH_PARAM;
    } catch {
      return rawKey.toLowerCase() !== BLOCKED_AUTO_LAUNCH_PARAM;
    }
  });
  return parts.length > 0 ? `?${parts.join("&")}` : "";
}

function buildFallbackUrl(requestUrl) {
  const fallback = new URL(requestUrl.toString());
  fallback.searchParams.set(BLOCKED_AUTO_LAUNCH_PARAM, "1");
  return fallback.toString();
}

function buildPrismPlaySchemeUrl(route, rawSearch) {
  return `${CUSTOM_SCHEME}://${route}${rawSearch}`;
}

function buildAndroidIntentUrl(route, rawSearch, fallbackUrl) {
  return `intent://${route}${rawSearch}#Intent;scheme=${CUSTOM_SCHEME};package=${APP_PACKAGE};S.browser_fallback_url=${encodeURIComponent(
    fallbackUrl
  )};end`;
}

function formatTimestampLabel(rawValue) {
  if (!rawValue) return null;
  const trimmed = String(rawValue).trim();
  if (!trimmed) return null;
  if (/^\d+$/.test(trimmed)) {
    const totalSec = Number.parseInt(trimmed, 10);
    if (!Number.isFinite(totalSec) || totalSec <= 0) return null;
    const hrs = Math.floor(totalSec / 3600);
    const mins = Math.floor((totalSec % 3600) / 60);
    const secs = totalSec % 60;
    const mm = String(mins).padStart(2, "0");
    const ss = String(secs).padStart(2, "0");
    return hrs > 0 ? `${hrs}:${mm}:${ss}` : `${mm}:${ss}`;
  }
  return trimmed.slice(0, 24);
}

function sanitizeDisplayTarget(parsedUrl) {
  const pathPreview = parsedUrl.pathname.length > 48
    ? `${parsedUrl.pathname.slice(0, 45)}...`
    : parsedUrl.pathname;
  return `${parsedUrl.protocol}//${parsedUrl.host}${pathPreview}`;
}

/**
 * Matches `/prismplay/open`, `/PrismPlay/open`, and `/open` (case-insensitive)
 * and extracts the optional route segment.
 */
export function parseAppLinkPath(pathname) {
  const raw = pathname || "/";
  const lower = raw.toLowerCase();
  for (const prefix of SUPPORTED_PREFIXES) {
    if (lower === prefix || lower === `${prefix}/` || lower.startsWith(`${prefix}/`)) {
      const rest = raw.slice(prefix.length).replace(/^\/+|\/+$/g, "");
      if (!rest) {
        return { matched: true, prefix, explicitRoute: null, route: null, extraSegments: [] };
      }
      const segments = rest.split("/").filter(Boolean);
      const route = segments[0].toLowerCase();
      return {
        matched: true,
        prefix,
        explicitRoute: route,
        route,
        extraSegments: segments.slice(1),
      };
    }
  }
  return { matched: false, prefix: null, explicitRoute: null, route: null, extraSegments: [] };
}

function isValidAssetLinksPayload(payload) {
  if (!Array.isArray(payload) || payload.length === 0) return false;
  const first = payload[0];
  if (!first || typeof first !== "object") return false;
  if (!Array.isArray(first.relation) || !first.relation.includes("delegate_permission/common.handle_all_urls")) {
    return false;
  }
  const target = first.target;
  if (!target || target.namespace !== "android_app" || target.package_name !== APP_PACKAGE) {
    return false;
  }
  return (
    Array.isArray(target.sha256_cert_fingerprints) &&
    target.sha256_cert_fingerprints.length > 0 &&
    target.sha256_cert_fingerprints.every(
      (fp) => typeof fp === "string" && /^([0-9A-Fa-f]{2}:){31}[0-9A-Fa-f]{2}$/.test(fp)
    )
  );
}

async function handleAssetLinks(url, env, isHead) {
  let jsonBody = JSON.stringify(EMBEDDED_ASSET_LINKS, null, 2);

  if (env && env.ASSETS && typeof env.ASSETS.fetch === "function") {
    try {
      const assetReq = new Request(new URL("/.well-known/assetlinks.json", url.origin).toString(), {
        method: "GET",
      });
      const assetRes = await env.ASSETS.fetch(assetReq);
      if (assetRes.ok) {
        const text = await assetRes.text();
        const parsed = JSON.parse(text);
        if (isValidAssetLinksPayload(parsed)) {
          jsonBody = text;
        }
      }
    } catch {
      // Fall back to validated embedded Digital Asset Links JSON
    }
  }

  const headers = new Headers();
  headers.set("Content-Type", "application/json; charset=utf-8");
  headers.set("Access-Control-Allow-Origin", "*");
  headers.set("Cache-Control", "public, max-age=300");
  headers.set("X-Content-Type-Options", "nosniff");
  return respond(jsonBody, 200, headers, isHead);
}

async function fetchLatestReleaseInfo(env, fetchImpl) {
  const fallback = {
    versionTag: null,
    downloadUrl: RELEASES_LATEST_URL,
    releasePageUrl: RELEASES_LATEST_URL,
    isDirectApk: false,
  };

  // Allow environments to disable upstream lookup (e.g. deterministic local tests)
  if (env && env.DISABLE_GITHUB_RELEASE_LOOKUP === "true") {
    return fallback;
  }

  const doFetch = fetchImpl || fetch;
  const controller = typeof AbortController === "function" ? new AbortController() : null;
  const timer = controller ? setTimeout(() => controller.abort(), 2500) : null;

  try {
    const res = await doFetch(RELEASES_API_URL, {
      headers: {
        Accept: "application/vnd.github+json",
        "User-Agent": "PrismPlay-DeepLink-Worker/1.0",
      },
      signal: controller ? controller.signal : undefined,
      cf: { cacheTtl: 300, cacheEverything: true },
    });
    if (!res || !res.ok) return fallback;
    const data = await res.json();
    const versionTag =
      typeof data?.tag_name === "string" && data.tag_name.trim()
        ? data.tag_name.trim().slice(0, 48).replace(/-build\.\d+\.\d+$/i, "")
        : null;
    const htmlUrl = validateSafeExternalUrl(data?.html_url, true)?.toString() || RELEASES_LATEST_URL;
    const assets = Array.isArray(data?.assets) ? data.assets : [];
    const universalAsset = assets.find(
      (a) => typeof a?.name === "string" && /universal.*\.apk$/i.test(a.name)
    );
    const anyApkAsset = universalAsset || assets.find(
      (a) => typeof a?.name === "string" && /\.apk$/i.test(a.name)
    );
    const apkUrl = anyApkAsset ? validateSafeExternalUrl(anyApkAsset.browser_download_url, true)?.toString() : null;

    return {
      versionTag,
      downloadUrl: apkUrl || htmlUrl,
      releasePageUrl: htmlUrl,
      isDirectApk: Boolean(apkUrl),
    };
  } catch {
    return fallback;
  } finally {
    if (timer) clearTimeout(timer);
  }
}

const SHARED_STYLES = `
  :root {
    color-scheme: dark;
    /* 8-point spacing grid & 4-point micro-increments */
    --space-1: 4px;
    --space-2: 8px;
    --space-3: 12px;
    --space-4: 16px;
    --space-5: 20px;
    --space-6: 24px;
    --space-8: 32px;
    --space-10: 40px;
    --space-12: 48px;
    /* 4-size typography scale (12px / 14px / 18px / 32px) */
    --text-caption: 0.75rem;
    --text-body: 0.875rem;
    --text-title: 1.125rem;
    --text-display: 2rem;
    /* 4-point corner radii */
    --radius-sm: 8px;
    --radius-md: 12px;
    --radius-lg: 16px;
    --radius-xl: 20px;
    --radius-2xl: 24px;
    --radius-pill: 999px;
    /* Surface & ambient palette */
    --bg: #05070d;
    --ambient-key: rgba(99, 102, 241, 0.26);
    --ambient-zenith: rgba(255, 255, 255, 0.05);
    --ambient-rim: rgba(56, 189, 248, 0.10);
    --ambient-counter: rgba(236, 72, 153, 0.18);
    --surface-card: rgba(15, 20, 32, 0.68);
    --surface-layer: rgba(26, 35, 52, 0.52);
    --surface-layer-hover: rgba(34, 46, 68, 0.68);
    --border-glass: rgba(255, 255, 255, 0.12);
    --border-glass-strong: rgba(129, 140, 248, 0.42);
    --specular-top: inset 0 1px 0 rgba(255, 255, 255, 0.14);
    --specular-subtle: inset 0 1px 0 rgba(255, 255, 255, 0.08);
    --text: #f8fafc;
    --text-secondary: #cbd5e1;
    --muted: #94a3b8;
    --accent: #6366f1;
    --accent-2: #a855f7;
    --success: #34d399;
    --warning: #fbbf24;
    --danger: #f87171;
  }
  * { box-sizing: border-box; }
  html, body {
    margin: 0;
    padding: 0;
    min-height: 100%;
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
    color: var(--text);
    background-color: var(--bg);
    background-image:
      radial-gradient(ellipse 68% 48% at 12% 8%, var(--ambient-key), transparent 64%),
      radial-gradient(ellipse 52% 36% at 50% -4%, var(--ambient-zenith), transparent 60%),
      radial-gradient(ellipse 48% 40% at 94% 36%, var(--ambient-rim), transparent 62%),
      radial-gradient(ellipse 64% 48% at 84% 92%, var(--ambient-counter), transparent 62%);
    background-attachment: fixed;
    -webkit-font-smoothing: antialiased;
  }
  .page {
    min-height: 100vh;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    padding: var(--space-6) var(--space-4) var(--space-8);
  }
  .card {
    position: relative;
    width: 100%;
    max-width: 544px;
    background: linear-gradient(165deg, rgba(22, 29, 46, 0.78), var(--surface-card) 56%);
    border: 1px solid var(--border-glass);
    border-radius: var(--radius-2xl);
    padding: var(--space-8);
    backdrop-filter: blur(24px) saturate(150%);
    -webkit-backdrop-filter: blur(24px) saturate(150%);
    box-shadow:
      0 32px 64px -16px rgba(0, 0, 0, 0.56),
      0 8px 24px -8px rgba(79, 70, 229, 0.14),
      var(--specular-top);
    overflow: hidden;
  }
  .card::before {
    content: "";
    position: absolute;
    inset: 0;
    pointer-events: none;
    background: radial-gradient(circle at 14% 0%, rgba(129, 140, 248, 0.14), transparent 46%);
  }
  .card > * {
    position: relative;
    z-index: 1;
  }
  .brand {
    display: flex;
    align-items: center;
    gap: var(--space-4);
    margin-bottom: var(--space-6);
  }
  .logo {
    width: var(--space-12);
    height: var(--space-12);
    border-radius: var(--radius-md);
    background: linear-gradient(135deg, #4f46e5, #9333ea 56%, #ec4899);
    display: flex;
    align-items: center;
    justify-content: center;
    box-shadow:
      0 12px 24px -4px rgba(124, 58, 237, 0.44),
      var(--specular-top);
    flex-shrink: 0;
  }
  .brand-text h1 {
    margin: 0;
    font-size: var(--text-display);
    font-weight: 700;
    letter-spacing: -0.03em;
    line-height: 40px;
  }
  .brand-sub {
    color: var(--muted);
    font-size: var(--text-body);
    line-height: 20px;
  }
  .badge-row {
    display: flex;
    flex-wrap: wrap;
    gap: var(--space-2);
    margin-bottom: var(--space-4);
  }
  .badge {
    display: inline-flex;
    align-items: center;
    gap: var(--space-1);
    padding: var(--space-1) var(--space-3);
    border-radius: var(--radius-pill);
    font-size: var(--text-caption);
    line-height: 16px;
    font-weight: 600;
    letter-spacing: 0.02em;
    background: rgba(99, 102, 241, 0.16);
    border: 1px solid rgba(129, 140, 248, 0.32);
    color: #c7d2fe;
    box-shadow: var(--specular-subtle);
  }
  .badge.ok {
    background: rgba(52, 211, 153, 0.14);
    border-color: rgba(52, 211, 153, 0.32);
    color: #a7f3d0;
  }
  .badge.warn {
    background: rgba(251, 191, 36, 0.14);
    border-color: rgba(251, 191, 36, 0.36);
    color: #fde68a;
  }
  .badge.err {
    background: rgba(248, 113, 113, 0.14);
    border-color: rgba(248, 113, 113, 0.36);
    color: #fecaca;
  }
  h2 {
    margin: 0 0 var(--space-2);
    font-size: var(--text-title);
    line-height: 24px;
    font-weight: 700;
    letter-spacing: -0.015em;
  }
  p.lead {
    margin: 0 0 var(--space-6);
    color: var(--text-secondary);
    font-size: var(--text-body);
    line-height: 24px;
  }
  .status-banner {
    display: flex;
    align-items: center;
    gap: var(--space-3);
    padding: var(--space-3) var(--space-4);
    border-radius: var(--radius-lg);
    background: rgba(99, 102, 241, 0.14);
    border: 1px solid rgba(129, 140, 248, 0.28);
    color: #e0e7ff;
    font-size: var(--text-body);
    line-height: 20px;
    margin-bottom: var(--space-4);
    box-shadow: var(--specular-subtle);
  }
  .spinner {
    width: var(--space-4);
    height: var(--space-4);
    border: 2px solid rgba(199, 210, 254, 0.32);
    border-top-color: #c7d2fe;
    border-radius: 50%;
    flex-shrink: 0;
    animation: spin 0.85s linear infinite;
  }
  @keyframes spin {
    to { transform: rotate(360deg); }
  }
  .meta-box {
    background: var(--surface-layer);
    border: 1px solid rgba(255, 255, 255, 0.08);
    border-radius: var(--radius-lg);
    padding: var(--space-4);
    margin-bottom: var(--space-6);
    font-size: var(--text-body);
    box-shadow: var(--specular-subtle);
  }
  .meta-row {
    display: flex;
    justify-content: space-between;
    align-items: flex-start;
    gap: var(--space-3);
    padding: var(--space-1) 0;
  }
  .meta-row + .meta-row {
    border-top: 1px solid rgba(255, 255, 255, 0.08);
    margin-top: var(--space-1);
    padding-top: var(--space-2);
  }
  .meta-key {
    color: var(--muted);
    font-weight: 500;
    flex-shrink: 0;
  }
  .meta-val {
    color: var(--text);
    text-align: right;
    word-break: break-word;
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    font-size: var(--text-caption);
    line-height: 16px;
  }
  .actions {
    display: flex;
    flex-direction: column;
    gap: var(--space-3);
  }
  .btn {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: var(--space-2);
    width: 100%;
    min-height: var(--space-12);
    padding: var(--space-3) var(--space-4);
    border-radius: var(--radius-lg);
    border: 1px solid transparent;
    font-size: var(--text-body);
    line-height: 20px;
    font-weight: 600;
    text-decoration: none;
    cursor: pointer;
    transition: transform 0.14s ease, opacity 0.16s ease, background-color 0.16s ease, border-color 0.16s ease;
  }
  .btn:active { transform: scale(0.985); }
  .btn-primary {
    background: linear-gradient(135deg, var(--accent), var(--accent-2));
    color: #ffffff;
    box-shadow:
      0 12px 24px -4px rgba(99, 102, 241, 0.42),
      var(--specular-top);
  }
  .btn-primary:hover { opacity: 0.94; }
  .btn-secondary {
    background: var(--surface-layer);
    border-color: var(--border-glass);
    color: #f8fafc;
    box-shadow: var(--specular-subtle);
  }
  .btn-secondary:hover {
    background: var(--surface-layer-hover);
    border-color: rgba(255, 255, 255, 0.22);
  }
  .btn-row {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: var(--space-3);
  }
  .btn-ghost {
    background: transparent;
    border-color: rgba(255, 255, 255, 0.14);
    color: var(--text-secondary);
    font-size: var(--text-body);
    min-height: var(--space-12);
  }
  .btn-ghost:hover {
    background: rgba(255, 255, 255, 0.06);
    color: #ffffff;
  }
  .routes-grid {
    display: flex;
    flex-wrap: wrap;
    gap: var(--space-2);
    margin: var(--space-4) 0 var(--space-2);
  }
  .route-chip {
    display: inline-block;
    padding: var(--space-2) var(--space-3);
    border-radius: var(--radius-sm);
    background: var(--surface-layer);
    border: 1px solid rgba(255, 255, 255, 0.08);
    color: #e2e8f0;
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    font-size: var(--text-caption);
    line-height: 16px;
    text-decoration: none;
    box-shadow: var(--specular-subtle);
    transition: border-color 0.16s ease, background-color 0.16s ease, color 0.16s ease;
  }
  .route-chip:hover {
    background: var(--surface-layer-hover);
    border-color: var(--border-glass-strong);
    color: #ffffff;
  }
  .features {
    display: grid;
    grid-template-columns: repeat(3, 1fr);
    gap: var(--space-3);
    margin: 0 0 var(--space-6);
  }
  .feature {
    background: var(--surface-layer);
    border: 1px solid rgba(255, 255, 255, 0.08);
    border-radius: var(--radius-lg);
    padding: var(--space-3);
    text-align: center;
    box-shadow: var(--specular-subtle);
  }
  .feature strong {
    display: block;
    font-size: var(--text-body);
    line-height: 20px;
    color: var(--text);
    margin-bottom: var(--space-1);
  }
  .feature span {
    display: block;
    font-size: var(--text-caption);
    line-height: 16px;
    color: var(--muted);
  }
  .helper-note {
    margin: var(--space-4) 0 0;
    color: var(--muted);
    font-size: var(--text-caption);
    line-height: 16px;
    text-align: center;
  }
  footer {
    margin-top: var(--space-6);
    display: flex;
    flex-wrap: wrap;
    justify-content: center;
    gap: var(--space-4);
    font-size: var(--text-caption);
    line-height: 16px;
    color: var(--muted);
  }
  footer a {
    color: var(--text-secondary);
    text-decoration: none;
  }
  footer a:hover {
    color: #ffffff;
    text-decoration: underline;
  }
  .hidden { display: none !important; }
  .faq-section {
    margin-top: var(--space-6);
    padding-top: var(--space-6);
    border-top: 1px solid rgba(255, 255, 255, 0.10);
  }
  .faq-title {
    margin: 0 0 var(--space-4);
    font-size: var(--text-title);
    line-height: 24px;
    font-weight: 700;
    letter-spacing: -0.015em;
    color: var(--text);
    display: flex;
    align-items: center;
    gap: var(--space-2);
  }
  .faq-list {
    display: flex;
    flex-direction: column;
    gap: var(--space-2);
  }
  .faq-item {
    background: var(--surface-layer);
    border: 1px solid rgba(255, 255, 255, 0.08);
    border-radius: var(--radius-lg);
    overflow: hidden;
    box-shadow: var(--specular-subtle);
    transition: border-color 0.16s ease, background-color 0.16s ease;
  }
  .faq-item[open] {
    border-color: var(--border-glass-strong);
    background: var(--surface-layer-hover);
  }
  .faq-summary {
    min-height: var(--space-12);
    padding: var(--space-3) var(--space-4);
    font-size: var(--text-body);
    line-height: 20px;
    font-weight: 600;
    color: var(--text);
    cursor: pointer;
    list-style: none;
    display: flex;
    justify-content: space-between;
    align-items: center;
    gap: var(--space-3);
    user-select: none;
  }
  .faq-summary::-webkit-details-marker {
    display: none;
  }
  .faq-summary::after {
    content: "";
    width: var(--space-2);
    height: var(--space-2);
    border-right: 2px solid var(--muted);
    border-bottom: 2px solid var(--muted);
    transform: rotate(45deg);
    transition: transform 0.2s ease, border-color 0.2s ease;
    flex-shrink: 0;
  }
  .faq-item[open] .faq-summary::after {
    transform: rotate(-135deg);
    border-color: var(--accent);
  }
  .faq-content {
    padding: 0 var(--space-4) var(--space-4);
    color: var(--text-secondary);
    font-size: var(--text-body);
    line-height: 20px;
  }
  .faq-content p {
    margin: 0 0 var(--space-2);
  }
  .faq-content p:last-child {
    margin-bottom: 0;
  }
  .faq-content code {
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    font-size: var(--text-caption);
    line-height: 16px;
    background: rgba(5, 7, 13, 0.56);
    padding: 2px var(--space-2);
    border-radius: var(--radius-sm);
    color: #c7d2fe;
    border: 1px solid rgba(255, 255, 255, 0.10);
    word-break: break-all;
  }
  .faq-content ol, .faq-content ul {
    margin: var(--space-2) 0;
    padding-left: var(--space-5);
  }
  .faq-content li {
    margin-bottom: var(--space-1);
  }
  .faq-content strong {
    color: var(--text);
  }
  .btn:focus-visible,
  .route-chip:focus-visible,
  .faq-summary:focus-visible,
  footer a:focus-visible {
    outline: 2px solid var(--accent);
    outline-offset: 2px;
  }
  .btn:disabled,
  .btn[aria-disabled="true"] {
    opacity: 0.52;
    cursor: not-allowed;
    pointer-events: none;
  }
  @media (prefers-reduced-motion: reduce) {
    *, *::before, *::after {
      animation-duration: 0.01ms !important;
      animation-iteration-count: 1 !important;
      transition-duration: 0.01ms !important;
    }
    .btn:active { transform: none; }
  }
  @media (max-width: 480px) {
    .card { padding: var(--space-6) var(--space-4); border-radius: var(--radius-xl); }
    .features { grid-template-columns: 1fr; text-align: left; gap: var(--space-2); }
    .feature { display: flex; justify-content: space-between; align-items: center; padding: var(--space-3) var(--space-4); }
    .feature strong { margin-bottom: 0; }
    .btn-row { grid-template-columns: 1fr; }
    .faq-summary { padding: var(--space-3); }
    .faq-content { padding: 0 var(--space-3) var(--space-3); }
  }
`;

const PRISM_SVG = `<svg width="26" height="26" viewBox="0 0 24 24" fill="none" aria-hidden="true">
  <path d="M7.5 4.75L19 12L7.5 19.25V4.75Z" fill="#ffffff" fill-opacity="0.96"/>
  <path d="M7.5 4.75L14 12L7.5 19.25V4.75Z" fill="#c4b5fd" fill-opacity="0.55"/>
</svg>`;

function renderPageShell({ title, bodyHtml, scriptText, nonce }) {
  const safeTitle = escapeHtml(title);
  const inlineScript = scriptText ? `<script nonce="${escapeHtml(nonce)}">${scriptText}</script>` : "";
  return `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <meta name="theme-color" content="#07090f" />
  <meta name="description" content="Open media streams, playlists, and subtitles directly in PrismPlay for Android or download the latest release APK." />
  <title>${safeTitle}</title>
  <style>${SHARED_STYLES}</style>
</head>
<body>
  <main class="page">
    <section class="card" role="main">
      <header class="brand">
        <div class="logo" aria-hidden="true">${PRISM_SVG}</div>
        <div class="brand-text">
          <h1>PrismPlay</h1>
          <div class="brand-sub">Android Video, IPTV &amp; Streaming Player</div>
        </div>
      </header>
      ${bodyHtml}
    </section>
    <footer>
      <a href="/">Home</a>
      <a href="/#faq">FAQ</a>
      <a href="/open">Deep Links</a>
      <a href="${escapeHtml(RELEASES_LATEST_URL)}" rel="noopener noreferrer">GitHub Releases</a>
      <a href="/.well-known/assetlinks.json">Asset Links JSON</a>
    </footer>
  </main>
  ${inlineScript}
</body>
</html>`;
}

function renderHomePage({ userAgent, releaseInfo, nonce }) {
  const isAndroid = isAndroidUserAgent(userAgent);
  const openHref = isAndroid
    ? buildAndroidIntentUrl("history", "", `https://${APP_LINK_HOST}/?no_auto=1`)
    : `${CUSTOM_SCHEME}://history`;
  const versionBadge = releaseInfo.versionTag
    ? `<span class="badge ok">Latest ${escapeHtml(releaseInfo.versionTag)}</span>`
    : `<span class="badge ok">Android App Links</span>`;
  const downloadLabel = releaseInfo.isDirectApk && releaseInfo.versionTag
    ? `Download Latest APK (${escapeHtml(releaseInfo.versionTag)})`
    : "Download Latest APK";

  const bodyHtml = `
    <div class="badge-row">
      ${versionBadge}
      <span class="badge">Universal Deep Links</span>
    </div>
    <p class="lead">
      Native Android media player built for local video, HLS/DASH streams, IPTV playlists, and instant subtitle loading via verified App Links.
    </p>
    <div class="features">
      <div class="feature"><strong>4K &amp; Adaptive</strong><span>HLS, DASH, RTSP, MP4, MKV</span></div>
      <div class="feature"><strong>IPTV &amp; EPG</strong><span>M3U playlists &amp; zapping</span></div>
      <div class="feature"><strong>Subtitles</strong><span>SRT, VTT, TTML, ASS/SSA</span></div>
    </div>
    <div class="actions">
      <a class="btn btn-primary" href="${escapeHtml(openHref)}">Open PrismPlay</a>
      <a class="btn btn-secondary" href="${escapeHtml(releaseInfo.downloadUrl)}" rel="noopener noreferrer">${downloadLabel}</a>
    </div>
    <div class="routes-grid" aria-label="Supported deep-link paths">
      <a class="route-chip" href="/open">/open</a>
      <a class="route-chip" href="/PrismPlay/open">/PrismPlay/open</a>
      <a class="route-chip" href="/prismplay/open">/prismplay/open</a>
      <a class="route-chip" href="/prismplay/open/stream">/stream</a>
      <a class="route-chip" href="/prismplay/open/playlist">/playlist</a>
      <a class="route-chip" href="/prismplay/open/settings">/settings</a>
    </div>
    <p class="helper-note">
      Supported routes: play, stream, watch, queue, playlist, iptv, m3u, subtitle, history, and settings.
    </p>
    <section class="faq-section" id="faq" aria-labelledby="faq-heading">
      <h2 id="faq-heading" class="faq-title">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true" style="flex-shrink:0;">
          <circle cx="12" cy="12" r="10" stroke="currentColor" stroke-width="2"/>
          <path d="M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
          <circle cx="12" cy="17" r="1" fill="currentColor"/>
        </svg>
        Frequently Asked Questions
      </h2>
      <div class="faq-list">
        <details class="faq-item" open>
          <summary class="faq-summary">How do I install the PrismPlay APK on Android?</summary>
          <div class="faq-content">
            <ol>
              <li>Tap <strong>${downloadLabel}</strong> above to download the latest release APK from GitHub.</li>
              <li>When downloaded, open the notification or find the file in your browser's <strong>Downloads</strong>.</li>
              <li>If Android warns about <em>Install unknown apps</em>, tap <strong>Settings</strong>, toggle <strong>Allow from this source</strong> for your browser, and tap <strong>Install</strong>.</li>
            </ol>
          </div>
        </details>

        <details class="faq-item">
          <summary class="faq-summary">Why does Android warn that the file &quot;might be harmful&quot;?</summary>
          <div class="faq-content">
            <p>Android displays this standard Google Play Protect notice for <strong>any APK downloaded outside the Google Play Store</strong> (sideloaded). PrismPlay is 100% open-source, contains zero trackers or ads, and requests only necessary media permissions. Tap <strong>Download anyway</strong> and <strong>Install anyway</strong> to proceed.</p>
          </div>
        </details>

        <details class="faq-item">
          <summary class="faq-summary">Which APK build should I choose (Universal vs arm64)?</summary>
          <div class="faq-content">
            <p>The <strong>Universal APK</strong> includes native decoding libraries for all Android architectures (phones, tablets, Android TV, and emulators). If specific architecture builds are listed on GitHub, <strong>arm64-v8a</strong> is recommended for modern smartphones for optimal storage efficiency.</p>
          </div>
        </details>

        <details class="faq-item">
          <summary class="faq-summary">How do updates work with sideloaded APKs?</summary>
          <div class="faq-content">
            <p>Simply download the newer APK and install it directly over the existing installation. Android updates the app in-place — all your watch history, favorites, saved streams, and custom themes are safely preserved.</p>
          </div>
        </details>

        <details class="faq-item" open>
          <summary class="faq-summary">How do PrismPlay deep links and App Links work?</summary>
          <div class="faq-content">
            <p>PrismPlay supports verified <strong>Android App Links</strong> (e.g., <code>https://prismplay.arctixapis.workers.dev/open/...</code>) and custom URI schemes (<code>prismplay://...</code>). When you tap a supported link on Android, it automatically opens in PrismPlay and begins streaming or importing the media without having to copy-paste URLs.</p>
          </div>
        </details>

        <details class="faq-item">
          <summary class="faq-summary">Why does a deep link open in my browser instead of the app?</summary>
          <div class="faq-content">
            <p>On Android 12 and newer, verified web links must be associated with the app:</p>
            <ol>
              <li>Go to device <strong>Settings &gt; Apps &gt; PrismPlay &gt; Open by default</strong>.</li>
              <li>Ensure <strong>Open supported links</strong> is turned <strong>ON</strong>.</li>
              <li>Tap <strong>Add link</strong> and confirm that <code>prismplay.arctixapis.workers.dev</code> is checked.</li>
            </ol>
            <p>Alternatively, tapping <strong>Open in PrismPlay</strong> on any fallback landing page will trigger Android's app intent directly.</p>
          </div>
        </details>

        <details class="faq-item">
          <summary class="faq-summary">What deep link routes and parameters are supported?</summary>
          <div class="faq-content">
            <p>PrismPlay supports parameters for direct media streaming, queue management, subtitles, and configuration:</p>
            <ul>
              <li><code>/open/play?url=&lt;url&gt;&amp;t=&lt;seconds&gt;&amp;title=&lt;title&gt;</code> — Play media at an optional timestamp.</li>
              <li><code>/open/stream?url=&lt;url&gt;</code> — Stream live HLS (<code>.m3u8</code>), DASH (<code>.mpd</code>), or RTSP streams.</li>
              <li><code>/open/playlist?url=&lt;url&gt;</code> or <code>/open/iptv?url=&lt;url&gt;</code> — Import M3U IPTV channels and EPG feeds.</li>
              <li><code>/open/subtitle?url=&lt;url&gt;</code> — Attach external SRT, VTT, TTML, or ASS/SSA subtitles.</li>
              <li><code>/open/queue?url=&lt;url&gt;</code> — Append an item to the playback queue.</li>
              <li><code>/open/settings</code> — Jump straight into playback and audio booster settings.</li>
            </ul>
          </div>
        </details>
      </div>
    </section>
  `;

  return renderPageShell({
    title: "PrismPlay — Android Media Player",
    bodyHtml,
    scriptText: "",
    nonce,
  });
}

function renderDeepLinkPage({
  route,
  meta,
  rawSearch,
  targetUrl,
  customTitle,
  timestampLabel,
  hasSubtitle,
  isAndroid,
  shouldAutoLaunch,
  canonicalUrl,
  fallbackUrl,
  releaseInfo,
  nonce,
}) {
  const schemeUrl = buildPrismPlaySchemeUrl(route, rawSearch);
  const intentUrl = buildAndroidIntentUrl(route, rawSearch, fallbackUrl);
  const primaryHref = isAndroid ? intentUrl : schemeUrl;

  const versionBadge = releaseInfo.versionTag
    ? `<span class="badge ok">${escapeHtml(releaseInfo.versionTag)}</span>`
    : `<span class="badge">Android App</span>`;

  const downloadLabel = releaseInfo.isDirectApk && releaseInfo.versionTag
    ? `Download Latest APK (${escapeHtml(releaseInfo.versionTag)})`
    : "Download Latest APK";

  const statusHtml = shouldAutoLaunch
    ? `<div id="launch-status" class="status-banner" role="status" aria-live="polite">
        <span class="spinner" aria-hidden="true"></span>
        <span>Opening PrismPlay… If it doesn’t launch automatically, tap <strong>Open in PrismPlay</strong> or install the latest APK below.</span>
      </div>`
    : isAndroid
      ? `<div id="launch-status" class="status-banner" role="status" aria-live="polite">
          <span>PrismPlay wasn’t opened automatically. Tap <strong>Open in PrismPlay</strong> if installed, or download the latest APK.</span>
        </div>`
      : "";

  const metaRows = [];
  metaRows.push(
    `<div class="meta-row"><span class="meta-key">Action</span><span class="meta-val">${escapeHtml(route)}</span></div>`
  );
  if (customTitle) {
    metaRows.push(
      `<div class="meta-row"><span class="meta-key">Title</span><span class="meta-val">${escapeHtml(customTitle.slice(0, 120))}</span></div>`
    );
  }
  if (targetUrl) {
    metaRows.push(
      `<div class="meta-row"><span class="meta-key">Media</span><span class="meta-val">${escapeHtml(sanitizeDisplayTarget(targetUrl))}</span></div>`
    );
  }
  if (timestampLabel) {
    metaRows.push(
      `<div class="meta-row"><span class="meta-key">Start At</span><span class="meta-val">${escapeHtml(timestampLabel)}</span></div>`
    );
  }
  if (hasSubtitle) {
    metaRows.push(
      `<div class="meta-row"><span class="meta-key">Subtitles</span><span class="meta-val">Included</span></div>`
    );
  }

  const missingMediaNote =
    meta.requiresMedia && !targetUrl
      ? `<div class="badge-row"><span class="badge warn">No media URL parameter provided</span></div>`
      : "";

  const bodyHtml = `
    <div class="badge-row">
      <span class="badge">${escapeHtml(meta.label)}</span>
      ${versionBadge}
    </div>
    ${missingMediaNote}
    ${statusHtml}
    <h2>${escapeHtml(customTitle ? customTitle.slice(0, 80) : meta.label)}</h2>
    <p class="lead">${escapeHtml(meta.description)}</p>
    <div class="meta-box" aria-label="Link details">
      ${metaRows.join("")}
    </div>
    <div class="actions"
      id="launch-config"
      data-android="${isAndroid ? "1" : "0"}"
      data-auto-launch="${shouldAutoLaunch ? "1" : "0"}"
      data-intent-url="${escapeHtml(intentUrl)}"
      data-scheme-url="${escapeHtml(schemeUrl)}"
      data-copy-url="${escapeHtml(canonicalUrl)}">
      <a id="open-app" class="btn btn-primary" href="${escapeHtml(primaryHref)}">Open in PrismPlay</a>
      <a class="btn btn-secondary" href="${escapeHtml(releaseInfo.downloadUrl)}" rel="noopener noreferrer">${downloadLabel}</a>
      <div class="btn-row">
        <button id="copy-link" type="button" class="btn btn-ghost">Copy Link</button>
        <a class="btn btn-ghost" href="${escapeHtml(releaseInfo.releasePageUrl)}" rel="noopener noreferrer">Release Notes</a>
      </div>
    </div>
    <p class="helper-note">
      ${isAndroid
        ? "Don’t have PrismPlay yet? Download the latest release APK above and open this link again."
        : "On desktop? Copy this link or open it on an Android device with PrismPlay installed."}
    </p>
  `;

  // Static inline script: reads only escaped data-* attributes (no untrusted string interpolation).
  const scriptText = `(function () {
  var cfg = document.getElementById("launch-config");
  if (!cfg) return;
  var copyBtn = document.getElementById("copy-link");
  var copyUrl = cfg.getAttribute("data-copy-url") || window.location.href;
  if (copyBtn) {
    copyBtn.addEventListener("click", function () {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(copyUrl).then(function () {
          copyBtn.textContent = "Copied!";
          setTimeout(function () { copyBtn.textContent = "Copy Link"; }, 1800);
        }).catch(function () {
          copyBtn.textContent = "Copy failed";
        });
      } else {
        copyBtn.textContent = "Select URL bar";
      }
    });
  }
  var isAndroid = cfg.getAttribute("data-android") === "1";
  var shouldAuto = cfg.getAttribute("data-auto-launch") === "1";
  var intentUrl = cfg.getAttribute("data-intent-url");
  var statusEl = document.getElementById("launch-status");
  if (isAndroid && shouldAuto && intentUrl) {
    var key = "prismplay_attempted_" + window.location.pathname + window.location.search;
    var already = false;
    try {
      already = window.sessionStorage.getItem(key) === "1";
      if (!already) window.sessionStorage.setItem(key, "1");
    } catch (e) {}
    if (!already) {
      var leftPage = false;
      document.addEventListener("visibilitychange", function () {
        if (document.hidden) leftPage = true;
      });
      setTimeout(function () {
        window.location.href = intentUrl;
      }, 150);
      setTimeout(function () {
        if (!leftPage && statusEl) {
          statusEl.textContent = "PrismPlay didn’t open automatically. Tap Open in PrismPlay if installed, or download the latest APK below.";
        }
      }, 2200);
    } else if (statusEl) {
      statusEl.textContent = "Tap Open in PrismPlay if installed, or download the latest APK below.";
    }
  }
})();`;

  return renderPageShell({
    title: `${meta.label} — PrismPlay`,
    bodyHtml,
    scriptText,
    nonce,
  });
}

function renderErrorPage({ status, badge, heading, message, details, releaseInfo, nonce }) {
  const detailsHtml = details
    ? `<div class="meta-box"><div class="meta-row"><span class="meta-key">Details</span><span class="meta-val">${escapeHtml(details)}</span></div></div>`
    : "";

  const routesHtml =
    status === 404
      ? `<div class="routes-grid" aria-label="Valid routes">
          <a class="route-chip" href="/open">/open</a>
          <a class="route-chip" href="/PrismPlay/open">/PrismPlay/open</a>
          <a class="route-chip" href="/prismplay/open">/prismplay/open</a>
          <a class="route-chip" href="/prismplay/open/stream">/stream</a>
          <a class="route-chip" href="/prismplay/open/playlist">/playlist</a>
          <a class="route-chip" href="/prismplay/open/history">/history</a>
        </div>`
      : "";

  const bodyHtml = `
    <div class="badge-row">
      <span class="badge err">HTTP ${escapeHtml(String(status))}</span>
      <span class="badge">${escapeHtml(badge)}</span>
    </div>
    <h2>${escapeHtml(heading)}</h2>
    <p class="lead">${escapeHtml(message)}</p>
    ${detailsHtml}
    ${routesHtml}
    <div class="actions" style="margin-top: 18px;">
      <a class="btn btn-primary" href="/open">Open PrismPlay Hub</a>
      <a class="btn btn-secondary" href="${escapeHtml(releaseInfo?.downloadUrl || RELEASES_LATEST_URL)}" rel="noopener noreferrer">Download Latest APK</a>
    </div>
  `;

  return renderPageShell({
    title: `${status} ${heading} — PrismPlay`,
    bodyHtml,
    scriptText: "",
    nonce,
  });
}

async function handleDeepLinkRequest(request, url, routeInfo, env, fetchImpl, isHead) {
  const nonce = generateNonce();
  const userAgent = request.headers.get("User-Agent") || "";
  const isAndroid = isAndroidUserAgent(userAgent);
  const rawSearch = stripNoAutoParam(url.search);
  const noAuto = url.searchParams.get(BLOCKED_AUTO_LAUNCH_PARAM) === "1";

  const hasMediaParam = Boolean(
    url.searchParams.get("url") ||
      url.searchParams.get("uri") ||
      url.searchParams.get("src") ||
      url.searchParams.get("video")
  );

  let effectiveRoute = routeInfo.explicitRoute;
  if (!effectiveRoute) {
    effectiveRoute = hasMediaParam ? "play" : "history";
  }

  const meta = ROUTE_META[effectiveRoute];
  if (!meta) {
    const releaseInfo = await fetchLatestReleaseInfo(env, fetchImpl);
    const html = renderErrorPage({
      status: 404,
      badge: "Unknown Route",
      heading: "Deep-Link Route Not Found",
      message: "This PrismPlay link uses a route that isn’t supported. Choose one of the valid routes below.",
      details: `Unsupported route: ${effectiveRoute.slice(0, 64)}`,
      releaseInfo,
      nonce,
    });
    return respond(html, 404, baseSecurityHeaders(nonce), isHead);
  }

  const rawTarget =
    url.searchParams.get("url") ||
    url.searchParams.get("uri") ||
    url.searchParams.get("src") ||
    url.searchParams.get("video") ||
    "";

  let parsedTargetUrl = null;
  if (rawTarget) {
    parsedTargetUrl = validateSafeExternalUrl(rawTarget, false);
    if (!parsedTargetUrl) {
      const releaseInfo = await fetchLatestReleaseInfo(env, fetchImpl);
      const html = renderErrorPage({
        status: 400,
        badge: "Invalid Media URL",
        heading: "Unsupported Media Link",
        message: "PrismPlay web links only accept http, https, rtsp, or rtsps media URLs.",
        details: "Blocked or malformed URL parameter.",
        releaseInfo,
        nonce,
      });
      return respond(html, 400, baseSecurityHeaders(nonce), isHead);
    }
  }

  const rawSub = url.searchParams.get("sub") || url.searchParams.get("subtitle") || "";
  const hasSubtitle = Boolean(rawSub && validateSafeExternalUrl(rawSub, false));

  const customTitle = (url.searchParams.get("title") || url.searchParams.get("name") || "").trim() || null;
  const timestampLabel = formatTimestampLabel(
    url.searchParams.get("t") ||
      url.searchParams.get("time") ||
      url.searchParams.get("start") ||
      url.searchParams.get("pos")
  );

  const canonicalUrl = `${url.origin}${url.pathname}${rawSearch}`;
  const fallbackUrl = buildFallbackUrl(new URL(canonicalUrl));
  const releaseInfo = await fetchLatestReleaseInfo(env, fetchImpl);

  const shouldAutoLaunch = isAndroid && !noAuto && (hasMediaParam || effectiveRoute === "settings" || effectiveRoute === "history" || Boolean(routeInfo.explicitRoute));

  const html = renderDeepLinkPage({
    route: effectiveRoute,
    meta,
    rawSearch,
    targetUrl: parsedTargetUrl,
    customTitle,
    timestampLabel,
    hasSubtitle,
    isAndroid,
    shouldAutoLaunch,
    canonicalUrl,
    fallbackUrl,
    releaseInfo,
    nonce,
  });

  const headers = baseSecurityHeaders(nonce);
  headers.set("Cache-Control", "no-store");
  return respond(html, 200, headers, isHead);
}

export async function handleRequest(request, env = {}, _ctx = null, fetchImpl = null) {
  const method = (request.method || "GET").toUpperCase();
  const isHead = method === "HEAD";
  const url = new URL(request.url);
  const pathname = url.pathname || "/";
  const lowerPath = pathname.toLowerCase();

  // Digital Asset Links endpoints
  if (lowerPath === "/.well-known/assetlinks.json" || lowerPath === "/assetlinks.json") {
    if (method !== "GET" && method !== "HEAD") {
      const headers = new Headers();
      headers.set("Content-Type", "application/json; charset=utf-8");
      headers.set("Allow", "GET, HEAD");
      headers.set("X-Content-Type-Options", "nosniff");
      return respond(JSON.stringify({ error: "Method Not Allowed" }), 405, headers, isHead);
    }
    return handleAssetLinks(url, env, isHead);
  }

  if (method !== "GET" && method !== "HEAD") {
    const nonce = generateNonce();
    const headers = baseSecurityHeaders(nonce);
    headers.set("Allow", "GET, HEAD");
    const html = renderErrorPage({
      status: 405,
      badge: "Method Not Allowed",
      heading: "Unsupported Request Method",
      message: "This endpoint only accepts GET and HEAD requests.",
      details: `Method: ${method}`,
      releaseInfo: { downloadUrl: RELEASES_LATEST_URL },
      nonce,
    });
    return respond(html, 405, headers, isHead);
  }

  try {
    // Root landing page
    if (pathname === "/" || pathname === "/index.html") {
      const nonce = generateNonce();
      const releaseInfo = await fetchLatestReleaseInfo(env, fetchImpl);
      const html = renderHomePage({
        userAgent: request.headers.get("User-Agent") || "",
        releaseInfo,
        nonce,
      });
      const headers = baseSecurityHeaders(nonce);
      headers.set("Cache-Control", "public, max-age=120");
      return respond(html, 200, headers, isHead);
    }

    // PrismPlay deep-link routes: /open, /PrismPlay/open, /prismplay/open (+ optional sub-route)
    const routeInfo = parseAppLinkPath(pathname);
    if (routeInfo.matched) {
      return await handleDeepLinkRequest(request, url, routeInfo, env, fetchImpl, isHead);
    }

    // Block internal static config/dotfiles from public exposure
    const isHiddenFile = pathname.split("/").some((segment) => segment.startsWith(".") && segment.length > 1);
    if (STATIC_DENYLIST.has(lowerPath) || isHiddenFile) {
      const nonce = generateNonce();
      const releaseInfo = await fetchLatestReleaseInfo(env, fetchImpl);
      const html = renderErrorPage({
        status: 404,
        badge: "Not Found",
        heading: "Page Not Found",
        message: "The requested PrismPlay URL does not exist.",
        details: pathname.slice(0, 120),
        releaseInfo,
        nonce,
      });
      return respond(html, 404, baseSecurityHeaders(nonce), isHead);
    }

    // Try serving legitimate static assets from ./docs if bound
    if (env && env.ASSETS && typeof env.ASSETS.fetch === "function") {
      const assetRes = await env.ASSETS.fetch(request);
      if (assetRes && assetRes.status !== 404) {
        const resHeaders = new Headers(assetRes.headers);
        resHeaders.set("X-Content-Type-Options", "nosniff");
        resHeaders.set("Referrer-Policy", "strict-origin-when-cross-origin");
        return new Response(isHead ? null : assetRes.body, {
          status: assetRes.status,
          statusText: assetRes.statusText,
          headers: resHeaders,
        });
      }
    }

    // Custom 404 fallback page
    const nonce = generateNonce();
    const releaseInfo = await fetchLatestReleaseInfo(env, fetchImpl);
    const html = renderErrorPage({
      status: 404,
      badge: "Not Found",
      heading: "Page Not Found",
      message: "We couldn’t find that PrismPlay page or deep link. Use one of the supported links below.",
      details: pathname.slice(0, 120),
      releaseInfo,
      nonce,
    });
    return respond(html, 404, baseSecurityHeaders(nonce), isHead);
  } catch {
    const nonce = generateNonce();
    const html = renderErrorPage({
      status: 500,
      badge: "Server Error",
      heading: "Something Went Wrong",
      message: "PrismPlay encountered an unexpected error while rendering this page. You can still download the latest APK directly from GitHub.",
      details: null,
      releaseInfo: { downloadUrl: RELEASES_LATEST_URL },
      nonce,
    });
    return respond(html, 500, baseSecurityHeaders(nonce), isHead);
  }
}

export default {
  async fetch(request, env, ctx) {
    return handleRequest(request, env, ctx, null);
  },
};
