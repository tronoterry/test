/*
 * Lean Launcher: a minimal home screen for Samsung Tizen TVs.
 *
 * - Favourites row (your order), then every other installed app A-Z.
 * - Samsung's preinstalled extras are hidden by default; nothing is uninstalled.
 * - Apps you install later from the Samsung store show up on their own.
 * - Remote: arrows move, OK opens, hold OK for options; colour keys are shortcuts.
 */
(function () {
  'use strict';

  var P = window.Platform;
  var STORE_KEY = 'leanLauncher.v1';

  // Preinstalled apps that are hidden the first time they are seen. You can
  // un-hide any of them from the "Hidden" row. Matched against the app's name.
  var DEFAULT_HIDDEN = [
    /samsung tv plus/i, /samsung health/i, /samsung promotion/i, /universal guide/i,
    /e-?manual/i, /^gallery$/i, /art store/i, /samsung daily/i, /samsung kids/i,
    /pc on tv/i, /^workout$/i, /bixby/i, /alexa/i, /game launcher/i, /^tips$/i,
    /ambient/i, /rakuten/i, /facebook watch/i, /amazon music/i, /iheart/i
  ];

  // Pinned on first run if present, so the screen is useful straight away.
  var DEFAULT_PINNED = [
    /^netflix$/i, /^youtube$/i, /prime video/i, /disney/i, /^max$/i, /^plex$/i,
    /jellyfin/i, /^spotify$/i, /apple tv/i
  ];

  // How we find Samsung's app store, which is how you keep installing apps.
  var STORE_NAMES = [/^apps$/i, /samsung apps/i, /app store/i, /^store$/i];
  var STORE_IDS = ['com.samsung.tv.store', 'org.volt.apps', 'com.samsung.tv.apps'];

  // ---- State --------------------------------------------------------------
  var state = load();
  var apps = [];            // all launchable apps, {id,name,icon}
  var rows = [];            // [{key,title,items:[...]}], row 0 = top actions
  var focus = { row: 1, col: 0 };
  var lastCol = {};         // remembered column per row key
  var showHidden = false;
  var menu = null;          // {items:[{label,run}], index}

  function load() {
    try {
      var s = JSON.parse(localStorage.getItem(STORE_KEY));
      if (s && s.pinned && s.hidden && s.known) return s;
    } catch (e) { /* first run or corrupted */ }
    return { pinned: [], hidden: [], known: [], firstRun: true };
  }

  function save() {
    try { localStorage.setItem(STORE_KEY, JSON.stringify(state)); } catch (e) { /* storage full */ }
  }

  function matchesAny(name, patterns) {
    for (var i = 0; i < patterns.length; i++) if (patterns[i].test(name)) return true;
    return false;
  }

  function isPinned(id) { return state.pinned.indexOf(id) !== -1; }
  function isHidden(id) { return state.hidden.indexOf(id) !== -1; }
  function removeFrom(list, id) { var i = list.indexOf(id); if (i !== -1) list.splice(i, 1); }

  // ---- App list -----------------------------------------------------------
  function refreshApps() {
    return P.listApps().then(function (list) {
      var self = P.selfId();
      var seen = {};
      apps = list.filter(function (a) {
        if (!a.show || !a.name || a.id === self || seen[a.id]) return false;
        seen[a.id] = true;
        return true;
      });

      // Apply defaults only to apps never seen before. A pre-installed app that
      // a firmware update brings back is hidden again; anything you install
      // yourself shows up normally.
      apps.forEach(function (a) {
        if (state.known.indexOf(a.id) !== -1) return;
        state.known.push(a.id);
        if (matchesAny(a.name, DEFAULT_HIDDEN)) state.hidden.push(a.id);
        else if (state.firstRun && matchesAny(a.name, DEFAULT_PINNED)) state.pinned.push(a.id);
      });

      // Drop uninstalled apps from favourites so the row has no dead tiles.
      var ids = apps.map(function (a) { return a.id; });
      state.pinned = state.pinned.filter(function (id) { return ids.indexOf(id) !== -1; });

      if (state.firstRun) {
        // Keep the pinned order matching DEFAULT_PINNED, not install order.
        state.pinned.sort(function (x, y) { return rankPinned(x) - rankPinned(y); });
        state.firstRun = false;
      }
      save();
      buildRows();
      render();
    }).catch(function (err) {
      toast('Could not read installed apps: ' + (err && err.message ? err.message : err));
    });
  }

  function rankPinned(id) {
    var a = byId(id);
    for (var i = 0; a && i < DEFAULT_PINNED.length; i++) if (DEFAULT_PINNED[i].test(a.name)) return i;
    return 99;
  }

  function byId(id) {
    for (var i = 0; i < apps.length; i++) if (apps[i].id === id) return apps[i];
    return null;
  }

  function byName(a, b) { return a.name.localeCompare(b.name); }

  function findStore() {
    for (var i = 0; i < apps.length; i++) if (matchesAny(apps[i].name, STORE_NAMES)) return apps[i].id;
    return null;
  }

  function buildRows() {
    var fav = state.pinned.map(byId).filter(Boolean);
    var rest = apps.filter(function (a) { return !isPinned(a.id) && !isHidden(a.id); }).sort(byName);
    var hidden = apps.filter(function (a) { return isHidden(a.id) && !isPinned(a.id); }).sort(byName);

    var actions = [
      { action: true, label: 'Get apps', run: openStore },
      { action: true, label: showHidden ? 'Hide hidden apps' : 'Show hidden (' + hidden.length + ')', run: toggleHidden },
      { action: true, label: 'Refresh', run: function () { refreshApps().then(function () { toast('App list refreshed'); }); } }
    ];

    rows = [{ key: 'actions', items: actions }];
    rows.push({ key: 'fav', title: 'Favourites', items: fav, empty: 'Hold OK on any app and choose "Pin" to add it here.' });
    rows.push({ key: 'all', title: 'Apps', items: rest, empty: 'Nothing else installed.' });
    if (showHidden) rows.push({ key: 'hidden', title: 'Hidden', items: hidden, empty: 'No hidden apps.' });

    // Keep focus inside the new layout.
    if (focus.row >= rows.length) focus.row = rows.length - 1;
    clampCol();
  }

  // ---- Rendering ----------------------------------------------------------
  var elRows = document.getElementById('rows');
  var elActions = document.getElementById('actions');

  function letterColour(name) {
    var h = 0;
    for (var i = 0; i < name.length; i++) h = (h * 31 + name.charCodeAt(i)) % 360;
    return 'hsl(' + h + ',55%,68%)';
  }

  function tile(app) {
    var el = document.createElement('div');
    el.className = 'tile' + (isPinned(app.id) ? ' is-pinned' : '') + (isHidden(app.id) ? ' is-hidden' : '');

    var letter = document.createElement('div');
    letter.className = 'letter';
    letter.textContent = app.name.charAt(0).toUpperCase();
    letter.style.background = letterColour(app.name);

    if (app.icon) {
      var img = document.createElement('img');
      img.alt = '';
      img.src = app.icon;
      img.onerror = function () { img.replaceWith(letter); };
      el.appendChild(img);
    } else {
      el.appendChild(letter);
    }

    var label = document.createElement('div');
    label.className = 'label';
    label.textContent = app.name;
    el.appendChild(label);
    return el;
  }

  function render() {
    elActions.innerHTML = '';
    rows[0].items.forEach(function (a) {
      var b = document.createElement('div');
      b.className = 'action';
      b.textContent = a.label;
      elActions.appendChild(b);
    });

    elRows.innerHTML = '';
    for (var r = 1; r < rows.length; r++) {
      var row = rows[r];
      var section = document.createElement('section');
      section.className = 'row';
      var h = document.createElement('h2');
      h.textContent = row.title;
      var c = document.createElement('span');
      c.className = 'count';
      c.textContent = row.items.length;
      h.appendChild(c);
      section.appendChild(h);

      if (!row.items.length) {
        var e = document.createElement('div');
        e.className = 'empty';
        e.textContent = row.empty;
        section.appendChild(e);
      } else {
        var strip = document.createElement('div');
        strip.className = 'strip';
        row.items.forEach(function (a) { strip.appendChild(tile(a)); });
        section.appendChild(strip);
      }
      elRows.appendChild(section);
    }
    paintFocus();
  }

  function focusedEl() {
    if (focus.row === 0) return elActions.children[focus.col] || null;
    var section = elRows.children[focus.row - 1];
    var strip = section && section.querySelector('.strip');
    return strip ? strip.children[focus.col] : null;
  }

  var TILE_STEP = 248 + 28;   // tile width + gap (keep in sync with CSS)
  var VISIBLE = 6;            // tiles that fit across the screen

  function paintFocus() {
    var old = document.querySelectorAll('.focused');
    for (var i = 0; i < old.length; i++) old[i].classList.remove('focused');
    var el = focusedEl();
    if (el) el.classList.add('focused');

    // Horizontal scroll: keep the focused tile on-screen.
    if (focus.row > 0) {
      var section = elRows.children[focus.row - 1];
      var strip = section && section.querySelector('.strip');
      if (strip) {
        var first = Math.max(0, Math.min(focus.col - (VISIBLE - 2), rows[focus.row].items.length - VISIBLE));
        strip.style.transform = 'translateX(' + (-first * TILE_STEP) + 'px)';
      }
      // Vertical scroll: bring the row into view.
      if (section) {
        var top = section.offsetTop;                       // #rows is position:relative
        var bottom = top + section.offsetHeight;
        if (focus.row === 1) elRows.scrollTop = 0;
        else if (top < elRows.scrollTop) elRows.scrollTop = top;
        else if (bottom > elRows.scrollTop + elRows.clientHeight) elRows.scrollTop = bottom - elRows.clientHeight + 24;
      }
    }
  }

  // ---- Navigation ---------------------------------------------------------
  function clampCol() {
    var n = rows[focus.row] ? rows[focus.row].items.length : 0;
    focus.col = Math.max(0, Math.min(focus.col, n - 1));
  }

  function moveRow(delta) {
    var r = focus.row + delta;
    if (r < 0 || r >= rows.length) return;
    lastCol[rows[focus.row].key] = focus.col;
    focus.row = r;
    var remembered = lastCol[rows[r].key];
    if (remembered !== undefined) focus.col = remembered;
    else if (r === 0) focus.col = 0;   // top buttons: start at the first one
    clampCol();
    paintFocus();
  }

  function moveCol(delta) {
    var n = rows[focus.row].items.length;
    var c = focus.col + delta;
    if (c < 0 || c >= n) return;
    focus.col = c;
    paintFocus();
  }

  function current() {
    var row = rows[focus.row];
    return row ? row.items[focus.col] : null;
  }

  function activate() {
    var item = current();
    if (!item) return;
    if (item.action) { item.run(); return; }
    P.launch(item.id).catch(function (err) {
      toast('Could not open ' + item.name + (err && err.message ? ': ' + err.message : ''));
    });
  }

  // ---- Actions ------------------------------------------------------------
  function relayout(keepId) {
    buildRows();
    if (keepId) {
      // Follow the app to wherever it moved.
      for (var r = 1; r < rows.length; r++) {
        for (var c = 0; c < rows[r].items.length; c++) {
          if (rows[r].items[c].id === keepId) { focus.row = r; focus.col = c; }
        }
      }
      clampCol();
    }
    render();
  }

  function togglePin(app) {
    if (isPinned(app.id)) { removeFrom(state.pinned, app.id); toast('Unpinned ' + app.name); }
    else { state.pinned.push(app.id); removeFrom(state.hidden, app.id); toast('Pinned ' + app.name); }
    save();
    relayout(app.id);
  }

  function toggleHide(app) {
    if (isHidden(app.id)) { removeFrom(state.hidden, app.id); toast(app.name + ' is visible again'); }
    else {
      state.hidden.push(app.id);
      removeFrom(state.pinned, app.id);
      toast(app.name + ' hidden' + (showHidden ? '' : ' (see "Show hidden")'));
    }
    save();
    relayout(showHidden ? app.id : null);
  }

  function movePinned(app, delta) {
    var i = state.pinned.indexOf(app.id);
    var j = i + delta;
    if (i === -1) { toast('Pin an app first to reorder it'); return; }
    if (j < 0 || j >= state.pinned.length) return;
    state.pinned[i] = state.pinned[j];
    state.pinned[j] = app.id;
    save();
    relayout(app.id);
  }

  function toggleHidden() {
    showHidden = !showHidden;
    buildRows();
    if (showHidden) { focus.row = rows.length - 1; focus.col = 0; }
    else focus.col = 1;
    render();
  }

  function openStore() {
    var found = findStore();
    var ids = (found ? [found] : []).concat(STORE_IDS);
    (function next() {
      var id = ids.shift();
      if (!id) {
        toast('App store not found. Press Home on the remote and open "Apps".');
        return;
      }
      P.launch(id).catch(next);
    })();
  }

  function resetLayout() {
    state = { pinned: [], hidden: [], known: [], firstRun: true };
    save();
    showHidden = false;
    focus = { row: 1, col: 0 };
    refreshApps().then(function () { toast('Layout reset to defaults'); });
  }

  // ---- Options menu -------------------------------------------------------
  var elMenu = document.getElementById('menu');
  var elMenuTitle = document.getElementById('menu-title');
  var elMenuItems = document.getElementById('menu-items');

  function openMenu() {
    var app = current();
    var items = [];
    var title = 'Options';
    if (app && !app.action) {
      title = app.name;
      items.push({ label: 'Open', run: activate });
      items.push({ label: isPinned(app.id) ? 'Unpin from favourites' : 'Pin to favourites', run: function () { togglePin(app); } });
      if (isPinned(app.id)) {
        items.push({ label: 'Move left', run: function () { movePinned(app, -1); } });
        items.push({ label: 'Move right', run: function () { movePinned(app, 1); } });
      }
      items.push({ label: isHidden(app.id) ? 'Unhide' : 'Hide', run: function () { toggleHide(app); } });
    }
    items.push({ label: 'Reset layout to defaults', run: resetLayout });
    items.push({ label: 'Cancel', run: function () {} });

    menu = { items: items, index: 0 };
    elMenuTitle.textContent = title;
    elMenuItems.innerHTML = '';
    items.forEach(function (it) {
      var li = document.createElement('li');
      li.textContent = it.label;
      elMenuItems.appendChild(li);
    });
    elMenu.classList.remove('hidden');
    paintMenu();
  }

  function paintMenu() {
    for (var i = 0; i < elMenuItems.children.length; i++) {
      elMenuItems.children[i].classList.toggle('focused', i === menu.index);
    }
  }

  function closeMenu() {
    menu = null;
    elMenu.classList.add('hidden');
  }

  function menuKey(code) {
    if (is(code, 'UP')) { menu.index = Math.max(0, menu.index - 1); paintMenu(); }
    else if (is(code, 'DOWN')) { menu.index = Math.min(menu.items.length - 1, menu.index + 1); paintMenu(); }
    else if (is(code, 'ENTER')) { var it = menu.items[menu.index]; closeMenu(); it.run(); }
    else if (is(code, 'BACK')) closeMenu();
  }

  // ---- Toast --------------------------------------------------------------
  var elToast = document.getElementById('toast');
  var toastTimer = null;
  function toast(msg) {
    elToast.textContent = msg;
    elToast.classList.remove('hidden');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { elToast.classList.add('hidden'); }, 2600);
  }

  // ---- Clock --------------------------------------------------------------
  function tick() {
    var d = new Date();
    var hh = d.getHours(), mm = d.getMinutes();
    document.getElementById('time').textContent = hh + ':' + (mm < 10 ? '0' : '') + mm;
    document.getElementById('date').textContent = d.toLocaleDateString(undefined, { weekday: 'long', month: 'long', day: 'numeric' });
  }

  // ---- Input --------------------------------------------------------------
  function is(code, name) { return P.KEYS[name].indexOf(code) !== -1; }

  var HOLD_MS = 650;
  var enterTimer = null;
  var enterHeld = false;
  var enterDown = false;

  document.addEventListener('keydown', function (e) {
    var code = e.keyCode;

    if (is(code, 'ENTER')) {
      e.preventDefault();
      if (enterDown) return;               // ignore auto-repeat
      enterDown = true;
      enterHeld = false;
      if (!menu) {
        enterTimer = setTimeout(function () { enterHeld = true; openMenu(); }, HOLD_MS);
      }
      return;
    }

    if (menu) { e.preventDefault(); menuKey(code); return; }

    var app = current();
    var isApp = app && !app.action;

    if (is(code, 'LEFT')) moveCol(-1);
    else if (is(code, 'RIGHT')) moveCol(1);
    else if (is(code, 'UP')) moveRow(-1);
    else if (is(code, 'DOWN')) moveRow(1);
    else if (is(code, 'RED') && isApp) togglePin(app);
    else if (is(code, 'GREEN') && isApp) toggleHide(app);
    else if (is(code, 'YELLOW') && isApp) movePinned(app, -1);
    else if (is(code, 'BLUE') && isApp) movePinned(app, 1);
    else if (is(code, 'BACK')) {
      // This is the home screen, so Back never exits; it only steps out of "hidden".
      if (showHidden) toggleHidden();
    } else return;
    e.preventDefault();
  });

  document.addEventListener('keyup', function (e) {
    if (!is(e.keyCode, 'ENTER')) return;
    e.preventDefault();
    clearTimeout(enterTimer);
    var wasDown = enterDown;
    enterDown = false;
    if (!wasDown || enterHeld) return;     // long-press already handled
    if (menu) menuKey(e.keyCode);
    else activate();
  });

  // Pick up apps installed while we were in the background (e.g. from the store).
  document.addEventListener('visibilitychange', function () {
    if (!document.hidden) refreshApps();
  });

  // ---- Start --------------------------------------------------------------
  P.init();
  P.onPackagesChanged(function () { refreshApps(); });
  tick();
  setInterval(tick, 15000);
  refreshApps();
})();
