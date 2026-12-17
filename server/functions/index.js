// Eye Safe Kids server: licences and free trial, Google Play and Razorpay payments, referrals,
// parent-child phone linking and the admin panel API. One HTTPS function, served at /api/** on the
// Firebase Hosting site (see firebase.json). Firestore is closed to direct access (firestore.rules).
'use strict';

const crypto = require('crypto');
const { onRequest } = require('firebase-functions/v2/https');
const { defineSecret } = require('firebase-functions/params');
const admin = require('firebase-admin');
const { GoogleAuth } = require('google-auth-library');
const L = require('./lib');

admin.initializeApp();
const db = admin.firestore();
const { FieldValue: FV } = require('firebase-admin/firestore');

const PACKAGE = 'com.eyesafekids.app';
const ADMINS = ['mmvaghasiya@gmail.com'];
const RZP_KEY_ID = defineSecret('RAZORPAY_KEY_ID');
const RZP_KEY_SECRET = defineSecret('RAZORPAY_KEY_SECRET');
const RZP_WEBHOOK_SECRET = defineSecret('RAZORPAY_WEBHOOK_SECRET');

class HttpError extends Error { constructor(code, msg) { super(msg); this.code = code; } }
const sha = s => crypto.createHash('sha256').update(String(s)).digest('hex');

// ------------------------------------------------------------------ config (cached for a minute)
let cfgCache = null, cfgAt = 0;
async function getConfig() {
  const ttl = process.env.FUNCTIONS_EMULATOR === 'true' ? 0 : 60000;
  if (cfgCache && Date.now() - cfgAt < ttl) return cfgCache;
  const s = await db.doc('config/app').get();
  cfgCache = L.config(s.exists ? s.data() : {});
  cfgAt = Date.now();
  return cfgCache;
}

// ------------------------------------------------------------------ devices
// Each install makes a random id and a secret token; the server keeps only a hash of the token.
// hw = hash of Android's per-app device id: stays the same after reinstalling, so the trial is once per phone.
/** A phone id from a request: refused unless it looks like one (no empty ids, no '/', no '__proto__'). */
function idOf(v) {
  const s = String(v || '');
  if (!/^[A-Za-z0-9-]{16,64}$/.test(s)) throw new HttpError(400, 'Bad id');
  return s;
}
const has = (o, k) => !!o && Object.prototype.hasOwnProperty.call(o, k);

async function deviceAuth(req, body, create) {
  const did = String(body.did || '').slice(0, 64), token = String(body.token || '');
  if (!/^[A-Za-z0-9-]{16,64}$/.test(did) || token.length < 20) throw new HttpError(401, 'bad device');
  const ref = db.doc('devices/' + did);
  const snap = await ref.get();
  if (!snap.exists) {
    if (!create) throw new HttpError(401, 'unknown device');
    const hw = String(body.hw || '').slice(0, 64);
    const now = Date.now();
    let firstUse = now;
    if (hw) {
      const hwRef = db.doc('hw/' + hw);
      await db.runTransaction(async t => {
        const h = await t.get(hwRef);
        if (h.exists) firstUse = h.data().firstUse || now;
        else t.set(hwRef, { firstUse: now, firstDid: did });
      });
    }
    const dev = {
      tokenHash: sha(token), hw, created: now, firstUse, lastSeen: now,
      edition: String(body.edition || ''), version: Number(body.version || 0), sdk: Number(body.sdk || 0),
      model: String(body.model || '').slice(0, 60), lang: String(body.lang || '').slice(0, 8),
      activeDays: [L.dayKey(now)], paidUntil: 0, bonusUntil: 0, adminUntil: 0,
    };
    await ref.set(dev);
    return Object.assign({ id: did, ref }, dev);
  }
  const dev = snap.data();
  if (dev.tokenHash !== sha(token)) throw new HttpError(401, 'bad token');
  return Object.assign({ id: did, ref }, dev);
}

async function firstUseOf(dev) {
  return dev.firstUse || dev.created || Date.now();
}

async function ownCode(dev) {
  if (dev.refCode) return dev.refCode;
  for (let i = 0; i < 8; i++) {
    const code = L.newCode();
    const ok = await db.runTransaction(async t => {
      const r = db.doc('refcodes/' + code);
      if ((await t.get(r)).exists) return false;
      t.set(r, { did: dev.id, created: Date.now() });
      t.update(dev.ref, { refCode: code });
      return true;
    });
    if (ok) { dev.refCode = code; return code; }
  }
  return '';
}

// ------------------------------------------------------------------ status (the app calls this every few hours,
// and every few minutes on a child phone linked to a parent)
async function status(req, body) {
  const cfg = await getConfig();
  const dev = await deviceAuth(req, body, true);
  const now = Date.now(), today = L.dayKey(now);
  const upd = { lastSeen: now };
  for (const k of ['version', 'sdk']) if (body[k] && Number(body[k]) !== dev[k]) upd[k] = Number(body[k]);
  for (const k of ['edition', 'model', 'lang']) if (body[k] && String(body[k]) !== dev[k]) upd[k] = String(body[k]).slice(0, 60);
  let days = Array.isArray(dev.activeDays) ? dev.activeDays : [];
  if (!days.includes(today)) { days = days.concat(today).slice(-20); upd.activeDays = days; }

  // a child phone reports its state for the parent, and confirms the commands it has applied
  if (body.state && dev.familyId) upd.state = sanitizeState(body.state);
  if (Array.isArray(body.ack) && body.ack.length && Array.isArray(dev.cmds))
    upd.cmds = dev.cmds.filter(c => !body.ack.includes(c.id));

  // Google Play subscription renews by itself: check again when it is about to end
  if (dev.paySource === 'play' && dev.playToken && (dev.paidUntil || 0) < now + 2 * L.DAY && now - (dev.playCheckedAt || 0) > 6 * 3600e3) {
    try { Object.assign(upd, (await playUpdate(cfg, dev, dev.playToken, dev.playProduct)).upd); } catch (e) { console.warn('play recheck', e.message); }
  }
  await dev.ref.update(upd);
  Object.assign(dev, upd);
  await saveEventsAndErrors(dev, body, today);

  await maybeRewardReferral(cfg, dev);
  return await reply(cfg, dev);
}

async function reply(cfg, dev) {
  const firstUse = await firstUseOf(dev);
  const fresh = (await dev.ref.get()).data();
  Object.assign(dev, fresh);
  return {
    licence: L.licence(cfg, dev, firstUse),
    referral: { code: await ownCode(dev), usedCode: dev.referredBy ? dev.referredCode || '' : '', rewarded: !!dev.refRewarded,
                days: cfg.referralDays, minDays: cfg.referralMinDays },
    plans: cfg.plans.map(p => ({ id: p.id, months: p.months, rupees: p.rupees, play: p.play })),
    family: dev.familyId ? { id: dev.familyId, role: dev.role || '', name: dev.childName || '' } : null,
    cmds: dev.role === 'child' && Array.isArray(dev.cmds) ? dev.cmds : [],
    announcement: cfg.announcement || '',
    minVersion: cfg.minVersion || 0,
    serverTime: Date.now(),
  };
}

/** Setup steps / feature use (counted per day) and the app's error reports (for the admin panel). */
async function saveEventsAndErrors(dev, body, today) {
  const ev = Array.isArray(body.events) ? body.events.slice(0, 100) : [];
  const counts = {};
  for (const e of ev) {
    const n = String(e).replace(/[^A-Za-z0-9_]/g, '').slice(0, 60);
    if (n) counts[n] = (counts[n] || 0) + 1;
  }
  if (Object.keys(counts).length) {
    const inc = {};
    for (const [k, v] of Object.entries(counts)) inc['ev.' + k] = FV.increment(v);
    await db.doc('daily/' + today).set({ day: today }, { merge: true });
    await db.doc('daily/' + today).update(inc);
  }
  const errs = Array.isArray(body.errors) ? body.errors.slice(0, 10) : [];
  for (const e of errs) {
    const stack = String(e.s || '').slice(0, 3000);
    const where = String(e.w || '').slice(0, 100);
    const first = (stack.split('\n')[0] || '').slice(0, 200);
    await db.collection('errors').add({
      did: dev.id, model: dev.model || '', sdk: dev.sdk || 0, edition: dev.edition || '',
      version: String(e.v || '').slice(0, 20), where, first, stack,
      sig: crypto.createHash('sha1').update(where + '|' + first).digest('hex').slice(0, 16),
      at: Number(e.t) || Date.now(), received: Date.now(), issue: 0,
    });
  }
}

function sanitizeState(s) {
  const out = { at: Date.now() };
  if (Array.isArray(s.kids)) out.kids = s.kids.slice(0, 10).map(k => ({
    id: String(k.id || '').slice(0, 40), name: String(k.name || '').slice(0, 40),
    daily: Number(k.daily || 0), weekend: Number(k.weekend || 0), used: Number(k.used || 0),
    left: Number(k.left ?? -1), close: Number(k.close || 0),
  }));
  if (s.bed) out.bed = { on: !!s.bed.on, start: Number(s.bed.start || 0), end: Number(s.bed.end || 0) };
  out.paused = !!s.paused;
  out.protecting = !!s.protecting;
  return out;
}

// ------------------------------------------------------------------ referrals
async function useReferral(req, body) {
  const cfg = await getConfig();
  const dev = await deviceAuth(req, body, false);
  const code = String(body.code || '').toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 12);
  if (code.length < 4) throw new HttpError(400, 'Code not found');
  const c = await db.doc('refcodes/' + code).get();
  let owner = null;
  if (c.exists) {
    const o = await db.doc('devices/' + c.data().did).get();
    if (o.exists) owner = Object.assign({ id: o.id }, o.data());
  }
  const hw = dev.hw ? await db.doc('hw/' + dev.hw).get() : null;
  const why = L.referralProblem(dev, owner, hw && hw.exists ? hw.data().firstDid : '');
  if (why) throw new HttpError(400, why);
  await dev.ref.update({ referredBy: owner.id, referredCode: code, referredAt: Date.now() });
  Object.assign(dev, { referredBy: owner.id, referredCode: code });
  await maybeRewardReferral(cfg, dev);
  return await reply(cfg, dev);
}

/** Both phones get the reward once the new phone has used the app on enough different days. */
async function maybeRewardReferral(cfg, dev) {
  if (!dev.referredBy || dev.refRewarded) return;
  if ((dev.activeDays || []).length < cfg.referralMinDays) return;
  await db.runTransaction(async t => {
    const meRef = dev.ref, ownerRef = db.doc('devices/' + dev.referredBy);
    const [me, owner] = [await t.get(meRef), await t.get(ownerRef)];
    if (!me.exists || me.data().refRewarded) return;
    const m = me.data();
    t.update(meRef, Object.assign({ refRewarded: true }, L.giveDays(cfg, m, m.firstUse || m.created, cfg.referralDays, 'bonus')));
    if (owner.exists) {
      const o = owner.data();
      const year = Date.now() - 365 * L.DAY;
      const recent = (o.refRewards || []).filter(x => x > year);
      if (recent.length < cfg.referralMaxPerYear)
        t.update(ownerRef, Object.assign({ refRewards: recent.concat(Date.now()) }, L.giveDays(cfg, o, o.firstUse || o.created, cfg.referralDays, 'bonus')));
    }
    t.set(db.collection('referrals').doc(), { from: dev.referredBy, to: dev.id, code: m.referredCode || '', at: Date.now(), days: cfg.referralDays });
  });
}

// ------------------------------------------------------------------ Google Play subscriptions
const gauth = new GoogleAuth({ scopes: ['https://www.googleapis.com/auth/androidpublisher'] });

async function playApi(path, method = 'GET') {
  const client = await gauth.getClient();
  const r = await client.request({ url: 'https://androidpublisher.googleapis.com/androidpublisher/v3/applications/' + PACKAGE + path, method });
  return r.data;
}

/** Reads a subscription from Google Play and returns the fields to save. */
async function playUpdate(cfg, dev, token, productId) {
  const s = await playApi('/purchases/subscriptionsv2/tokens/' + encodeURIComponent(token));
  const item = (s.lineItems || [])[0] || {};
  const expiry = item.expiryTime ? Date.parse(item.expiryTime) : 0;
  const okStates = ['SUBSCRIPTION_STATE_ACTIVE', 'SUBSCRIPTION_STATE_IN_GRACE_PERIOD', 'SUBSCRIPTION_STATE_CANCELED'];
  const upd = { playCheckedAt: Date.now(), playState: s.subscriptionState || '' };
  if (okStates.includes(s.subscriptionState) && expiry > Date.now()) {
    const p = L.plan(cfg, item.productId || productId);
    Object.assign(upd, { paidUntil: expiry, paySource: 'play', plan: p ? p.id : (item.productId || productId), playToken: token, playProduct: item.productId || productId });
  }
  return { upd, raw: s, expiry, item };
}

async function playVerify(req, body) {
  const cfg = await getConfig();
  const dev = await deviceAuth(req, body, false);
  const token = String(body.purchaseToken || ''), productId = String(body.productId || '');
  if (!token) throw new HttpError(400, 'no token');
  const { upd, raw, expiry, item } = await playUpdate(cfg, dev, token, productId);
  if (!upd.paidUntil) throw new HttpError(402, 'Subscription is not active');
  // one subscription follows the phone it was last restored on
  const tRef = db.doc('playtokens/' + sha(token));
  const prev = await tRef.get();
  if (prev.exists && prev.data().did !== dev.id) await db.doc('devices/' + prev.data().did).update({ paidUntil: 0, playToken: '', paySource: '' }).catch(() => {});
  await tRef.set({ did: dev.id, at: Date.now() });
  await dev.ref.update(upd);
  const payId = 'play_' + (raw.latestOrderId || sha(token).slice(0, 20));
  await db.doc('payments/' + payId).set({ did: dev.id, source: 'play', plan: upd.plan, rupees: (L.plan(cfg, upd.plan) || {}).rupees || 0,
    ref: raw.latestOrderId || '', until: expiry, at: Date.now(), product: item.productId || productId }, { merge: true });
  if (raw.acknowledgementState !== 'ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED') {
    try { await playApi('/purchases/subscriptions/' + encodeURIComponent(item.productId || productId) + '/tokens/' + encodeURIComponent(token) + ':acknowledge', 'POST'); }
    catch (e) { console.warn('ack', e.message); }
  }
  return await reply(cfg, dev);
}

// ------------------------------------------------------------------ Razorpay (APK edition): prepaid months, no auto-renew
async function rzp(path, method, data) {
  const auth = Buffer.from(RZP_KEY_ID.value() + ':' + RZP_KEY_SECRET.value()).toString('base64');
  const r = await fetch('https://api.razorpay.com/v1' + path, {
    method, headers: { Authorization: 'Basic ' + auth, 'Content-Type': 'application/json' },
    body: data ? JSON.stringify(data) : undefined,
  });
  const j = await r.json();
  if (!r.ok) throw new HttpError(502, (j.error && j.error.description) || 'Razorpay error');
  return j;
}

async function rzpOrder(req, body) {
  const cfg = await getConfig();
  const dev = await deviceAuth(req, body, false);
  const p = L.plan(cfg, String(body.plan || ''));
  if (!p) throw new HttpError(400, 'Unknown plan');
  // During the free launch period nothing can be bought: paid time would run out while the app is free anyway.
  if (!cfg.paymentsLive) throw new HttpError(400, 'Eye Safe Kids is free right now. Nothing to pay.');
  if (!(p.rupees >= 1)) throw new HttpError(400, 'This plan has no price');
  const order = await rzp('/orders', 'POST', {
    amount: Math.round(p.rupees * 100), currency: 'INR', receipt: ('esk_' + dev.id).slice(0, 40),
    notes: { did: dev.id, plan: p.id },
  });
  await db.doc('orders/' + order.id).set({ did: dev.id, plan: p.id, rupees: p.rupees, at: Date.now(), status: 'created' });
  return { orderId: order.id, keyId: RZP_KEY_ID.value(), rupees: p.rupees, months: p.months, plan: p.id };
}

/** Adds the paid months once per payment (called by the pay page and by Razorpay's webhook). */
async function creditRazorpay(cfg, orderId, paymentId) {
  const oRef = db.doc('orders/' + orderId);
  return db.runTransaction(async t => {
    const o = await t.get(oRef);
    if (!o.exists) throw new HttpError(404, 'Order not found');
    const od = o.data();
    if (od.status === 'paid') return od.did;
    const dRef = db.doc('devices/' + od.did);
    const d = await t.get(dRef);
    if (!d.exists) throw new HttpError(404, 'Phone not found');
    const dv = d.data();
    const p = L.plan(cfg, od.plan);
    const until = L.extendPaid(cfg, dv, dv.firstUse || dv.created, p.months);
    t.update(dRef, { paidUntil: until, paySource: 'razorpay', plan: p.id });
    t.update(oRef, { status: 'paid', paymentId, paidAt: Date.now() });
    t.set(db.doc('payments/rzp_' + paymentId), { did: od.did, source: 'razorpay', plan: p.id, rupees: od.rupees, ref: paymentId, order: orderId, until, at: Date.now() });
    return od.did;
  });
}

async function rzpVerify(req, body) {
  const cfg = await getConfig();
  const { razorpay_order_id: o, razorpay_payment_id: p, razorpay_signature: s } = body;
  const want = crypto.createHmac('sha256', RZP_KEY_SECRET.value()).update(o + '|' + p).digest('hex');
  if (!o || !p || typeof s !== 'string' || s.length !== want.length || !crypto.timingSafeEqual(Buffer.from(want), Buffer.from(s)))
    throw new HttpError(400, 'Payment could not be verified');
  await creditRazorpay(cfg, o, p);
  return { ok: true };
}

async function rzpWebhook(req) {
  const sig = req.get('X-Razorpay-Signature') || '';
  const want = crypto.createHmac('sha256', RZP_WEBHOOK_SECRET.value()).update(req.rawBody).digest('hex');
  if (sig.length !== want.length || !crypto.timingSafeEqual(Buffer.from(sig), Buffer.from(want))) throw new HttpError(400, 'bad signature');
  const ev = req.body || {};
  const pay = ev.payload && ev.payload.payment && ev.payload.payment.entity;
  if ((ev.event === 'payment.captured' || ev.event === 'order.paid') && pay && pay.order_id)
    await creditRazorpay(await getConfig(), pay.order_id, pay.id);
  return { ok: true };
}

// ------------------------------------------------------------------ family: link a child phone to a parent's phone
async function familyCode(req, body) {
  const dev = await deviceAuth(req, body, false);
  let fid = dev.familyId;
  if (!fid || dev.role !== 'parent') {
    if (fid && dev.role === 'child') throw new HttpError(400, 'This phone is a child phone. Unlink it first.');
    const f = db.collection('families').doc();
    await f.set({ parent: dev.id, created: Date.now(), kids: {} });
    fid = f.id;
    await dev.ref.update({ familyId: fid, role: 'parent' });
  }
  let code;
  for (let i = 0; i < 10; i++) {
    code = String(Math.floor(100000 + Math.random() * 900000));
    const r = db.doc('linkcodes/' + code);
    const ok = await db.runTransaction(async t => {
      const s = await t.get(r);
      if (s.exists && s.data().exp > Date.now()) return false;
      t.set(r, { fid, exp: Date.now() + 30 * 60000 });
      return true;
    });
    if (ok) break;
  }
  return { code, minutes: 30, familyId: fid };
}

async function familyJoin(req, body) {
  const cfg = await getConfig();
  const dev = await deviceAuth(req, body, false);
  const code = String(body.code || '').replace(/\D/g, '').slice(0, 12);
  if (code.length < 6) throw new HttpError(400, 'Code not found or expired. Make a new one on the parent\'s phone.');
  const c = await db.doc('linkcodes/' + code).get();
  if (!c.exists || c.data().exp < Date.now()) throw new HttpError(400, 'Code not found or expired. Make a new one on the parent\'s phone.');
  const fid = c.data().fid;
  const f = await db.doc('families/' + fid).get();
  if (!f.exists) throw new HttpError(400, 'Family not found');
  if (f.data().parent === dev.id) throw new HttpError(400, 'Enter this code on the child\'s phone, not on the parent\'s phone.');
  const name = String(body.name || 'Child phone').slice(0, 40);
  await db.doc('families/' + fid).update({ ['kids.' + dev.id]: { name, at: Date.now() } });
  await dev.ref.update({ familyId: fid, role: 'child', childName: name, cmds: [] });
  await db.doc('linkcodes/' + code).delete();
  return await reply(cfg, dev);
}

async function familyLeave(req, body) {
  const cfg = await getConfig();
  const dev = await deviceAuth(req, body, false);
  const target = body.child ? idOf(body.child) : '';
  if (dev.role === 'parent' && target) {               // parent removes a child phone
    const f = await db.doc('families/' + dev.familyId).get();
    if (!f.exists || !has(f.data().kids, target)) throw new HttpError(404, 'Not in your family');
    await db.doc('families/' + dev.familyId).update({ ['kids.' + target]: FV.delete() });
    await db.doc('devices/' + target).update({ familyId: FV.delete(), role: FV.delete(), cmds: [] });
    return { ok: true };
  }
  if (dev.familyId && dev.role === 'child') await db.doc('families/' + dev.familyId).update({ ['kids.' + dev.id]: FV.delete() }).catch(() => {});
  await dev.ref.update({ familyId: FV.delete(), role: FV.delete(), cmds: [] });
  return await reply(cfg, dev);
}

async function familyList(req, body) {
  const dev = await deviceAuth(req, body, false);
  if (dev.role !== 'parent' || !dev.familyId) return { kids: [] };
  const f = await db.doc('families/' + dev.familyId).get();
  const kids = f.exists ? f.data().kids || {} : {};
  const out = [];
  for (const id of Object.keys(kids)) {
    const d = await db.doc('devices/' + id).get();
    if (!d.exists) continue;
    const x = d.data();
    out.push({ id, name: kids[id].name, model: x.model || '', lastSeen: x.lastSeen || 0, state: x.state || null,
      pending: (x.cmds || []).length });
  }
  return { kids: out };
}

const CMDS = ['setLimit', 'setBedtime', 'addTime', 'noLimitToday', 'bedAllow', 'pause', 'rename'];
async function familyCmd(req, body) {
  const dev = await deviceAuth(req, body, false);
  if (dev.role !== 'parent' || !dev.familyId) throw new HttpError(403, 'Not a parent phone');
  const child = idOf(body.child);
  const f = await db.doc('families/' + dev.familyId).get();
  if (!f.exists || !has(f.data().kids, child)) throw new HttpError(404, 'Not in your family');
  const cmd = body.cmd && typeof body.cmd === 'object' ? body.cmd : {};
  if (!CMDS.includes(cmd.type)) throw new HttpError(400, 'Unknown command');
  if (cmd.args != null && typeof cmd.args !== 'object') throw new HttpError(400, 'Bad command');
  const kid = await db.doc('devices/' + child).get();
  if (!kid.exists) throw new HttpError(404, 'Not in your family');
  // a phone that has been off for weeks: keep only the newest 30 waiting commands
  if ((kid.data().cmds || []).length >= 30) await kid.ref.update({ cmds: (kid.data().cmds || []).slice(-29) });
  const clean = { id: crypto.randomBytes(6).toString('hex'), type: cmd.type, at: Date.now(), args: JSON.parse(JSON.stringify(cmd.args || {})) };
  if (JSON.stringify(clean).length > 2000) throw new HttpError(400, 'Too big');
  await db.doc('devices/' + child).update({ cmds: FV.arrayUnion(clean) });
  if (cmd.type === 'rename') await db.doc('families/' + dev.familyId).update({ ['kids.' + child + '.name']: String((cmd.args || {}).name || '').slice(0, 40) });
  return { ok: true, id: clean.id };
}

// ------------------------------------------------------------------ admin (web panel, Google sign-in)
async function adminAuth(req) {
  const h = req.get('Authorization') || '';
  if (!h.startsWith('Bearer ')) throw new HttpError(401, 'Sign in');
  const t = await admin.auth().verifyIdToken(h.slice(7));
  if (!t.email_verified || !ADMINS.includes(String(t.email).toLowerCase())) throw new HttpError(403, 'Not an admin');
  return t.email;
}

function devSummary(id, d, cfg) {
  const lic = L.licence(cfg, d, d.firstUse || d.created);
  return { id, model: d.model || '', edition: d.edition || '', version: d.version || 0, lang: d.lang || '',
    created: d.created || 0, lastSeen: d.lastSeen || 0, activeDays: (d.activeDays || []).length,
    kind: lic.kind, until: lic.until, plan: d.plan || '', source: d.paySource || '', banned: !!d.banned,
    refCode: d.refCode || '', referredCode: d.referredCode || '', role: d.role || '', family: d.familyId || '', note: d.note || '' };
}

async function adminApi(req, path, body) {
  const who = await adminAuth(req);
  const cfg = await getConfig();
  const now = Date.now();
  if (path === 'admin/stats') {
    const dev = db.collection('devices');
    const cnt = async q => (await q.count().get()).data().count;
    const pays = await db.collection('payments').where('at', '>', now - 30 * L.DAY).get();
    let rev30 = 0; pays.forEach(p => { rev30 += p.data().rupees || 0; });
    const allPays = await db.collection('payments').get();
    let revAll = 0; allPays.forEach(p => { revAll += p.data().rupees || 0; });
    const recent = await dev.where('created', '>', now - 30 * L.DAY).select('created').get();
    const perDay = {};
    recent.forEach(d => { const k = L.dayKey(d.data().created); perDay[k] = (perDay[k] || 0) + 1; });
    return {
      admin: who, config: cfg,
      phones: await cnt(dev), active1: await cnt(dev.where('lastSeen', '>', now - L.DAY)),
      active7: await cnt(dev.where('lastSeen', '>', now - 7 * L.DAY)),
      paying: await cnt(dev.where('paidUntil', '>', now)),
      apk: await cnt(dev.where('edition', '==', 'direct')), play: await cnt(dev.where('edition', '==', 'play')),
      families: await cnt(db.collection('families')), referrals: await cnt(db.collection('referrals')),
      payments30: pays.size, revenue30: rev30, revenueAll: revAll, newPerDay: perDay,
    };
  }
  if (path === 'admin/devices') {
    let q = db.collection('devices');
    const f = String(body.filter || 'recent'), s = String(body.q || '').trim();
    if (s) {
      if (/^[A-Z0-9]{6}$/i.test(s)) {
        const c = await db.doc('refcodes/' + s.toUpperCase()).get();
        if (c.exists) { const d = await db.doc('devices/' + c.data().did).get(); return { list: d.exists ? [devSummary(d.id, d.data(), cfg)] : [] }; }
      }
      const d = await db.doc('devices/' + s).get();
      if (d.exists) return { list: [devSummary(d.id, d.data(), cfg)] };
      q = q.where('model', '>=', s).where('model', '<', s + '');
    } else if (f === 'paying') q = q.where('paidUntil', '>', now).orderBy('paidUntil', 'desc');
    else if (f === 'banned') q = q.where('banned', '==', true);
    else if (f === 'new') q = q.orderBy('created', 'desc');
    else q = q.orderBy('lastSeen', 'desc');
    const snap = await q.limit(100).get();
    return { list: snap.docs.map(d => devSummary(d.id, d.data(), cfg)) };
  }
  if (path === 'admin/device') {
    const ref = db.doc('devices/' + idOf(body.id));
    const s = await ref.get();
    if (!s.exists) throw new HttpError(404, 'Not found');
    const d = s.data();
    const upd = {};
    if (body.addDays) Object.assign(upd, L.giveDays(cfg, d, d.firstUse || d.created, body.addDays, 'admin', now));
    if (body.clearDays) { upd.adminUntil = 0; upd.adminDays = 0; }
    if (typeof body.ban === 'boolean') upd.banned = body.ban;
    if (typeof body.note === 'string') upd.note = body.note.slice(0, 500);
    if (Object.keys(upd).length) { await ref.update(upd); await db.collection('adminlog').add({ who, id: s.id, upd, at: now }); }
    const d2 = (await ref.get()).data();
    const pays = await db.collection('payments').where('did', '==', s.id).get();
    return { device: Object.assign(devSummary(s.id, d2, cfg), { state: d2.state || null, adminUntil: d2.adminUntil || 0, bonusUntil: d2.bonusUntil || 0, paidUntil: d2.paidUntil || 0, firstUse: d2.firstUse || 0 }),
      payments: pays.docs.map(p => p.data()).sort((a, b) => b.at - a.at) };
  }
  if (path === 'admin/payments') {
    const snap = await db.collection('payments').orderBy('at', 'desc').limit(200).get();
    return { list: snap.docs.map(p => Object.assign({ id: p.id }, p.data())) };
  }
  if (path === 'admin/referrals') {
    const snap = await db.collection('referrals').orderBy('at', 'desc').limit(200).get();
    return { list: snap.docs.map(p => p.data()) };
  }
  if (path === 'admin/funnel') {
    const days = Math.max(1, Math.min(90, Number(body.days) || 30));
    const from = L.dayKey(now - days * L.DAY);
    const snap = await db.collection('daily').where('day', '>=', from).get();
    const total = {};
    snap.forEach(d => { for (const [k, v] of Object.entries(d.data().ev || {})) total[k] = (total[k] || 0) + v; });
    const installs = (await db.collection('devices').where('created', '>', now - days * L.DAY).count().get()).data().count;
    return { days, installs, events: total };
  }
  if (path === 'admin/errors') {
    const snap = await db.collection('errors').orderBy('received', 'desc').limit(200).get();
    const groups = {};
    snap.forEach(d => {
      const e = d.data();
      const g = groups[e.sig] || (groups[e.sig] = { sig: e.sig, where: e.where, first: e.first, stack: e.stack, count: 0, phones: new Set(), versions: new Set(), last: 0, models: new Set() });
      g.count++; g.phones.add(e.did); g.versions.add(e.version); g.models.add(e.model); g.last = Math.max(g.last, e.received);
    });
    return { list: Object.values(groups).map(g => Object.assign(g, { phones: g.phones.size, versions: [...g.versions], models: [...g.models].slice(0, 5) }))
      .sort((a, b) => b.last - a.last) };
  }
  if (path === 'admin/config') {
    if (body.set) {
      const s = body.set, upd = {};
      for (const k of ['trialDays', 'referralDays', 'referralMinDays', 'referralMaxPerYear', 'graceDays', 'minVersion'])
        if (s[k] !== undefined) upd[k] = Math.max(0, Math.min(3650, Math.round(Number(s[k]) || 0)));
      if (typeof s.announcement === 'string') upd.announcement = s.announcement.slice(0, 300);
      if (typeof s.paymentsLive === 'boolean') {
        upd.paymentsLive = s.paymentsLive;
        if (s.paymentsLive && !cfg.paymentsLive && !cfg.launchAt) upd.launchAt = now;   // trials start counting today
      }
      if (Array.isArray(s.plans)) upd.plans = s.plans.slice(0, 6).map(p => ({ id: String(p.id), months: Number(p.months), rupees: Number(p.rupees), play: String(p.play || '') }));
      await db.doc('config/app').set(upd, { merge: true });
      await db.collection('adminlog').add({ who, config: upd, at: now });
      cfgCache = null;
    }
    return { config: await getConfig() };
  }
  throw new HttpError(404, 'Unknown');
}

// ------------------------------------------------------------------ router
const ROUTES = {
  'status': status, 'referral': useReferral, 'play/verify': playVerify,
  'rzp/order': rzpOrder, 'rzp/verify': rzpVerify,
  'family/code': familyCode, 'family/join': familyJoin, 'family/leave': familyLeave,
  'family/list': familyList, 'family/cmd': familyCmd,
};

exports.api = onRequest({ region: 'asia-south1', secrets: [RZP_KEY_ID, RZP_KEY_SECRET, RZP_WEBHOOK_SECRET], maxInstances: 20, memory: '256MiB' }, async (req, res) => {
  res.set('Cache-Control', 'no-store');
  const path = req.path.replace(/^\/+/, '').replace(/^api\//, '');
  try {
    if (req.method !== 'POST' && req.method !== 'GET') throw new HttpError(405, 'Method');
    const body = (req.method === 'POST' && typeof req.body === 'object' && req.body) || {};
    let out;
    if (path === 'rzp/hook') out = await rzpWebhook(req);
    else if (path.startsWith('admin/')) out = await adminApi(req, path, body);
    else if (ROUTES[path] && req.method === 'POST') out = await ROUTES[path](req, body);
    else if (path === 'ping') out = { ok: true, time: Date.now() };
    else throw new HttpError(404, 'Not found');
    res.json(out);
  } catch (e) {
    const code = e.code && Number.isInteger(e.code) && e.code >= 400 && e.code < 600 ? e.code : 500;
    if (code === 500) console.error(path, e);
    res.status(code).json({ error: code === 500 ? 'Server error' : e.message });
  }
});
