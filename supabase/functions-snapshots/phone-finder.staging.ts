import { createClient } from "npm:@supabase/supabase-js@2.95.0";

const URL = Deno.env.get("SUPABASE_URL") ?? "";
const secretKeysRaw = Deno.env.get("SUPABASE_SECRET_KEYS");
const secretKey = secretKeysRaw
  ? (JSON.parse(secretKeysRaw) as Record<string, string>).default
  : (Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "");
const STUDIO_ORIGIN = "https://idrisfolajuwon-bot.github.io";
// Keep this disabled until written carrier authorisation, legal review and a tested integration exist.
const CARRIER_REFERRAL_ENABLED = false;

const admin = createClient(URL, secretKey, {
  auth: { persistSession: false, autoRefreshToken: false },
});

function headers(origin: string | null) {
  const allowed = !origin || origin === STUDIO_ORIGIN;
  return {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "Access-Control-Allow-Origin": origin ? (allowed ? origin : STUDIO_ORIGIN) : STUDIO_ORIGIN,
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "Authorization, Content-Type, apikey, x-client-info",
    "Vary": "Origin",
  };
}
function reply(data: unknown, status: number, origin: string | null) {
  return new Response(JSON.stringify(data), { status, headers: headers(origin) });
}
function bearer(req: Request) {
  const value = req.headers.get("Authorization") ?? "";
  const match = value.match(/^Bearer\s+(.+)$/i);
  return match?.[1]?.trim() ?? "";
}
function base64url(bytes: Uint8Array) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}
async function hashToken(token: string) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}
async function signedInUser(req: Request) {
  const token = bearer(req);
  if (!token) return null;
  const { data, error } = await admin.auth.getUser(token);
  if (error || !data.user) return null;
  return data.user;
}
async function ownedDevice(deviceId: string, ownerId: string) {
  const { data, error } = await admin
    .from("phone_finder_devices")
    .select("id,owner_id,nickname,brand,model,status,recovery_enabled,last_seen_at")
    .eq("id", deviceId)
    .eq("owner_id", ownerId)
    .maybeSingle();
  if (error) throw error;
  return data;
}

Deno.serve(async (req: Request) => {
  const origin = req.headers.get("Origin");
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: headers(origin) });
  if (origin && origin !== STUDIO_ORIGIN) return reply({ error: "Origin not allowed." }, 403, origin);
  if (req.method !== "POST") return reply({ error: "Method not allowed." }, 405, origin);
  if (!URL || !secretKey) return reply({ error: "Phone Finder service is not configured." }, 503, origin);

  let body: Record<string, unknown>;
  try {
    const raw = await req.text();
    if (raw.length > 12000) return reply({ error: "Request is too large." }, 413, origin);
    body = JSON.parse(raw);
    if (!body || typeof body !== "object" || Array.isArray(body)) throw new Error("Invalid body");
  } catch {
    return reply({ error: "Send valid JSON." }, 400, origin);
  }

  const action = String(body.action ?? "");
  try {
    if (action === "pause") {
      const deviceToken = bearer(req);
      if (deviceToken.length < 32 || deviceToken.length > 200) return reply({ error: "Device credential is invalid." }, 401, origin);
      const tokenHash = await hashToken(deviceToken);
      const { data: credential, error: credentialError } = await admin
        .from("device_credentials")
        .select("device_id,revoked_at")
        .eq("token_hash", tokenHash)
        .maybeSingle();
      if (credentialError) throw credentialError;
      if (!credential || credential.revoked_at) return reply({ error: "Device credential is invalid or revoked." }, 401, origin);
      const { error: pauseError } = await admin.from("phone_finder_devices")
        .update({ recovery_enabled: false, status: "paused" })
        .eq("id", credential.device_id);
      if (pauseError) throw pauseError;
      return reply({ ok: true, paused: true }, 200, origin);
    }

    if (action === "report") {
      const deviceToken = bearer(req);
      if (deviceToken.length < 32 || deviceToken.length > 200) return reply({ error: "Device credential is invalid." }, 401, origin);
      const tokenHash = await hashToken(deviceToken);
      const { data: credential, error: credentialError } = await admin
        .from("device_credentials")
        .select("device_id,revoked_at")
        .eq("token_hash", tokenHash)
        .maybeSingle();
      if (credentialError) throw credentialError;
      if (!credential || credential.revoked_at) return reply({ error: "Device credential is invalid or revoked." }, 401, origin);

      const { data: device, error: deviceError } = await admin
        .from("phone_finder_devices")
        .select("id,owner_id,recovery_enabled,status")
        .eq("id", credential.device_id)
        .maybeSingle();
      if (deviceError) throw deviceError;
      if (!device || !device.recovery_enabled || device.status === "paused" || device.status === "revoked") {
        return reply({ error: "Recovery is disabled for this device." }, 403, origin);
      }

      const latitude = Number(body.latitude);
      const longitude = Number(body.longitude);
      const accuracy = body.accuracy_m == null ? null : Number(body.accuracy_m);
      if (!Number.isFinite(latitude) || latitude < -90 || latitude > 90 ||
          !Number.isFinite(longitude) || longitude < -180 || longitude > 180 ||
          (accuracy !== null && (!Number.isFinite(accuracy) || accuracy < 0 || accuracy > 100000))) {
        return reply({ error: "Location values are invalid." }, 400, origin);
      }
      const reportedAt = new Date().toISOString();
      const { error: locationError } = await admin.from("phone_finder_last_locations").upsert({
        device_id: device.id,
        owner_id: device.owner_id,
        latitude,
        longitude,
        accuracy_m: accuracy,
        reported_at: reportedAt,
        source: "android_companion",
      }, { onConflict: "device_id" });
      if (locationError) throw locationError;
      const { error: updateError } = await admin.from("phone_finder_devices")
        .update({ status: "active", last_seen_at: reportedAt })
        .eq("id", device.id);
      if (updateError) throw updateError;
      await admin.from("device_credentials").update({ last_used_at: reportedAt }).eq("device_id", device.id);
      return reply({ ok: true, reported_at: reportedAt }, 200, origin);
    }


    // Guest intake is staging-only until adult-led privacy/legal approval and abuse controls are complete.
    if (action === "create_guest_case") {
      const ownerName = String(body.owner_name ?? "").trim();
      const email = String(body.contact_email ?? "").trim().toLowerCase();
      const phone = String(body.contact_phone ?? "").trim();
      const brand = String(body.brand ?? "").trim();
      const model = String(body.model ?? "").trim();
      const imeiRaw = String(body.imei ?? "").trim();
      const imei = imeiRaw || null;
      const operator = String(body.network_operator ?? "");
      const area = String(body.last_seen_area ?? "").trim();
      const lastSeenRaw = String(body.last_seen_at ?? "");
      const lastSeen = new Date(lastSeenRaw);
      const emailOk = /^[^\s@]+@example\.invalid$/.test(email) && email.length <= 254;
      const phoneOk = /^0{8,20}$/.test(phone);
      const operators = ["MTN", "Airtel", "Glo", "9mobile", "Unknown"];
      if (ownerName.length < 2 || ownerName.length > 100 || !emailOk || !phoneOk ||
          brand.length < 2 || brand.length > 40 || model.length < 1 || model.length > 80 ||
          (imei !== null && !/^\d{15}$/.test(imei)) || !operators.includes(operator) ||
          area.length < 2 || area.length > 120 || !lastSeenRaw ||
          Number.isNaN(lastSeen.getTime()) || lastSeen.getTime() > Date.now() + 5 * 60 * 1000) {
        return reply({ error: "Check the required contact and phone details. IMEI is optional and must contain 15 digits if supplied." }, 400, origin);
      }
      const secretBytes = new Uint8Array(32);
      crypto.getRandomValues(secretBytes);
      const recoverySecret = base64url(secretBytes);
      const recoverySecretHash = await hashToken(recoverySecret);
      const emailHash = await hashToken(email);
      const refBytes = new Uint8Array(6);
      crypto.getRandomValues(refBytes);
      const caseReference = "IDF-G-" + [...refBytes].map((b) => b.toString(16).padStart(2, "0")).join("").toUpperCase();
      const { data: created, error: createError } = await admin.rpc("create_phone_recovery_guest_case_limited", {
        p_case_reference: caseReference,
        p_owner_name: ownerName,
        p_contact_email: email,
        p_contact_phone: phone,
        p_brand: brand,
        p_model: model,
        p_imei: imei,
        p_network_operator: operator,
        p_last_seen_area: area,
        p_last_seen_at: lastSeen.toISOString(),
        p_recovery_secret_hash: recoverySecretHash,
        p_email_hash: emailHash,
      });
      if (createError) {
        if (createError.message === "GUEST_CASE_RATE_LIMIT") {
          return reply({ error: "For safety, this email can submit up to 3 staging recovery cases in 24 hours." }, 429, origin);
        }
        if (createError.code === "22023") return reply({ error: "Some recovery details are invalid. Check the form and try again." }, 400, origin);
        throw createError;
      }
      return reply({
        ok: true,
        case: { case_reference: caseReference, status: "submitted", created_at: created?.[0]?.created_at ?? new Date().toISOString() },
        recovery_secret: recoverySecret,
        message: "Staging case created. Save the recovery secret now; it cannot be shown again. No phone location was requested or generated, and no email or carrier notification was sent."
      }, 201, origin);
    }

    if (action === "guest_case_status") {
      const caseReference = String(body.case_reference ?? "").trim().toUpperCase();
      const recoverySecret = String(body.recovery_secret ?? "").trim();
      if (!/^IDF-G-[A-F0-9]{12}$/.test(caseReference) || recoverySecret.length < 40 || recoverySecret.length > 60) {
        return reply({ error: "Enter a valid case reference and recovery secret." }, 400, origin);
      }
      const secretHash = await hashToken(recoverySecret);
      const { data: guestCase, error: lookupError } = await admin
        .from("phone_recovery_guest_cases")
        .select("id,case_reference,brand,model,status,ownership_status,last_seen_area,created_at,updated_at")
        .eq("case_reference", caseReference)
        .eq("recovery_secret_hash", secretHash)
        .maybeSingle();
      if (lookupError) throw lookupError;
      if (!guestCase) return reply({ error: "Case reference or recovery secret is incorrect." }, 404, origin);
      const { data: caseEvents, error: eventsError } = await admin
        .from("phone_recovery_guest_case_events")
        .select("event_type,status_to,ownership_to,public_message,created_at")
        .eq("case_id", guestCase.id)
        .order("created_at", { ascending: true });
      if (eventsError) throw eventsError;
      const { id: _privateId, ...publicCase } = guestCase;
      return reply({ ok: true, case: { ...publicCase, events: caseEvents ?? [] } }, 200, origin);
    }

    const user = await signedInUser(req);
    if (!user) return reply({ error: "Sign in to your IDRIS account first." }, 401, origin);

    // Dashboard access uses trusted app_metadata, never user-editable user_metadata.
    const isFounderConsole = user.app_metadata?.idris_founder_console === true;
    if (action === "founder_overview") {
      if (!isFounderConsole) return reply({ error: "This account is not authorized to access the founder console." }, 403, origin);

      // Return aggregate counts only. No case references, owner IDs, locations, evidence,
      // emails, internal notes or per-user records are exposed to the founder console.
      const [caseTotal, submittedCases, deviceTotal, activeDevices] = await Promise.all([
        admin.from("phone_recovery_cases").select("id", { count: "exact", head: true }),
        admin.from("phone_recovery_cases").select("id", { count: "exact", head: true }).eq("status", "submitted"),
        admin.from("phone_finder_devices").select("id", { count: "exact", head: true }),
        admin.from("phone_finder_devices").select("id", { count: "exact", head: true }).eq("status", "active"),
      ]);
      const countErrors = [caseTotal.error, submittedCases.error, deviceTotal.error, activeDevices.error].filter(Boolean);
      if (countErrors.length) throw countErrors[0];

      return reply({
        ok: true,
        generated_at: new Date().toISOString(),
        cases: {
          total: caseTotal.count ?? 0,
          submitted: submittedCases.count ?? 0,
        },
        devices: {
          total: deviceTotal.count ?? 0,
          active: activeDevices.count ?? 0,
        },
        safeguards: {
          reviewer_separate: true,
          adult_reviewer_required: true,
          carrier_referral_enabled: CARRIER_REFERRAL_ENABLED,
          case_details_exposed: false,
          ownership_decisions_enabled: false,
        },
      }, 200, origin);
    }

    // Reviewer roles are assigned only by an adult project administrator through
    // a trusted admin-controlled process. The founder-facing API cannot grant roles.
    
    // Recovery-review permission is separate and remains restricted to an appointed reviewer.
    const isRecoveryReviewer = user.app_metadata?.phone_recovery_reviewer === true;

    // Guest-case review is separate from signed-in case review and remains adult-reviewer only.
    if (action === "review_list_guest_cases") {
      if (!isRecoveryReviewer) return reply({ error: "This account is not authorized to review recovery cases." }, 403, origin);
      const { data: guestCases, error: guestCaseError } = await admin
        .from("phone_recovery_guest_cases")
        .select("id,case_reference,brand,model,network_operator,last_seen_area,last_seen_at,status,ownership_status,created_at,updated_at")
        .order("created_at", { ascending: false })
        .limit(100);
      if (guestCaseError) throw guestCaseError;
      const ids = (guestCases ?? []).map((item) => item.id);
      let guestEvents: Record<string, unknown>[] = [];
      if (ids.length) {
        const { data, error: eventError } = await admin
          .from("phone_recovery_guest_case_events")
          .select("case_id,event_type,status_from,status_to,ownership_from,ownership_to,evidence_type,public_message,created_at")
          .in("case_id", ids)
          .order("created_at", { ascending: true });
        if (eventError) throw eventError;
        guestEvents = (data ?? []) as Record<string, unknown>[];
      }
      return reply({
        ok: true,
        carrier_referral_enabled: false,
        cases: (guestCases ?? []).map(({ id, ...item }) => ({
          ...item,
          events: guestEvents.filter((event) => event.case_id === id).map(({ case_id: _caseId, ...event }) => event),
        })),
      }, 200, origin);
    }

    if (action === "review_guest_case") {
      if (!isRecoveryReviewer) return reply({ error: "This account is not authorized to review recovery cases." }, 403, origin);
      const caseReference = String(body.case_reference ?? "").trim().toUpperCase();
      const decision = String(body.decision ?? "").trim().toLowerCase();
      const allowedDecisions = ["start_review", "request_information", "verify_ownership", "reject_ownership", "close"];
      if (!/^IDF-G-[A-F0-9]{12}$/.test(caseReference) || !allowedDecisions.includes(decision)) {
        return reply({ error: "A valid guest case reference and review decision are required." }, 400, origin);
      }
      const evidenceType = String(body.evidence_type ?? "").trim().toLowerCase() || null;
      const evidenceChecked = body.evidence_checked === true;
      if (["verify_ownership", "reject_ownership"].includes(decision) &&
          (!evidenceChecked || !["purchase_receipt", "carrier_account_record", "manufacturer_record", "official_report", "other_authorized_record"].includes(evidenceType ?? ""))) {
        return reply({ error: "Ownership decisions require an approved evidence category and explicit reviewer confirmation. Use synthetic test evidence only in staging; do not upload identity documents." }, 400, origin);
      }
      const { data: reviewedCase, error: reviewError } = await admin.rpc("apply_phone_recovery_guest_review", {
        p_case_reference: caseReference,
        p_actor_id: user.id,
        p_decision: decision,
        p_evidence_type: evidenceType,
        p_evidence_checked: evidenceChecked,
      });
      if (reviewError) {
        const message = String(reviewError.message ?? "");
        const allowed = ["GUEST_CASE_NOT_FOUND", "INVALID_STATUS_TRANSITION", "OWNERSHIP_EVIDENCE_REQUIRED", "CASE_ALREADY_CLOSED", "INVALID_REVIEW_REQUEST"];
        return reply({ error: allowed.some((code) => message.includes(code))
          ? message.slice(0, 180)
          : "The guest review action could not be completed." }, 409, origin);
      }
      const result = Array.isArray(reviewedCase) ? reviewedCase[0] : reviewedCase;
      return reply({ ok: true, case: result }, 200, origin);
    }

    if (action === "review_list_cases") {
      if (!isRecoveryReviewer) return reply({ error: "This account is not authorized to review recovery cases." }, 403, origin);
      const { data: cases, error: caseError } = await admin
        .from("phone_recovery_cases")
        .select("id,case_reference,brand,model,last_seen_area,last_seen_at,status,ownership_status,created_at,updated_at")
        .order("created_at", { ascending: false })
        .limit(100);
      if (caseError) throw caseError;
      const ids = (cases ?? []).map((item) => item.id);
      let events: Record<string, unknown>[] = [];
      if (ids.length) {
        const { data, error: eventError } = await admin
          .from("phone_recovery_case_events")
          .select("case_id,event_type,status_from,status_to,ownership_from,ownership_to,evidence_type,public_message,internal_note,actor_role,created_at")
          .in("case_id", ids)
          .order("created_at", { ascending: true });
        if (eventError) throw eventError;
        events = (data ?? []) as Record<string, unknown>[];
      }
      return reply({
        ok: true,
        carrier_referral_enabled: CARRIER_REFERRAL_ENABLED,
        cases: (cases ?? []).map((item) => ({
          ...item,
          events: events.filter((event) => event.case_id === item.id),
        })),
      }, 200, origin);
    }

    if (action === "review_case") {
      if (!isRecoveryReviewer) return reply({ error: "This account is not authorized to review recovery cases." }, 403, origin);
      const caseReference = String(body.case_reference ?? "").trim().toUpperCase();
      const decision = String(body.decision ?? "").trim().toLowerCase();
      const allowedDecisions = ["start_review", "verify_ownership", "reject_ownership", "mark_referral_ready", "close"];
      if (!/^IDF-[A-F0-9]{8}$/.test(caseReference) || !allowedDecisions.includes(decision)) {
        return reply({ error: "A valid case reference and review decision are required." }, 400, origin);
      }
      const evidenceType = String(body.evidence_type ?? "").trim().toLowerCase();
      const evidenceChecked = body.evidence_checked === true;
      const publicMessage = String(body.public_message ?? "").trim().slice(0, 500);
      const internalNote = String(body.internal_note ?? "").trim().slice(0, 600);
      const referralReference = String(body.referral_reference ?? "").trim();
      if (["verify_ownership", "reject_ownership"].includes(decision) &&
          (!evidenceChecked || !["purchase_receipt", "carrier_account_record", "manufacturer_record", "official_report", "other_authorized_record"].includes(evidenceType))) {
        return reply({ error: "Confirm that evidence was checked through an approved secure process and choose its category. Do not upload or paste identity documents here." }, 400, origin);
      }
      if (decision === "mark_referral_ready" &&
          (!/^[A-Z0-9][A-Z0-9._-]{5,99}$/i.test(referralReference) || !CARRIER_REFERRAL_ENABLED)) {
        return reply({ error: "Authorized carrier referral is not enabled for this project. No carrier partnership or referral has been configured." }, 409, origin);
      }
      const { data: caseRow, error: lookupError } = await admin
        .from("phone_recovery_cases")
        .select("id")
        .eq("case_reference", caseReference)
        .maybeSingle();
      if (lookupError) throw lookupError;
      if (!caseRow) return reply({ error: "Recovery case not found." }, 404, origin);
      const { data: reviewedCase, error: reviewError } = await admin.rpc("apply_phone_recovery_review", {
        p_case_id: caseRow.id,
        p_actor_id: user.id,
        p_decision: decision,
        p_evidence_type: evidenceType || null,
        p_evidence_checked: evidenceChecked,
        p_public_message: publicMessage,
        p_internal_note: internalNote,
        p_referral_reference: referralReference || null,
        p_carrier_referral_enabled: CARRIER_REFERRAL_ENABLED,
      });
      if (reviewError) {
        const message = String(reviewError.message ?? "");
        return reply({ error: message.includes("case") || message.includes("Ownership") || message.includes("review") || message.includes("evidence") || message.includes("referral")
          ? message.slice(0, 240)
          : "The review action could not be completed." }, 409, origin);
      }
      return reply({ ok: true, case: reviewedCase }, 200, origin);
    }

    if (action === "create_case") {
      const brand = String(body.brand ?? "").trim().slice(0, 40);
      const model = String(body.model ?? "").trim().slice(0, 80);
      const area = String(body.last_seen_area ?? "").trim().slice(0, 80);
      const lastSeenRaw = String(body.last_seen_at ?? "");
      const lastSeen = new Date(lastSeenRaw);
      if (brand.length < 2 || model.length < 1 || area.length < 2 ||
          !lastSeenRaw || Number.isNaN(lastSeen.getTime()) ||
          lastSeen.getTime() > Date.now() + 5 * 60 * 1000) {
        return reply({ error: "Enter the phone brand, model, approximate area and a valid last-seen date/time." }, 400, origin);
      }
      const { data: recoveryCase, error: createError } = await admin.rpc("create_phone_recovery_case_limited", {
        p_owner_id: user.id,
        p_brand: brand,
        p_model: model,
        p_last_seen_area: area,
        p_last_seen_at: lastSeen.toISOString(),
      });
      if (createError) {
        if (createError.message === "CASE_RATE_LIMIT") {
          return reply({ error: "For safety, this account can submit up to 3 new recovery cases in 24 hours." }, 429, origin);
        }
        if (createError.code === "22023") {
          return reply({ error: "Enter valid recovery case details." }, 400, origin);
        }
        throw createError;
      }
      return reply({
        ok: true,
        case: recoveryCase,
        message: "Your case has been saved privately. Device ownership is not yet verified, and no carrier location request has been made."
      }, 201, origin);
    }

    if (action === "list_cases") {
      const { data: cases, error: listError } = await admin
        .from("phone_recovery_cases")
        .select("id,case_reference,brand,model,last_seen_area,last_seen_at,status,ownership_status,created_at,updated_at")
        .eq("owner_id", user.id)
        .order("created_at", { ascending: false })
        .limit(20);
      if (listError) throw listError;
      const ids = (cases ?? []).map((item) => item.id);
      let events: Record<string, unknown>[] = [];
      if (ids.length) {
        const { data, error: eventError } = await admin
          .from("phone_recovery_case_events")
          .select("case_id,event_type,status_to,ownership_to,public_message,created_at")
          .in("case_id", ids)
          .order("created_at", { ascending: true });
        if (eventError) throw eventError;
        events = (data ?? []) as Record<string, unknown>[];
      }
      return reply({
        ok: true,
        cases: (cases ?? []).map((item) => ({
          case_reference: item.case_reference,
          brand: item.brand,
          model: item.model,
          last_seen_area: item.last_seen_area,
          last_seen_at: item.last_seen_at,
          status: item.status,
          ownership_status: item.ownership_status,
          created_at: item.created_at,
          updated_at: item.updated_at,
          events: events.filter((event) => event.case_id === item.id).map((event) => ({
            event_type: event.event_type,
            status_to: event.status_to,
            ownership_to: event.ownership_to,
            public_message: event.public_message,
            created_at: event.created_at,
          })),
        })),
      }, 200, origin);
    }

    const deviceId = String(body.device_id ?? "");
    if (!/^[0-9a-f-]{36}$/i.test(deviceId)) return reply({ error: "A valid device ID is required." }, 400, origin);
    const device = await ownedDevice(deviceId, user.id);
    if (!device) return reply({ error: "That device is not registered to this account." }, 404, origin);

    if (action === "enroll") {
      if (device.status === "revoked") return reply({ error: "This device was revoked. Register it again to set it up." }, 409, origin);
      const random = new Uint8Array(32);
      crypto.getRandomValues(random);
      const deviceToken = base64url(random);
      const tokenHash = await hashToken(deviceToken);
      const now = new Date().toISOString();
      const { error: credentialError } = await admin.from("device_credentials").upsert({
        device_id: device.id,
        token_hash: tokenHash,
        created_at: now,
        last_used_at: null,
        revoked_at: null,
      }, { onConflict: "device_id" });
      if (credentialError) throw credentialError;
      const { error: updateError } = await admin.from("phone_finder_devices").update({
        recovery_enabled: true,
        status: "awaiting_companion",
      }).eq("id", device.id).eq("owner_id", user.id);
      if (updateError) throw updateError;
      return reply({
        ok: true,
        device_token: deviceToken,
        message: "Save this one-time setup credential in the Android companion. It will not be shown again.",
      }, 200, origin);
    }

    if (action === "location") {
      if (device.status === "revoked") {
        return reply({ error: "Recovery was revoked for this device." }, 409, origin);
      }
      const { data: location, error } = await admin.from("phone_finder_last_locations")
        .select("latitude,longitude,accuracy_m,reported_at")
        .eq("device_id", device.id)
        .eq("owner_id", user.id)
        .maybeSingle();
      if (error) throw error;
      return reply({ ok: true, device, location: location ?? null }, 200, origin);
    }

    if (action === "revoke") {
      const now = new Date().toISOString();
      const { error: credentialError } = await admin.from("device_credentials")
        .update({ revoked_at: now }).eq("device_id", device.id);
      if (credentialError) throw credentialError;
      const { error: deviceError } = await admin.from("phone_finder_devices")
        .update({ recovery_enabled: false, status: "revoked" }).eq("id", device.id).eq("owner_id", user.id);
      if (deviceError) throw deviceError;
      const { error: locationError } = await admin.from("phone_finder_last_locations")
        .delete().eq("device_id", device.id).eq("owner_id", user.id);
      if (locationError) throw locationError;
      return reply({ ok: true, revoked: true }, 200, origin);
    }

    return reply({ error: "Unknown Phone Finder action." }, 400, origin);
  } catch (error) {
    console.error("PHONE_FINDER_ERROR", String((error as Error)?.message ?? error).slice(0, 240));
    return reply({ error: "Phone Finder could not complete that request. Please try again." }, 500, origin);
  }
});