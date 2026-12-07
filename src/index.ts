import { handleConfigPanel } from "./config-panel";

export interface Env {
  DB: D1Database;
  ADMIN_API_TOKEN: string;
  CODE_ENCRYPTION_KEY: string;
  CF_ACCOUNT_1_API_TOKEN?: string;
  CF_ACCOUNT_2_API_TOKEN?: string;
  CF_ACCOUNT_3_API_TOKEN?: string;
  CF_ACCOUNT_4_API_TOKEN?: string;
  CF_ACCOUNT_5_API_TOKEN?: string;
  CF_ACCOUNT_6_API_TOKEN?: string;
  CF_ACCOUNT_7_API_TOKEN?: string;
  CF_ACCOUNT_8_API_TOKEN?: string;
}

type Plan = "NEX_4G_PREMIUM" | "NEX_5G_ULTIMATE";

function speedPolicyFor(plan: Plan) {
  return plan === "NEX_5G_ULTIMATE"
    ? { tier: plan, mode: "uncapped" as const, limitBps: null }
    : { tier: plan, mode: "capped" as const, limitBps: 2 * 1024 * 1024 };
}
type Purpose = "activate" | "logout";

function validCountryCode(value: unknown): value is string {
  return typeof value === "string" && /^[A-Z]{2}$/.test(value);
}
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

async function encryptCode(code: string, secret: string): Promise<string> {
  const keyBytes = await crypto.subtle.digest("SHA-256", encoder.encode(secret));
  const key = await crypto.subtle.importKey("raw", keyBytes, "AES-GCM", false, ["encrypt"]);
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const encrypted = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, encoder.encode(code));
  return toBase64(new Uint8Array([...iv, ...new Uint8Array(encrypted)]));
}

async function decryptCode(value: string, secret: string): Promise<string | null> {
  try {
    const raw = Uint8Array.from(atob(value), c => c.charCodeAt(0));
    const iv = raw.slice(0, 12);
    const ciphertext = raw.slice(12);
    const keyBytes = await crypto.subtle.digest("SHA-256", encoder.encode(secret));
    const key = await crypto.subtle.importKey("raw", keyBytes, "AES-GCM", false, ["decrypt"]);
    const clear = await crypto.subtle.decrypt({ name: "AES-GCM", iv }, key, ciphertext);
    return new TextDecoder().decode(clear);
  } catch { return null; }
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
    "INSERT INTO device_challenges (id, purpose, nonce, public_key_hash, public_key_jwk, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?, ?)"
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
    "SELECT nonce, public_key_hash, public_key_jwk, expires_at, used_at FROM device_challenges WHERE id = ? AND purpose = ?"
  ).bind(challengeId, purpose).first<{
    nonce: string; public_key_hash: string; public_key_jwk: string; expires_at: number; used_at: number | null;
  }>();
  if (!challenge || challenge.used_at !== null || challenge.expires_at <= Date.now()) return null;

  let jwk: PublicJwk;
  try {
    jwk = JSON.parse(challenge.public_key_jwk) as PublicJwk;
  } catch {
    return null;
  }
  const message = `NEXVPN|${purpose}|${challengeId}|${challenge.nonce}`;
  if (!(await verifyProof(jwk, message, signature))) return null;
  return { keyHash: challenge.public_key_hash, jwk };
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
    "SELECT plan, duration_months + bonus_months AS duration_months, activated_at, expires_at, device_public_key_hash, revoked_at FROM subscriptions WHERE code_hash = ?"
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
    "SELECT plan, duration_months + bonus_months AS duration_months, activated_at, expires_at FROM subscriptions WHERE code_hash = ?"
  ).bind(codeHash).first<{ plan: Plan; duration_months: number; activated_at: number; expires_at: number }>();

  return json({
    ok: true,
    message: "اشتراک با موفقیت فعال شد.",
    plan: fresh?.plan,
    allowedCountries: [],
    countryRestrictions: false,
    speedPolicy: fresh ? speedPolicyFor(fresh.plan) : null,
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


function isAdmin(request: Request, env: Env): boolean {
  return !!env.ADMIN_API_TOKEN && request.headers.get("Authorization") === `Bearer ${env.ADMIN_API_TOKEN}`;
}

async function listSubscriptions(request: Request, env: Env): Promise<Response> {
  if (!isAdmin(request, env)) return error("دسترسی غیرمجاز است.", 401);
  const url = new URL(request.url);
  const search = (url.searchParams.get("q") || "").trim().toUpperCase();
  const rows = await env.DB.prepare(
    "SELECT code_hash, code_ciphertext, plan, duration_months + bonus_months AS duration_months, created_at, activated_at, expires_at, revoked_at, device_public_key_hash FROM subscriptions ORDER BY created_at DESC LIMIT 500"
  ).all<{
    code_hash: string; code_ciphertext: string | null; plan: Plan; duration_months: number;
    created_at: number; activated_at: number | null; expires_at: number | null;
    revoked_at: number | null; device_public_key_hash: string | null;
  }>();
  const now = Date.now();
  const items = [];
  for (const row of rows.results || []) {
    const code = row.code_ciphertext && env.CODE_ENCRYPTION_KEY
      ? await decryptCode(row.code_ciphertext, env.CODE_ENCRYPTION_KEY) : null;
    if (search && !(code || "").includes(search) && !row.code_hash.includes(search.toLowerCase())) continue;
    const status = row.revoked_at !== null ? "revoked"
      : row.activated_at === null ? "unused"
      : (row.expires_at || 0) <= now ? "expired" : "active";
    items.push({
      id: row.code_hash,
      code: code || null,
      legacy: !code,
      plan: row.plan,
      durationMonths: row.duration_months,
      createdAt: row.created_at,
      activatedAt: row.activated_at,
      expiresAt: row.expires_at,
      remainingMs: row.expires_at === null ? null : Math.max(0, row.expires_at - now),
      status,
      deviceBound: !!row.device_public_key_hash
    });
  }
  return json({ ok: true, items });
}

async function deleteSubscription(request: Request, env: Env): Promise<Response> {
  if (!isAdmin(request, env)) return error("دسترسی غیرمجاز است.", 401);
  const body = await readJson(request);
  if (!body || typeof body.id !== "string" || !/^[a-f0-9]{64}$/.test(body.id)) return error("شناسه اشتراک نامعتبر است.");
  const result = await env.DB.prepare("DELETE FROM subscriptions WHERE code_hash = ?").bind(body.id).run();
  if ((result.meta.changes ?? 0) !== 1) return error("اشتراک پیدا نشد.", 404);
  return json({ ok: true, message: "اشتراک و کد آن برای همیشه حذف شد." });
}

async function updateSubscription(request: Request, env: Env, action: "revoke" | "extend"): Promise<Response> {
  if (!isAdmin(request, env)) return error("دسترسی غیرمجاز است.", 401);
  const body = await readJson(request);
  if (!body || typeof body.id !== "string" || !/^[a-f0-9]{64}$/.test(body.id)) return error("شناسه اشتراک نامعتبر است.");
  const now = Date.now();
  if (action === "revoke") {
    const result = await env.DB.prepare(
      "UPDATE subscriptions SET revoked_at = ?, device_public_key_hash = NULL, device_public_key_jwk = NULL WHERE code_hash = ? AND revoked_at IS NULL"
    ).bind(now, body.id).run();
    if ((result.meta.changes ?? 0) !== 1) return error("اشتراک پیدا نشد یا قبلاً مسدود شده است.", 404);
    return json({ ok: true, message: "اشتراک مسدود شد." });
  }
  const months = Number(body.months);
  if (!Number.isInteger(months) || months < 1 || months > 24) return error("مدت تمدید باید بین ۱ تا ۲۴ ماه باشد.");
  const row = await env.DB.prepare(
    "SELECT activated_at, expires_at, revoked_at, duration_months FROM subscriptions WHERE code_hash = ?"
  ).bind(body.id).first<{ activated_at: number | null; expires_at: number | null; revoked_at: number | null; duration_months: number; bonus_months: number }>();
  if (!row || row.revoked_at !== null) return error("اشتراک پیدا نشد یا مسدود شده است.", 404);
  if (row.activated_at === null || row.expires_at === null) {
    await env.DB.prepare("UPDATE subscriptions SET bonus_months = bonus_months + ? WHERE code_hash = ? AND activated_at IS NULL AND revoked_at IS NULL")
      .bind(months, body.id).run();
  } else {
    const base = Math.max(now, row.expires_at);
    const nextExpiry = addCalendarMonths(base, months);
    await env.DB.prepare("UPDATE subscriptions SET expires_at = ? WHERE code_hash = ? AND revoked_at IS NULL")
      .bind(nextExpiry, body.id).run();
  }
  return json({ ok: true, message: "مدت اشتراک تمدید شد." });
}

async function createCodes(request: Request, env: Env): Promise<Response> {
  if (!env.ADMIN_API_TOKEN || !env.CODE_ENCRYPTION_KEY) return error("تنظیمات محرمانه مدیر کامل نیست.", 503);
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
    const encryptedCode = await encryptCode(code, env.CODE_ENCRYPTION_KEY);
    await env.DB.prepare(
      "INSERT INTO subscriptions (code_hash, plan, duration_months, created_at, code_ciphertext) VALUES (?, ?, ?, ?, ?)"
    ).bind(codeHash, plan, duration, createdAt, encryptedCode).run();
    codes.push(code);
  }
  return json({ ok: true, count: codes.length, codes }, 201);
}


type FeedServer = {
  id: string;
  country: string;
  protocol: "vless" | "vmess" | "trojan" | "ss" | "hy2" | "tuic";
  config: string;
  source: string;
  permissionConfirmed: boolean;
  checkedAt: number;
  latencyMs: number;
};

async function publishFeed(request: Request, env: Env): Promise<Response> {
  if (!isAdmin(request, env)) return error("دسترسی غیرمجاز است.", 401);
  const body = await readJson(request);
  if (!body || body.version !== 1 || !Array.isArray(body.servers) || body.servers.length > 500) {
    return error("ساختار فهرست سرورها معتبر نیست.");
  }
  const now = Date.now();
  const servers: FeedServer[] = [];
  const ids = new Set<string>();
  for (const item of body.servers) {
    if (!item || typeof item !== "object") return error("یکی از رکوردهای سرور نامعتبر است.");
    const x = item as Record<string, unknown>;
    if (typeof x.id !== "string" || !/^[a-zA-Z0-9_-]{1,64}$/.test(x.id) || ids.has(x.id) ||
        !validCountryCode(x.country) ||
        !["vless", "vmess", "trojan", "ss", "hy2", "tuic"].includes(String(x.protocol)) ||
        typeof x.config !== "string" || x.config.length > 12000 ||
        typeof x.source !== "string" || !/^https:\/\//i.test(x.source) ||
        x.permissionConfirmed !== true ||
        typeof x.checkedAt !== "number" || !Number.isFinite(x.checkedAt) || x.checkedAt > now + 60000 || now - x.checkedAt > 30 * 60 * 1000 ||
        typeof x.latencyMs !== "number" || !Number.isFinite(x.latencyMs) || x.latencyMs < 1 || x.latencyMs > 30000) {
      return error("رکورد سرور رد شد؛ منبع مجاز، کشور، پروتکل یا زمان آزمایش معتبر نیست.");
    }
    const prefix: Record<string, string> = {
      vless: "vless://", vmess: "vmess://", trojan: "trojan://",
      ss: "ss://", hy2: "hy2://", tuic: "tuic://"
    };
    if (!x.config.startsWith(prefix[String(x.protocol)])) return error("پروتکل با قالب کانفیگ مطابقت ندارد.");
    ids.add(x.id);
    servers.push({
      id: x.id, country: x.country, protocol: x.protocol as FeedServer["protocol"],
      config: x.config, source: x.source, permissionConfirmed: true,
      checkedAt: x.checkedAt, latencyMs: x.latencyMs
    });
  }

  // D1 stores each server as a separate row, avoiding an external object-storage dependency.
  const statements: D1PreparedStatement[] = [
    env.DB.prepare("DELETE FROM feed_servers")
  ];
  for (const server of servers) {
    statements.push(env.DB.prepare(
      "INSERT INTO feed_servers (id, country, protocol, config, source, permission_confirmed, checked_at, latency_ms) VALUES (?, ?, ?, ?, ?, 1, ?, ?)"
    ).bind(server.id, server.country, server.protocol, server.config, server.source, server.checkedAt, server.latencyMs));
  }
  statements.push(env.DB.prepare(
    "INSERT INTO feed_metadata (id, generated_at, server_count) VALUES (1, ?, ?) ON CONFLICT(id) DO UPDATE SET generated_at = excluded.generated_at, server_count = excluded.server_count"
  ).bind(now, servers.length));
  await env.DB.batch(statements);
  return json({ ok: true, count: servers.length, generatedAt: now });
}

async function feedStatus(request: Request, env: Env): Promise<Response> {
  if (!isAdmin(request, env)) return error("دسترسی غیرمجاز است.", 401);
  const row = await env.DB.prepare(
    "SELECT generated_at, server_count FROM feed_metadata WHERE id = 1"
  ).first<{ generated_at: number; server_count: number }>();
  if (!row) return json({ ok: true, ready: false, count: 0 });
  return json({ ok: true, ready: true, count: row.server_count, generatedAt: row.generated_at });
}

async function getAuthorizedServers(request: Request, env: Env): Promise<Response> {
  const body = await readJson(request);
  if (!body || typeof body.code !== "string" || typeof body.nonce !== "string" ||
      !/^[A-Fa-f0-9]{32,64}$/.test(body.nonce) || typeof body.timestamp !== "number" ||
      typeof body.signature !== "string") return error("درخواست دریافت سرورها ناقص است.");
  const code = body.code.trim().toUpperCase();
  if (!/^NEX-[A-F0-9]{20}$/.test(code)) return error("کد اشتراک نامعتبر است.", 401);
  const now = Date.now();
  if (Math.abs(now - body.timestamp) > 60 * 1000) return error("زمان درخواست معتبر نیست؛ ساعت دستگاه را بررسی کنید.", 401);
  const codeHash = await sha256(code);
  const sub = await env.DB.prepare(
    "SELECT plan, expires_at, device_public_key_hash, device_public_key_jwk, revoked_at FROM subscriptions WHERE code_hash = ?"
  ).bind(codeHash).first<{
    plan: Plan; plan: Plan; expires_at: number | null; device_public_key_hash: string | null;
    device_public_key_jwk: string | null; revoked_at: number | null;
  }>();
  if (!sub || sub.revoked_at !== null || !sub.expires_at || sub.expires_at <= now ||
      !sub.device_public_key_hash || !sub.device_public_key_jwk) return error("اشتراک فعال و متصل به این دستگاه پیدا نشد.", 403);
  let jwk: PublicJwk;
  try { jwk = JSON.parse(sub.device_public_key_jwk) as PublicJwk; }
  catch { return error("کلید دستگاه معتبر نیست.", 403); }
  const message = `NEXVPN|servers|${code}|${body.timestamp}|${body.nonce}`;
  if (!(await verifyProof(jwk, message, body.signature))) return error("امضای دستگاه نامعتبر است.", 401);
  try {
    await env.DB.prepare("DELETE FROM feed_request_nonces WHERE expires_at < ?").bind(now).run();
    await env.DB.prepare("INSERT INTO feed_request_nonces (nonce, code_hash, created_at, expires_at) VALUES (?, ?, ?, ?)")
      .bind(body.nonce, codeHash, now, now + 5 * 60 * 1000).run();
  } catch {
    return error("این درخواست قبلاً استفاده شده است.", 409);
  }

  const meta = await env.DB.prepare(
    "SELECT generated_at, server_count FROM feed_metadata WHERE id = 1"
  ).first<{ generated_at: number; server_count: number }>();
  if (!meta) return error("هنوز سرور تأییدشده‌ای منتشر نشده است.", 503);
  if (now - meta.generated_at > 30 * 60 * 1000) {
    return error("فهرست سرورها قدیمی است؛ منتظر به‌روزرسانی بمانید.", 503);
  }
  const result = await env.DB.prepare(
    "SELECT id, country, protocol, config, source, permission_confirmed, checked_at, latency_ms FROM feed_servers WHERE permission_confirmed = 1 AND checked_at >= ? ORDER BY latency_ms ASC LIMIT 500"
  ).bind(now - 30 * 60 * 1000).all<{
    id: string; country: string; protocol: FeedServer["protocol"]; config: string;
    source: string; permission_confirmed: number; checked_at: number; latency_ms: number;
  }>();
  const servers: FeedServer[] = (result.results || [])
    .map(x => ({
      id: x.id, country: x.country, protocol: x.protocol, config: x.config,
      source: x.source, permissionConfirmed: x.permission_confirmed === 1,
      checkedAt: x.checked_at, latencyMs: x.latency_ms
    }));
  return json({ ok: true, generatedAt: meta.generated_at, servers });
}



async function getAuthorizedConfigs(request: Request, env: Env): Promise<Response> {
  const body = await readJson(request);
  if (!body || typeof body.code !== "string" || typeof body.nonce !== "string" ||
      !/^[A-Fa-f0-9]{32,64}$/.test(body.nonce) || typeof body.timestamp !== "number" ||
      typeof body.signature !== "string") return error("درخواست دریافت کانفیگ ناقص است.");
  const code = body.code.trim().toUpperCase();
  if (!/^NEX-[A-F0-9]{20}$/.test(code)) return error("کد اشتراک نامعتبر است.", 401);
  const now = Date.now();
  if (Math.abs(now - body.timestamp) > 60 * 1000) return error("زمان درخواست معتبر نیست؛ ساعت دستگاه را بررسی کنید.", 401);

  const codeHash = await sha256(code);
  const sub = await env.DB.prepare(
    "SELECT plan, expires_at, device_public_key_hash, device_public_key_jwk, revoked_at FROM subscriptions WHERE code_hash = ?"
  ).bind(codeHash).first<{
    expires_at: number | null; device_public_key_hash: string | null;
    device_public_key_jwk: string | null; revoked_at: number | null;
  }>();
  if (!sub || sub.revoked_at !== null || !sub.expires_at || sub.expires_at <= now ||
      !sub.device_public_key_hash || !sub.device_public_key_jwk) return error("اشتراک فعال و متصل به این دستگاه پیدا نشد.", 403);

  let jwk: PublicJwk;
  try { jwk = JSON.parse(sub.device_public_key_jwk) as PublicJwk; }
  catch { return error("کلید دستگاه معتبر نیست.", 403); }
  const message = `NEXVPN|configs|${code}|${body.timestamp}|${body.nonce}`;
  if (!(await verifyProof(jwk, message, body.signature))) return error("امضای دستگاه نامعتبر است.", 401);

  try {
    await env.DB.prepare("DELETE FROM feed_request_nonces WHERE expires_at < ?").bind(now).run();
    await env.DB.prepare("INSERT INTO feed_request_nonces (nonce, code_hash, created_at, expires_at) VALUES (?, ?, ?, ?)")
      .bind(body.nonce, codeHash, now, now + 5 * 60 * 1000).run();
  } catch {
    return error("این درخواست قبلاً استفاده شده است.", 409);
  }

  if (!env.CODE_ENCRYPTION_KEY) return error("سرویس رمزگشایی کانفیگ آماده نیست.", 503);
  const rows = await env.DB.prepare(
    "SELECT id, account_slot, label, minimum_plan, config, created_at FROM managed_json_configs WHERE enabled = 1 AND (minimum_plan = 'NEX_4G_PREMIUM' OR minimum_plan = ?) ORDER BY account_slot, created_at DESC LIMIT 20"
  ).bind(sub.plan).all<{id:string;account_slot:number;label:string;minimum_plan:Plan;config:string;created_at:number}>();

  const items: Array<{id:string;accountSlot:number;label:string;minimumPlan:Plan;createdAt:number;config:unknown}> = [];
  let totalBytes = 0;
  for (const row of rows.results || []) {
    const clear = await decryptCode(row.config, env.CODE_ENCRYPTION_KEY);
    if (clear === null) return error("خواندن امن یکی از کانفیگ‌ها ناموفق بود.", 503);
    totalBytes += encoder.encode(clear).length;
    if (totalBytes > 2 * 1024 * 1024) return error("حجم کانفیگ‌های فعال بیش از حد مجاز است.", 413);
    let config: unknown;
    try { config = JSON.parse(clear); }
    catch { return error("ساختار یکی از کانفیگ‌های ذخیره‌شده معتبر نیست.", 503); }
    items.push({
      id: row.id, accountSlot: row.account_slot, label: row.label,
      minimumPlan: row.minimum_plan, createdAt: row.created_at, config
    });
  }

  return new Response(JSON.stringify({ok:true, plan:sub.plan, speedPolicy:speedPolicyFor(sub.plan), count:items.length, items}), {
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...corsHeaders,
      "Cache-Control": "no-store, private",
      "Pragma": "no-cache"
    }
  });
}

function cloudflareAccountToken(env: Env, slot: number): string | undefined {
  switch (slot) {
    case 1: return env.CF_ACCOUNT_1_API_TOKEN;
    case 2: return env.CF_ACCOUNT_2_API_TOKEN;
    case 3: return env.CF_ACCOUNT_3_API_TOKEN;
    case 4: return env.CF_ACCOUNT_4_API_TOKEN;
    case 5: return env.CF_ACCOUNT_5_API_TOKEN;
    case 6: return env.CF_ACCOUNT_6_API_TOKEN;
    case 7: return env.CF_ACCOUNT_7_API_TOKEN;
    case 8: return env.CF_ACCOUNT_8_API_TOKEN;
    default: return undefined;
  }
}

async function listCloudflareAccounts(request: Request, env: Env): Promise<Response> {
  if (!isAdmin(request, env)) return error("دسترسی غیرمجاز است.", 401);
  const rows = await env.DB.prepare(
    "SELECT slot, account_id, display_name, enabled, health_status, daily_request_count, daily_request_limit, usage_reset_at, last_checked_at, last_error_code, last_error_at FROM cloudflare_accounts ORDER BY slot"
  ).all<{
    slot: number; account_id: string; display_name: string; enabled: number;
    health_status: string; daily_request_count: number; daily_request_limit: number;
    usage_reset_at: number | null; last_checked_at: number | null;
    last_error_code: string | null; last_error_at: number | null;
  }>();
  const bySlot = new Map((rows.results || []).map(row => [row.slot, row]));
  const items = Array.from({ length: 8 }, (_, index) => {
    const slot = index + 1;
    const row = bySlot.get(slot);
    return {
      slot,
      configured: Boolean(row),
      accountId: row?.account_id ?? null,
      displayName: row?.display_name ?? null,
      enabled: row ? row.enabled === 1 : false,
      health: row?.health_status ?? "not_configured",
      dailyRequestCount: row?.daily_request_count ?? null,
      dailyRequestLimit: row?.daily_request_limit ?? null,
      usageResetAt: row?.usage_reset_at ?? null,
      lastCheckedAt: row?.last_checked_at ?? null,
      lastErrorCode: row?.last_error_code ?? null,
      tokenConfigured: Boolean(cloudflareAccountToken(env, slot)),
    };
  });
  return json({ ok: true, items });
}

async function saveCloudflareAccount(request: Request, env: Env): Promise<Response> {
  if (!isAdmin(request, env)) return error("دسترسی غیرمجاز است.", 401);
  const body = await readJson(request);
  if (!body || !Number.isInteger(body.slot) || Number(body.slot) < 1 || Number(body.slot) > 8 ||
      typeof body.accountId !== "string" || !/^[a-f0-9]{32}$/i.test(body.accountId) ||
      typeof body.displayName !== "string" || !body.displayName.trim() || body.displayName.trim().length > 64) {
    return error("شماره جایگاه، شناسه حساب یا نام نمایشی معتبر نیست.");
  }
  const slot = Number(body.slot);
  const now = Date.now();
  await env.DB.prepare(
    "INSERT INTO cloudflare_accounts (slot, account_id, display_name, enabled, health_status, created_at, updated_at) VALUES (?, ?, ?, 1, 'unknown', ?, ?) ON CONFLICT(slot) DO UPDATE SET account_id = excluded.account_id, display_name = excluded.display_name, enabled = 1, health_status = 'unknown', last_error_code = NULL, updated_at = excluded.updated_at"
  ).bind(slot, body.accountId.toLowerCase(), body.displayName.trim(), now, now).run();
  return json({ ok: true, message: "اطلاعات حساب ذخیره شد. برای بررسی دسترسی، توکن متناظر را به‌صورت Worker Secret تنظیم کنید." });
}

async function setCloudflareAccountEnabled(request: Request, env: Env): Promise<Response> {
  if (!isAdmin(request, env)) return error("دسترسی غیرمجاز است.", 401);
  const body = await readJson(request);
  if (!body || !Number.isInteger(body.slot) || Number(body.slot) < 1 || Number(body.slot) > 8 ||
      typeof body.enabled !== "boolean") return error("شماره حساب یا وضعیت فعال‌بودن معتبر نیست.");
  const result = await env.DB.prepare(
    "UPDATE cloudflare_accounts SET enabled = ?, health_status = ?, updated_at = ? WHERE slot = ?"
  ).bind(body.enabled ? 1 : 0, body.enabled ? "unknown" : "disabled", Date.now(), Number(body.slot)).run();
  if ((result.meta.changes ?? 0) !== 1) return error("این جایگاه حساب ثبت نشده است.", 404);
  return json({ ok: true });
}

async function checkCloudflareAccounts(request: Request, env: Env): Promise<Response> {
  if (!isAdmin(request, env)) return error("دسترسی غیرمجاز است.", 401);
  const rows = await env.DB.prepare(
    "SELECT slot, account_id FROM cloudflare_accounts WHERE enabled = 1 ORDER BY slot"
  ).all<{ slot: number; account_id: string }>();
  const now = Date.now();
  const results = await Promise.all((rows.results || []).map(async row => {
    const token = cloudflareAccountToken(env, row.slot);
    if (!token) {
      await env.DB.prepare("UPDATE cloudflare_accounts SET health_status = 'unavailable', last_error_code = 'TOKEN_MISSING', last_error_at = ?, last_checked_at = ?, updated_at = ? WHERE slot = ?")
        .bind(now, now, now, row.slot).run();
      return { slot: row.slot, ok: false, error: "TOKEN_MISSING" };
    }
    try {
      const response = await fetch("https://api.cloudflare.com/client/v4/accounts/" + row.account_id, {
        headers: { Authorization: "Bearer " + token, Accept: "application/json" },
        signal: AbortSignal.timeout(10000),
      });
      const data = await response.json() as { success?: boolean; errors?: Array<{ code?: number }> };
      const ok = response.ok && data.success === true;
      const errorCode = ok ? null : String(data.errors?.[0]?.code ?? response.status);
      await env.DB.prepare(
        "UPDATE cloudflare_accounts SET health_status = ?, last_checked_at = ?, last_error_code = ?, last_error_at = ?, updated_at = ? WHERE slot = ?"
      ).bind(ok ? "healthy" : "degraded", now, errorCode, ok ? null : now, now, row.slot).run();
      return { slot: row.slot, ok, error: errorCode };
    } catch {
      await env.DB.prepare(
        "UPDATE cloudflare_accounts SET health_status = 'unavailable', last_checked_at = ?, last_error_code = 'NETWORK_ERROR', last_error_at = ?, updated_at = ? WHERE slot = ?"
      ).bind(now, now, now, row.slot).run();
      return { slot: row.slot, ok: false, error: "NETWORK_ERROR" };
    }
  }));
  return json({ ok: true, checkedAt: now, results });
}


async function refreshCloudflareUsage(request: Request, env: Env): Promise<Response> {
  if (!isAdmin(request, env)) return error("دسترسی غیرمجاز است.", 401);
  const rows = await env.DB.prepare(
    "SELECT slot, account_id FROM cloudflare_accounts WHERE enabled = 1 ORDER BY slot"
  ).all<{ slot: number; account_id: string }>();
  const now = new Date();
  const start = new Date(now.getTime());
  start.setUTCHours(0, 0, 0, 0);
  const nextReset = new Date(start.getTime() + 24 * 60 * 60 * 1000).getTime();
  const query = `query GetWorkersDailyUsage($accountTag: string!, $start: Time!, $end: Time!) {
    viewer {
      accounts(filter: { accountTag: $accountTag }) {
        workersInvocationsAdaptive(limit: 10000, filter: {
          datetime_geq: $start,
          datetime_leq: $end
        }) {
          sum { requests }
        }
      }
    }
  }`;
  const results = await Promise.all((rows.results || []).map(async row => {
    const token = cloudflareAccountToken(env, row.slot);
    if (!token) return { slot: row.slot, ok: false, error: "TOKEN_MISSING" };
    try {
      const response = await fetch("https://api.cloudflare.com/client/v4/graphql", {
        method: "POST",
        headers: {
          Authorization: "Bearer " + token,
          "Content-Type": "application/json",
          Accept: "application/json",
        },
        body: JSON.stringify({
          query,
          variables: {
            accountTag: row.account_id,
            start: start.toISOString(),
            end: now.toISOString(),
          },
        }),
        signal: AbortSignal.timeout(15000),
      });
      const payload = await response.json() as {
        data?: { viewer?: { accounts?: Array<{ workersInvocationsAdaptive?: Array<{ sum?: { requests?: number } }> }> } };
        errors?: Array<{ message?: string; extensions?: { code?: string } }>;
      };
      if (!response.ok || payload.errors?.length || !payload.data?.viewer?.accounts?.length) {
        const message = payload.errors?.[0]?.message || "Analytics API request failed";
        const code = payload.errors?.[0]?.extensions?.code || String(response.status);
        return { slot: row.slot, ok: false, error: code, message };
      }
      const buckets = payload.data.viewer.accounts[0].workersInvocationsAdaptive || [];
      const used = buckets.reduce((total, bucket) => total + Number(bucket.sum?.requests || 0), 0);
      await env.DB.prepare(
        "UPDATE cloudflare_accounts SET daily_request_count = ?, usage_reset_at = ?, updated_at = ? WHERE slot = ?"
      ).bind(used, Math.floor(nextReset / 1000), now.getTime(), row.slot).run();
      return {
        slot: row.slot,
        ok: true,
        used,
        limit: 100000,
        remaining: Math.max(0, 100000 - used),
        percent: Math.min(100, Math.round((used / 100000) * 1000) / 10),
        resetAt: nextReset,
        measuredAt: now.getTime(),
        approximate: true,
      };
    } catch {
      return { slot: row.slot, ok: false, error: "NETWORK_ERROR" };
    }
  }));
  return json({
    ok: true,
    results,
    note: "آمار از Workers Analytics API دریافت شده و تخمینی است؛ برای عدد قطعی سهمیه، داشبورد Cloudflare مرجع نهایی است.",
  });
}

function cloudflareAccountsPage(): Response {
  const html = `<!doctype html><html lang="fa" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>NEXVPN Cloudflare Accounts</title>
<style>body{font-family:system-ui;background:#101322;color:#f4f5fb;margin:0;padding:20px}main{max-width:760px;margin:20px auto;background:#1a2033;padding:20px;border-radius:16px}input,button{box-sizing:border-box;width:100%;padding:11px;margin:6px 0;border-radius:9px;border:1px solid #46506b;background:#11182a;color:white;font:inherit}button{background:#7657ed;border:0;font-weight:700}small,.muted{color:#bac2d8}.card{border:1px solid #46506b;background:#11182a;border-radius:10px;padding:12px;margin:10px 0}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(210px,1fr));gap:10px}</style></head><body><div id="adminGate" style="position:fixed;inset:0;z-index:99999;background:#090e1b;display:flex;align-items:center;justify-content:center;padding:20px"><div style="width:min(440px,100%);background:#182238;border:1px solid #405071;border-radius:18px;padding:22px;box-shadow:0 20px 80px #0009"><h2 style="margin-top:0">ورود مدیر — حساب‌های Cloudflare</h2><p style="color:#b8c5dc;line-height:1.8">ابتدا رمز مدیر را وارد و تأیید کن؛ سپس مدیریت حساب‌ها و وضعیت آن‌ها فعال می‌شود.</p><label for="gateToken">رمز مدیر</label><input id="gateToken" type="password" autocomplete="current-password" style="box-sizing:border-box;width:100%;padding:12px;border-radius:10px;border:1px solid #52627f;background:#0a1224;color:white;font:inherit"><button id="gateVerify" type="button" style="width:100%;padding:12px;margin-top:12px;border:0;border-radius:10px;background:#7657ed;color:white;font:inherit;font-weight:700">تأیید و ورود به پنل</button><div id="gateStatus" role="status" style="color:#ffbdc7;margin-top:10px"></div></div></div><script>(()=>{const $=id=>document.getElementById(id);$("gateVerify").addEventListener("click",async()=>{const token=$("gateToken").value.trim();if(!token){$("gateStatus").textContent="رمز مدیر را وارد کن.";return}$("gateVerify").disabled=true;$("gateStatus").textContent="در حال بررسی...";try{const response=await fetch("/admin/subscriptions",{headers:{Authorization:"Bearer "+token}});const data=await response.json();if(!response.ok||!data.ok)throw new Error(data.error||"رمز مدیر نادرست است.");$("admin").value=token;$("adminGate").remove();await load();}catch(e){$("gateStatus").textContent=e.message||"بررسی انجام نشد."}finally{if($("gateVerify"))$("gateVerify").disabled=false}});$("gateToken").addEventListener("keydown",e=>{if(e.key==="Enter")$("gateVerify").click()})})();</script><main>
<h2>مدیریت حساب‌های Cloudflare</h2><p class="muted">این صفحه فقط اطلاعات حساب و سلامت دسترسی API را مدیریت می‌کند. توکن‌ها را در این صفحه وارد نکنید؛ آن‌ها باید به‌صورت Worker Secret ثبت شوند.</p>
<label>توکن مدیر</label><input id="admin" type="password" autocomplete="off">
<div class="grid"><div><label>جایگاه (۱ تا ۸)</label><input id="slot" type="number" min="1" max="8" value="1"></div><div><label>Cloudflare Account ID</label><input id="accountId" autocomplete="off"></div></div>
<label>نام نمایشی</label><input id="displayName" maxlength="64" value="Cloudflare Account 1">
<button id="save">ذخیره حساب</button><button id="check">بررسی توکن‌ها و دسترسی حساب‌ها</button><button id="usage">به‌روزرسانی مصرف روزانه</button><div id="status" class="muted"></div><p class="muted">مصرف روزانه به‌صورت تخمینی از Workers Analytics دریافت می‌شود؛ عدد قطعی سهمیه را در داشبورد Cloudflare بررسی کنید.</p><h3>وضعیت و مصرف ۸ جایگاه</h3><div id="items"></div>
<script>
const $=id=>document.getElementById(id);
function headers(){return {"Authorization":"Bearer "+$("admin").value.trim(),"Content-Type":"application/json"}}
async function load(){if(!$("admin").value.trim())return;const r=await fetch("/admin/cloudflare/accounts",{headers:headers()});const d=await r.json();if(!d.ok)throw Error(d.error||r.status);$("items").innerHTML="";for(const x of d.items){const el=document.createElement("section");el.className="card";const title=document.createElement("b");title.textContent="حساب "+x.slot+" — "+(x.displayName||"ثبت‌نشده");const info=document.createElement("p");info.className="muted";info.textContent="Account ID: "+(x.accountId||"—")+" | Token: "+(x.tokenConfigured?"ثبت شده":"ثبت نشده")+" | وضعیت: "+x.health;el.append(title,info);if(x.configured){const usage=document.createElement("p");usage.className="muted";if(x.dailyRequestCount===null){usage.textContent="مصرف امروز: هنوز دریافت نشده";}else{const used=Number(x.dailyRequestCount);const limit=Number(x.dailyRequestLimit||100000);const remaining=Math.max(0,limit-used);usage.textContent="مصرف تخمینی امروز: "+used.toLocaleString("en-US")+" / "+limit.toLocaleString("en-US")+" | باقی‌مانده: "+remaining.toLocaleString("en-US")+" ("+Math.min(100,Math.round(used/limit*1000)/10)+"٪)";const bar=document.createElement("progress");bar.max=limit;bar.value=Math.min(limit,used);bar.style.width="100%";el.append(usage,bar); }if(x.dailyRequestCount===null)el.append(usage);}const toggle=document.createElement("button");toggle.textContent=x.enabled?"غیرفعال‌کردن":"فعال‌کردن";toggle.onclick=async()=>{await fetch("/admin/cloudflare/accounts/enabled",{method:"POST",headers:headers(),body:JSON.stringify({slot:x.slot,enabled:!x.enabled})});await load()};el.append(toggle);$("items").append(el)}}
$("save").onclick=async()=>{try{const r=await fetch("/admin/cloudflare/accounts",{method:"POST",headers:headers(),body:JSON.stringify({slot:Number($("slot").value),accountId:$("accountId").value.trim(),displayName:$("displayName").value.trim()})});const d=await r.json();$("status").textContent=d.ok?"ذخیره شد. حالا Secret متناظر را در Worker تنظیم کنید.":d.error;await load()}catch(e){$("status").textContent=e.message}};
$("check").onclick=async()=>{try{const r=await fetch("/admin/cloudflare/accounts/check",{method:"POST",headers:headers()});const d=await r.json();$("status").textContent=d.ok?"بررسی تمام شد: "+d.results.filter(x=>x.ok).length+" حساب سالم از "+d.results.length:"خطا: "+d.error;await load()}catch(e){$("status").textContent=e.message}};
$("usage").onclick=async()=>{try{$("usage").disabled=true;$("status").textContent="در حال دریافت آمار مصرف...";const r=await fetch("/admin/cloudflare/usage",{method:"POST",headers:headers()});const d=await r.json();if(!d.ok)throw Error(d.error||r.status);const failed=d.results.filter(x=>!x.ok);$("status").textContent="آمار به‌روزرسانی شد: "+d.results.filter(x=>x.ok).length+" حساب؛ "+(failed.length?"خطا در "+failed.length+" حساب.":"بدون خطا.")+(failed.length?" جزئیات: "+failed.map(x=>"حساب "+x.slot+": "+(x.error||"خطا")).join(" | "):"");await load()}catch(e){$("status").textContent=e.message}finally{$("usage").disabled=false}};
</script></main></body></html>`;
  return new Response(html, { headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" } });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") return new Response(null, { headers: corsHeaders });
    const url = new URL(request.url);
    try {
      const configPanelResponse = await handleConfigPanel(request, env);
      if (configPanelResponse) return configPanelResponse;
      if (request.method === "POST" && url.pathname === "/admin/feed/publish") {
        return await publishFeed(request, env);
      }
      if (request.method === "GET" && url.pathname === "/admin/feed/status") {
        return await feedStatus(request, env);
      }
      if (request.method === "POST" && url.pathname === "/api/configs") {
        return await getAuthorizedConfigs(request, env);
      }
      if (request.method === "POST" && url.pathname === "/api/servers") {
        return await getAuthorizedServers(request, env);
      }
      if (request.method === "GET" && url.pathname === "/health") {
        return json({ ok: true, service: "NEXVPN API", timestamp: Date.now() });
      }
      if (request.method === "GET" && url.pathname === "/api/countries") {
        const rows = await env.DB.prepare(
          "SELECT DISTINCT country FROM feed_servers WHERE permission_confirmed = 1 AND checked_at >= ? ORDER BY country"
        ).bind(Date.now() - 30 * 60 * 1000).all<{ country: string }>();
        return json({
          ok: true,
          countries: (rows.results || []).filter(row => validCountryCode(row.country)).map(row => ({ code: row.country })),
          countryRestrictions: false,
          note: "این فهرست فقط مکان‌های موجود در فید را نشان می‌دهد و محدودیت پلن نیست.",
        });
      }
      if (request.method === "GET" && url.pathname === "/admin/cloudflare") {
        return cloudflareAccountsPage();
      }
      if (request.method === "GET" && url.pathname === "/admin/cloudflare/accounts") {
        return await listCloudflareAccounts(request, env);
      }
      if (request.method === "POST" && url.pathname === "/admin/cloudflare/accounts") {
        return await saveCloudflareAccount(request, env);
      }
      if (request.method === "POST" && url.pathname === "/admin/cloudflare/accounts/enabled") {
        return await setCloudflareAccountEnabled(request, env);
      }
      if (request.method === "POST" && url.pathname === "/admin/cloudflare/accounts/check") {
        return await checkCloudflareAccounts(request, env);
      }
      if (request.method === "POST" && url.pathname === "/admin/cloudflare/usage") {
        return await refreshCloudflareUsage(request, env);
      }
      if (request.method === "GET" && url.pathname === "/admin") {
        const html = `<!doctype html>
<html lang="fa" dir="rtl">
<head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>NEXVPN Admin</title>
<style>
body{font-family:system-ui;background:#101322;color:#f4f5fb;margin:0;padding:24px}
main{max-width:520px;margin:32px auto;background:#1a2033;padding:24px;border-radius:18px}
h1{font-size:23px;margin-top:0}label{display:block;margin:16px 0 6px}
input,select,button{box-sizing:border-box;width:100%;padding:12px;border-radius:10px;border:1px solid #46506b;background:#11182a;color:white;font:inherit}
button{margin-top:20px;background:#7657ed;border:0;font-weight:700;cursor:pointer}
small{color:#bac2d8}.result{white-space:pre-wrap;overflow-wrap:anywhere;margin-top:16px}
</style></head>
<body><div id="adminGate" style="position:fixed;inset:0;z-index:99999;background:#090e1b;display:flex;align-items:center;justify-content:center;padding:20px"><div style="width:min(440px,100%);background:#182238;border:1px solid #405071;border-radius:18px;padding:22px;box-shadow:0 20px 80px #0009"><h2 style="margin-top:0">ورود مدیر — پنل NEXVPN</h2><p style="color:#b8c5dc;line-height:1.8">ابتدا رمز مدیر را وارد و تأیید کن؛ بعد از تأیید، ساخت کدها و مدیریت اشتراک‌ها باز می‌شود.</p><label for="gateToken">رمز مدیر</label><input id="gateToken" type="password" autocomplete="current-password" style="box-sizing:border-box;width:100%;padding:12px;border-radius:10px;border:1px solid #52627f;background:#0a1224;color:white;font:inherit"><button id="gateVerify" type="button" style="width:100%;padding:12px;margin-top:12px;border:0;border-radius:10px;background:#7657ed;color:white;font:inherit;font-weight:700">تأیید و ورود به پنل</button><div id="gateStatus" role="status" style="color:#ffbdc7;margin-top:10px"></div></div></div><script>(()=>{const $=id=>document.getElementById(id);$("gateVerify").addEventListener("click",async()=>{const token=$("gateToken").value.trim();if(!token){$("gateStatus").textContent="رمز مدیر را وارد کن.";return}$("gateVerify").disabled=true;$("gateStatus").textContent="در حال بررسی...";try{const response=await fetch("/admin/subscriptions",{headers:{Authorization:"Bearer "+token}});const data=await response.json();if(!response.ok||!data.ok)throw new Error(data.error||"رمز مدیر نادرست است.");$("token").value=token;$("adminGate").remove();await loadSubscriptions();}catch(e){$("gateStatus").textContent=e.message||"بررسی انجام نشد."}finally{if($("gateVerify"))$("gateVerify").disabled=false}});$("gateToken").addEventListener("keydown",e=>{if(e.key==="Enter")$("gateVerify").click()})})();</script><main><h1>پنل ساخت کد NEXVPN</h1>
<p><small>کدهای اشتراک را برای صدور دستی تولید کن. توکن فقط در همین صفحه و تا زمان بستن آن در حافظه می‌ماند.</small></p>
<label>توکن مدیر (ADMIN_API_TOKEN)</label><input id="token" type="password" autocomplete="off" placeholder="توکن محرمانه را وارد کن">
<label>پلن</label><select id="plan"><option value="NEX_4G_PREMIUM">NEX 4G Premium</option><option value="NEX_5G_ULTIMATE">NEX 5G Ultimate</option></select>
<label>مدت اشتراک</label><select id="duration"><option value="1">۱ ماه</option><option value="3">۳ ماه</option><option value="6">۶ ماه</option><option value="12">۱۲ ماه</option></select>
<label>تعداد کد (حداکثر ۱۰۰)</label><input id="count" type="number" min="1" max="100" value="1">
<button id="create">ساخت کد اشتراک</button><div class="result" id="result" role="status"></div>
<hr style="border-color:#46506b;margin:28px 0">
<h2>مدیریت اشتراک‌ها</h2>
<label>جست‌وجوی کد</label><input id="search" placeholder="کد یا بخشی از کد">
<button id="refresh" type="button">نمایش / تازه‌سازی اشتراک‌ها</button>
<div id="subscriptions" class="result"></div>
<script>
const $=id=>document.getElementById(id);
$("create").addEventListener("click",async()=>{
 const token=$("token").value.trim(), count=Number($("count").value);
 if(!token){$("result").textContent="توکن مدیر را وارد کن.";return}
 if(!Number.isInteger(count)||count<1||count>100){$("result").textContent="تعداد باید بین ۱ تا ۱۰۰ باشد.";return}
 $("create").disabled=true;$("result").textContent="در حال ساخت...";
 try{
  const res=await fetch("/admin/codes",{method:"POST",headers:{"Content-Type":"application/json","Authorization":"Bearer "+token},body:JSON.stringify({plan:$("plan").value,durationMonths:Number($("duration").value),count})});
  const data=await res.json();
  $("result").textContent=data.ok ? "کدها ذخیره شدند و در فهرست اشتراک‌ها باقی می‌مانند.\\n"+data.codes.join("\\n") : "خطا: "+(data.error||res.status);
  if(data.ok) await loadSubscriptions();
 }catch(e){$("result").textContent="ارتباط با سرور برقرار نشد."}
 finally{$("create").disabled=false}
});

async function loadSubscriptions(){
 const token=$("token").value.trim();
 if(!token){$("subscriptions").textContent="ابتدا توکن مدیر را وارد کن.";return}
 $("subscriptions").textContent="در حال دریافت...";
 try{
  const res=await fetch("/admin/subscriptions?q="+encodeURIComponent($("search").value.trim()),{headers:{"Authorization":"Bearer "+token}});
  const data=await res.json();
  if(!data.ok) throw new Error(data.error||"خطا");
  const box=$("subscriptions");box.textContent="";
  if(!data.items.length){box.textContent="اشتراکی پیدا نشد.";return}
  for(const item of data.items){
   const card=document.createElement("section");
   card.style.cssText="background:#11182a;border:1px solid #46506b;border-radius:12px;padding:14px;margin:12px 0";
   const status={unused:"فعال‌نشده",active:"فعال",expired:"منقضی",revoked:"مسدود"}[item.status];
   const remaining=item.remainingMs===null?"شروع نشده":Math.floor(item.remainingMs/86400000)+" روز و "+Math.floor(item.remainingMs%86400000/3600000)+" ساعت";
   const code=item.code||("کد قدیمی؛ قابل بازیابی نیست • شناسه: "+item.id.slice(-10));
   const info=document.createElement("div");
   info.textContent=code+"\\n"+item.plan+" • "+item.durationMonths+" ماه • "+status+"\\nزمان باقی‌مانده: "+remaining;
   info.style.whiteSpace="pre-wrap";info.style.overflowWrap="anywhere";
   card.appendChild(info);
   if(item.status!=="revoked"){
    const actions=document.createElement("div");actions.style.cssText="display:flex;gap:8px;margin-top:10px";
    const extend=document.createElement("button");extend.textContent="تمدید";
    extend.onclick=async()=>{
      const months=Number(prompt("چند ماه اضافه شود؟ (۱ تا ۲۴)","1"));
      if(!Number.isInteger(months)||months<1||months>24)return;
      await manageSubscription("extend",item.id,{months});
    };
    const revoke=document.createElement("button");revoke.textContent=item.status==="revoked"?"مسدود شده":"مسدودکردن";revoke.style.background="#a8324a";
    revoke.disabled=item.status==="revoked";
    revoke.onclick=async()=>{if(confirm("این اشتراک مسدود شود؟"))await manageSubscription("revoke",item.id,{})};
    const remove=document.createElement("button");remove.textContent="حذف دائمی";remove.style.background="#6b2635";
    remove.onclick=async()=>{if(confirm("این اشتراک و کد آن برای همیشه از پایگاه داده حذف شود؟ این کار برگشت‌پذیر نیست."))await manageSubscription("delete",item.id,{})};
    actions.append(extend,revoke,remove);card.appendChild(actions);
   }
   box.appendChild(card);
  }
 }catch(e){$("subscriptions").textContent="خطا: "+e.message}
}
async function manageSubscription(action,id,extra){
 const token=$("token").value.trim();
 try{
  const res=await fetch("/admin/subscriptions/"+action,{method:"POST",headers:{"Content-Type":"application/json","Authorization":"Bearer "+token},body:JSON.stringify({id,...extra})});
  const data=await res.json();
  if(!res.ok||!data.ok) throw new Error(data.error||("خطای سرور: "+res.status));
  $("subscriptions").textContent=data.message||"عملیات انجام شد.";
  await loadSubscriptions();
 }catch(e){$("subscriptions").textContent="خطا در انجام عملیات: "+e.message}
}

$("refresh").addEventListener("click",loadSubscriptions);
$("search").addEventListener("input",()=>{clearTimeout(window._searchTimer);window._searchTimer=setTimeout(loadSubscriptions,400)});

</script></main></body></html>`;
        return new Response(html, { headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" } });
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
      if (request.method === "GET" && url.pathname === "/admin/subscriptions") {
        return await listSubscriptions(request, env);
      }
      if (request.method === "POST" && url.pathname === "/admin/subscriptions/revoke") {
        return await updateSubscription(request, env, "revoke");
      }
      if (request.method === "POST" && url.pathname === "/admin/subscriptions/delete") {
        return await deleteSubscription(request, env);
      }
      if (request.method === "POST" && url.pathname === "/admin/subscriptions/extend") {
        return await updateSubscription(request, env, "extend");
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
