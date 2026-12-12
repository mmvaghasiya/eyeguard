const test = require('node:test');
const assert = require('node:assert');
const L = require('../lib');
const D = L.DAY;

test('payments off: everyone free, nothing counted', () => {
  const cfg = L.config({});
  const lic = L.licence(cfg, { paidUntil: 0 }, Date.now() - 100 * D);
  assert.equal(lic.active, true); assert.equal(lic.kind, 'free'); assert.equal(lic.trialDaysLeft, 30);
});

test('trial counts from launch day for old phones, from first use for new ones', () => {
  const now = Date.UTC(2027, 0, 20);
  const cfg = L.config({ paymentsLive: true, launchAt: Date.UTC(2027, 0, 1) });
  const old = L.licence(cfg, {}, Date.UTC(2026, 11, 1), now);          // used before launch
  assert.equal(old.kind, 'trial'); assert.equal(old.trialDaysLeft, 11);
  const fresh = L.licence(cfg, {}, Date.UTC(2027, 0, 15), now);
  assert.equal(fresh.trialDaysLeft, 25);
  const ended = L.licence(cfg, {}, Date.UTC(2027, 0, 1), Date.UTC(2027, 1, 5));
  assert.equal(ended.active, false); assert.equal(ended.kind, 'expired');
});

test('buying during the trial adds months after the trial (nothing lost)', () => {
  const now = Date.UTC(2027, 0, 10);
  const cfg = L.config({ paymentsLive: true, launchAt: Date.UTC(2027, 0, 1) });
  const until = L.extendPaid(cfg, {}, Date.UTC(2027, 0, 1), 1, now);
  assert.equal(until, Date.UTC(2027, 1, 28));                             // trial ends 31 Jan, + 1 month = 28 Feb
  const lic = L.licence(cfg, { paidUntil: until }, Date.UTC(2027, 0, 1), now);
  assert.equal(lic.kind, 'paid'); assert.ok(lic.active);
});

test('referral bonus stacks after paid time; banned phone is off', () => {
  const now = Date.UTC(2027, 5, 1);
  const cfg = L.config({ paymentsLive: true, launchAt: Date.UTC(2027, 0, 1) });
  const dev = { paidUntil: now + 10 * D };
  assert.equal(L.extendBonus(cfg, dev, 0, 30, now), now + 40 * D);
  assert.equal(L.licence(cfg, Object.assign({ banned: true }, dev), 0, now).active, false);
});

test('referral checks', () => {
  const now = Date.now();
  const me = { id: 'a', hw: 'h1', created: now };
  assert.equal(L.referralProblem(me, null, 'a', now), 'Code not found');
  assert.match(L.referralProblem(me, { id: 'a' }, 'a', now), /own code/);
  assert.match(L.referralProblem(me, { id: 'b', hw: 'h1' }, 'a', now), /same phone/);
  assert.match(L.referralProblem(me, { id: 'b', hw: 'h2' }, 'z', now), /new phones/);
  assert.match(L.referralProblem(Object.assign({}, me, { created: now - 8 * D }), { id: 'b', hw: 'h2' }, 'a', now), /7 days/);
  assert.equal(L.referralProblem(me, { id: 'b', hw: 'h2' }, 'a', now), '');
  assert.match(L.referralProblem(Object.assign({ referredBy: 'b' }, me), { id: 'c' }, 'a', now), /already/);
});

test('codes and plans', () => {
  assert.match(L.newCode(), /^[A-HJ-NP-Z2-9]{6}$/);
  const cfg = L.config({});
  assert.equal(L.plan(cfg, 'esk_m12').months, 12);
  assert.equal(L.plan(cfg, 'm3').rupees, 65);
});
