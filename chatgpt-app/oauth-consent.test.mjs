import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const consentHtml = await readFile(
  new URL("../studio/oauth-consent.html", import.meta.url),
  "utf8"
);

const moduleScript = consentHtml.match(/<script type="module">([\\s\\S]*?)<\\/script>/);

test("OAuth consent page module has valid JavaScript syntax", () => {
  assert.ok(moduleScript, "the OAuth consent page module script exists");
  assert.doesNotThrow(() => new Function(moduleScript[1]));
});

test("OAuth consent UI only permits ChatGPT's documented HTTPS callback paths", () => {
  assert.match(consentHtml, /callback\\.hostname === "chatgpt\\.com"/);
  assert.match(consentHtml, /connector_platform_oauth_redirect/);
  assert.match(consentHtml, /connector\\/oauth\\/\[\^/\]\+/);
  assert.match(consentHtml, /scopes\\.includes\\("email"\\)/);
});

test("OAuth consent screen requires an identified requesting application", () => {
  assert.match(consentHtml, /details\\?\\.client\\?\\.name/);
  assert.match(consentHtml, /approveAuthorization/);
  assert.match(consentHtml, /denyAuthorization/);
});
