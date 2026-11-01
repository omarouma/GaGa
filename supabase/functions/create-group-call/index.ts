// Creates a multi-party (group) LiveKit call for a GaGa group chat.
//
// Mirrors the 1:1 `create-call` function but:
//   * takes only `chat_id` (no callee) — participants come from the group,
//   * authorises on group membership rather than friendship,
//   * rings every other member with a single push per recipient.
//
// The heavy lifting (membership list, busy check, idempotent insert) lives in
// the `gaga_create_group_call` RPC so two concurrent requests can never create
// overlapping calls.

const url = Deno.env.get("SUPABASE_URL") ?? "";
const anon = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
const serviceHeaders = {
  apikey: service,
  Authorization: `Bearer ${service}`,
  "Content-Type": "application/json",
};
const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: cors });

const errorStatus: Record<string, number> = {
  BUSY: 409,
  CALL_ALREADY_FINISHED: 409,
  INVALID_REQUEST_ID: 409,
  NOT_CHAT_MEMBERS: 403,
  CHAT_NOT_FOUND: 404,
  GROUP_TOO_SMALL: 400,
  INVALID_CALL_REQUEST: 400,
};

async function rest(path: string, init: RequestInit = {}) {
  const response = await fetch(`${url}/rest/v1/${path}`, {
    ...init,
    headers: serviceHeaders,
    signal: AbortSignal.timeout(10_000),
  });
  if (!response.ok) throw new Error(`Database request failed (${response.status})`);
  return response;
}

async function callerName(callerId: string): Promise<string> {
  const response = await rest(
    `users?select=display_name,name,username&id=eq.${encodeURIComponent(callerId)}`,
  );
  const [caller] = await response.json();
  return caller?.display_name || caller?.name || caller?.username || "GaGa User";
}

/** Rings every participant except the caller. Best-effort, never fatal. */
async function notify(
  call: Record<string, unknown>,
  callerId: string,
  chatId: string,
  type: string,
) {
  const participants = Array.isArray(call.participants) ? (call.participants as string[]) : [];
  const recipients = participants.filter((id) => id && id !== callerId);
  if (recipients.length === 0) return;
  const name = await callerName(callerId);
  const base = {
    call_id: call.call_id,
    caller_id: callerId,
    chat_id: chatId,
    conversation_id: chatId,
    room_id: call.room_id,
    call_type: type,
    is_group: true,
  };
  const work = recipients.map(async (userId) => {
    await rest("notifications", {
      method: "POST",
      body: JSON.stringify({
        user_id: userId,
        actor_id: callerId,
        type: "call",
        title: name,
        body: `Incoming group ${type} call`,
        data: base,
        created_at: new Date().toISOString(),
      }),
    });
    const push = await fetch(`${url}/functions/v1/send-fcm-push`, {
      method: "POST",
      headers: serviceHeaders,
      signal: AbortSignal.timeout(10_000),
      body: JSON.stringify({
        ...base,
        type: "call",
        user_id: userId,
        caller_name: name,
        is_video: type === "video",
      }),
    });
    if (!push.ok) throw new Error("Call push failed");
  });
  const results = await Promise.allSettled(work);
  if (results.some((r) => r.status === "rejected")) {
    console.warn("A group call notification delivery path failed");
  }
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
  if (req.method !== "POST") return json({ error: "METHOD_NOT_ALLOWED" }, 405);

  const authorization = req.headers.get("Authorization") ?? "";
  if (!/^Bearer \S+$/i.test(authorization)) return json({ error: "UNAUTHORIZED" }, 401);

  let body: Record<string, unknown>;
  try {
    body = await req.json();
  } catch {
    return json({ error: "INVALID_JSON" }, 400);
  }

  const chatId = typeof body.chat_id === "string" ? body.chat_id.trim() : "";
  const type = typeof body.type === "string" ? body.type : "voice";
  const requestId = typeof body.request_id === "string" ? body.request_id : null;
  if (!chatId || (type !== "voice" && type !== "video")) {
    return json({ error: "INVALID_CALL_REQUEST" }, 400);
  }
  if (requestId && !/^[0-9a-f-]{36}$/i.test(requestId)) {
    return json({ error: "INVALID_REQUEST_ID" }, 400);
  }

  // 1. Authenticate the caller.
  let callerId: string | null = null;
  try {
    const me = await fetch(`${url}/auth/v1/user`, {
      headers: { apikey: anon, Authorization: authorization },
      signal: AbortSignal.timeout(10_000),
    });
    if (me.status === 401 || me.status === 403) return json({ error: "UNAUTHORIZED" }, 401);
    if (!me.ok) return json({ error: "AUTH_UNAVAILABLE" }, 503);
    callerId = (await me.json()).id ?? null;
  } catch {
    return json({ error: "AUTH_UNAVAILABLE" }, 503);
  }
  if (!callerId) return json({ error: "UNAUTHORIZED" }, 401);

  // 2. Create the call atomically (membership + busy check inside the RPC).
  let call: Record<string, unknown>;
  try {
    const response = await rest("rpc/gaga_create_group_call", {
      method: "POST",
      body: JSON.stringify({
        p_chat_id: chatId,
        p_type: type,
        p_caller_id: callerId,
        p_request_id: requestId,
      }),
    });
    call = await response.json();
  } catch {
    return json({ error: "CALL_UNAVAILABLE" }, 503);
  }

  const error = typeof call.error === "string" ? call.error : null;
  if (error) {
    return json({ error, message: call.message ?? error }, errorStatus[error] ?? 400);
  }

  // 3. Ring the other members without blocking the response.
  const background = notify(call, callerId, chatId, type);
  // deno-lint-ignore no-explicit-any
  const runtime = (globalThis as any).EdgeRuntime;
  if (runtime?.waitUntil) runtime.waitUntil(background);
  else await background;

  return json(call);
});
