const MAX_SOURCE_BYTES = 2 * 1024 * 1024;
const MAX_OUTPUT_BYTES = 2 * 1024 * 1024;
const MAX_CONFIGS = 1200;
const SOURCE_TIMEOUT_MS = 12000;

const DEFAULT_SOURCES = [
  "https://raw.githubusercontent.com/morpheusadam/v2ray-config/main/subs/bundles/verified-iran.txt",
  "https://raw.githubusercontent.com/morpheusadam/v2ray-config/main/subs/bundles/verified-lite.txt",
  "https://raw.githubusercontent.com/imnocrew/vpn-configs/master/top100-vless.txt",
];

const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff",
};

function decodeSubscription(raw) {
  const text = raw.trim();
  if (/^(vless|vmess|trojan|ss|shadowsocks):\/\//im.test(text)) {
    return text;
  }

  try {
    const compact = text.replace(/\s+/g, "");
    const binary = atob(compact);
    const bytes = Uint8Array.from(binary, (char) => char.charCodeAt(0));
    return new TextDecoder().decode(bytes);
  } catch {
    return text;
  }
}

async function fetchSource(sourceUrl) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), SOURCE_TIMEOUT_MS);

  try {
    const response = await fetch(sourceUrl, {
      method: "GET",
      headers: {
        "User-Agent": "FERINET-Subscription-Relay/2.0",
        Accept: "text/plain,*/*",
      },
      redirect: "follow",
      signal: controller.signal,
    });

    if (!response.ok) return [];
    const declaredLength = Number(response.headers.get("content-length") || 0);
    if (declaredLength > MAX_SOURCE_BYTES) return [];

    const raw = await response.text();
    if (new TextEncoder().encode(raw).length > MAX_SOURCE_BYTES) return [];

    return decodeSubscription(raw)
      .split(/\r?\n/)
      .map((line) => line.trim())
      .filter((line) => /^(vless|vmess|trojan|ss|shadowsocks):\/\//i.test(line));
  } catch {
    return [];
  } finally {
    clearTimeout(timer);
  }
}

function encodeBase64Utf8(value) {
  const bytes = new TextEncoder().encode(value);
  let binary = "";
  const chunkSize = 0x8000;
  for (let offset = 0; offset < bytes.length; offset += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(offset, offset + chunkSize));
  }
  return btoa(binary);
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    if (request.method !== "GET") {
      return new Response("Method not allowed", {
        status: 405,
        headers: { ...CORS_HEADERS, Allow: "GET, OPTIONS" },
      });
    }

    const url = new URL(request.url);
    if (url.pathname === "/health") {
      return new Response("FERINET multi-source subscription relay is online", {
        status: 200,
        headers: { ...CORS_HEADERS, "Content-Type": "text/plain; charset=utf-8" },
      });
    }

    if (url.pathname !== "/" && url.pathname !== "/subscription") {
      return new Response("Not found", { status: 404, headers: CORS_HEADERS });
    }

    const sources = [...DEFAULT_SOURCES];
    if (env.SUB_URL_1) {
      try {
        const custom = new URL(env.SUB_URL_1);
        if (custom.protocol === "https:") sources.unshift(custom.toString());
      } catch {
        // Ignore an invalid optional custom source; public sources remain available.
      }
    }

    const results = await Promise.all(sources.map(fetchSource));
    const unique = [];
    const seen = new Set();

    for (const configs of results) {
      for (const config of configs) {
        const normalized = config.replace(/#.*$/, "");
        if (!seen.has(normalized)) {
          seen.add(normalized);
          unique.push(normalized);
          if (unique.length >= MAX_CONFIGS) break;
        }
      }
      if (unique.length >= MAX_CONFIGS) break;
    }

    if (unique.length === 0) {
      return new Response("No working subscription sources returned configurations", {
        status: 502,
        headers: CORS_HEADERS,
      });
    }

    const named = unique.map((config, index) => `${config}#FERICONF%20${index + 1}`);
    const payload = encodeBase64Utf8(named.join("\n"));
    if (new TextEncoder().encode(payload).length > MAX_OUTPUT_BYTES) {
      return new Response("Combined subscription too large", {
        status: 413,
        headers: CORS_HEADERS,
      });
    }

    return new Response(payload, {
      status: 200,
      headers: {
        ...CORS_HEADERS,
        "Content-Type": "text/plain; charset=utf-8",
        "X-FERINET-Config-Count": String(named.length),
        "X-FERINET-Source-Count": String(results.filter((items) => items.length > 0).length),
      },
    });
  },
};
