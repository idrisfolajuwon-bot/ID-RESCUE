import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const consentHtml = await readFile(
  new URL("../studio/oauth-consent.html", import.meta.url),
  "utf8"
);

const moduleTag = '<script type="module">';
const moduleStart = consentHtml.indexOf(moduleTag);
const scriptStart = moduleStart < 0 ? -1 : moduleStart + moduleTag.length;
const scriptEnd = scriptStart < 0 ? -1 : consentHtml.indexOf("</script>", scriptStart);
const moduleSource = scriptStart >= 0 && scriptEnd >= 0
  ? consentHtml.slice(scriptStart, scriptEnd)
  : "";

test("OAuth consent page module has valid JavaScript syntax", () => {
  assert.ok(moduleSource, "the OAuth consent page module script exists");
  assert.doesNotThrow(() => new Function(moduleSource));
});

test("OAuth consent UI only permits ChatGPT's documented HTTPS callback paths", () => {
  assert.ok(consentHtml.includes('callback.hostname === "chatgpt.com"'));
  assert.ok(consentHtml.includes('callback.protocol === "https:"'));
  assert.ok(consentHtml.includes("/connector_platform_oauth_redirect"));
  assert.ok(consentHtml.includes("/connector"));
  assert.ok(consentHtml.includes('scopes.includes("email")'));
});

test("OAuth consent screen requires an identified application and explicit approval", () => {
  assert.ok(consentHtml.includes("details?.client?.name"));
  assert.ok(consentHtml.includes("approveAuthorization"));
  assert.ok(consentHtml.includes("denyAuthorization"));
});
