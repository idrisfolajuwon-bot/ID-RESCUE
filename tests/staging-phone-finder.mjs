#!/usr/bin/env node
/**
 * IDRIS FIND staging-only integration checks.
 * Node.js 18+; no dependencies.
 *
 * Required environment:
 *   STAGING_SUPABASE_URL
 *   STAGING_SUPABASE_ANON_KEY
 *   STAGING_PROJECT_REF
 *   STAGING_USER_A_ACCESS_TOKEN
 *   STAGING_USER_B_ACCESS_TOKEN
 *
 * This script creates dummy cases. Run only against a disposable staging project
 * and fresh fictional accounts. It deliberately refuses the known production ref.
 */
import assert from "node:assert/strict";

const required = [
  "STAGING_SUPABASE_URL",
  "STAGING_SUPABASE_ANON_KEY",
  "STAGING_PROJECT_REF",
  "STAGING_USER_A_ACCESS_TOKEN",
  "STAGING_USER_B_ACCESS_TOKEN",
];
for (const name of required) {
  if (!process.env[name]) {
    console.error(`Missing required environment variable: ${name}`);
    process.exit(2);
  }
}

const url = process.env.STAGING_SUPABASE_URL.replace(/\/$/, "");
const projectRef = process.env.STAGING_PROJECT_REF;
const PRODUCTION_REF = "fgkylbebokqcviqcbmoi";

assert.notEqual(projectRef, PRODUCTION_REF, "Refusing to run mutations against production.");
assert.match(projectRef, /^[a-z0-9]{20}$/, "STAGING_PROJECT_REF must be a Supabase project ref.");
const parsed = new URL(url);
assert.equal(parsed.protocol, "https:", "Staging URL must use HTTPS.");
assert.equal(parsed.hostname, `${projectRef}.supabase.co`, "URL host must match STAGING_PROJECT_REF.");
assert.equal(process.env.CONFIRM_DISPOSABLE_STAGING, "YES", "Set CONFIRM_DISPOSABLE_STAGING=YES after confirming this is disposable staging.");

const endpoint = `${url}/functions/v1/phone-finder`;
const anonKey = process.env.STAGING_SUPABASE_ANON_KEY;
const tokenA = process.env.STAGING_USER_A_ACCESS_TOKEN;
const tokenB = process.env.STAGING_USER_B_ACCESS_TOKEN;
const results = [];

async function call(action, token, extra = {}) {
  const headers = { "Content-Type": "application/json", apikey: anonKey };
  if (token !== null) headers.Authorization = `Bearer ${token}`;
  const response = await fetch(endpoint, {
    method: "POST",
    headers,
    body: JSON.stringify({ action, ...extra }),
    signal: AbortSignal.timeout(15000),
  });
  const text = await response.text();
  let body;
  try { body = text ? JSON.parse(text) : {}; } catch { body = { raw: text.slice(0, 300) }; }
  return { status: response.status, body };
}
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  console.log(`${ok ? "PASS" : "FAIL"}  ${name} — ${detail}`);
}
function dummyCase(i) {
  return {
    brand: "TEST-BRAND",
    model: `TEST-MODEL-${i}`,
    last_seen_area: `STAGING-ONLY-AREA-${i}`,
    last_seen_at: new Date(Date.now() - 60_000).toISOString(),
  };
}

try {
  const preflight = await fetch(endpoint, {
    method: "OPTIONS",
    headers: {
      Origin: "https://idrisfolajuwon-bot.github.io",
      "Access-Control-Request-Method": "POST",
      "Access-Control-Request-Headers": "authorization, apikey, content-type, x-client-info",
    },
    signal: AbortSignal.timeout(15000),
  });
  const allowedHeaders = (preflight.headers.get("access-control-allow-headers") || "").toLowerCase();
  const corsOk = preflight.status === 204 &&
    ["authorization", "apikey", "content-type", "x-client-info"].every((header) => allowedHeaders.includes(header));
  record("CORS-01 Studio browser preflight headers allowed", corsOk,
    `HTTP ${preflight.status}; allowed headers: ${allowedHeaders || "(none)"}`);
  assert.ok(corsOk, "Studio browser preflight did not allow all required headers.");

  const anonymous = await call("create_case", null, dummyCase("ANON"));
  record("AUTH-01 anonymous create rejected", anonymous.status === 401, `HTTP ${anonymous.status}`);
  assert.equal(anonymous.status, 401);

  const invalid = await call("create_case", "not-a-valid-access-token", dummyCase("INVALID"));
  record("AUTH-02 invalid token rejected", invalid.status === 401, `HTTP ${invalid.status}`);
  assert.equal(invalid.status, 401);

  const createdRefs = [];
  for (let i = 1; i <= 3; i++) {
    const result = await call("create_case", tokenA, dummyCase(`A${i}`));
    const ok = result.status === 201 && typeof result.body?.case?.case_reference === "string";
    record(`CASE-A-${i} account A dummy case created`, ok, `HTTP ${result.status}`);
    assert.ok(ok, JSON.stringify(result.body));
    createdRefs.push(result.body.case.case_reference);
  }

  const fourth = await call("create_case", tokenA, dummyCase("A4"));
  record("CASE-06 account A fourth case rate-limited", fourth.status === 429, `HTTP ${fourth.status}`);
  assert.equal(fourth.status, 429);

  const accountBList = await call("list_cases", tokenB);
  const bJson = JSON.stringify(accountBList.body);
  const noLeak = accountBList.status === 200 && createdRefs.every((ref) => !bJson.includes(ref));
  record("CASE-03 account B cannot see account A cases", noLeak, `HTTP ${accountBList.status}; A references absent`);
  assert.ok(noLeak, "Account B response exposed an account A case reference.");

  // Fresh account B is used for a concurrent burst to exercise the atomic limit.
  const burst = await Promise.all(
    Array.from({ length: 6 }, (_, i) => call("create_case", tokenB, dummyCase(`B-BURST-${i + 1}`)))
  );
  const successes = burst.filter((r) => r.status === 201).length;
  const limited = burst.filter((r) => r.status === 429).length;
  const atomicLimit = successes === 3 && limited === 3;
  record("CASE-06 concurrent burst capped at exactly three", atomicLimit,
    `${successes} created; ${limited} rate-limited; statuses ${burst.map((r) => r.status).join(",")}`);
  assert.ok(atomicLimit, "Concurrent submissions did not produce exactly 3 successes and 3 rate limits.");

  console.log("\nSTAGING CHECKS PASSED. Review and clean up the dummy records/accounts in the staging project.");
} catch (error) {
  console.error("\nSTAGING CHECKS FAILED:", error?.message ?? error);
  process.exitCode = 1;
}
