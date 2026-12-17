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
  assert.equal(L.plan(cfg, 'm3').rupees, 27);
});

test('free days earned during the free launch period are kept for later', () => {
  const off = L.config({ paymentsLive: false });
  const dev = {};
  Object.assign(dev, L.giveDays(off, dev, 0, 30, 'bonus'));
  Object.assign(dev, L.giveDays(off, dev, 0, 30, 'bonus'));
  Object.assign(dev, L.giveDays(off, dev, 0, 10, 'admin'));
  assert.deepEqual(dev, { bonusDays: 60, adminDays: 10 });
  assert.equal(L.licence(off, dev, 0).kind, 'free');
  const launch = Date.UTC(2027, 0, 1);
  const on = L.config({ paymentsLive: true, launchAt: launch });
  const lic = L.licence(on, dev, Date.UTC(2026, 11, 1), launch + D);
  assert.equal(lic.until, launch + 100 * D);          // 30 trial + 60 referral + 10 gift
  assert.equal(lic.kind, 'trial');
  assert.equal(lic.daysLeft, 99);
  // after launch, a gift is a date again, after the time already owned
  assert.deepEqual(L.giveDays(on, dev, Date.UTC(2026, 11, 1), 5, 'admin', launch + D), { adminUntil: launch + 105 * D });
  assert.deepEqual(L.giveDays(on, dev, 0, -5, 'admin'), {});
  assert.deepEqual(L.giveDays(on, dev, 0, 'abc', 'admin'), {});
});

test('plan months: end of month and leap year', () => {
  assert.equal(new Date(L.addMonths(Date.UTC(2027, 0, 31), 1)).toISOString().slice(0, 10), '2027-02-28');
  assert.equal(new Date(L.addMonths(Date.UTC(2028, 0, 31), 1)).toISOString().slice(0, 10), '2028-02-29');
  assert.equal(new Date(L.addMonths(Date.UTC(2027, 10, 30), 3)).toISOString().slice(0, 10), '2028-02-29');
  assert.equal(new Date(L.addMonths(Date.UTC(2027, 2, 15), 12)).toISOString().slice(0, 10), '2028-03-15');
});

test('India day key changes at midnight India time', () => {
  assert.equal(L.dayKey(Date.UTC(2027, 0, 1, 18, 29)), '20270101');
  assert.equal(L.dayKey(Date.UTC(2027, 0, 1, 18, 31)), '20270102');
});

test('prices per month go down with longer plans', () => {
  const ps = L.config({}).plans;
  for (let i = 1; i < ps.length; i++) assert.ok(ps[i].rupees / ps[i].months < ps[i - 1].rupees / ps[i - 1].months);
  for (const p of ps) assert.ok(p.rupees >= 10);   // Play's lowest price in India
});
