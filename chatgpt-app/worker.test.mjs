import test from "node:test";
import assert from "node:assert/strict";
import worker from "./worker.js";

const SUPABASE_URL = "https://idris-test.supabase.co";
const SUPABASE_AUTH = SUPABASE_URL + "/auth/v1";
const SUPABASE_KEY = "sb_publishable_test_key";
const RESOURCE_URL = "https://mcp.example.test";
const USER_ID = "00000000-0000-4000-8000-000000000001";

function encodeJson(value) {
  return Buffer.from(JSON.stringify(value)).toString("base64url");
}

function makeToken(overrides = {}) {
  const claims = {
    iss: SUPABASE_AUTH,
    aud: ["authenticated", RESOURCE_URL],
    exp: Math.floor(Date.now() / 1000) + 600,
    sub: USER_ID,
    role: "authenticated",
    client_id: "test-oauth-client",
    is_anonymous: false,
    idris_mcp_access: true,
    idris_mcp_scopes: ["email"],
    ...overrides
  };
  return encodeJson({ alg: "RS256", typ: "JWT", kid: "test-key" }) +
    "." + encodeJson(claims) + ".test-signature";
}

function makeEnv(options = {}) {
  const clientKeys = [];
  return {
    SUPABASE_URL,
    SUPABASE_PUBLISHABLE_KEY: SUPABASE_KEY,
    IDRIS_MCP_OAUTH_CLIENT_ID: "test-oauth-client",
    MCP_RESOURCE_URL: RESOURCE_URL,
    IDRIS_API: {
      fetch: async request => {
        const path = new URL(request.url).pathname;
        if (path === "/chat") {
          const body = await request.json();
          assert.equal(body.messages.at(-1).content, "Say hello.");
          return new Response(JSON.stringify({ reply: "Hello from IDRIS AI STUDIO." }), {
            status: 200,
            headers: { "Content-Type": "application/json" }
          });
        }
        if (path === "/image") {
          return new Response(new Uint8Array([137, 80, 78, 71]), {
            status: 200,
            headers: { "Content-Type": "image/png" }
          });
        }
        return new Response("Not found", { status: 404 });
      }
    },
    IDRIS_MCP_CLIENT_LIMIT: {
      limit: async input => {
        clientKeys.push(input.key);
        return { success: options.clientLimit !== false };
      }
    },
    IDRIS_MCP_GLOBAL_LIMIT: {
      limit: async () => ({ success: options.globalLimit !== false })
    },
    __clientKeys: clientKeys
  };
}

async function post(payload, headers = {}, env = {}) {
  const request = new Request("https://mcp.example.test/mcp", {
    method: "POST",
    headers: { "Content-Type": "application/json", ...headers },
    body: JSON.stringify(payload)
  });
  const response = await worker.fetch(request, env);
  return { response, body: response.status === 202 ? null : await response.json() };
}

async function withMockSupabaseUser(userId, callback) {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async (input, init = {}) => {
    assert.equal(String(input), SUPABASE_AUTH + "/user");
    const headers = new Headers(init.headers || {});
    assert.equal(headers.get("apikey"), SUPABASE_KEY);
    assert.match(headers.get("Authorization") || "", /^Bearer /);
    return new Response(JSON.stringify({ id: userId }), {
      status: 200,
      headers: { "Content-Type": "application/json" }
    });
  };
  try {
    return await callback();
  } finally {
    globalThis.fetch = originalFetch;
  }
}

test("health endpoint advertises the two IDRIS tools", async () => {
  const response = await worker.fetch(new Request("https://mcp.example.test/health"), {});
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.ok, true);
  assert.deepEqual(body.tools, ["ask_idris_ai", "create_image"]);
});

test("protected resource metadata identifies Supabase as the OAuth issuer", async () => {
  const response = await worker.fetch(
    new Request("https://mcp.example.test/.well-known/oauth-protected-resource"),
    makeEnv()
  );
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.resource, RESOURCE_URL);
  assert.deepEqual(body.authorization_servers, [SUPABASE_AUTH]);
  assert.deepEqual(body.scopes_supported, ["email"]);
});

test("unauthenticated tool calls receive an OAuth challenge", async () => {
  const { response, body } = await post({
    jsonrpc: "2.0", id: 1, method: "tools/call",
    params: { name: "ask_idris_ai", arguments: { question: "Say hello." } }
  }, {}, makeEnv());

  assert.equal(response.status, 401);
  assert.match(response.headers.get("WWW-Authenticate") || "", /oauth-protected-resource/);
  assert.equal(body.result.isError, true);
  assert.ok(body.result._meta["mcp/www_authenticate"][0].includes('error="invalid_token"'));
});

test("tokens missing the authenticated audience are rejected", async () => {
  const token = makeToken({ aud: RESOURCE_URL });
  const { response, body } = await post({
    jsonrpc: "2.0", id: 24, method: "tools/call",
    params: { name: "ask_idris_ai", arguments: { question: "Say hello." } }
  }, { Authorization: "Bearer " + token }, makeEnv());

  assert.equal(response.status, 401);
  assert.equal(body.result.isError, true);
});

test("tokens for a different audience are rejected before Supabase user lookup", async () => {
  const token = makeToken({ aud: "https://another-resource.example" });
  const { response, body } = await post({
    jsonrpc: "2.0", id: 2, method: "tools/call",
    params: { name: "ask_idris_ai", arguments: { question: "Say hello." } }
  }, { Authorization: "Bearer " + token }, makeEnv());

  assert.equal(response.status, 401);
  assert.equal(body.result.isError, true);
});

test("tokens from an unapproved OAuth client are rejected before Supabase user lookup", async () => {
  const token = makeToken({ client_id: "different-oauth-client" });
  const { response, body } = await post({
    jsonrpc: "2.0", id: 22, method: "tools/call",
    params: { name: "ask_idris_ai", arguments: { question: "Say hello." } }
  }, { Authorization: "Bearer " + token }, makeEnv());

  assert.equal(response.status, 401);
  assert.equal(body.result.isError, true);
});

test("MCP authentication fails closed when the approved OAuth client is not configured", async () => {
  const token = makeToken();
  const env = makeEnv();
  delete env.IDRIS_MCP_OAUTH_CLIENT_ID;
  const { response, body } = await post({
    jsonrpc: "2.0", id: 23, method: "tools/call",
    params: { name: "ask_idris_ai", arguments: { question: "Say hello." } }
  }, { Authorization: "Bearer " + token }, env);

  assert.equal(response.status, 503);
  assert.equal(body.error.code, -32002);
});

test("expired OAuth tokens are rejected", async () => {
  const token = makeToken({ exp: Math.floor(Date.now() / 1000) - 10 });
  const { response, body } = await post({
    jsonrpc: "2.0", id: 20, method: "tools/call",
    params: { name: "ask_idris_ai", arguments: { question: "Say hello." } }
  }, { Authorization: "Bearer " + token }, makeEnv());

  assert.equal(response.status, 401);
  assert.equal(body.result.isError, true);
});

test("tokens without the IDRIS permission claims are rejected", async () => {
  const token = makeToken({ idris_mcp_access: false, idris_mcp_scopes: [] });
  const { response, body } = await post({
    jsonrpc: "2.0", id: 21, method: "tools/call",
    params: { name: "ask_idris_ai", arguments: { question: "Say hello." } }
  }, { Authorization: "Bearer " + token }, makeEnv());

  assert.equal(response.status, 401);
  assert.equal(body.result.isError, true);
});

test("a valid Supabase OAuth token can call IDRIS AI and is rate-limited by account", async () => {
  const token = makeToken();
  const env = makeEnv();
  await withMockSupabaseUser(USER_ID, async () => {
    const { response, body } = await post({
      jsonrpc: "2.0", id: 3, method: "tools/call",
      params: { name: "ask_idris_ai", arguments: { question: "Say hello." } }
    }, { Authorization: "Bearer " + token }, env);

    assert.equal(response.status, 200);
    assert.equal(body.result.isError, false);
    assert.equal(body.result.content[0].text, "Hello from IDRIS AI STUDIO.");
    assert.deepEqual(env.__clientKeys, ["user:" + USER_ID]);
  });
});

test("tool execution fails closed when rate-limit bindings reject the request", async () => {
  const token = makeToken();
  const env = makeEnv({ clientLimit: false });
  await withMockSupabaseUser(USER_ID, async () => {
    const { response, body } = await post({
      jsonrpc: "2.0", id: 4, method: "tools/call",
      params: { name: "ask_idris_ai", arguments: { question: "Say hello." } }
    }, { Authorization: "Bearer " + token }, env);

    assert.equal(response.status, 200);
    assert.equal(body.result.isError, true);
    assert.match(body.result.content[0].text, /request limit/);
  });
});

test("unknown route returns 404", async () => {
  const response = await worker.fetch(new Request("https://mcp.example.test/other"), {});
  assert.equal(response.status, 404);
});

test("OPTIONS allows Bearer authorization headers", async () => {
  const response = await worker.fetch(new Request("https://mcp.example.test/mcp", { method: "OPTIONS" }), {});
  assert.equal(response.status, 204);
  assert.match(response.headers.get("Access-Control-Allow-Methods"), /POST/);
  assert.match(response.headers.get("Access-Control-Allow-Headers"), /Authorization/);
});

test("malformed JSON returns a parse error", async () => {
  const response = await worker.fetch(new Request("https://mcp.example.test/mcp", {
    method: "POST",
    body: "{",
    headers: { "Content-Type": "application/json" }
  }), makeEnv());
  assert.equal(response.status, 400);
  const body = await response.json();
  assert.equal(body.error.code, -32700);
});

test("legacy MCP initialization negotiates a supported protocol version", async () => {
  const { response, body } = await post({
    jsonrpc: "2.0", id: 5, method: "initialize",
    params: { protocolVersion: "2025-03-26", capabilities: {}, clientInfo: { name: "test", version: "1" } }
  });
  assert.equal(response.status, 200);
  assert.equal(body.result.protocolVersion, "2025-03-26");
  assert.equal(body.result.serverInfo.name, "idris-ai-studio");
});

test("legacy tools/list advertises OAuth and does not advertise anonymous access", async () => {
  const { body } = await post({ jsonrpc: "2.0", id: 6, method: "tools/list", params: {} });
  const tools = body.result.tools;
  assert.deepEqual(tools.map(tool => tool.name), ["ask_idris_ai", "create_image"]);
  for (const tool of tools) {
    assert.deepEqual(tool._meta.securitySchemes, [{ type: "oauth2", scopes: ["email"] }]);
  }
});

test("modern MCP discovery returns the advertised capability set", async () => {
  const { response, body } = await post(
    {
      jsonrpc: "2.0", id: 7, method: "server/discover",
      params: { _meta: {
        "io.modelcontextprotocol/protocolVersion": "2026-07-28",
        "io.modelcontextprotocol/clientCapabilities": {}
      } }
    },
    { "MCP-Protocol-Version": "2026-07-28", "Mcp-Method": "server/discover" }
  );
  assert.equal(response.status, 200);
  assert.equal(body.result.resultType, "complete");
  assert.deepEqual(body.result.supportedVersions, ["2026-07-28"]);
  assert.ok(body.result.capabilities.tools);
});

test("modern tools/list includes result metadata and OAuth schemes", async () => {
  const { body } = await post(
    {
      jsonrpc: "2.0", id: 8, method: "tools/list",
      params: { _meta: {
        "io.modelcontextprotocol/protocolVersion": "2026-07-28",
        "io.modelcontextprotocol/clientCapabilities": {}
      } }
    },
    { "MCP-Protocol-Version": "2026-07-28", "Mcp-Method": "tools/list" }
  );
  assert.equal(body.result.resultType, "complete");
  assert.equal(body.result.tools.length, 2);
  assert.ok(body.result.tools.every(tool => tool._meta.securitySchemes[0].type === "oauth2"));
});

test("oversized declared requests are rejected before parsing", async () => {
  const response = await worker.fetch(new Request("https://mcp.example.test/mcp", {
    method: "POST",
    headers: { "Content-Type": "application/json", "Content-Length": "16001" },
    body: "{}"
  }), makeEnv());
  assert.equal(response.status, 413);
});
