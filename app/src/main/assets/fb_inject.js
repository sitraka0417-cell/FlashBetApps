(function () {
  if (window.__fbInit) return;
  window.__fbInit = true;
  var B = window.FlashBridge;
  if (!B) return;

  function visible(el) {
    if (!el) return false;
    var r = el.getClientRects();
    if (!r || r.length === 0) return false;
    var cs = window.getComputedStyle(el);
    return cs.visibility !== 'hidden' && cs.display !== 'none';
  }

  function pwdFields() {
    var all = document.querySelectorAll('input[type="password"]');
    var out = [];
    for (var i = 0; i < all.length; i++) if (visible(all[i])) out.push(all[i]);
    return out;
  }

  // Ny saha laharana/identifiant = ny input farany miseho alohan'ny saha mot de passe
  function userField(pwd) {
    var scope = pwd.form || document;
    var all = scope.querySelectorAll('input');
    var best = null;
    for (var i = 0; i < all.length; i++) {
      var el = all[i];
      if (el === pwd) break;
      var t = (el.type || 'text').toLowerCase();
      if (['text', 'tel', 'email', 'number', 'search', ''].indexOf(t) < 0) continue;
      if (el.readOnly || el.disabled || !visible(el)) continue;
      best = el;
    }
    return best;
  }

  function setVal(el, v) {
    var proto = (el instanceof HTMLTextAreaElement) ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    var d = Object.getOwnPropertyDescriptor(proto, 'value');
    if (d && d.set) d.set.call(el, v); else el.value = v;
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  }

  window.__fbFill = function (u, p) {
    var pw = pwdFields();
    if (!pw.length) return false;
    var pwd = pw[0];
    var uf = userField(pwd);
    if (uf) setVal(uf, u);
    setVal(pwd, p);
    return true;
  };

  window.__fbBlob = function (url, name) {
    fetch(url).then(function (r) { return r.blob(); }).then(function (b) {
      var fr = new FileReader();
      fr.onloadend = function () { B.saveBlob(fr.result, b.type || '', name || ''); };
      fr.readAsDataURL(b);
    })['catch'](function () {});
  };

  // Raisina izay soratana (laharana + mot de passe) mba hahafantarana ny fidirana
  var tt = null;
  function report() {
    var pw = pwdFields();
    if (pw.length !== 1) return;
    var uf = userField(pw[0]);
    if (!uf) return;
    var u = uf.value || '', p = pw[0].value || '';
    if (u && p) B.typed(u, p);
  }
  function schedule() { clearTimeout(tt); tt = setTimeout(report, 250); }
  document.addEventListener('input', schedule, true);
  document.addEventListener('change', schedule, true);

  // Fanaraha-maso ny pejy login (SPA sy pejy mahazatra)
  var shown = false, saw = false;
  function tick() {
    var n = pwdFields().length;
    if (n === 1) {
      saw = true;
      if (!shown) { shown = true; B.loginFormShown(); }
    } else if (n === 0) {
      shown = false;
      if (saw) { saw = false; B.formState(false); }
    } else {
      shown = false;
    }
  }
  setInterval(tick, 700);
  setTimeout(function () { B.formState(pwdFields().length > 0); }, 1800);

  // Ho an'ny pull-to-refresh: tsy atao refresh raha mbola mihetsika ny lisitra anatiny
  document.addEventListener('touchstart', function (e) {
    var el = e.target, inner = false;
    while (el && el !== document.body && el !== document.documentElement) {
      if (el.scrollTop > 0) { inner = true; break; }
      el = el.parentElement;
    }
    B.innerScrolled(inner);
  }, { passive: true, capture: true });
})();
