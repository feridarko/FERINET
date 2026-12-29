const MAX_BYTES = 2 * 1024 * 1024;
const TIMEOUT_MS = 15000;

export default {
  async fetch(request, env) {
    const cors = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, OPTIONS",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    };

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: cors });
    }

    if (request.method !== "GET") {
      return new Response("Method not allowed", {
        status: 405,
        headers: { ...cors, Allow: "GET, OPTIONS" },
      });
    }

    const url = new URL(request.url);

    if (url.pathname === "/health") {
      return new Response("FERINET subscription relay is online", {
        status: 200,
        headers: { ...cors, "Content-Type": "text/plain; charset=utf-8" },
      });
    }

    if (url.pathname !== "/" && url.pathname !== "/subscription") {
      return new Response("Not found", { status: 404, headers: cors });
    }

    if (!env.SUB_URL_1) {
      return new Response("Subscription not configured", {
        status: 503,
        headers: cors,
      });
    }

    let upstreamUrl;
    try {
      upstreamUrl = new URL(env.SUB_URL_1);
      if (upstreamUrl.protocol !== "https:") {
        throw new Error("HTTPS required");
      }
    } catch {
      return new Response("Invalid subscription configuration", {
        status: 500,
        headers: cors,
      });
    }

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), TIMEOUT_MS);

    try {
      const upstream = await fetch(upstreamUrl.toString(), {
        method: "GET",
        headers: {
          "User-Agent": "FERINET/1.0",
          Accept: "*/*",
        },
        redirect: "follow",
        signal: controller.signal,
      });

      if (!upstream.ok) {
        return new Response("Upstream subscription error", {
          status: 502,
          headers: cors,
        });
      }

      const contentLength = Number(upstream.headers.get("content-length") || 0);
      if (contentLength > MAX_BYTES) {
        return new Response("Subscription too large", {
          status: 413,
          headers: cors,
        });
      }

      const source = await upstream.text();
      if (new TextEncoder().encode(source).length > MAX_BYTES) {
        return new Response("Subscription too large", {
          status: 413,
          headers: cors,
        });
      }

      let decoded = source.trim();
      try {
        decoded = atob(decoded.replace(/\s+/g, ""));
      } catch {
        // The upstream already returned plain-text subscription content.
      }

      const configs = decoded
        .split(/\r?\n/)
        .map((line) => line.trim())
        .filter((line) =>
          /^(vless|vmess|trojan|ss|shadowsocks):\/\//i.test(line)
        );

      const uniqueConfigs = [...new Set(configs)];

      if (uniqueConfigs.length === 0) {
        return new Response("No valid configurations found", {
          status: 502,
          headers: cors,
        });
      }

      return new Response(btoa(uniqueConfigs.join("\n")), {
        status: 200,
        headers: {
          ...cors,
          "Content-Type": "text/plain; charset=utf-8",
        },
      });
    } catch {
      return new Response("Subscription fetch failed", {
        status: 502,
        headers: cors,
      });
    } finally {
      clearTimeout(timer);
    }
  },
};
