// Evaluates the <session-liveness> block of each dashboard copy and asserts the staleness rules.
// Also simulates the "active classes" filter over a few sessions (sweepStaleSessions decision).
const fs = require('fs');
const vm = require('vm');
const assert = require('assert');

const root = '/home/mujtaba/Projects/ImmersiveVREnvironment/';
const files = [
  'Teacher-Web-Dashboard/dashboard.html',
  'Teacher-Web-Dashboard/index.html',
  'Teacher-Student-Android-App/app/src/main/assets/teacher_dashboard.html',
];

for (const f of files) {
  const html = fs.readFileSync(root + f, 'utf8');
  const m = html.match(/\/\/ <session-liveness>([\s\S]*?)\/\/ <\/session-liveness>/);
  assert(m, f + ': markers not found');
  const ctx = {};
  vm.createContext(ctx);
  vm.runInContext(m[1] + '\nthis.api = { SESSION_LIVENESS, isLiveStatus, isSessionRunning, sessionLastActive, isSessionStale };', ctx);
  const a = ctx.api;
  const T = a.SESSION_LIVENESS.STALE_MS;
  const now = 1_000_000_000;

  assert.strictEqual(T, 180000);
  assert.strictEqual(a.SESSION_LIVENESS.HEARTBEAT_MS, 30000);
  // boundary
  assert.strictEqual(a.isSessionStale({ lastActiveAt: now - T }, now), false, 'exactly at threshold is not stale');
  assert.strictEqual(a.isSessionStale({ lastActiveAt: now - T - 1 }, now), true, '1 ms past threshold is stale');
  // precedence = latest of the four fields
  assert.strictEqual(a.sessionLastActive({ lastActiveAt: 10, updatedAt: 50, startedAt: 20, createdAt: 5 }), 50);
  assert.strictEqual(a.sessionLastActive({ lastActiveAt: 90, updatedAt: 50, startedAt: 20 }), 90);
  // legacy sessions fall back to startedAt / createdAt
  assert.strictEqual(a.sessionLastActive({ startedAt: 20, createdAt: 5 }), 20);
  assert.strictEqual(a.sessionLastActive({ createdAt: 5 }), 5);
  assert.strictEqual(a.isSessionStale({ startedAt: now - T - 1 }, now), true);
  // unknown activity is never stale
  assert.strictEqual(a.sessionLastActive({}), 0);
  assert.strictEqual(a.sessionLastActive(null), 0);
  assert.strictEqual(a.isSessionStale({}, now), false);
  assert.strictEqual(a.isSessionStale(null, now), false);
  // status vocabularies
  for (const s of ['live', 'LIVE', 'in_session', ' In_Session ', 'active']) assert.strictEqual(a.isLiveStatus(s), true, s);
  for (const s of ['idle', 'closed', '', null, undefined]) assert.strictEqual(a.isLiveStatus(s), false, String(s));
  assert.strictEqual(a.isSessionRunning({ status: 'ended' }), false);
  assert.strictEqual(a.isSessionRunning({ status: 'closed' }), false);
  assert.strictEqual(a.isSessionRunning({ status: 'active' }), true);
  assert.strictEqual(a.isSessionRunning({ status: 'waiting' }), true);
  assert.strictEqual(a.isSessionRunning(null), false);

  // Active-class filter: same decision sweepStaleSessions() makes for a class marked live.
  const decide = (session) => (!session || !a.isSessionRunning(session) || a.isSessionStale(session, now)) ? 'END' : 'KEEP';
  const heartbeating = { status: 'active', startedAt: now - 3600e3, lastActiveAt: now - 20e3 };
  const abandoned = { status: 'active', startedAt: now - 3600e3, lastActiveAt: now - 10 * 60e3 };
  const closed = { status: 'closed', lastActiveAt: now - 1000 };
  assert.strictEqual(decide(heartbeating), 'KEEP');
  assert.strictEqual(decide(abandoned), 'END');
  assert.strictEqual(decide(closed), 'END');
  assert.strictEqual(decide(null), 'END');
  console.log('PASS ' + f);
}
