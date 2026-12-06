var __pending = {};
var __idCounter = 0;
var __hookCbs = {};
function __bridgeCall(kind, payload) { return __bridge(kind, payload === undefined ? null : JSON.stringify(payload)); }
function __resolve(id, payload, isErr) { var p = __pending[id]; if (p) { delete __pending[id]; if (isErr) p.rej(JSON.parse(payload)); else p.res(JSON.parse(payload)); } }
function __reportError(e) { try { __bridgeCall('plugin.error', {message: String(e && e.stack || e)}); } catch (x) {} }

function __wrapHandles (v) {
  if (typeof v === 'string' && v.indexOf('@h') === 0) return new JH(v);
  return v;
}
__dispatchHook = function (payloadJson) {
  var req = JSON.parse(payloadJson);
  var fn = __hookCbs[req.key];
  if (!fn) return JSON.stringify({action: 'proceed'});
  try {
    var p = req.payload;
    if (p) {
      p['this'] = __wrapHandles(p['this']);
      p.result = __wrapHandles(p.result);
      if (p.args) { for (var i = 0; i < p.args.length; i++) p.args[i] = __wrapHandles(p.args[i]); }
    }
    return JSON.stringify(fn(p) || {action: 'proceed'});
  } catch (e) {
    var msg = String((e && (e.message || e)) || e);
    return '\u0001ERR\u0001' + msg + (e && e.stack ? '\n' + e.stack : '');
  }
};

__dispatchEvent = function (type, payloadJson) {
  try {
    if (type === 'timer') __runTimers();
  } catch (e) { __reportError(e); }
};

var __timers = [];
function setTimeout(fn, ms) {
  var id = 't' + (++__idCounter);
  __timers.push({id: id, at: __now() + (ms || 0), fn: fn});
  __bridgeCall('time.schedule', {ms: Math.max(0, ms || 0)});
  return id;
}
function __now() { return __bridgeCall('time.now', {}).ms || 0; }
function __runTimers() {
  var now = __now();
  for (var i = 0; i < __timers.length; i++) {
    var t = __timers[i];
    if (t.at <= now) {
      __timers.splice(i--, 1);
      try { t.fn(); } catch (e) { __reportError(e); }
    }
  }
  if (__timers.length) {
    var next = Math.min.apply(null, __timers.map(function (t) { return t.at - now; }));
    __bridgeCall('time.schedule', {ms: Math.max(0, next)});
  }
}

function JH (h) { this.__h = h; }
function Java$call (payload) { return __bridgeCall('java', payload); }
JH.prototype.call = function (method) { return __jv(Java$call({op: 'call', h: this.__h, method: method, args: __args(arguments)})); };
JH.prototype.get = function (name) { return __jv(Java$call({op: 'get', h: this.__h, name: name})); };
JH.prototype.set = function (name, v) { var r = Java$call({op: 'set', h: this.__h, name: name, v: __out(v)}); if (r.err) throw new Error(r.err); };
function __outAll (a) { var out = []; for (var i = 0; i < a.length; i++) out.push(__out(a[i])); return out; }
JH.prototype.$static = function (method) {
  var rest = Array.prototype.slice.call(arguments, 1);
  var hints = null;
  if (rest.length && rest[0] instanceof Array) { hints = rest.shift(); }
  return __jv(Java$call({op: 'static', cls: this.__h, method: method, args: __outAll(rest), params: hints}));
};
JH.prototype.$new = function () {
  var rest = Array.prototype.slice.call(arguments, 0);
  var hints = null;
  if (rest.length && rest[0] instanceof Array) { hints = rest.shift(); }
  return __jv(Java$call({op: 'new', cls: this.__h, args: __outAll(rest), params: hints}));
};
JH.prototype.$sget = function (name) { return __jv(Java$call({op: 'get', cls: this.__h, name: name})); };
JH.prototype.$sset = function (name, v) { var r = Java$call({op: 'set', cls: this.__h, name: name, v: __out(v)}); if (r.err) throw new Error(r.err); };
JH.prototype.hook = function (method, opts) {
  opts = opts || {};
  var beforeKey = null, afterKey = null;
  if (opts.before) { beforeKey = 'cb' + (++__idCounter); __hookCbs[beforeKey] = opts.before; }
  if (opts.after) { afterKey = 'cb' + (++__idCounter); __hookCbs[afterKey] = opts.after; }
  var req = {op: 'hook', cls: this.__h, method: method, params: opts.params || null, priority: opts.priority || 0, beforeKey: beforeKey, afterKey: afterKey};
  if (opts.receiver) { req.receiver = opts.receiver; }
  var r = Java$call(req);
  if (r.err) throw new Error(r.err);
  return r.hookId;
};
function __args (a) { var out = []; for (var i = 1; i < a.length; i++) out.push(__out(a[i])); return out; }
function __out (v) { return v instanceof JH ? v.__h : (v === undefined ? null : v); }
function __jv (r) {
  if (r.err) throw new Error(r.err);
  var v = r.h !== undefined && r.h !== null ? r.h : r.v;
  if (typeof v === 'string' && v.indexOf('@h') === 0) return new JH(v);
  return v;
}
var Java = {
  use: function (name) {
    var cls = __jv(Java$call({op: 'find', name: name}));
    return cls;
  },
  release: function (v) { if (v instanceof JH) __bridgeCall('java', {op: 'release', h: v.__h}); },
  runOnUiThread: function (ops) {
    if (!ops || !ops.length) return;
    var batch = [];
    for (var i = 0; i < ops.length; i++) {
      if (ops[i]) batch.push(ops[i]);
    }
    if (batch.length) __bridgeCall('java', {op: 'post', ops: batch});
  }
};
JH.prototype.uiCall = function (method) {
  return {op: 'call', h: this.__h, method: method, args: __args(arguments)};
};
JH.prototype.uiSet = function (name, v) {
  return {op: 'set', h: this.__h, name: name, v: __out(v)};
};
JH.prototype.uiStatic = function (method) {
  var rest = Array.prototype.slice.call(arguments, 1);
  var hints = null;
  if (rest.length && rest[0] instanceof Array) { hints = rest.shift(); }
  return {op: 'static', cls: this.__h, method: method, args: __outAll(rest), params: hints};
};
Java.unhook = function (hookId) { var r = Java$call({op: 'unhook', hookId: hookId}); if (r.err) throw new Error(r.err); };
Java.keep = function (v) { if (v instanceof JH) { var r = Java$call({op: 'keep', h: v.__h}); if (r.err) throw new Error(r.err); } };
function log (message) { __bridgeCall('plugin.error', { message: String(message === undefined ? '' : message) }); }
var storage = {
  get: function (key) {
    var r = __bridgeCall('storage.get', { key: String(key) });
    return r && r.value !== undefined && r.value !== null ? r.value : null;
  },
  set: function (key, value) { __bridgeCall('storage.set', { key: String(key), value: value === undefined ? null : value }); }
};
