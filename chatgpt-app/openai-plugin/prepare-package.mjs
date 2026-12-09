import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const checkOnly = process.argv.includes("--check-only");
const suppliedUrl = process.env.MCP_SERVER_URL || "";
const serverUrl = checkOnly ? "https://mcp.example.invalid/mcp" : suppliedUrl;

function fail(message) {
  console.error("OpenAI plugin package preparation failed: " + message);
  process.exit(1);
}

if (!serverUrl) fail("Set MCP_SERVER_URL to the deployed public HTTPS MCP endpoint ending in /mcp.");
let parsed;
try { parsed = new URL(serverUrl); } catch { fail("MCP_SERVER_URL must be a valid URL."); }
if (parsed.protocol !== "https:" || parsed.pathname !== "/mcp" || parsed.search || parsed.hash || parsed.username || parsed.password) {
  fail("MCP_SERVER_URL must be an HTTPS URL ending exactly in /mcp, with no credentials, query or fragment.");
}

const plugin = JSON.parse(fs.readFileSync(path.join(here, "plugin.json.template"), "utf8"));
const mcpText = fs.readFileSync(path.join(here, "mcp.json.template"), "utf8").replaceAll("__MCP_SERVER_URL__", serverUrl);
const mcp = JSON.parse(mcpText);
const ui = plugin?.extensions?.["com.openai"]?.interface;
for (const field of ["displayName", "shortDescription", "longDescription", "developerName", "category", "websiteURL", "supportURL", "privacyPolicyURL", "termsOfServiceURL", "logo"]) {
  if (typeof ui?.[field] !== "string" || !ui[field].trim()) fail("Missing required listing field: " + field);
}
if (ui.displayName.length > 30 || ui.shortDescription.length > 30) fail("Display name or short description exceeds OpenAI's published limit.");
function luminance(hex) {
  const values = hex.slice(1).match(/../g).map(value => parseInt(value, 16) / 255).map(value => value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4);
  return 0.2126 * values[0] + 0.7152 * values[1] + 0.0722 * values[2];
}
function contrast(a, b) {
  const values = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (values[0] + 0.05) / (values[1] + 0.05);
}
if (!/^#[0-9A-Fa-f]{6}$/.test(ui.brandColor || "") || contrast(ui.brandColor, "#FFFFFF") < 2) fail("brandColor must have at least 2:1 contrast against white.");
if (ui.brandColorDark && (!/^#[0-9A-Fa-f]{6}$/.test(ui.brandColorDark) || contrast(ui.brandColorDark, "#212121") < 2)) fail("brandColorDark must have at least 2:1 contrast against #212121.");
if (mcp?.mcpServers?.["idris-ai-studio"]?.url !== serverUrl) fail("Generated MCP server URL does not match MCP_SERVER_URL.");
if (mcp.mcpServers["idris-ai-studio"].extensions["com.openai"].auth.client.mode !== "dcr") fail("Expected Supabase Dynamic Client Registration configuration.");
const iconPath = path.join(here, "assets", "idris-ai-studio.svg");
if (!fs.existsSync(iconPath)) fail("The app listing icon is missing.");
const icon = fs.readFileSync(iconPath, "utf8");
if (!/<svg\b/.test(icon) || !/viewBox="0 0 512 512"/.test(icon)) fail("The app icon must be a square SVG with a 512 by 512 viewBox.");
const review = JSON.parse(fs.readFileSync(path.join(here, "review-cases.draft.json"), "utf8"));
if (!Array.isArray(review.positive) || review.positive.length !== 5 || !Array.isArray(review.negative) || review.negative.length !== 3) {
  fail("The review plan must contain exactly five positive and three negative cases.");
}
if (review.status !== "DRAFT_ONLY_NOT_YET_EXECUTED") fail("Review cases must remain clearly marked as unexecuted until real tests are complete.");

if (checkOnly) {
  console.log("OpenAI plugin templates are valid. A real deployed MCP URL and end-to-end review evidence are still required.");
} else {
  const output = path.join(here, "dist");
  fs.rmSync(output, { recursive: true, force: true });
  fs.mkdirSync(path.join(output, "assets"), { recursive: true });
  fs.writeFileSync(path.join(output, "plugin.json"), JSON.stringify(plugin, null, 2) + "\n");
  fs.writeFileSync(path.join(output, "mcp.json"), mcpText);
  fs.copyFileSync(iconPath, path.join(output, "assets", "idris-ai-studio.svg"));
  console.log("Prepared package folder: " + output);
  console.log("ZIP the contents of this folder only after OAuth, reviewer cases and public listing URLs have been verified.");
}
