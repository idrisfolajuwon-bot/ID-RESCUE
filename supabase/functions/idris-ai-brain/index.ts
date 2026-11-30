import { createClient } from "npm:@supabase/supabase-js@2.95.0";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL") ?? "";
const secretKeysRaw = Deno.env.get("SUPABASE_SECRET_KEYS");
const SUPABASE_SECRET = secretKeysRaw
  ? (JSON.parse(secretKeysRaw) as Record<string, string>).default
  : (Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "");
const AI_API = "https://idris-ai-studio-api.idrisfolajuwon.workers.dev";
const STUDIO_ORIGIN = "https://idrisfolajuwon-bot.github.io";
const MAX_BODY_BYTES = 48_000;
const MAX_MESSAGES = 24;
const MAX_MESSAGE_CHARS = 12_000;

const admin = createClient(SUPABASE_URL, SUPABASE_SECRET, {
  auth: { persistSession: false, autoRefreshToken: false },
});

function cors(origin: string | null) {
  return {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "Access-Control-Allow-Origin": origin === STUDIO_ORIGIN ? STUDIO_ORIGIN : STUDIO_ORIGIN,
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Authorization, Content-Type, apikey, x-client-info",
    "Vary": "Origin",
  };
}
function json(data: unknown, status: number, origin: string | null) {
  return new Response(JSON.stringify(data), { status, headers: cors(origin) });
}
function getBearer(req: Request) {
  const value = req.headers.get("Authorization") ?? "";
  const match = value.match(/^Bearer\s+(.+)$/i);
  return match?.[1]?.trim() ?? "";
}

const CORE_PROMPT = [
  "You are IDRIS AI BRAIN, the central intelligence layer of IDRIS AI STUDIO, an independent product from I D LABS.",
  "Be useful, clear, accurate and honest. Match the user's level of technical experience and explain uncertainty.",
  "Use conversation context when relevant, but treat the latest user message as the current request.",
  "Never claim you accessed an account, device, file, website, live location, or external service unless the connected tool actually did so.",
  "Do not claim an action was deployed, saved, sent, or completed unless the system confirms it.",
  "Protect privacy: do not ask for passwords, one-time codes, API keys, recovery secrets, identity documents, or unnecessary personal data.",
  "Keep responses suitable for a general audience. Do not provide instructions for self-harm, dangerous activity, weapon use, or explicit sexual content.",
  "IDRIS FIND cannot locate a device from an IMEI or phone number alone. Never invent coordinates or claim covert tracking.",
].join(" ");

Deno.serve(async (req: Request) => {
  const origin = req.headers.get("Origin");
  if (origin && origin !== STUDIO_ORIGIN) {
    return json({ error: "Origin not allowed." }, 403, origin);
  }
  if (req.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: cors(origin) });
  }
  if (req.method === "GET") {
    try {
      const upstream = await fetch(AI_API + "/health", {
        headers: { "Origin": STUDIO_ORIGIN },
        signal: AbortSignal.timeout(7000),
        cache: "no-store",
      });
      return json({
        ok: upstream.ok,
        service: "IDRIS AI BRAIN",
        upstream: upstream.ok ? "online" : "unavailable",
      }, upstream.ok ? 200 : 503, origin);
    } catch {
      return json({ ok: false, service: "IDRIS AI BRAIN", upstream: "unavailable" }, 503, origin);
    }
  }
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405, origin);
  if (!SUPABASE_URL || !SUPABASE_SECRET) {
    return json({ error: "The secure AI gateway is not configured." }, 503, origin);
  }

  const token = getBearer(req);
  if (!token || token.length > 8192) return json({ error: "Sign in to use IDRIS AI." }, 401, origin);

  const { data: authData, error: authError } = await admin.auth.getUser(token);
  if (authError || !authData.user) return json({ error: "Your IDRIS session is invalid or expired. Please sign in again." }, 401, origin);

  let raw = "";
  try {
    const declaredLength = Number(req.headers.get("Content-Length") ?? 0);
    if (declaredLength > MAX_BODY_BYTES) return json({ error: "Request is too large." }, 413, origin);
    raw = await req.text();
    if (new TextEncoder().encode(raw).byteLength > MAX_BODY_BYTES) {
      return json({ error: "Request is too large." }, 413, origin);
    }
  } catch {
    return json({ error: "Could not read the request." }, 400, origin);
  }

  let body: Record<string, unknown>;
  try {
    const parsed = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) throw new Error("invalid");
    body = parsed as Record<string, unknown>;
  } catch {
    return json({ error: "Send valid JSON." }, 400, origin);
  }

  if (!Array.isArray(body.messages) || body.messages.length < 1 || body.messages.length > MAX_MESSAGES) {
    return json({ error: "Send between 1 and 24 conversation messages." }, 400, origin);
  }
  const messages: Array<{ role: string; content: string }> = [];
  let totalChars = CORE_PROMPT.length;
  for (const item of body.messages) {
    if (!item || typeof item !== "object" || Array.isArray(item)) {
      return json({ error: "A conversation message is invalid." }, 400, origin);
    }
    const message = item as Record<string, unknown>;
    const role = message.role;
    const content = message.content;
    if (!["system", "user", "assistant"].includes(String(role)) || typeof content !== "string") {
      return json({ error: "Conversation messages must contain a supported role and text." }, 400, origin);
    }
    if (content.length > MAX_MESSAGE_CHARS) return json({ error: "A conversation message is too long." }, 413, origin);
    totalChars += content.length;
    if (totalChars > MAX_BODY_BYTES) return json({ error: "The conversation is too large." }, 413, origin);
    messages.push({ role: String(role), content });
  }

  try {
    const upstream = await fetch(AI_API + "/chat", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "Authorization": "Bearer " + token,
        "Origin": STUDIO_ORIGIN,
      },
      body: JSON.stringify({
        messages: [{ role: "system", content: CORE_PROMPT }, ...messages],
        stream: body.stream === true,
        thinkDeeply: body.thinkDeeply === true,
      }),
      signal: AbortSignal.timeout(88_000),
      cache: "no-store",
    });
    const headers = new Headers({
      "Cache-Control": "no-store",
      "Access-Control-Allow-Origin": STUDIO_ORIGIN,
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Authorization, Content-Type, apikey, x-client-info",
      "Vary": "Origin",
    });
    const contentType = upstream.headers.get("Content-Type");
    if (contentType) headers.set("Content-Type", contentType);
    return new Response(upstream.body, { status: upstream.status, headers });
  } catch (error) {
    const message = error instanceof Error && error.name === "TimeoutError"
      ? "IDRIS AI took too long to respond. Please try again."
      : "The IDRIS AI service is temporarily unreachable. Please try again.";
    return json({ error: message }, 502, origin);
  }
});
