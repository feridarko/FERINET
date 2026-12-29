/**
 * FERINET central subscription relay.
 *
 * Configure SUBSCRIPTION_URL as a Worker Secret in Cloudflare.
 * Never commit the upstream subscription URL to this repository.
 */
const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, HEAD, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type",
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff"
};

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: cors });
    }

    if (url.pathname === "/health") {
      return new Response("FERINET subscription relay is online", {
        status: 200,
        headers: { ...cors, "Content-Type": "text/plain; charset=utf-8" }
      });
    }

    if (url.pathname !== "/" && url.pathname !== "/subscription") {
      return new Response("Not Found", {
        status: 404,
        headers: { ...cors, "Content-Type": "text/plain; charset=utf-8" }
      });
    }

    if (request.method !== "GET" && request.method !== "HEAD") {
      return new Response("Method Not Allowed", {
        status: 405,
        headers: { ...cors, "Allow": "GET, HEAD, OPTIONS" }
      });
    }

    if (!env.SUBSCRIPTION_URL) {
      return new Response("Subscription not configured", {
        status: 503,
        headers: { ...cors, "Content-Type": "text/plain; charset=utf-8" }
      });
    }

    let upstreamUrl;
    try {
      upstreamUrl = new URL(env.SUBSCRIPTION_URL);
      if (upstreamUrl.protocol !== "https:" && upstreamUrl.protocol !== "http:") {
        throw new Error("Unsupported protocol");
      }
    } catch {
      return new Response("Invalid subscription configuration", {
        status: 500,
        headers: { ...cors, "Content-Type": "text/plain; charset=utf-8" }
      });
    }

    try {
      const upstream = await fetch(upstreamUrl.toString(), {
        method: request.method,
        headers: { "User-Agent": "FERINET-Android/1.0", "Accept": "*/*" },
        redirect: "follow",
        signal: request.signal
      });

      if (!upstream.ok) {
        return new Response("Subscription provider error", {
          status: 502,
          headers: { ...cors, "Content-Type": "text/plain; charset=utf-8" }
        });
      }

      const headers = new Headers(cors);
      headers.set(
        "Content-Type",
        upstream.headers.get("Content-Type") || "text/plain; charset=utf-8"
      );
      const disposition = upstream.headers.get("Content-Disposition");
      if (disposition) headers.set("Content-Disposition", disposition);

      return new Response(request.method === "HEAD" ? null : upstream.body, {
        status: 200,
        headers
      });
    } catch {
      return new Response("Subscription unavailable", {
        status: 502,
        headers: { ...cors, "Content-Type": "text/plain; charset=utf-8" }
      });
    }
  }
};
