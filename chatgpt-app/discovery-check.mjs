const projectRef = "fgkylbebokqcviqcbmoi";
const endpoint = `https://${projectRef}.supabase.co/.well-known/oauth-authorization-server/auth/v1`;
const expectedIssuer = `https://${projectRef}.supabase.co/auth/v1`;

const response = await fetch(endpoint, {
  headers: { Accept: "application/json" },
  signal: AbortSignal.timeout(15000)
});

if (!response.ok) {
  throw new Error(`Supabase OAuth discovery returned HTTP ${response.status}`);
}

const metadata = await response.json();
const result = {
  issuer: metadata.issuer ?? null,
  authorization_endpoint: metadata.authorization_endpoint ?? null,
  token_endpoint: metadata.token_endpoint ?? null,
  registration_endpoint: metadata.registration_endpoint ?? null,
  client_id_metadata_document_supported: metadata.client_id_metadata_document_supported === true,
  authorization_response_iss_parameter_supported: metadata.authorization_response_iss_parameter_supported === true,
  code_challenge_methods_supported: metadata.code_challenge_methods_supported ?? [],
  token_endpoint_auth_methods_supported: metadata.token_endpoint_auth_methods_supported ?? [],
  grant_types_supported: metadata.grant_types_supported ?? [],
  scopes_supported: metadata.scopes_supported ?? []
};

console.log("Supabase OAuth discovery preflight:");
console.log(JSON.stringify(result, null, 2));

const problems = [];
if (result.issuer !== expectedIssuer) problems.push("issuer does not match the expected Supabase Auth issuer");
if (!result.authorization_endpoint?.startsWith("https://")) problems.push("HTTPS authorization_endpoint is missing");
if (!result.token_endpoint?.startsWith("https://")) problems.push("HTTPS token_endpoint is missing");
if (!result.code_challenge_methods_supported.includes("S256")) problems.push("PKCE S256 is not advertised");
if (!result.token_endpoint_auth_methods_supported.includes("none")) problems.push("Public-client token authentication method 'none' is not advertised");
if (!result.grant_types_supported.includes("authorization_code")) problems.push("authorization_code grant is not advertised");
if (!result.scopes_supported.includes("email")) problems.push("email scope is not advertised");
if (!result.registration_endpoint && !result.client_id_metadata_document_supported) {
  problems.push("neither dynamic client registration nor Client ID Metadata Documents is advertised");
}

if (problems.length) {
  console.error("OAuth preflight blockers:");
  for (const problem of problems) console.error("- " + problem);
  process.exitCode = 1;
} else {
  console.log("Discovery checks passed. This does not prove live consent/token exchange or RFC 8707 resource-to-audience handling.");
}
