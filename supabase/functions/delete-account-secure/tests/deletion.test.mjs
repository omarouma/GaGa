import test from 'node:test';
import assert from 'node:assert/strict';

// The Firebase helper signs a JWT with Web Crypto. Stub only the signing
// primitives so the tests exercise the request flow without a real key.
const realCrypto = globalThis.crypto;
Object.defineProperty(globalThis, 'crypto', {
  configurable: true,
  value: {
    getRandomValues: realCrypto.getRandomValues.bind(realCrypto),
    randomUUID: realCrypto.randomUUID.bind(realCrypto),
    subtle: {
      importKey: async () => ({}),
      sign: async () => new Uint8Array([1, 2, 3, 4]),
    },
  },
});

let handler;
globalThis.Deno = {
  env: {
    get: key =>
      ({
        SUPABASE_URL: 'https://example.supabase.co',
        SUPABASE_ANON_KEY: 'public-test',
        SUPABASE_SERVICE_ROLE_KEY: 'service-test',
        FIREBASE_PROJECT_ID: 'test-project',
        FIREBASE_CLIENT_EMAIL: 'firebase@test-project.iam.gserviceaccount.com',
        FIREBASE_PRIVATE_KEY: '-----BEGIN PRIVATE KEY-----\\nMIIB\\n-----END PRIVATE KEY-----\\n',
      })[key],
  },
  serve: fn => {
    handler = fn;
  },
};
await import('../index.ts');

const request = (auth = true, body) =>
  new Request('https://example/delete-account-secure', {
    method: 'POST',
    headers: auth ? { Authorization: 'Bearer user-test' } : {},
    body: body ? JSON.stringify(body) : undefined,
  });

/** Routes the deletion flow; individual tests override one or more steps. */
function router(overrides = {}) {
  const calls = [];
  let lists = 0;
  globalThis.fetch = async (url, init = {}) => {
    const u = String(url);
    calls.push(u);
    for (const [match, respond] of Object.entries(overrides)) {
      if (u.includes(match)) return respond(u, init, calls);
    }
    if (u.includes('/auth/v1/user')) return Response.json({ id: 'user-test' });
    if (u.includes('gaga_deletion_media')) {
      return Response.json(lists++ === 0 ? [{ bucket_id: 'media', name: 'uid/photo.jpg' }] : []);
    }
    if (u.includes('/storage/v1/object/')) return Response.json([]);
    if (u.includes('delete_own_account')) return new Response(null, { status: 204 });
    if (u.includes('oauth2.googleapis.com/token')) return Response.json({ access_token: 'g-token', expires_in: 3600 });
    if (u.includes('identitytoolkit.googleapis.com')) return Response.json({ kind: 'identitytoolkit#DeleteAccountResponse' });
    if (u.includes('-default-rtdb.firebaseio.com')) return new Response(null, { status: 200 });
    if (u.includes(':runQuery')) return Response.json([]);
    if (u.includes('gaga_deletion_tombstone_clear')) return new Response(null, { status: 204 });
    if (u.includes('gaga_deletion_tombstone_record')) return new Response(null, { status: 204 });
    throw new Error(`Unexpected route: ${u}`);
  };
  return calls;
}

test('unauthenticated deletion makes no backend calls', async () => {
  globalThis.fetch = async () => {
    throw new Error('Unexpected backend call');
  };
  assert.equal((await handler(request(false))).status, 401);
});

test('failed recent-auth check never deletes files or account', async () => {
  const calls = router({
    'gaga_deletion_media': () => new Response(null, { status: 403 }),
  });
  assert.equal((await handler(request(true))).status, 403);
  assert.ok(calls.some(x => x.includes('gaga_deletion_media')));
  assert.equal(calls.some(x => x.includes('delete_own_account')), false);
  assert.equal(calls.some(x => x.includes('identitytoolkit')), false);
});

test('failed Storage cleanup retains the account for retry', async () => {
  const calls = router({
    '/storage/v1/object/': () => new Response(null, { status: 503 }),
  });
  assert.equal((await handler(request(true))).status, 503);
  assert.equal(calls.some(x => x.includes('delete_own_account')), false);
  assert.equal(calls.some(x => x.includes('identitytoolkit')), false);
});

test('owned bytes are removed before account finalization and Firebase cleanup', async () => {
  const calls = router();
  assert.equal((await handler(request(true))).status, 204);
  const index = needle => calls.findIndex(x => x.includes(needle));
  assert.ok(index('/storage/v1/object/') < index('delete_own_account'));
  assert.ok(index('delete_own_account') < index('identitytoolkit'));
  assert.ok(index('identitytoolkit') < index('gaga_deletion_tombstone_clear'));
});

test('Firebase failure after Supabase deletion records a retry tombstone', async () => {
  const calls = router({
    'identitytoolkit.googleapis.com': () => new Response('{"error":"boom"}', { status: 500 }),
  });
  assert.equal((await handler(request(true))).status, 204);
  assert.ok(calls.some(x => x.includes('gaga_deletion_tombstone_record')));
  assert.equal(calls.some(x => x.includes('gaga_deletion_tombstone_clear')), false);
});

test('service-role retry drains a pending tombstone', async () => {
  const calls = [];
  globalThis.fetch = async (url, init = {}) => {
    const u = String(url);
    calls.push(u);
    if (u.includes('gaga_deletion_tombstone_pending')) {
      return Response.json([{ user_id: 'user-test', firebase_uid: 'user-test', attempts: 1, last_error: 'auth' }]);
    }
    if (u.includes('oauth2.googleapis.com/token')) return Response.json({ access_token: 'g-token', expires_in: 3600 });
    if (u.includes('identitytoolkit.googleapis.com')) return Response.json({ kind: 'identitytoolkit#DeleteAccountResponse' });
    if (u.includes('-default-rtdb.firebaseio.com')) return new Response(null, { status: 200 });
    if (u.includes(':runQuery')) return Response.json([]);
    if (u.includes('gaga_deletion_tombstone_clear')) return new Response(null, { status: 204 });
    throw new Error(`Unexpected route: ${u}`);
  };
  const response = await handler(
    new Request('https://example/delete-account-secure', {
      method: 'POST',
      headers: { Authorization: 'Bearer service-test' },
      body: JSON.stringify({ retry_tombstones: true }),
    }),
  );
  assert.equal(response.status, 200);
  const body = await response.json();
  assert.equal(body.cleared, 1);
  assert.equal(body.failed, 0);
  assert.ok(calls.some(x => x.includes('gaga_deletion_tombstone_clear')));
});
