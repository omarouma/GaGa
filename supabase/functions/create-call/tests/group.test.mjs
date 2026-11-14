import test from 'node:test';
import assert from 'node:assert/strict';
import {createHandler} from '../handler.ts';

const caller='11111111-1111-4111-8111-111111111111';
const member='22222222-2222-4222-8222-222222222222';

/**
 * Group path fixture. `authorize` is deliberately fatal: a group call must never
 * run the 1:1 admission check, because there is no single callee to admit.
 */
function fixture(result = {call_id:member, room_id:'gaga_call_'+member.replaceAll('-',''),
  participant_ids:[caller, member], call_type:'voice'}) {
  const state = {created:0, createdGroup:0, notified:0, notifiedGroup:0, authorized:0};
  const handler = createHandler({
    authenticate: async () => caller,
    authorize: async () => { state.authorized++; return {allowed:true, reason:'OK'}; },
    create: async () => { state.created++; return result; },
    notify: async () => { state.notified++; },
    createGroup: async () => { state.createdGroup++; return result; },
    notifyGroup: async () => { state.notifiedGroup++; },
    background: work => { void work; },
    appId: 0,
  });
  return {handler, state};
}

const groupRequest = (extra = {}) => new Request('https://example/create-call', {
  method: 'POST',
  headers: {Authorization: 'Bearer test'},
  body: JSON.stringify({chat_id: 'group-chat', type: 'voice', ...extra}),
});

test('a request without callee_id takes the group path and skips 1:1 admission', async () => {
  const f = fixture();
  const r = await f.handler(groupRequest());
  assert.equal(r.status, 200);
  assert.deepEqual(f.state, {created:0, createdGroup:1, notified:0, notifiedGroup:1, authorized:0});
  const body = await r.json();
  assert.equal(body.call_id, member);
  assert.equal(body.room_id, 'gaga_call_' + member.replaceAll('-', ''));
});

test('a group call rings the whole participant list, not one person', async () => {
  const f = fixture();
  let ringed = null;
  const handler = createHandler({
    authenticate: async () => caller,
    authorize: async () => { throw new Error('must not run for a group call'); },
    create: async () => { throw new Error('must not run for a group call'); },
    notify: async () => { throw new Error('must not run for a group call'); },
    createGroup: async () => ({call_id: member, room_id: 'gaga_call_x',
      participant_ids: [caller, member, '33333333-3333-4333-8333-333333333333']}),
    notifyGroup: async call => { ringed = call.participant_ids; },
    background: work => { void work; },
    appId: 0,
  });
  void f;
  const r = await handler(groupRequest());
  assert.equal(r.status, 200);
  assert.deepEqual(ringed, [caller, member, '33333333-3333-4333-8333-333333333333']);
});

test('a replayed group call does not ring the group twice', async () => {
  const f = fixture({call_id: member, room_id: 'gaga_call_x', participant_ids: [caller, member], replayed: true});
  const r = await f.handler(groupRequest());
  assert.equal(r.status, 200);
  assert.equal(f.state.notifiedGroup, 0, 'replayed calls must not re-notify');
  const body = await r.json();
  assert.equal(body.replayed, undefined, 'replayed flag is internal');
});

test('group refusals map to actionable statuses and messages', async () => {
  const cases = [['NOT_A_GROUP', 400], ['NO_CALLABLE_MEMBERS', 409], ['CHAT_NOT_FOUND', 404], ['BUSY', 409]];
  for (const [error, status] of cases) {
    const f = fixture({error});
    const r = await f.handler(groupRequest());
    assert.equal(r.status, status, error);
    const body = await r.json();
    assert.equal(body.error, error);
    assert.ok(typeof body.message === 'string' && body.message.length > 0, error);
    assert.equal(f.state.notifiedGroup, 0, error);
  }
});

test('group calling is refused cleanly when the deployment lacks the RPC', async () => {
  const handler = createHandler({
    authenticate: async () => caller,
    authorize: async () => ({allowed: true, reason: 'OK'}),
    create: async () => ({}),
    notify: async () => {},
    background: work => { void work; },
    appId: 0,
  });
  const r = await handler(groupRequest());
  assert.equal(r.status, 503);
  assert.equal((await r.json()).error, 'GROUP_CALLS_UNAVAILABLE');
});

test('an invalid type is rejected before either path runs', async () => {
  const f = fixture();
  const r = await f.handler(groupRequest({type: 'hologram'}));
  assert.equal(r.status, 400);
  assert.equal(f.state.createdGroup, 0);
});
