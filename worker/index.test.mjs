import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import {
  APP_PACKAGE,
  RELEASES_LATEST_URL,
  RELEASE_SHA256_FINGERPRINT,
  handleRequest,
  parseAppLinkPath,
  stripNoAutoParam,
} from "./index.js";

const HOST = "https://prismplay.arctixapis.workers.dev";
const DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36";
const ANDROID_UA = "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36";

const docsDir = path.resolve(process.cwd(), "docs");

function createMockAssetsEnv({ overrideAssetLinks = null, disableGithub = true } = {}) {
  return {
    DISABLE_GITHUB_RELEASE_LOOKUP: disableGithub ? "true" : "false",
    ASSETS: {
      async fetch(req) {
        const reqUrl = new URL(req.url);
        if (overrideAssetLinks && reqUrl.pathname === "/.well-known/assetlinks.json") {
          return overrideAssetLinks();
        }
        const safePath = path.normalize(reqUrl.pathname).replace(/^(\.\.(\/|\\|$))+/, "");
        const candidate = path.join(docsDir, safePath);
        if (fs.existsSync(candidate) && fs.statSync(candidate).isFile()) {
          const body = fs.readFileSync(candidate);
          const ext = path.extname(candidate).toLowerCase();
          const type =
            ext === ".json"
              ? "application/json; charset=utf-8"
              : ext === ".html"
                ? "text/html; charset=utf-8"
                : "application/octet-stream";
          return new Response(body, { status: 200, headers: { "Content-Type": type } });
        }
        return new Response("Not Found", { status: 404 });
      },
    },
  };
}

function makeRequest(urlPath, { method = "GET", ua = DESKTOP_UA } = {}) {
  return new Request(`${HOST}${urlPath}`, {
    method,
    headers: { "User-Agent": ua },
  });
}

test("parseAppLinkPath handles /open, /PrismPlay/open, /prismplay/open, and sub-routes", () => {
  assert.deepEqual(parseAppLinkPath("/open"), {
    matched: true,
    prefix: "/open",
    explicitRoute: null,
    route: null,
    extraSegments: [],
  });
  assert.deepEqual(parseAppLinkPath("/PrismPlay/open/"), {
    matched: true,
    prefix: "/prismplay/open",
    explicitRoute: null,
    route: null,
    extraSegments: [],
  });
  assert.deepEqual(parseAppLinkPath("/prismplay/open/stream"), {
    matched: true,
    prefix: "/prismplay/open",
    explicitRoute: "stream",
    route: "stream",
    extraSegments: [],
  });
  assert.deepEqual(parseAppLinkPath("/PRISMPLAY/OPEN/Queue/extra"), {
    matched: true,
    prefix: "/prismplay/open",
    explicitRoute: "queue",
    route: "queue",
    extraSegments: ["extra"],
  });
  assert.equal(parseAppLinkPath("/other/path").matched, false);
  assert.equal(parseAppLinkPath("/opener").matched, false);
});

test("stripNoAutoParam removes only no_auto and preserves other params verbatim", () => {
  assert.equal(stripNoAutoParam("?url=https%3A%2F%2Fcdn.example.com%2Fa.mp4%3Ftoken%3D1%26b%3D2&no_auto=1&t=45"), "?url=https%3A%2F%2Fcdn.example.com%2Fa.mp4%3Ftoken%3D1%26b%3D2&t=45");
  assert.equal(stripNoAutoParam("?no_auto=1"), "");
  assert.equal(stripNoAutoParam(""), "");
});

test("GET / renders polished landing page with APK download link and FAQ section", async () => {
  const res = await handleRequest(makeRequest("/"), createMockAssetsEnv());
  assert.equal(res.status, 200);
  assert.match(res.headers.get("content-type"), /^text\/html; charset=utf-8/i);
  assert.equal(res.headers.get("x-content-type-options"), "nosniff");
  const html = await res.text();
  assert.match(html, /PrismPlay/);
  assert.ok(html.includes(RELEASES_LATEST_URL));
  assert.ok(html.includes("Download Latest APK"));
  assert.ok(html.includes("/prismplay/open"));
  assert.ok(html.includes('id="faq"'), "Landing page must include FAQ section");
  assert.ok(html.includes("Frequently Asked Questions"), "Landing page must display FAQ title");
  assert.ok(html.includes("How do I install the PrismPlay APK on Android?"), "FAQ must cover APK installation");
  assert.ok(html.includes("Why does Android warn that the file &quot;might be harmful&quot;?"), "FAQ must explain Play Protect / unknown app notice");
  assert.ok(html.includes("How do PrismPlay deep links and App Links work?"), "FAQ must cover deep link usage");
  assert.ok(html.includes("Why does a deep link open in my browser instead of the app?"), "FAQ must explain Android 12+ Open by default setup");
  assert.ok(html.includes('href="/#faq">FAQ</a>'), "Footer must link to FAQ");
});

test("GET /open, /PrismPlay/open, and /prismplay/open return direct HTTP 200 landing pages (no 307 redirect)", async () => {
  for (const routePath of ["/open", "/open/", "/PrismPlay/open", "/PrismPlay/open/", "/prismplay/open", "/prismplay/open/"]) {
    const res = await handleRequest(makeRequest(routePath), createMockAssetsEnv());
    assert.equal(res.status, 200, `Expected 200 for ${routePath}`);
    const html = await res.text();
    assert.ok(html.includes("Open in PrismPlay"), `Missing open CTA for ${routePath}`);
    assert.ok(html.includes("Download Latest APK"), `Missing download CTA for ${routePath}`);
    assert.ok(html.includes('href="prismplay://history"'), `Bare ${routePath} should open prismplay://history cleanly`);
    assert.ok(html.includes('data-auto-launch="0"'), `Desktop ${routePath} should not auto-launch`);
  }
});

test("preserves all deep-link query parameters verbatim on desktop and Android", async () => {
  const query = "?url=https%3A%2F%2Fcdn.example.com%2Flive.m3u8%3Ftoken%3Dabc%26sig%3Dxyz&t=95&title=Live%20Match&sub=https%3A%2F%2Fcdn.example.com%2Fen.srt";
  const desktopRes = await handleRequest(makeRequest(`/prismplay/open/stream${query}`, { ua: DESKTOP_UA }), createMockAssetsEnv());
  assert.equal(desktopRes.status, 200);
  const desktopHtml = await desktopRes.text();
  const expectedScheme = `prismplay://stream${query}`;
  assert.ok(desktopHtml.includes(expectedScheme.replaceAll("&", "&amp;")), "Desktop page must preserve full query string in prismplay:// href");
  assert.ok(desktopHtml.includes("01:35"), "Should display formatted start timestamp");
  assert.ok(desktopHtml.includes("Included"), "Should show subtitle indicator");
  assert.ok(desktopHtml.includes('data-auto-launch="0"'));

  const androidRes = await handleRequest(makeRequest(`/PrismPlay/open/stream${query}`, { ua: ANDROID_UA }), createMockAssetsEnv());
  assert.equal(androidRes.status, 200);
  const androidHtml = await androidRes.text();
  assert.ok(androidHtml.includes('data-auto-launch="1"'), "Android page should enable one-shot auto-launch");
  assert.ok(androidHtml.includes(`intent://stream${query.replaceAll("&", "&amp;")}#Intent;scheme=prismplay;package=${APP_PACKAGE};S.browser_fallback_url=`), "Android page must build safe intent:// URI with fallback");
  assert.ok(androidHtml.includes("no_auto%3D1"), "Fallback URL must set no_auto=1 to prevent redirect loops");
});

test("Android no_auto=1 prevents redirect loop and is stripped from app URI", async () => {
  const res = await handleRequest(
    makeRequest("/prismplay/open/play?url=https%3A%2F%2Fcdn.example.com%2Fclip.mp4&t=12&no_auto=1", { ua: ANDROID_UA }),
    createMockAssetsEnv()
  );
  assert.equal(res.status, 200);
  const html = await res.text();
  assert.ok(html.includes('data-auto-launch="0"'));
  assert.ok(html.includes('data-scheme-url="prismplay://play?url=https%3A%2F%2Fcdn.example.com%2Fclip.mp4&amp;t=12"'));
});

test("all documented PrismPlay routes return HTTP 200", async () => {
  const routes = [
    "/open/play?url=https%3A%2F%2Fcdn.example.com%2Fv.mp4",
    "/open/stream?url=https%3A%2F%2Fcdn.example.com%2Flive.m3u8",
    "/open/watch?url=https%3A%2F%2Fcdn.example.com%2Fv.mp4",
    "/open/open?url=https%3A%2F%2Fcdn.example.com%2Fv.mp4",
    "/PrismPlay/open/queue?url=https%3A%2F%2Fcdn.example.com%2Fv2.mkv",
    "/prismplay/open/playlist?url=https%3A%2F%2Fcdn.example.com%2Flist.m3u",
    "/prismplay/open/iptv?url=https%3A%2F%2Fcdn.example.com%2Flist.m3u",
    "/prismplay/open/m3u?url=https%3A%2F%2Fcdn.example.com%2Flist.m3u",
    "/prismplay/open/subtitle?url=https%3A%2F%2Fcdn.example.com%2Fen.srt",
    "/prismplay/open/subtitles?url=https%3A%2F%2Fcdn.example.com%2Fen.vtt",
    "/prismplay/open/sub?url=https%3A%2F%2Fcdn.example.com%2Fen.ass",
    "/prismplay/open/history",
    "/prismplay/open/settings",
  ];
  for (const r of routes) {
    const res = await handleRequest(makeRequest(r), createMockAssetsEnv());
    assert.equal(res.status, 200, `Expected 200 for ${r}`);
  }
});

test("/.well-known/assetlinks.json and /assetlinks.json return valid JSON with CORS & fallback", async () => {
  for (const p of ["/.well-known/assetlinks.json", "/assetlinks.json"]) {
    const res = await handleRequest(makeRequest(p), createMockAssetsEnv());
    assert.equal(res.status, 200, `Expected 200 for ${p}`);
    assert.equal(res.headers.get("content-type"), "application/json; charset=utf-8");
    assert.equal(res.headers.get("access-control-allow-origin"), "*");
    assert.equal(res.headers.get("x-content-type-options"), "nosniff");
    const json = await res.json();
    assert.equal(json[0].target.package_name, APP_PACKAGE);
    assert.ok(json[0].target.sha256_cert_fingerprints.includes(RELEASE_SHA256_FINGERPRINT));
  }

  // Fallback when ASSETS binding fails
  const fallbackRes = await handleRequest(
    makeRequest("/.well-known/assetlinks.json"),
    createMockAssetsEnv({ overrideAssetLinks: () => new Response("err", { status: 500 }) })
  );
  assert.equal(fallbackRes.status, 200);
  const fallbackJson = await fallbackRes.json();
  assert.equal(fallbackJson[0].target.package_name, APP_PACKAGE);
});

test("escapes XSS payloads and rejects unsafe media schemes with HTTP 400", async () => {
  const xssRes = await handleRequest(
    makeRequest(`/prismplay/open/play?url=https%3A%2F%2Fcdn.example.com%2Fclip.mp4&title=${encodeURIComponent('<script>alert("xss")</script>')}`),
    createMockAssetsEnv()
  );
  assert.equal(xssRes.status, 200);
  const xssHtml = await xssRes.text();
  assert.ok(!xssHtml.includes('<script>alert("xss")</script>'), "Raw script tag must never appear in HTML");
  assert.ok(xssHtml.includes("&lt;script&gt;alert(&quot;xss&quot;)&lt;/script&gt;"), "Payload must be HTML-escaped");

  // CSP nonce matches inline script nonce
  const csp = xssRes.headers.get("content-security-policy") || "";
  const nonceMatch = csp.match(/'nonce-([a-f0-9]+)'/);
  assert.ok(nonceMatch, "CSP must declare script nonce");
  assert.ok(xssHtml.includes(`<script nonce="${nonceMatch[1]}">`), "Inline script must use matching CSP nonce");

  for (const badUrl of ["javascript:alert(1)", "data:text/html,<script>alert(1)</script>", "file:///etc/passwd"]) {
    const badRes = await handleRequest(
      makeRequest(`/prismplay/open/play?url=${encodeURIComponent(badUrl)}`),
      createMockAssetsEnv()
    );
    assert.equal(badRes.status, 400, `Expected 400 for blocked URL ${badUrl}`);
    const badHtml = await badRes.text();
    assert.ok(!badHtml.includes(badUrl), "Blocked payload must not be reflected verbatim");
  }
});

test("returns proper 404, 405, and HEAD responses", async () => {
  const notFoundRes = await handleRequest(makeRequest("/does-not-exist"), createMockAssetsEnv());
  assert.equal(notFoundRes.status, 404);
  assert.match(await notFoundRes.text(), /Page Not Found/);

  const unknownRouteRes = await handleRequest(makeRequest("/prismplay/open/nonexistent"), createMockAssetsEnv());
  assert.equal(unknownRouteRes.status, 404);
  assert.match(await unknownRouteRes.text(), /Deep-Link Route Not Found/);

  const configBlockedRes = await handleRequest(makeRequest("/_headers"), createMockAssetsEnv());
  assert.equal(configBlockedRes.status, 404);

  const postRes = await handleRequest(makeRequest("/prismplay/open", { method: "POST" }), createMockAssetsEnv());
  assert.equal(postRes.status, 405);
  assert.equal(postRes.headers.get("allow"), "GET, HEAD");

  const assetPostRes = await handleRequest(makeRequest("/.well-known/assetlinks.json", { method: "POST" }), createMockAssetsEnv());
  assert.equal(assetPostRes.status, 405);
  assert.equal(assetPostRes.headers.get("allow"), "GET, HEAD");

  const headRes = await handleRequest(makeRequest("/prismplay/open", { method: "HEAD" }), createMockAssetsEnv());
  assert.equal(headRes.status, 200);
  assert.equal(await headRes.text(), "");
});

test("enriches Download Latest APK button from GitHub API and falls back cleanly on error", async () => {
  const mockedFetch = async () =>
    new Response(
      JSON.stringify({
        tag_name: "v4.4.4-build.143.1",
        html_url: "https://github.com/Arctixgh/PrismPlay/releases/tag/v4.4.4-build.143.1",
        assets: [
          {
            name: "PrismPlay-v4.4.4-universal-release-build-143.apk",
            browser_download_url:
              "https://github.com/Arctixgh/PrismPlay/releases/download/v4.4.4-build.143.1/PrismPlay-v4.4.4-universal-release-build-143.apk",
          },
        ],
      }),
      { status: 200, headers: { "Content-Type": "application/json" } }
    );

  const okRes = await handleRequest(
    makeRequest("/prismplay/open"),
    createMockAssetsEnv({ disableGithub: false }),
    null,
    mockedFetch
  );
  assert.equal(okRes.status, 200);
  const okHtml = await okRes.text();
  assert.ok(okHtml.includes("Download Latest APK (v4.4.4)"));
  assert.ok(okHtml.includes("PrismPlay-v4.4.4-universal-release-build-143.apk"));

  const failingFetch = async () => {
    throw new Error("network down");
  };
  const fallbackRes = await handleRequest(
    makeRequest("/prismplay/open"),
    createMockAssetsEnv({ disableGithub: false }),
    null,
    failingFetch
  );
  assert.equal(fallbackRes.status, 200);
  const fallbackHtml = await fallbackRes.text();
  assert.ok(fallbackHtml.includes(RELEASES_LATEST_URL));
});
