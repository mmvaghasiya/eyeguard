// Pure rules for licences, plans and referrals (no Firestore here, so they can be tested).
'use strict';

const DAY = 24 * 3600 * 1000;

const DEFAULT_CONFIG = {
  paymentsLive: false,        // false: everyone uses the app free and no trial days are counted
  launchAt: 0,                // when payments went live (ms); the trial counts from max(first use, launchAt)
  trialDays: 30,
  referralDays: 30,           // both people get this many free days
  referralMinDays: 3,         // ... once the new phone has used the app on this many different days
  referralMaxPerYear: 12,     // rewards one referrer can earn in a year
  graceDays: 3,               // phone offline: keeps working this long after its paid/free time ends
  minVersion: 0,              // versionCode below this is asked to update
  announcement: '',           // short message shown on every phone's home screen ('' = none)
  plans: [
    { id: 'm1', months: 1, rupees: 25, play: 'esk_m1' },
    { id: 'm3', months: 3, rupees: 65, play: 'esk_m3' },
    { id: 'm6', months: 6, rupees: 115, play: 'esk_m6' },
    { id: 'm12', months: 12, rupees: 199, play: 'esk_m12' },
  ],
};

function config(stored) {
  const c = Object.assign({}, DEFAULT_CONFIG, stored || {});
  if (!Array.isArray(c.plans) || !c.plans.length) c.plans = DEFAULT_CONFIG.plans;
  return c;
}

function plan(cfg, id) {
  return cfg.plans.find(p => p.id === id || p.play === id) || null;
}

function addMonths(ms, months) {
  const d = new Date(ms), day = d.getUTCDate();
  d.setUTCDate(1);
  d.setUTCMonth(d.getUTCMonth() + months);
  const last = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 0)).getUTCDate();
  d.setUTCDate(Math.min(day, last));          // 31 Jan + 1 month = 28 Feb, not 3 Mar
  return d.getTime();
}

/** When this phone's free trial ends (0 while payments are off: nothing is counted yet). */
function trialEnd(cfg, firstUse) {
  if (!cfg.paymentsLive) return 0;
  const start = Math.max(firstUse || Date.now(), cfg.launchAt || 0);
  return start + cfg.trialDays * DAY;
}

/** The furthest date this phone may use the app until. */
function entitledUntil(cfg, dev, firstUse) {
  return Math.max(trialEnd(cfg, firstUse), dev.paidUntil || 0, dev.bonusUntil || 0, dev.adminUntil || 0);
}

/** Licence as the app sees it. */
function licence(cfg, dev, firstUse, now = Date.now()) {
  const until = entitledUntil(cfg, dev, firstUse);
  const tEnd = trialEnd(cfg, firstUse);
  let kind = 'free';
  if (cfg.paymentsLive) {
    if ((dev.paidUntil || 0) > now) kind = 'paid';
    else if ((dev.adminUntil || 0) > now || (dev.bonusUntil || 0) > now) kind = 'bonus';
    else if (tEnd > now) kind = 'trial';
    else kind = 'expired';
  }
  const active = !dev.banned && (!cfg.paymentsLive || until > now);
  return {
    active,
    kind,                                   // free (payments off) | trial | paid | bonus | expired
    paymentsLive: !!cfg.paymentsLive,
    until,                                  // ms; app keeps working offline until this + grace
    graceDays: cfg.graceDays,
    trialDaysLeft: cfg.paymentsLive ? Math.max(0, Math.ceil((tEnd - now) / DAY)) : cfg.trialDays,
    daysLeft: cfg.paymentsLive ? Math.max(0, Math.ceil((until - now) / DAY)) : -1,
    plan: dev.plan || '',
    source: dev.paySource || '',
    banned: !!dev.banned,
  };
}

/** New end date when adding `days` free days (they start after any time already owned). */
function extendBonus(cfg, dev, firstUse, days, now = Date.now()) {
  const base = Math.max(now, entitledUntil(cfg, dev, firstUse));
  return base + days * DAY;
}

/** New paid-until after buying `months` (added after any time already owned, so nothing is lost). */
function extendPaid(cfg, dev, firstUse, months, now = Date.now()) {
  const base = Math.max(now, entitledUntil(cfg, dev, firstUse));
  return addMonths(base, months);
}

/** Can `dev` (new phone) use the code of `owner`? Returns '' when fine, or the reason. */
function referralProblem(dev, owner, hwFirstDid, now = Date.now()) {
  if (!owner) return 'Code not found';
  if (dev.referredBy) return 'A code was already used on this phone';
  if (owner.id === dev.id) return 'You can\'t use your own code';
  if (owner.hw && owner.hw === dev.hw) return 'You can\'t use a code from the same phone';
  if (hwFirstDid && hwFirstDid !== dev.id) return 'Codes are only for new phones';
  if (now - (dev.created || now) > 7 * DAY) return 'Codes can be used in the first 7 days only';
  return '';
}

/** 6-character referral code without look-alike letters. */
function newCode(rand = Math.random) {
  const A = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
  let s = '';
  for (let i = 0; i < 6; i++) s += A[Math.floor(rand() * A.length)];
  return s;
}

function dayKey(ms = Date.now()) {
  // India time, so "a day" matches what parents see
  return new Date(ms + 5.5 * 3600 * 1000).toISOString().slice(0, 10).replace(/-/g, '');
}

module.exports = {
  DAY, DEFAULT_CONFIG, config, plan, addMonths, trialEnd, entitledUntil, licence,
  extendBonus, extendPaid, referralProblem, newCode, dayKey,
};
