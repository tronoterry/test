/*
 * Platform layer: wraps the Tizen web APIs so app.js stays simple, and
 * falls back to mock data when opened in a desktop browser for development.
 * Written in plain ES2015 because 2020 Tizen 5.5 TVs ship an older Chromium.
 */
(function (global) {
  'use strict';

  var hasTizen = typeof global.tizen !== 'undefined' && !!global.tizen.application;

  // Key codes. Tizen sends these for the remote; desktop keys are mapped for testing.
  var KEYS = {
    LEFT: [37], UP: [38], RIGHT: [39], DOWN: [40],
    ENTER: [13],
    BACK: [10009, 27, 8],          // Return, Esc, Backspace
    RED: [403, 82],                // ColorF0Red, "R"
    GREEN: [404, 72],              // ColorF1Green, "H"
    YELLOW: [405, 188],            // ColorF2Yellow, ","
    BLUE: [406, 190]               // ColorF3Blue, "."
  };

  function registerRemoteKeys() {
    if (!hasTizen || !global.tizen.tvinputdevice) return;
    ['ColorF0Red', 'ColorF1Green', 'ColorF2Yellow', 'ColorF3Blue'].forEach(function (k) {
      try { global.tizen.tvinputdevice.registerKey(k); } catch (e) { /* key not on this model */ }
    });
  }

  function iconUrl(path) {
    if (!path) return '';
    if (/^(https?:|file:|data:)/.test(path)) return path;
    return path.charAt(0) === '/' ? 'file://' + path : path;
  }

  function normalise(info) {
    return {
      id: info.id,
      name: (info.name || info.id || '').trim(),
      icon: iconUrl(info.iconPath),
      show: info.show !== false
    };
  }

  // ---- Mock data for desktop development -------------------------------
  var MOCK = [
    'Netflix', 'YouTube', 'Prime Video', 'Disney+', 'Plex', 'Jellyfin', 'Spotify',
    'Apple TV', 'Max', 'Twitch', 'Samsung TV Plus', 'Samsung Health', 'Universal Guide',
    'e-Manual', 'Gallery', 'SmartThings', 'Internet', 'Apps', 'Samsung Promotion',
    'Art Store', 'PC on TV', 'Ambient Mode'
  ].map(function (n, i) {
    return { id: 'mock.' + n.toLowerCase().replace(/[^a-z0-9]+/g, ''), name: n, icon: '', show: true, _i: i };
  });

  var Platform = {
    isTV: hasTizen,
    KEYS: KEYS,

    init: function () {
      registerRemoteKeys();
    },

    /** Resolve to an array of {id, name, icon, show}. */
    listApps: function () {
      return new Promise(function (resolve, reject) {
        if (!hasTizen) { resolve(MOCK.slice()); return; }
        try {
          global.tizen.application.getAppsInfo(
            function (infos) { resolve(infos.map(normalise)); },
            function (err) { reject(err); }
          );
        } catch (e) { reject(e); }
      });
    },

    /** Launch an app by its Tizen application id. */
    launch: function (appId) {
      return new Promise(function (resolve, reject) {
        if (!hasTizen) { console.log('[mock] launch', appId); resolve(); return; }
        try {
          global.tizen.application.launch(appId, resolve, reject);
        } catch (e) { reject(e); }
      });
    },

    /** Fire cb() whenever a package is installed, updated or removed. */
    onPackagesChanged: function (cb) {
      if (!hasTizen || !global.tizen.package) return;
      try {
        global.tizen.package.setPackageInfoEventListener({
          oninstalled: cb, onupdated: cb, onuninstalled: cb
        });
      } catch (e) { /* privilege missing (e.g. running under TizenBrew): fall back to visibility refresh */ }
    },

    selfId: function () {
      if (!hasTizen) return 'mock.self';
      try { return global.tizen.application.getCurrentApplication().appInfo.id; } catch (e) { return ''; }
    }
  };

  global.Platform = Platform;
})(window);
