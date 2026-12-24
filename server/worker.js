// We Chat backup endpoint.
//
// Stores one encrypted blob per recovery code. The code never reaches the
// server: the app sends sha256(code) as the key and the blob is already
// encrypted on the phone, so this Worker cannot read anyone's messages.

const MAX_BYTES = 24 * 1024 * 1024;

function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

function keyFrom(request) {
  const raw = (request.headers.get("x-backup-key") || "").trim().toLowerCase();
  return /^[0-9a-f]{64}$/.test(raw) ? raw : "";
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const key = keyFrom(request);

    if (url.pathname === "/" || url.pathname === "/health") {
      return json({ ok: true, service: "wchat-backup" });
    }
    if (url.pathname !== "/v1/blob") return json({ error: "not found" }, 404);
    if (!key) return json({ error: "bad key" }, 400);

    if (request.method === "PUT" || request.method === "POST") {
      const buf = await request.arrayBuffer();
      if (buf.byteLength === 0) return json({ error: "empty" }, 400);
      if (buf.byteLength > MAX_BYTES) return json({ error: "too large" }, 413);
      const at = Date.now();
      await env.BACKUP.put(key, buf, { metadata: { at, size: buf.byteLength } });
      return json({ ok: true, at, size: buf.byteLength });
    }

    if (request.method === "HEAD") {
      const meta = await env.BACKUP.getWithMetadata(key, { type: "arrayBuffer" });
      if (!meta.value) return new Response(null, { status: 404 });
      return new Response(null, {
        status: 200,
        headers: {
          "x-backup-at": String((meta.metadata && meta.metadata.at) || 0),
          "x-backup-size": String(meta.value.byteLength || 0),
        },
      });
    }

    if (request.method === "GET") {
      const got = await env.BACKUP.getWithMetadata(key, { type: "arrayBuffer" });
      if (!got.value) return json({ error: "no backup" }, 404);
      return new Response(got.value, {
        status: 200,
        headers: {
          "content-type": "application/octet-stream",
          "x-backup-at": String((got.metadata && got.metadata.at) || 0),
        },
      });
    }

    if (request.method === "DELETE") {
      await env.BACKUP.delete(key);
      return json({ ok: true });
    }

    return json({ error: "method" }, 405);
  },
};
