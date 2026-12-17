// End-to-end tests against the Firebase emulators (run in CI: npm run itest).
'use strict';
const test = require('node:test');
const assert = require('node:assert');
const crypto = require('crypto');
const admin = require('firebase-admin');

const PROJECT = process.env.GCLOUD_PROJECT || 'demo-eyesafe';
const BASE = `http://127.0.0.1:5001/${PROJECT}/asia-south1/api`;
admin.initializeApp({ projectId: PROJECT });
const db = admin.firestore();

const rnd = () => crypto.randomBytes(12).toString('hex');
function phone(extra) { return Object.assign({ did: 'd' + rnd(), token: 't' + rnd() + rnd(), hw: 'h' + rnd(), edition: 'play', version: 160, model: 'Test Phone' }, extra); }
async function call(path, body, headers) {
  const r = await fetch(BASE + '/' + path, { method: 'POST', headers: Object.assign({ 'Content-Type': 'application/json' }, headers || {}), body: JSON.stringify(body || {}) });
  const j = await r.json();
  return { status: r.status, ...j };
}

test('new phone: free while payments are off, gets a referral code', async () => {
  const p = phone();
  const r = await call('status', p);
  assert.equal(r.status, 200);
  assert.equal(r.licence.active, true);
  assert.equal(r.licence.kind, 'free');
  assert.match(r.referral.code, /^[A-Z0-9]{6}$/);
  const again = await call('status', p);
  assert.equal(again.referral.code, r.referral.code);
  const wrong = await call('status', Object.assign({}, p, { token: 'x'.repeat(40) }));
  assert.equal(wrong.status, 401);
});

test('trial counts once per phone, even after reinstalling', async () => {
  await db.doc('config/app').set({ paymentsLive: true, launchAt: Date.now() - 40 * 864e5 });
  await new Promise(r => setTimeout(r, 1100));
  const hw = 'h' + rnd();
  await db.doc('hw/' + hw).set({ firstUse: Date.now() - 40 * 864e5, firstDid: 'old' });
  const r = await call('status', phone({ hw }));
  assert.equal(r.licence.kind, 'expired');
  assert.equal(r.licence.active, false);
  const fresh = await call('status', phone());
  assert.equal(fresh.licence.kind, 'trial');
  assert.equal(fresh.licence.trialDaysLeft, 30);
  await db.doc('config/app').set({ paymentsLive: false, launchAt: 0 });
});

test('referral: both phones get the free days after the new phone is used enough', async () => {
  await db.doc('config/app').set({ paymentsLive: true, launchAt: Date.now(), referralMinDays: 1, referralDays: 30 });
  const a = phone(), b = phone();
  const ra = await call('status', a);
  await call('status', b);
  const bad = await call('referral', Object.assign({}, a, { code: ra.referral.code }));
  assert.equal(bad.status, 400);
  const rb = await call('referral', Object.assign({}, b, { code: ra.referral.code }));
  assert.equal(rb.status, 200, rb.error);
  assert.equal(rb.referral.rewarded, true);
  assert.ok(rb.licence.until > Date.now() + 55 * 864e5);           // 30 trial + 30 bonus
  const ra2 = await call('status', a);
  assert.ok(ra2.licence.until > Date.now() + 55 * 864e5);
  const twice = await call('referral', Object.assign({}, b, { code: ra.referral.code }));
  assert.equal(twice.status, 400);
  await db.doc('config/app').set({ paymentsLive: false, launchAt: 0, referralMinDays: 3 });
});

test('family: link a child phone, send a command, child applies it', async () => {
  const parent = phone(), child = phone(), other = phone();
  await call('status', parent); await call('status', child); await call('status', other);
  const c = await call('family/code', parent);
  assert.match(c.code, /^\d{6}$/);
  const self = await call('family/join', Object.assign({}, parent, { code: c.code, name: 'x' }));
  assert.equal(self.status, 400);
  const j = await call('family/join', Object.assign({}, child, { code: c.code, name: 'Riya\'s phone' }));
  assert.equal(j.status, 200, j.error);
  assert.equal(j.family.role, 'child');
  await call('status', Object.assign({}, child, { state: { kids: [{ id: 'p1', name: 'Riya', daily: 60, used: 20, left: 40 }], bed: { on: true, start: 1290, end: 390 } } }));
  const list = await call('family/list', parent);
  assert.equal(list.kids.length, 1);
  assert.equal(list.kids[0].state.kids[0].name, 'Riya');
  const cmd = await call('family/cmd', Object.assign({}, parent, { child: child.did, cmd: { type: 'addTime', args: { pid: 'p1', min: 15 } } }));
  assert.equal(cmd.status, 200);
  const hacker = await call('family/cmd', Object.assign({}, other, { child: child.did, cmd: { type: 'pause', args: { on: true } } }));
  assert.equal(hacker.status, 403);
  const s = await call('status', child);
  assert.equal(s.cmds.length, 1);
  assert.equal(s.cmds[0].type, 'addTime');
  const s2 = await call('status', Object.assign({}, child, { ack: [s.cmds[0].id] }));
  assert.equal(s2.cmds.length, 0);
  const leave = await call('family/leave', Object.assign({}, parent, { child: child.did }));
  assert.equal(leave.status, 200);
  assert.equal((await call('family/list', parent)).kids.length, 0);
});

test('Razorpay: verified payment adds the months once', async () => {
  await db.doc('config/app').set({ paymentsLive: true, launchAt: Date.now() - 60 * 864e5 });
  const p = phone({ edition: 'direct' });
  await db.doc('hw/' + p.hw).set({ firstUse: Date.now() - 60 * 864e5, firstDid: p.did });
  const before = await call('status', p);
  assert.equal(before.licence.active, false);
  const orderId = 'order_' + rnd();
  await db.doc('orders/' + orderId).set({ did: p.did, plan: 'm3', rupees: 27, at: Date.now(), status: 'created' });
  const payId = 'pay_' + rnd();
  const sig = crypto.createHmac('sha256', 'localsecret').update(orderId + '|' + payId).digest('hex');
  const bad = await call('rzp/verify', { razorpay_order_id: orderId, razorpay_payment_id: payId, razorpay_signature: 'f'.repeat(64) });
  assert.equal(bad.status, 400);
  const ok = await call('rzp/verify', { razorpay_order_id: orderId, razorpay_payment_id: payId, razorpay_signature: sig });
  assert.equal(ok.status, 200, ok.error);
  const after = await call('status', p);
  assert.equal(after.licence.kind, 'paid');
  assert.ok(after.licence.until > Date.now() + 85 * 864e5);
  // the webhook for the same payment changes nothing
  const body = JSON.stringify({ event: 'payment.captured', payload: { payment: { entity: { id: payId, order_id: orderId } } } });
  const hs = crypto.createHmac('sha256', 'hooksecret').update(body).digest('hex');
  const r = await fetch(BASE + '/rzp/hook', { method: 'POST', headers: { 'Content-Type': 'application/json', 'X-Razorpay-Signature': hs }, body });
  assert.equal(r.status, 200);
  const again = await call('status', p);
  assert.equal(again.licence.until, after.licence.until);
  await db.doc('config/app').set({ paymentsLive: false, launchAt: 0 });
});

test('admin: only the admin email gets in', async () => {
  async function idToken(email) {
    const u = await admin.auth().createUser({ email, emailVerified: true });
    const ct = await admin.auth().createCustomToken(u.uid);
    const r = await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithCustomToken?key=x',
      { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ token: ct, returnSecureToken: true }) });
    return (await r.json()).idToken;
  }
  const no = await call('admin/stats', {}, { Authorization: 'Bearer ' + await idToken('someone@example.com') });
  assert.equal(no.status, 403);
  const H = { Authorization: 'Bearer ' + await idToken('mmvaghasiya@gmail.com') };
  const st = await call('admin/stats', {}, H);
  assert.equal(st.status, 200, st.error);
  assert.ok(st.phones >= 1);
  const list = await call('admin/devices', { filter: 'recent' }, H);
  assert.ok(list.list.length >= 1);
  const d = await call('admin/device', { id: list.list[0].id, addDays: 30, note: 'test' }, H);
  assert.equal(d.device.note, 'test');
  const cfg = await call('admin/config', { set: { trialDays: 30, announcement: 'hello' } }, H);
  assert.equal(cfg.config.announcement, 'hello');
  for (const f of ['paying', 'new', 'banned']) assert.equal((await call('admin/devices', { filter: f }, H)).status, 200);
  assert.equal((await call('admin/payments', {}, H)).status, 200);
  assert.equal((await call('admin/referrals', {}, H)).status, 200);
  const none = await call('admin/stats', {});
  assert.equal(none.status, 401);
});

test('setup steps and error reports reach the admin panel', async () => {
  const p = phone();
  await call('status', Object.assign({}, p, { events: ['setup_welcome', 'setup_questions', 'protection_on'],
    errors: [{ t: Date.now(), w: 'camera', s: 'java.lang.IllegalStateException: boom\n  at x.y(Z.java:1)', v: '3.170' }] }));
  const real = await admin.auth().getUserByEmail('mmvaghasiya@gmail.com').catch(() => null) || await admin.auth().createUser({ email: 'mmvaghasiya@gmail.com', emailVerified: true });
  const ct = await admin.auth().createCustomToken(real.uid);
  const tok = (await (await fetch('http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:signInWithCustomToken?key=x',
    { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ token: ct, returnSecureToken: true }) })).json()).idToken;
  const H = { Authorization: 'Bearer ' + tok };
  const f = await call('admin/funnel', { days: 7 }, H);
  assert.equal(f.status, 200, f.error);
  assert.ok(f.events.setup_welcome >= 1);
  assert.ok(f.events.protection_on >= 1);
  const e = await call('admin/errors', {}, H);
  assert.equal(e.status, 200, e.error);
  assert.ok(e.list.some(g => g.where === 'camera' && g.first.includes('boom')));
});

test('free launch period: referral days are saved for after launch, nothing can be bought', async () => {
  await db.doc('config/app').set({ paymentsLive: false, launchAt: 0, referralMinDays: 1, referralDays: 30 });
  const a = phone(), b = phone();
  const ra = await call('status', a);
  await call('status', b);
  const rb = await call('referral', Object.assign({}, b, { code: ra.referral.code }));
  assert.equal(rb.status, 200, rb.error);
  assert.equal(rb.licence.kind, 'free');
  assert.equal(rb.licence.trialDaysLeft, 60);                       // 30 trial + 30 saved
  const order = await call('rzp/order', Object.assign({}, a, { plan: 'm1' }));
  assert.equal(order.status, 400);
  assert.match(order.error, /free/);
  await db.doc('config/app').set({ paymentsLive: true, launchAt: Date.now(), referralMinDays: 3 });
  const live = await call('status', b);
  assert.equal(live.licence.kind, 'trial');
  assert.ok(live.licence.until > Date.now() + 59 * 864e5);
  await db.doc('config/app').set({ paymentsLive: false, launchAt: 0, referralMinDays: 3 });
});

test('bad input is refused, not crashing the server', async () => {
  const p = phone();
  await call('status', p);
  for (const body of [{}, { did: 'x' }, { did: p.did, token: '' }, { did: p.did, token: p.token.slice(0, -1) + 'z' }])
    assert.ok([400, 401].includes((await call('status', body)).status));
  assert.equal((await call('referral', Object.assign({}, p, { code: 'ZZZZZZ' }))).status, 400);
  assert.equal((await call('referral', Object.assign({}, p, { code: { $gt: '' } }))).status, 400);
  assert.equal((await call('rzp/order', Object.assign({}, p, { plan: 'nope' }))).status, 400);
  assert.equal((await call('family/join', Object.assign({}, p, { code: '000000' }))).status >= 400, true);
  const big = await call('status', Object.assign({}, p, { events: Array(5000).fill('x'.repeat(300)) }));
  assert.ok(big.status < 500, 'huge event list: ' + big.status);
  const r = await fetch(BASE + '/status', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{not json' });
  assert.ok(r.status < 500, 'broken JSON: ' + r.status);
  assert.equal((await call('no/such/path', p)).status, 404);
  const par = phone();
  await call('status', par);
  await call('family/code', par);
  for (const child of ['__proto__', 'constructor', '', 'a/b'])
    assert.ok([400, 404].includes((await call('family/cmd', Object.assign({}, par, { child, cmd: { type: 'pause' } }))).status), child);
});
