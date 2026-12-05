export interface Env {
  DB: D1Database;
  ADMIN_API_TOKEN: string;
}

type Plan = "NEX_4G_PREMIUM" | "NEX_5G_ULTIMATE";
type Purpose = "activate" | "logout";
type PublicJwk = JsonWebKey & { kty: "EC"; crv: "P-256"; x: string; y: string };

const encoder = new TextEncoder();
const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET,POST,OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type,Authorization",
  "Access-Control-Max-Age": "86400",
};

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", ...corsHeaders },
  });
}

function error(message: string, status = 400): Response {
  return json({ ok: false, error: message }, status);
}

function randomHex(bytes = 16): string {
  const data = crypto.getRandomValues(new Uint8Array(bytes));
  return [...data].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function toBase64(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary);
}

async function sha256(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(value));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function normalizeJwk(value: unknown): PublicJwk | null {
  if (!value || typeof value !== "object") return null;
  const jwk = value as Record<string, unknown>;
  if (jwk.kty !== "EC" || jwk.crv !== "P-256" ||
      typeof jwk.x !== "string" || typeof jwk.y !== "string" ||
      "d" in jwk || "key_ops" in jwk && Array.isArray(jwk.key_ops) && jwk.key_ops.includes("sign")) {
    return null;
  }
  return { kty: "EC", crv: "P-256", x: jwk.x, y: jwk.y, ext: true };
}

async function verifyProof(jwk: PublicJwk, message: string, signatureB64: string): Promise<boolean> {
  try {
    const key = await crypto.subtle.importKey("jwk", jwk, { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
    const signature = Uint8Array.from(atob(signatureB64), (c) => c.charCodeAt(0));
    return await crypto.subtle.verify({ name: "ECDSA", hash: "SHA-256" }, key, signature, encoder.encode(message));
  } catch {
    return false;
  }
}

function addCalendarMonths(startMs: number, months: number): number {
  const start = new Date(startMs);
  const day = start.getUTCDate();
  const target = new Date(Date.UTC(start.getUTCFullYear(), start.getUTCMonth() + months, 1,
    start.getUTCHours(), start.getUTCMinutes(), start.getUTCSeconds(), start.getUTCMilliseconds()));
  const lastDay = new Date(Date.UTC(target.getUTCFullYear(), target.getUTCMonth() + 1, 0)).getUTCDate();
  target.setUTCDate(Math.min(day, lastDay));
  return target.getTime();
}

async function readJson(request: Request): Promise<Record<string, unknown> | null> {
  try {
    const value = await request.json();
    return value && typeof value === "object" ? value as Record<string, unknown> : null;
  } catch {
    return null;
  }
}

async function createChallenge(request: Request, env: Env, purpose: Purpose): Promise<Response> {
  const body = await readJson(request);
  if (!body) return error("بدنه درخواست نامعتبر است.");
  const jwk = normalizeJwk(body.publicKeyJwk);
  if (!jwk) return error("کلید دستگاه معتبر نیست.");
  const publicKeyJson = JSON.stringify(jwk);
  const publicKeyHash = await sha256(publicKeyJson);
  const id = randomHex(16);
  const nonce = randomHex(32);
  const now = Date.now();
  await env.DB.prepare(
    "INSERT INTO device_challenges (id, purpose, nonce, device_public_key_hash, device_public_jwk, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?, ?)"
  ).bind(id, purpose, nonce, publicKeyHash, publicKeyJson, now, now + 5 * 60 * 1000).run();

  const message = `NEXVPN|${purpose}|${id}|${nonce}`;
  return json({ ok: true, challengeId: id, message, expiresInSeconds: 300 });
}

async function consumeChallenge(
  env: Env,
  challengeId: string,
  purpose: Purpose,
  signature: string,
): Promise<{ keyHash: string; jwk: PublicJwk } | null> {
  const challenge = await env.DB.prepare(
    "SELECT nonce, device_public_key_hash, device_public_jwk, expires_at, used_at FROM device_challenges WHERE id = ? AND purpose = ?"
  ).bind(challengeId, purpose).first<{
    nonce: string; device_public_key_hash: string; device_public_jwk: string; expires_at: number; used_at: number | null;
  }>();
  if (!challenge || challenge.used_at !== null || challenge.expires_at <= Date.now()) return null;

  let jwk: PublicJwk;
  try {
    jwk = JSON.parse(challenge.device_public_jwk) as PublicJwk;
  } catch {
    return null;
  }
  const message = `NEXVPN|${purpose}|${challengeId}|${challenge.nonce}`;
  if (!(await verifyProof(jwk, message, signature))) return null;
  return { keyHash: challenge.device_public_key_hash, jwk };
}

async function activate(request: Request, env: Env): Promise<Response> {
  const body = await readJson(request);
  if (!body || typeof body.code !== "string" || typeof body.challengeId !== "string" ||
      typeof body.signature !== "string") return error("اطلاعات فعال‌سازی ناقص است.");

  const code = body.code.trim().toUpperCase();
  if (!/^NEX-[A-F0-9]{20}$/.test(code)) return error("کد اشتراک نامعتبر است.");
  const proof = await consumeChallenge(env, body.challengeId, "activate", body.signature);
  if (!proof) return error("تأیید دستگاه ناموفق بود؛ دوباره تلاش کنید.", 401);

  const codeHash = await sha256(code);
  const now = Date.now();
  const sub = await env.DB.prepare(
    "SELECT plan, duration_months, activated_at, expires_at, device_public_key_hash, revoked_at FROM subscriptions WHERE code_hash = ?"
  ).bind(codeHash).first<{
    plan: Plan; duration_months: number; activated_at: number | null; expires_at: number | null;
    device_public_key_hash: string | null; revoked_at: number | null;
  }>();

  if (!sub || sub.revoked_at !== null) return error("کد اشتراک معتبر نیست.", 404);
  if (sub.expires_at !== null && sub.expires_at <= now) return error("اعتبار اشتراک به پایان رسیده است.", 410);
  if (sub.device_public_key_hash && sub.device_public_key_hash !== proof.keyHash) {
    return error("این اشتراک روی دستگاه دیگری فعال است. ابتدا از دستگاه قبلی خارج شوید.", 409);
  }

  const expiresAt = sub.expires_at ?? addCalendarMonths(now, sub.duration_months);
  const results = await env.DB.batch([
    env.DB.prepare(
      "UPDATE device_challenges SET used_at = ? WHERE id = ? AND purpose = 'activate' AND used_at IS NULL AND expires_at > ?"
    ).bind(now, body.challengeId, now),
    env.DB.prepare(
      "UPDATE subscriptions SET activated_at = COALESCE(activated_at, ?), expires_at = COALESCE(expires_at, ?), device_public_key_hash = ?, device_public_key_jwk = ? WHERE code_hash = ? AND revoked_at IS NULL AND (expires_at IS NULL OR expires_at > ?) AND (device_public_key_hash IS NULL OR device_public_key_hash = ?) AND EXISTS (SELECT 1 FROM device_challenges WHERE id = ? AND used_at = ?)"
    ).bind(now, expiresAt, proof.keyHash, JSON.stringify(proof.jwk), codeHash, now, proof.keyHash, body.challengeId, now),
  ]);

  if ((results[0]?.meta.changes ?? 0) !== 1 || (results[1]?.meta.changes ?? 0) !== 1) {
    return error("فعال‌سازی انجام نشد؛ وضعیت اشتراک را دوباره بررسی کنید.", 409);
  }

  const fresh = await env.DB.prepare(
    "SELECT plan, duration_months, activated_at, expires_at FROM subscriptions WHERE code_hash = ?"
  ).bind(codeHash).first<{ plan: Plan; duration_months: number; activated_at: number; expires_at: number }>();

  return json({
    ok: true,
    message: "اشتراک با موفقیت فعال شد.",
    plan: fresh?.plan,
    durationMonths: fresh?.duration_months,
    activatedAt: fresh?.activated_at,
    expiresAt: fresh?.expires_at,
  });
}

async function logout(request: Request, env: Env): Promise<Response> {
  const body = await readJson(request);
  if (!body || typeof body.code !== "string" || typeof body.challengeId !== "string" ||
      typeof body.signature !== "string") return error("اطلاعات خروج ناقص است.");

  const code = body.code.trim().toUpperCase();
  if (!/^NEX-[A-F0-9]{20}$/.test(code)) return error("درخواست خروج نامعتبر است.");
  const proof = await consumeChallenge(env, body.challengeId, "logout", body.signature);
  if (!proof) return error("تأیید دستگاه ناموفق بود؛ دوباره تلاش کنید.", 401);

  const codeHash = await sha256(code);
  const now = Date.now();
  const results = await env.DB.batch([
    env.DB.prepare(
      "UPDATE device_challenges SET used_at = ? WHERE id = ? AND purpose = 'logout' AND used_at IS NULL AND expires_at > ?"
    ).bind(now, body.challengeId, now),
    env.DB.prepare(
      "UPDATE subscriptions SET device_public_key_hash = NULL, device_public_key_jwk = NULL WHERE code_hash = ? AND device_public_key_hash = ? AND revoked_at IS NULL AND expires_at > ? AND EXISTS (SELECT 1 FROM device_challenges WHERE id = ? AND used_at = ?)"
    ).bind(codeHash, proof.keyHash, now, body.challengeId, now),
  ]);
  if ((results[0]?.meta.changes ?? 0) !== 1 || (results[1]?.meta.changes ?? 0) !== 1) {
    return error("خروج انجام نشد؛ این دستگاه مالک اشتراک فعال نیست.", 409);
  }
  return json({ ok: true, message: "از این دستگاه خارج شدید. اکنون می‌توانید روی دستگاه دیگری وارد شوید." });
}

async function createCodes(request: Request, env: Env): Promise<Response> {
  if (!env.ADMIN_API_TOKEN) return error("تنظیمات مدیر انجام نشده است.", 503);
  if (request.headers.get("Authorization") !== `Bearer ${env.ADMIN_API_TOKEN}`) {
    return error("دسترسی غیرمجاز است.", 401);
  }
  const body = await readJson(request);
  if (!body || !["NEX_4G_PREMIUM", "NEX_5G_ULTIMATE"].includes(String(body.plan)) ||
      ![1, 3, 6, 12].includes(Number(body.durationMonths))) {
    return error("پلن یا مدت اشتراک نامعتبر است.");
  }
  const count = Number(body.count ?? 1);
  if (!Number.isInteger(count) || count < 1 || count > 100) return error("تعداد کد باید بین ۱ تا ۱۰۰ باشد.");

  const plan = body.plan as Plan;
  const duration = Number(body.durationMonths);
  const createdAt = Date.now();
  const codes: string[] = [];
  for (let i = 0; i < count; i++) {
    const code = `NEX-${randomHex(10).toUpperCase()}`;
    const codeHash = await sha256(code);
    await env.DB.prepare(
      "INSERT INTO subscriptions (id, code_hash, plan, duration_months, created_at) VALUES (?, ?, ?, ?, ?)"
    ).bind(randomHex(16), codeHash, plan, duration, createdAt).run();
    codes.push(code);
  }
  return json({ ok: true, count: codes.length, codes }, 201);
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") return new Response(null, { headers: corsHeaders });
    const url = new URL(request.url);
    try {
      if (request.method === "GET" && url.pathname === "/health") {
        return json({ ok: true, service: "NEXVPN API", timestamp: Date.now() });
      }
      if (request.method === "POST" && url.pathname === "/api/challenge/activate") {
        return await createChallenge(request, env, "activate");
      }
      if (request.method === "POST" && url.pathname === "/api/challenge/logout") {
        return await createChallenge(request, env, "logout");
      }
      if (request.method === "POST" && url.pathname === "/api/activate") {
        return await activate(request, env);
      }
      if (request.method === "POST" && url.pathname === "/api/logout") {
        return await logout(request, env);
      }
      if (request.method === "POST" && url.pathname === "/admin/codes") {
        return await createCodes(request, env);
      }
      return error("مسیر موردنظر پیدا نشد.", 404);
    } catch (err) {
      // Do not leak database details or secrets to clients.
      console.error("NEXVPN API error", err);
      return error("خطای داخلی سرور رخ داد.", 500);
    }
  },
};
