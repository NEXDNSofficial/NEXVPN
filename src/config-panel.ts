export interface ConfigPanelEnv {
  DB: D1Database;
  ADMIN_API_TOKEN: string;
  CODE_ENCRYPTION_KEY: string;
}

type Protocol = "vless" | "vmess" | "trojan" | "ss" | "hy2" | "tuic";
const prefixes: Record<Protocol, string> = {
  vless: "vless://", vmess: "vmess://", trojan: "trojan://",
  ss: "ss://", hy2: "hy2://", tuic: "tuic://"
};
const headers = {
  "Content-Type": "application/json; charset=utf-8",
  "Access-Control-Allow-Origin": "*"
};
function reply(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), { status, headers });
}
function fail(message: string, status = 400): Response {
  return reply({ ok: false, error: message }, status);
}
function authorized(request: Request, env: ConfigPanelEnv): boolean {
  return !!env.ADMIN_API_TOKEN && request.headers.get("Authorization") === "Bearer " + env.ADMIN_API_TOKEN;
}
async function body(request: Request): Promise<Record<string, unknown> | null> {
  try {
    const value = await request.json();
    return value && typeof value === "object" ? value as Record<string, unknown> : null;
  } catch { return null; }
}
async function encryptConfig(value: string, secret: string): Promise<string> {
  const encoder = new TextEncoder();
  const digest = await crypto.subtle.digest("SHA-256", encoder.encode(secret));
  const key = await crypto.subtle.importKey("raw", digest, "AES-GCM", false, ["encrypt"]);
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const encrypted = await crypto.subtle.encrypt({name:"AES-GCM", iv}, key, encoder.encode(value));
  const bytes = new Uint8Array([...iv, ...new Uint8Array(encrypted)]);
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary);
}
function id(): string {
  return Array.from(crypto.getRandomValues(new Uint8Array(16))).map(x => x.toString(16).padStart(2, "0")).join("");
}
async function list(request: Request, env: ConfigPanelEnv): Promise<Response> {
  if (!authorized(request, env)) return fail("دسترسی غیرمجاز است.", 401);
  const rows = await env.DB.prepare(
    "SELECT id, account_slot, label, protocol, enabled, created_at FROM managed_configs ORDER BY account_slot, created_at DESC"
  ).all<{id:string;account_slot:number;label:string;protocol:string;enabled:number;created_at:number}>();
  return reply({ok:true, items:rows.results || []});
}
async function upload(request: Request, env: ConfigPanelEnv): Promise<Response> {
  if (!authorized(request, env)) return fail("دسترسی غیرمجاز است.", 401);
  if (!env.CODE_ENCRYPTION_KEY) return fail("کلید رمزنگاری Worker تنظیم نشده است.", 503);
  await ensureJsonConfigTable(env);
  const data = await body(request);
  const slot = Number(data && data.accountSlot);
  if (!data || !Number.isInteger(slot) || slot < 1 || slot > 8 ||
      typeof data.configs !== "string" || data.configs.length > 500000) return fail("شماره حساب یا متن کانفیگ‌ها معتبر نیست.");
  const lines = data.configs.split(/\r?\n/).map(x => x.trim()).filter(Boolean);
  if (!lines.length || lines.length > 200) return fail("تعداد کانفیگ‌ها باید بین ۱ تا ۲۰۰ باشد.");
  const statements: D1PreparedStatement[] = [];
  const now = Date.now();
  for (let i = 0; i < lines.length; i++) {
    const config = lines[i];
    const protocol = (Object.keys(prefixes) as Protocol[]).find(p => config.startsWith(prefixes[p]));
    if (!protocol || config.length > 12000) return fail("خط " + (i + 1) + ": نوع کانفیگ پشتیبانی نمی‌شود یا طول آن بیش از حد است.");
    const base = typeof data.label === "string" && data.label.trim() ? data.label.trim().slice(0, 40) : protocol.toUpperCase();
    const label = base + (lines.length > 1 ? " " + (i + 1) : "");
    statements.push(env.DB.prepare(
      "INSERT INTO managed_configs (id, account_slot, label, protocol, config, enabled, created_at) VALUES (?, ?, ?, ?, ?, 1, ?)"
    ).bind(id(), slot, label, protocol, await encryptConfig(config, env.CODE_ENCRYPTION_KEY), now));
  }
  await env.DB.batch(statements);
  return reply({ok:true, count:lines.length, accountSlot:slot}, 201);
}
async function remove(request: Request, env: ConfigPanelEnv): Promise<Response> {
  if (!authorized(request, env)) return fail("دسترسی غیرمجاز است.", 401);
  const data = await body(request);
  if (!data || typeof data.id !== "string" || !/^[a-f0-9]{32}$/.test(data.id)) return fail("شناسه کانفیگ نامعتبر است.");
  const result = await env.DB.prepare("DELETE FROM managed_configs WHERE id = ?").bind(data.id).run();
  if ((result.meta.changes || 0) !== 1) return fail("کانفیگ پیدا نشد.", 404);
  return reply({ok:true});
}

async function ensureJsonConfigTable(env: ConfigPanelEnv): Promise<void> {
  await env.DB.prepare(`
    CREATE TABLE IF NOT EXISTS managed_json_configs (
      id TEXT PRIMARY KEY,
      account_slot INTEGER NOT NULL CHECK (account_slot BETWEEN 1 AND 8),
      label TEXT NOT NULL,
      config TEXT NOT NULL,
      enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0,1)),
      created_at INTEGER NOT NULL
    )
  `).run();
  await env.DB.prepare(
    "CREATE INDEX IF NOT EXISTS idx_managed_json_configs_account_enabled ON managed_json_configs(account_slot, enabled, created_at)"
  ).run();
}

async function uploadJson(request: Request, env: ConfigPanelEnv): Promise<Response> {
  if (!authorized(request, env)) return fail("دسترسی غیرمجاز است.", 401);
  if (!env.CODE_ENCRYPTION_KEY) return fail("کلید رمزنگاری Worker تنظیم نشده است.", 503);
  const data = await body(request);
  const slot = Number(data && data.accountSlot);
  if (!data || !Number.isInteger(slot) || slot < 1 || slot > 8 ||
      typeof data.config !== "string" || data.config.length > 500000) {
    return fail("شماره حساب یا متن JSON معتبر نیست.");
  }
  let parsed: unknown;
  try { parsed = JSON.parse(data.config); } catch { return fail("JSON معتبر نیست؛ ساختار و ویرگول‌ها را بررسی کن."); }
  if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
    return fail("ریشه JSON باید یک شیء باشد.");
  }
  const minimumPlan = data.minimumPlan === "NEX_5G_ULTIMATE" ? "NEX_5G_ULTIMATE"
    : data.minimumPlan === "NEX_4G_PREMIUM" ? "NEX_4G_PREMIUM" : null;
  if (!minimumPlan) return fail("سطح اشتراک کانفیگ معتبر نیست.");
  const label = typeof data.label === "string" && data.label.trim()
    ? data.label.trim().slice(0, 64) : "JSON config";
  const encrypted = await encryptConfig(data.config, env.CODE_ENCRYPTION_KEY);
  await env.DB.prepare(
    "INSERT INTO managed_json_configs (id, account_slot, label, minimum_plan, config, enabled, created_at) VALUES (?, ?, ?, ?, ?, 1, ?)"
  ).bind(id(), slot, label, minimumPlan, encrypted, Date.now()).run();
  return reply({ok:true, label, accountSlot:slot}, 201);
}
async function listJson(request: Request, env: ConfigPanelEnv): Promise<Response> {
  if (!authorized(request, env)) return fail("دسترسی غیرمجاز است.", 401);
  const rows = await env.DB.prepare(
    "SELECT id, account_slot, label, minimum_plan, enabled, created_at FROM managed_json_configs ORDER BY account_slot, created_at DESC"
  ).all<{id:string;account_slot:number;label:string;minimum_plan:string;enabled:number;created_at:number}>();
  return reply({ok:true, items:rows.results || []});
}
async function removeJson(request: Request, env: ConfigPanelEnv): Promise<Response> {
  if (!authorized(request, env)) return fail("دسترسی غیرمجاز است.", 401);
  const data = await body(request);
  if (!data || typeof data.id !== "string" || !/^[a-f0-9]{32}$/.test(data.id)) return fail("شناسه نامعتبر است.");
  const result = await env.DB.prepare("DELETE FROM managed_json_configs WHERE id = ?").bind(data.id).run();
  if ((result.meta.changes || 0) !== 1) return fail("مورد پیدا نشد.", 404);
  return reply({ok:true});
}

const page = '<!doctype html><html lang="fa" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>NEXVPN Config Manager</title><style>*{box-sizing:border-box}body{font-family:system-ui;background:#0b1020;color:#f3f5ff;margin:0;padding:16px}main{max-width:850px;margin:20px auto;background:#151d31;border:1px solid #303d59;border-radius:20px;padding:20px}h1{font-size:23px}.muted{color:#aebbd3;font-size:13px;line-height:1.8}.panel{background:#0d1528;border:1px solid #34425f;border-radius:14px;padding:14px;margin:14px 0}label{display:block;margin:10px 0 6px}input,select,textarea,button{width:100%;padding:12px;border-radius:10px;border:1px solid #405071;background:#0a1224;color:#fff;font:inherit}textarea{min-height:180px;direction:ltr;text-align:left}button{background:#7159e8;border:0;font-weight:700;margin-top:10px}.item{display:flex;justify-content:space-between;align-items:center;gap:10px;border-bottom:1px solid #303d59;padding:12px 0}.item button{width:auto;background:#9b354b}.tag{color:#b8aaff;font-size:12px}.row{display:grid;grid-template-columns:1fr 2fr;gap:10px}@media(max-width:560px){.row{grid-template-columns:1fr}.item{align-items:flex-start;flex-direction:column}.item button{width:100%}}</style></head><body><div id="adminGate" style="position:fixed;inset:0;z-index:99999;background:#090e1b;display:flex;align-items:center;justify-content:center;padding:20px"><div style="width:min(440px,100%);background:#182238;border:1px solid #405071;border-radius:18px;padding:22px;box-shadow:0 20px 80px #0009"><h2 style="margin-top:0">ورود مدیر — مدیریت کانفیگ</h2><p style="color:#b8c5dc;line-height:1.8">رمز مدیر را وارد و تأیید کن تا بارگذاری حساب‌های Cloudflare، کانفیگ‌ها و JSON فعال شود.</p><label for="gateToken">رمز مدیر</label><input id="gateToken" type="password" autocomplete="current-password" style="box-sizing:border-box;width:100%;padding:12px;border-radius:10px;border:1px solid #52627f;background:#0a1224;color:white;font:inherit"><button id="gateVerify" type="button" style="width:100%;padding:12px;margin-top:12px;border:0;border-radius:10px;background:#7657ed;color:white;font:inherit;font-weight:700">تأیید و ورود به پنل</button><div id="gateStatus" role="status" style="color:#ffbdc7;margin-top:10px"></div></div></div><script>(()=>{const $=id=>document.getElementById(id);$("gateVerify").addEventListener("click",async()=>{const token=$("gateToken").value.trim();if(!token){$("gateStatus").textContent="رمز مدیر را وارد کن.";return}$("gateVerify").disabled=true;$("gateStatus").textContent="در حال بررسی...";try{const response=await fetch("/admin/subscriptions",{headers:{Authorization:"Bearer "+token}});const data=await response.json();if(!response.ok||!data.ok)throw new Error(data.error||"رمز مدیر نادرست است.");$("token").value=token;$("adminGate").remove();await load();}catch(e){$("gateStatus").textContent=e.message||"بررسی انجام نشد."}finally{if($("gateVerify"))$("gateVerify").disabled=false}});$("gateToken").addEventListener("keydown",e=>{if(e.key==="Enter")$("gateVerify").click()})})();</script><main><h1>مدیریت کانفیگ‌های NEXVPN</h1><p class="muted">کانفیگ‌ها را در گروه حساب مربوطه ذخیره کن. پنل دسته‌بندی و مدیریت می‌کند؛ جابه‌جایی به‌دلیل رسیدن به سهمیه برای دور زدن محدودیت سرویس انجام نمی‌شود.</p><section class="panel"><label>توکن مدیر</label><input id="token" type="password" autocomplete="off" placeholder="ADMIN_API_TOKEN"><div class="row"><div><label>گروه حساب</label><select id="accountSelect"><option value="">ابتدا حساب‌های ثبت‌شده را بارگذاری کنید</option></select></div><div><label>نام گروه / برچسب</label><input id="label" maxlength="40" placeholder="مثلاً سرورهای اروپا"></div></div><label>کانفیگ‌ها (هر خط یک کانفیگ)</label><textarea id="configs" placeholder="vless://...&#10;vmess://...&#10;trojan://..."></textarea><button id="upload">ذخیره کانفیگ‌ها</button><div id="status" class="muted"></div></section><section class="panel"><h3>ورود کانفیگ JSON</h3><p class="muted">متن کامل فایل JSON را وارد کن. پنل فقط آن را اعتبارسنجی و به‌صورت رمزنگاری‌شده ذخیره می‌کند.</p><label>حساب Cloudflare مخصوص این JSON</label><select id="jsonAccountSelect"><option value="">ابتدا حساب‌ها را بارگذاری کن</option></select><label>نام / برچسب</label><input id="jsonLabel" maxlength="64" placeholder="مثلاً کانفیگ اصلی"><label>حداقل پلن لازم</label><select id="jsonMinimumPlan"><option value="NEX_4G_PREMIUM">4G PREMIUM و بالاتر</option><option value="NEX_5G_ULTIMATE">فقط 5G ULTIMATE</option></select><label>متن کامل JSON</label><textarea id="jsonConfig" style="min-height:260px" placeholder="Paste a JSON object here"></textarea><button id="saveJson">ذخیره JSON</button><button id="refreshJson" type="button">نمایش JSONهای ذخیره‌شده</button><div id="jsonStatus" class="muted"></div><div id="jsonItems"></div></section><section class="panel"><h3>کانفیگ‌های ثبت‌شده</h3><button id="refresh">تازه‌سازی فهرست</button><div id="items" class="muted"></div></section><script>const $=id=>document.getElementById(id);const hs=()=>({"Authorization":"Bearer "+$("token").value.trim(),"Content-Type":"application/json"});let accountNames=new Map();async function load(){if(!$("token").value.trim())return;const ar=await fetch("/admin/cloudflare/accounts",{headers:hs()});const ad=await ar.json();if(!ad.ok)throw Error(ad.error||"خطا در دریافت حساب‌های Cloudflare");const available=(ad.items||[]).filter(x=>x.configured);accountNames=new Map();for(const x of available)accountNames.set(x.slot,x.displayName);for(const selectId of ["accountSelect","jsonAccountSelect"]){const select=$(selectId);const previous=select.value;select.textContent="";for(const x of available){const option=document.createElement("option");option.value=String(x.slot);option.textContent=x.displayName+" · حساب "+x.slot+(x.enabled?"":" · غیرفعال");option.disabled=!x.enabled;select.append(option)}if(!available.length){const option=document.createElement("option");option.value="";option.textContent="هیچ حسابی ثبت نشده؛ ابتدا /admin/cloudflare را تکمیل کن";select.append(option)}else if(available.some(x=>String(x.slot)===previous&&x.enabled)){select.value=previous}}const r=await fetch("/admin/configs/list",{headers:hs()});const d=await r.json();if(!d.ok)throw Error(d.error||"خطا");$("items").textContent="";if(!d.items.length){$("items").textContent="هنوز کانفیگی ثبت نشده است.";return}for(const x of d.items){const el=document.createElement("div");el.className="item";const info=document.createElement("div");const b=document.createElement("b");b.textContent=(accountNames.get(x.account_slot)||"حساب ثبت‌نشده "+x.account_slot)+" · "+x.label;const sub=document.createElement("div");sub.className="tag";sub.textContent=x.protocol.toUpperCase()+" · "+(x.enabled?"فعال":"غیرفعال");info.append(b,sub);const del=document.createElement("button");del.textContent="حذف";del.onclick=async()=>{if(!confirm("این کانفیگ حذف شود؟"))return;const q=await fetch("/admin/configs/delete",{method:"POST",headers:hs(),body:JSON.stringify({id:x.id})});const z=await q.json();$("status").textContent=z.ok?"حذف شد.":z.error;await load()};el.append(info,del);$("items").append(el)}}async function loadJson(){const r=await fetch("/admin/configs/json-list",{headers:hs()});const d=await r.json();if(!d.ok)throw Error(d.error||"خطا");const box=$("jsonItems");box.textContent="";if(!d.items.length){box.textContent="هنوز JSON ذخیره نشده است.";return}for(const x of d.items){const el=document.createElement("div");el.className="item";const info=document.createElement("span");info.textContent=(accountNames.get(x.account_slot)||"حساب "+x.account_slot)+" · "+x.label+" · "+(x.minimum_plan==="NEX_5G_ULTIMATE"?"فقط 5G":"4G و بالاتر")+" · "+new Date(x.created_at).toLocaleString();const del=document.createElement("button");del.textContent="حذف";del.onclick=async()=>{if(!confirm("این JSON حذف شود؟"))return;const q=await fetch("/admin/configs/json-delete",{method:"POST",headers:hs(),body:JSON.stringify({id:x.id})});const z=await q.json();$("jsonStatus").textContent=z.ok?"حذف شد.":z.error;await loadJson()};el.append(info,del);box.append(el)}}$("saveJson").onclick=async()=>{try{if(!$("jsonAccountSelect").value)throw Error("برای JSON یک حساب فعال Cloudflare انتخاب کن.");const raw=$("jsonConfig").value;JSON.parse(raw);$("saveJson").disabled=true;$("jsonStatus").textContent="در حال ذخیره امن...";const r=await fetch("/admin/configs/json-upload",{method:"POST",headers:hs(),body:JSON.stringify({accountSlot:Number($("jsonAccountSelect").value),label:$("jsonLabel").value,minimumPlan:$("jsonMinimumPlan").value,config:raw})});const d=await r.json();if(!d.ok)throw Error(d.error||"خطا");$("jsonStatus").textContent="JSON با موفقیت و به‌صورت رمزنگاری‌شده ذخیره شد."; $("jsonConfig").value="";await loadJson()}catch(e){$("jsonStatus").textContent=e.message}finally{$("saveJson").disabled=false}};$("refreshJson").onclick=()=>loadJson().catch(e=>$("jsonStatus").textContent=e.message);$("upload").onclick=async()=>{try{if(!$("accountSelect").value)throw Error("ابتدا یک حساب واقعی و فعال از فهرست انتخاب کن.");$("upload").disabled=true;$("status").textContent="در حال ذخیره...";const r=await fetch("/admin/configs/upload",{method:"POST",headers:hs(),body:JSON.stringify({accountSlot:Number($("accountSelect").value),label:$("label").value,configs:$("configs").value})});const d=await r.json();if(!d.ok)throw Error(d.error||"خطا");$("status").textContent=d.count+" کانفیگ در گروه حساب "+d.accountSlot+" ذخیره شد.";$("configs").value="";await load()}catch(e){$("status").textContent=e.message}finally{$("upload").disabled=false}};$("refresh").onclick=()=>load().catch(e=>$("status").textContent=e.message);</script></main></body></html>';
export async function handleConfigPanel(request: Request, env: ConfigPanelEnv): Promise<Response | null> {
  const path = new URL(request.url).pathname;
  if (path === "/admin/configs" && request.method === "GET") {
    return new Response(page, {headers:{"Content-Type":"text/html; charset=utf-8","Cache-Control":"no-store"}});
  }
  if (path === "/admin/configs/list" && request.method === "GET") return list(request, env);
  if (path === "/admin/configs/upload" && request.method === "POST") return upload(request, env);
  if (path === "/admin/configs/delete" && request.method === "POST") return remove(request, env);
  if (path === "/admin/configs/json-upload" && request.method === "POST") return uploadJson(request, env);
  if (path === "/admin/configs/json-list" && request.method === "GET") return listJson(request, env);
  if (path === "/admin/configs/json-delete" && request.method === "POST") return removeJson(request, env);
  return null;
}
