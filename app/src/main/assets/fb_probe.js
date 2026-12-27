(function () {
  if (window.__fbProbe) return;
  window.__fbProbe = true;
  function L(s) { try { console.log('FBPROBE ' + s); } catch (e) {} }
  function d(x) {
    try {
      if (x instanceof Error) return x.name + ': ' + x.message;
      if (x && typeof x === 'object') {
        var j = JSON.stringify(x);
        if (j && j !== '{}') return j.slice(0, 400);
        return Object.prototype.toString.call(x) + ' keys=' + Object.keys(x).join(',');
      }
      return String(x);
    } catch (e) { return '[unserializable]'; }
  }
  try {
    L('env online=' + navigator.onLine + ' notif=' + (typeof Notification) + ' sw=' + ('serviceWorker' in navigator) +
      ' ws=' + (typeof WebSocket) + ' secure=' + window.isSecureContext +
      ' brands=' + d(navigator.userAgentData && navigator.userAgentData.brands));
  } catch (e) {}

  // console.error / warn => soratra mazava (tsy "[object Object]")
  ['error', 'warn'].forEach(function (k) {
    try {
      var o = console[k];
      console[k] = function () {
        try { L(k + ' ' + [].map.call(arguments, d).join(' | ')); } catch (e) {}
        return o.apply(console, arguments);
      };
    } catch (e) {}
  });
  window.addEventListener('error', function (e) { L('onerror ' + e.message + ' @' + e.filename + ':' + e.lineno); });
  window.addEventListener('unhandledrejection', function (e) { L('rejection ' + d(e.reason)); });

  // fetch
  try {
    var of = window.fetch;
    if (of) window.fetch = function (i, o) {
      var u = (typeof i === 'string') ? i : (i && i.url);
      var m = (o && o.method) || (i && i.method) || 'GET';
      return of.apply(this, arguments).then(function (r) {
        if (!r.ok) L('fetch ' + r.status + ' ' + m + ' ' + u);
        return r;
      }, function (e) { L('fetch FAIL ' + m + ' ' + u + ' : ' + d(e)); throw e; });
    };
  } catch (e) {}

  // XMLHttpRequest
  try {
    var oo = XMLHttpRequest.prototype.open, os = XMLHttpRequest.prototype.send;
    XMLHttpRequest.prototype.open = function (m, u) { this.__m = m; this.__u = u; return oo.apply(this, arguments); };
    XMLHttpRequest.prototype.send = function () {
      var x = this;
      x.addEventListener('loadend', function () {
        if (x.status === 0 || x.status >= 400) L('xhr ' + x.status + ' ' + x.__m + ' ' + x.__u);
      });
      return os.apply(this, arguments);
    };
  } catch (e) {}

  // WebSocket
  try {
    var OW = window.WebSocket;
    if (OW) {
      var W = function (u, p) {
        var ws = (p === undefined) ? new OW(u) : new OW(u, p);
        L('ws new ' + u);
        ws.addEventListener('error', function () { L('ws error ' + u); });
        ws.addEventListener('close', function (e) { L('ws close ' + e.code + ' ' + u); });
        return ws;
      };
      W.prototype = OW.prototype; W.CONNECTING = 0; W.OPEN = 1; W.CLOSING = 2; W.CLOSED = 3;
      window.WebSocket = W;
    }
  } catch (e) {}

  // Toerana (geolocation)
  try {
    var g = navigator.geolocation;
    if (g && g.getCurrentPosition) {
      var gp = g.getCurrentPosition.bind(g);
      g.getCurrentPosition = function (s, e, o) {
        L('geo request');
        return gp(function (p) { L('geo ok'); if (s) s(p); },
          function (er) { L('geo error code=' + (er && er.code) + ' ' + (er && er.message)); if (e) e(er); }, o);
      };
    }
  } catch (e) {}
})();
