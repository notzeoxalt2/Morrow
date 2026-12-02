var __async = (_0x1750ab, _0x374b0d, _0x425222) => {
  return new Promise((_0x25582f, _0x5b90ea) => {
    var _0x55645f = _0x43b88e => {
      try {
        _0x5dc19c(_0x425222.next(_0x43b88e));
      } catch (_0x54a602) {
        _0x5b90ea(_0x54a602);
      }
    };
    var _0x17ebe3 = _0x5d81cc => {
      try {
        _0x5dc19c(_0x425222.throw(_0x5d81cc));
      } catch (_0x4aa80f) {
        _0x5b90ea(_0x4aa80f);
      }
    };
    var _0x5dc19c = _0x12d3a0 => _0x12d3a0.done ? _0x25582f(_0x12d3a0.value) : Promise.resolve(_0x12d3a0.value).then(_0x55645f, _0x17ebe3);
    _0x5dc19c((_0x425222 = _0x425222.apply(_0x1750ab, _0x374b0d)).next());
  });
};
var PROVIDER_NAME = "MoviesHunt";
var TMDB_API_KEY = "439c478a771f35c05022f9feabcca01c";
// movieshunt.run 301s through .hair/.actor to .bond (paths preserved); use the live host directly.
var movieshuntBase = "https://movieshunt.bond";
var abhilinksBase = "https://abhilinks.site";
var currentUA = "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";
var UAS = ["Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36", "Mozilla/5.0 (Linux; Android 13; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.0.0 Mobile Safari/537.36", "Mozilla/5.0 (Linux; Android 12; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/115.0.0.0 Mobile Safari/537.36", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"];
function log(_0x31693e) {
  console.log("[" + PROVIDER_NAME + "] " + _0x31693e);
}
function hdrs(_0x17e151) {
  return Object.assign({}, {
    "User-Agent": currentUA,
    "Accept-Language": "en-US,en;q=0.9",
    Accept: "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
  }, _0x17e151 || {});
}
var FETCH_TIMEOUT = 12000;
function raceTimeout(_0x59861b) {
  return new Promise(function (_0x2d2fb3, _0x8108d5) {
    setTimeout(function () {
      _0x8108d5(new Error("Timeout"));
    }, _0x59861b);
  });
}
function fetchText(_0x5a461e, _0x39ad72) {
  return __async(this, null, function* () {
    try {
      var _0x480aa8 = yield Promise.race([fetch(_0x5a461e, _0x39ad72 || {}), raceTimeout(FETCH_TIMEOUT)]);
      if (_0x480aa8 && _0x480aa8.ok) {
        return yield _0x480aa8.text();
      }
    } catch (_0x206690) {}
    return null;
  });
}
function fetchJson(_0x1cdeba, _0x3e56f2) {
  return __async(this, null, function* () {
    try {
      var _0x142245 = yield Promise.race([fetch(_0x1cdeba, _0x3e56f2 || {}), raceTimeout(FETCH_TIMEOUT)]);
      if (_0x142245 && _0x142245.ok) {
        return yield _0x142245.json();
      }
    } catch (_0x181162) {}
    return null;
  });
}
function getTMDBInfo(_0x30733c, _0xeacd58) {
  return __async(this, null, function* () {
    var _0x5dda87 = _0xeacd58 === "tv" || _0xeacd58 === "series" ? "tv" : "movie";
    var _0x2b1e06 = "https://api.themoviedb.org/3/" + _0x5dda87 + "/" + _0x30733c + "?api_key=" + TMDB_API_KEY + "&language=en-US";
    return yield fetchJson(_0x2b1e06, {
      headers: {
        "User-Agent": currentUA
      }
    });
  });
}
function parseSearchResults(_0x4c2672) {
  var _0x1c3113 = [];
  var _0x48ac38 = /<h\d[^>]*class="[^"]*entry-title[^"]*"[^>]*>([\s\S]*?)<\/h\d>/gi;
  var _0x3ee030;
  while ((_0x3ee030 = _0x48ac38.exec(_0x4c2672)) !== null) {
    var _0x34d893 = _0x3ee030[1];
    var _0x4f8e1f = _0x34d893.match(/<a[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/i);
    if (_0x4f8e1f) {
      var _0x154561 = _0x4f8e1f[1];
      if (_0x154561.indexOf("http") !== 0) {
        _0x154561 = movieshuntBase + (_0x154561.startsWith("/") ? "" : "/") + _0x154561;
      }
      var _0x3f983b = _0x4f8e1f[2].replace(/<[^>]+>/g, "").trim();
      if (_0x3f983b.length > 5) {
        _0x1c3113.push({
          title: _0x3f983b,
          url: _0x154561
        });
      }
    }
  }
  return _0x1c3113;
}
function searchSite(_0x42cbdf) {
  return __async(this, null, function* () {
    var _0x2749b3 = [];
    var _0x191469 = [_0x42cbdf.replace(/'/g, "").trim()];
    var _0xc65b00 = _0x42cbdf.replace(/[^a-zA-Z0-9 ]/g, " ").replace(/\s+/g, " ").trim();
    if (_0xc65b00 !== _0x191469[0]) {
      _0x191469.push(_0xc65b00);
    }
    var _0x2fe763 = _0xc65b00.replace(/\s*\d{4}\s*/g, " ").trim();
    if (_0x2fe763 && _0x191469.indexOf(_0x2fe763) < 0) {
      _0x191469.push(_0x2fe763);
    }
    var _0x5ead67 = _0xc65b00.split(" ").filter(function (_0x22fdce) {
      return _0x22fdce.length > 2;
    });
    while (_0x5ead67.length > 1) {
      _0x5ead67.pop();
      var _0x56463 = _0x5ead67.join(" ");
      if (_0x56463.length > 3 && _0x191469.indexOf(_0x56463) < 0) {
        _0x191469.push(_0x56463);
      }
    }
    if (_0xc65b00) {
      var _0x5a1b3a = _0xc65b00.split(" ");
      if (_0x5a1b3a.length > 1) {
        var _0x368ef2 = _0x5a1b3a.slice(-Math.min(2, _0x5a1b3a.length)).join(" ");
        if (_0x368ef2.length > 3 && _0x191469.indexOf(_0x368ef2) < 0) {
          _0x191469.push(_0x368ef2);
        }
        var _0x35e876 = _0x5a1b3a[_0x5a1b3a.length - 1];
        if (_0x35e876.length > 3 && /[a-zA-Z]/.test(_0x35e876) && _0x191469.indexOf(_0x35e876) < 0) {
          _0x191469.push(_0x35e876);
        }
      }
    }
    for (var _0x5bef5a = 0; _0x5bef5a < _0x191469.length; _0x5bef5a++) {
      var _0x1c3578 = _0x191469[_0x5bef5a];
      if (_0x1c3578.length < 3) {
        continue;
      }
      // The WP ?s= page is now a JS shell (search.html) backed by a JSON endpoint.
      var _0x218ded = [];
      var _lk = yield fetchJson(movieshuntBase + "/lookup.php?q=" + encodeURIComponent(_0x1c3578) + "&page=1&per_page=30", {
        headers: hdrs({
          Accept: "application/json, text/plain, */*"
        })
      });
      if (_lk && _lk.hits && _lk.hits.length) {
        _0x218ded = _lk.hits.filter(function (h) {
          return h && h.permalink && h.post_title;
        }).map(function (h) {
          return {
            title: String(h.post_title).replace(/&#8211;|&#8217;/g, function (e) {
              return e === "&#8211;" ? "-" : "'";
            }),
            url: h.permalink.indexOf("http") === 0 ? h.permalink : movieshuntBase + h.permalink
          };
        });
      } else {
        var _0x4b7b7d = yield fetchText(movieshuntBase + "/?s=" + encodeURIComponent(_0x1c3578), {
          headers: hdrs()
        });
        if (_0x4b7b7d) {
          _0x218ded = parseSearchResults(_0x4b7b7d);
        }
      }
      if (_0x218ded && _0x218ded.length) {
        log("Search '" + _0x1c3578 + "' found " + _0x218ded.length + " results");
        return _0x218ded;
      }
    }
    return _0x2749b3;
  });
}
function matchHits(_0xbcc84a, _0x20027d, _0x5b86f5) {
  var _0x8b4d86 = (_0x5b86f5 ? _0x20027d.name : _0x20027d.title) || "";
  var _0x574091 = _0x5b86f5 ? (_0x20027d.first_air_date || "").split("-")[0] : (_0x20027d.release_date || "").split("-")[0];
  var _0x56e944 = _0x8b4d86.toLowerCase().replace(/[\u2018\u2019\u201A\u201B\u2032\u2035]/g, "'");
  var _0x23e902 = /\b(and|&|the|a|an)\b/g;
  var _0x104c83 = _0x56e944.replace(_0x23e902, "").replace(/\s+/g, " ").trim();
  var _0x1a0806 = _0x56e944.split(/\s+/).filter(function (_0x43c4f5) {
    return _0x43c4f5.length > 1;
  });
  var _0x2950bc = [];
  var _0x1695f2 = {};
  for (var _0x1bbcce = 0; _0x1bbcce < _0xbcc84a.length; _0x1bbcce++) {
    var _0x3ea9ab = _0xbcc84a[_0x1bbcce];
    var _0xea8102 = _0x3ea9ab.title || "";
    var _0x44595a = _0x3ea9ab.url || "";
    if (_0x1695f2[_0x44595a]) {
      continue;
    }
    _0x1695f2[_0x44595a] = true;
    var _0x135b70 = _0xea8102.toLowerCase().replace(/[\u2018\u2019\u201A\u201B\u2032\u2035]/g, "'");
    var _0x45d4bd = 0;
    if (_0x135b70 === _0x56e944) {
      _0x45d4bd += 100;
    } else if (_0x135b70.indexOf(_0x56e944) >= 0 || _0x56e944.indexOf(_0x135b70) >= 0) {
      _0x45d4bd += 50;
    } else {
      var _0x311c89 = _0x135b70.replace(_0x23e902, "").replace(/\s+/g, " ").trim();
      if (_0x311c89.indexOf(_0x104c83) >= 0 || _0x104c83.indexOf(_0x311c89) >= 0) {
        _0x45d4bd += 50;
      } else if (_0x311c89.replace(/[^a-z0-9\s]/g, "").trim() === _0x104c83.replace(/[^a-z0-9\s]/g, "").trim()) {
        _0x45d4bd += 60;
      }
    }
    if (_0x45d4bd === 0 && _0x1a0806.length > 1) {
      var _0x1e9e79 = _0x135b70.split(/\s+/).filter(function (_0x5925f1) {
        return _0x5925f1.length > 1;
      });
      var _0x46d0a0 = 0;
      for (var _0x1d6f28 = 0; _0x1d6f28 < _0x1a0806.length; _0x1d6f28++) {
        for (var _0x3bca6c = 0; _0x3bca6c < _0x1e9e79.length; _0x3bca6c++) {
          if (_0x1a0806[_0x1d6f28] === _0x1e9e79[_0x3bca6c] || _0x1e9e79[_0x3bca6c].indexOf(_0x1a0806[_0x1d6f28]) === 0 || _0x1a0806[_0x1d6f28].indexOf(_0x1e9e79[_0x3bca6c]) === 0) {
            _0x46d0a0++;
            break;
          }
        }
      }
      if (_0x46d0a0 >= Math.min(_0x1a0806.length, 3)) {
        _0x45d4bd += 50;
      }
    }
    if (_0x45d4bd >= 50 && _0x574091 && _0xea8102.indexOf(_0x574091) >= 0) {
      _0x45d4bd += 10;
    }
    // Movies: reject posts whose release year is clearly different (Fight Club 1999 vs 2023).
    if (_0x45d4bd >= 50 && !_0x5b86f5 && _0x574091) {
      var _py = _0xea8102.match(/\((19\d{2}|20\d{2})\)/);
      if (_py && Math.abs(parseInt(_py[1]) - parseInt(_0x574091)) > 1) {
        _0x45d4bd = 0;
      }
    }
    if (_0x45d4bd >= 50) {
      _0x2950bc.push({
        doc: _0x3ea9ab,
        score: _0x45d4bd
      });
    }
  }
  _0x2950bc.sort(function (_0x14835f, _0x34e38f) {
    return _0x34e38f.score - _0x14835f.score;
  });
  var _0x4181ad = [];
  for (var _0x58ee5b = 0; _0x58ee5b < Math.min(_0x2950bc.length, 5); _0x58ee5b++) {
    _0x4181ad.push(_0x2950bc[_0x58ee5b].doc);
  }
  return _0x4181ad;
}
function extractAbhilinksUrl(_0x187d86) {
  var _0x481f78 = _0x187d86.match(/<a[^>]*href="(https:\/\/abhilinks\.(?:life|site)\/[^"]+)"[^>]*class="btn"[^>]*>/i);
  if (_0x481f78) {
    return _0x481f78[1];
  }
  var _0x971738 = _0x187d86.match(/<a[^>]*href="(https:\/\/abhilinks\.(?:life|site)\/[^"]+)"[^>]*>/i);
  if (_0x971738) {
    return _0x971738[1];
  }
  return null;
}
function extractQualityOptions(_0x20fe67) {
  var _0x23729e = [];
  var _0x503fcb = /(2160|1080|720|480)[pP](?:\s+\w{1,15})?\s*\[([^\]]+)\]/g;
  var _0x52cacc;
  while ((_0x52cacc = _0x503fcb.exec(_0x20fe67)) !== null) {
    var _0x187712 = _0x52cacc[1].toLowerCase() + "p";
    var _0x1d7858 = _0x52cacc[2];
    if (_0x187712 === "480p") {
      continue;
    }
    var _0x8ad359 = _0x52cacc.index;
    var _0x149d52 = _0x20fe67.substring(Math.max(0, _0x8ad359 - 200), _0x8ad359 + 600);
    var _0x39b7b3 = _0x149d52.match(/href="(https:\/\/hubcloud\.[a-z]+\/(?:drive|video)\/[^"]+)"/i);
    var _0x1ec54e = _0x149d52.match(/href="((?:https:\/\/href\.li\/\?)?https:\/\/vcloud\.[a-z]+\/[^"]+)"/i);
    if (_0x39b7b3) {
      _0x23729e.push({
        quality: _0x187712,
        size: _0x1d7858,
        type: "hubcloud",
        url: _0x39b7b3[1]
      });
    } else if (_0x1ec54e) {
      _0x23729e.push({
        quality: _0x187712,
        size: _0x1d7858,
        type: "vcloud",
        url: _0x1ec54e[1]
      });
    }
  }
  return _0x23729e;
}
function extractVcloudUrl(_0x4692d9) {
  var _0x2d1ca4 = _0x4692d9.match(/(https:\/\/vcloud\.[a-z]+)\/([^"&?]+)/i);
  if (_0x2d1ca4) {
    return _0x2d1ca4[1] + "/" + _0x2d1ca4[2];
  }
  return null;
}
// "10Gbps" buttons (pixel.<hubcloud host>/?id=...) 302 through a worker to an HTML wrapper
// ".../dl.php?link=<direct url>"; follow the hops manually and take the link= target.
function resolvePixelRedirect(url) {
  return __async(this, null, function* () {
    var cur = url;
    for (var hop = 0; hop < 5; hop++) {
      var m = cur.match(/[?&]link=([^&]+)/);
      if (m && hop > 0) {
        try {
          return decodeURIComponent(m[1]);
        } catch (e) {
          return m[1];
        }
      }
      var res = null;
      try {
        res = yield Promise.race([fetch(cur, {
          headers: hdrs(),
          redirect: "manual"
        }), raceTimeout(8000)]);
      } catch (e) {
        return null;
      }
      if (!res) return null;
      var loc = res.headers && res.headers.get ? res.headers.get("location") : null;
      if (res.status >= 300 && res.status < 400 && loc) {
        cur = loc.indexOf("http") === 0 ? loc : new URL(loc, cur).toString();
        continue;
      }
      return null;
    }
    return null;
  });
}
function extractAllLinks(html) {
  return __async(this, null, function* () {
    var body = String(html || "").replace(/<!--[\s\S]*?-->/g, "");
    var links = extractFSLLinks(body);
    var px = [];
    var re = /href="(https:\/\/(?:pixel|gpdl\d*)\.[^"]+)"/gi;
    var m;
    while ((m = re.exec(body)) !== null) {
      if (px.indexOf(m[1]) < 0) px.push(m[1].replace(/&amp;/g, "&"));
    }
    var tm = body.match(/<title>([^<]*)<\/title>/i);
    var title = tm ? tm[1] : "";
    var qm = title.match(/(2160|1080|720|480)p/i);
    var resolved = yield Promise.all(px.map(resolvePixelRedirect));
    resolved.forEach(function (u) {
      if (u) links.push({ url: u, type: "10Gbps", quality: qm ? qm[1] + "p" : "", rawText: title });
    });
    return links;
  });
}
function processHubcloud(_0x53d57c) {
  return __async(this, null, function* () {
    var _0x66e1d6 = yield fetchText(_0x53d57c, {
      headers: hdrs({
        Referer: abhilinksBase + "/"
      })
    });
    if (!_0x66e1d6) {
      return null;
    }
    var _0x4af464 = _0x66e1d6.match(/href="(https:\/\/[^"]*hubcloud\.php[^"]*)"/i);
    if (!_0x4af464) {
      return null;
    }
    var _0x44815f = _0x4af464[1].replace(/&amp;/g, "&");
    var _0x2fd0cb = "Mozilla/5.0 (X11; Ubuntu; Linux x86_64; rv:152.0) Gecko/20100101 Firefox/152.0";
    var _0x1bad6c = yield fetchText(_0x44815f, {
      headers: {
        "User-Agent": _0x2fd0cb,
        Accept: "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Accept-Language": "en-US,en;q=0.5",
        Referer: _0x53d57c,
        DNT: "1",
        Cookie: "xla=s4t"
      }
    });
    if (!_0x1bad6c || _0x1bad6c.length < 500) {
      return null;
    }
    return yield extractAllLinks(_0x1bad6c);
  });
}
function processVcloud(_0x2103c8) {
  return __async(this, null, function* () {
    var _0xe77736 = yield fetchText(_0x2103c8, {
      headers: hdrs({
        Referer: abhilinksBase + "/"
      })
    });
    if (!_0xe77736) {
      return null;
    }
    var _0x55d29d = _0xe77736.match(/atob\s*\(\s*atob\s*\(\s*['"]([^'"]+)['"]\s*\)\s*\)/);
    if (!_0x55d29d) {
      return null;
    }
    var _0x43d203;
    var _0x22cb2a;
    try {
      _0x43d203 = atob(_0x55d29d[1]);
      _0x22cb2a = atob(_0x43d203);
    } catch (_0x395319) {
      return null;
    }
    var _0x2597d7 = yield fetchText(_0x22cb2a, {
      headers: hdrs({
        Referer: movieshuntBase + "/",
        Cookie: "xla=s4t"
      })
    });
    if (!_0x2597d7) {
      return null;
    }
    return yield extractAllLinks(_0x2597d7);
  });
}
function extractFSLLinks(_0x325d9b) {
  var _0x208d5b = [];
  var _0x1b3a38 = _0x325d9b.match(/<a[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/gi);
  if (!_0x1b3a38) {
    return _0x208d5b;
  }
  for (var _0x40e07e = 0; _0x40e07e < _0x1b3a38.length; _0x40e07e++) {
    var _0x1ad292 = _0x1b3a38[_0x40e07e];
    var _0x2e9704 = _0x1ad292.match(/href="([^"]+)"/i);
    var _0x6ea2d4 = _0x1ad292.match(/>([\s\S]*?)<\/a>/i);
    if (!_0x2e9704) {
      continue;
    }
    var _0x2f5eb1 = _0x2e9704[1].replace(/&amp;/g, "&");
    var _0x4e905b = _0x6ea2d4 ? _0x6ea2d4[1].replace(/<[^>]+>/g, "").trim() : "";
    if (!_0x2f5eb1 || _0x2f5eb1.indexOf("javascript:") === 0) {
      continue;
    }
    if (/telegram/i.test(_0x4e905b) || /tg\//i.test(_0x2f5eb1)) {
      continue;
    }
    if (/hubcloud\.[a-z]+|gpdl2|hbplay/i.test(_0x2f5eb1)) {
      continue;
    }
    var _0x1ba466 = "";
    var _pd = _0x2f5eb1.match(/pixeldrain\.[a-z]+\/u\/([A-Za-z0-9]+)/i);
    if (_pd) {
      _0x2f5eb1 = "https://pixeldrain.dev/api/file/" + _pd[1] + "?download";
      _0x1ba466 = "Pixeldrain";
    } else if (/cdn\.fsl-buckets\.life/i.test(_0x2f5eb1) || /r2\.cloudflarestorage/i.test(_0x2f5eb1) || /r2\.dev/i.test(_0x2f5eb1)) {
      _0x1ba466 = "FSLv2";
    } else if (/hub\.(latent|whistle)/i.test(_0x2f5eb1)) {
      _0x1ba466 = "FSL";
    } else if (/workers\.dev/i.test(_0x2f5eb1)) {
      _0x1ba466 = "Worker";
    } else {
      continue;
    }
    var _0x41d550 = "";
    var _0x40aab7 = _0x4e905b.match(/(2160|1080|720|480)\s*[pP]/i);
    if (_0x40aab7) {
      _0x41d550 = _0x40aab7[1].toLowerCase() + "p";
    }
    _0x208d5b.push({
      url: _0x2f5eb1,
      type: _0x1ba466,
      quality: _0x41d550,
      rawText: _0x4e905b
    });
  }
  return _0x208d5b;
}
// Post titles name a season ("Season 4") or a range ("Season 1-5"/"S01-S05"); a post
// for another season must not be used for the requested one.
function seasonFitsTitle(title, season) {
  if (!season || isNaN(season)) return true;
  var t = String(title || "");
  var r = t.match(/(?:Season|S)\s*0*(\d{1,2})\s*(?:-|–|to|&)\s*(?:Season|S)?\s*0*(\d{1,2})/i);
  if (r) return season >= parseInt(r[1]) && season <= parseInt(r[2]);
  var one = t.match(/(?:Season\s*|\bS)0*(\d{1,2})\b/i);
  if (one) return parseInt(one[1]) === season;
  return true;
}
function seasonExact(title, season) {
  var one = String(title || "").match(/(?:Season\s*|\bS)0*(\d{1,2})\b/i);
  return one && parseInt(one[1]) === season ? 1 : 0;
}
// Hubcloud pages often carry a stale pixeldrain button whose file is gone; check them in parallel.
function dropDeadPixeldrain(streams) {
  return __async(this, null, function* () {
    var checks = yield Promise.all(streams.map(function (st) {
      var m = String(st.url || "").match(/pixeldrain\.[a-z]+\/api\/file\/([A-Za-z0-9]+)/i);
      if (!m) return Promise.resolve(true);
      return fetchJson("https://pixeldrain.dev/api/file/" + m[1] + "/info", {}).then(function (j) {
        return !!(j && j.success !== false && j.id);
      });
    }));
    return streams.filter(function (_, i) {
      return checks[i];
    });
  });
}
function dedupe(_0x4bf438) {
  var _0x461301 = {};
  return (_0x4bf438 || []).filter(function (_0xf9c09c) {
    if (!_0xf9c09c || !_0xf9c09c.url) {
      return false;
    }
    if (_0x461301[_0xf9c09c.url]) {
      return false;
    }
    _0x461301[_0xf9c09c.url] = true;
    return true;
  });
}
function extractEpisodes(_0x2e4c8d) {
  var _0x5df0a0 = [];
  var _0x399c5c = /-:\s*Episodes?\s*:\s*(\d+)\s*:-/gi;
  var _0x1031cb = [];
  var _0x5dc188;
  while ((_0x5dc188 = _0x399c5c.exec(_0x2e4c8d)) !== null) {
    _0x1031cb.push({
      num: parseInt(_0x5dc188[1]),
      idx: _0x5dc188.index
    });
  }
  if (_0x1031cb.length === 0) {
    var _0x4f1092 = />\s*Episode\s*(\d+)\s*</gi;
    while ((_0x5dc188 = _0x4f1092.exec(_0x2e4c8d)) !== null) {
      _0x1031cb.push({
        num: parseInt(_0x5dc188[1]),
        idx: _0x5dc188.index
      });
    }
  }
  for (var _0x4e001d = 0; _0x4e001d < _0x1031cb.length; _0x4e001d++) {
    var _0x152570 = _0x1031cb[_0x4e001d].idx;
    var _0x4df64b = _0x4e001d + 1 < _0x1031cb.length ? _0x1031cb[_0x4e001d + 1].idx : _0x2e4c8d.length;
    var _0xd81823 = _0x2e4c8d.substring(_0x152570, _0x4df64b);
    var _0x465b63 = [];
    var _0x5051a2 = /href="(https:\/\/hubcloud\.[a-z]+\/(?:drive|video)\/[^"]+)"/gi;
    var _0x2be59c;
    while ((_0x2be59c = _0x5051a2.exec(_0xd81823)) !== null) {
      _0x465b63.push({
        type: "hubcloud",
        url: _0x2be59c[1]
      });
    }
    var _0xfbf45f = /href="((?:https:\/\/href\.li\/\?)?https:\/\/vcloud\.[a-z]+\/[^"]+)"/gi;
    while ((_0x2be59c = _0xfbf45f.exec(_0xd81823)) !== null) {
      var _0x43559a = extractVcloudUrl(_0x2be59c[1]);
      if (_0x43559a) {
        _0x465b63.push({
          type: "vcloud",
          url: _0x43559a
        });
      }
    }
    if (_0x465b63.length) {
      _0x5df0a0.push({
        number: _0x1031cb[_0x4e001d].num,
        links: _0x465b63
      });
    }
  }
  return _0x5df0a0;
}
function extractSeasonLinks(_0x1dcfe6) {
  var _0x270685 = {};
  var _0xfbb9da = /<h4[^>]*>([\s\S]*?)<\/h4>/gi;
  var _0x24646c = [];
  var _0xb06cca;
  while ((_0xb06cca = _0xfbb9da.exec(_0x1dcfe6)) !== null) {
    _0x24646c.push({
      inner: _0xb06cca[1],
      start: _0xb06cca.index,
      end: _0xb06cca.index + _0xb06cca[0].length
    });
  }
  for (var _0x502eff = 0; _0x502eff < _0x24646c.length; _0x502eff++) {
    var _0x1299b2 = _0x24646c[_0x502eff];
    var _0x452671 = _0x1299b2.inner.match(/Season\s+(\d+)/i);
    var _0x213cb1 = _0x1299b2.inner.match(/(\d+p)/i);
    if (!_0x452671 || !_0x213cb1) {
      continue;
    }
    var _0x33c6cc = parseInt(_0x452671[1]);
    var _0x318229 = _0x213cb1[1].toLowerCase();
    var _0x515b3a = _0x24646c[_0x502eff].end;
    var _0x74b9de = _0x502eff + 1 < _0x24646c.length ? _0x24646c[_0x502eff + 1].start : _0x1dcfe6.length;
    var _0x3b2681 = _0x1dcfe6.substring(_0x515b3a, _0x74b9de);
    var _0x331be4 = _0x3b2681.match(/href="(https:\/\/abhilinks\.(?:life|site)\/archives\/\d+)\/?"/i);
    if (_0x331be4) {
      if (!_0x270685[_0x33c6cc]) {
        _0x270685[_0x33c6cc] = {};
      }
      if (!_0x270685[_0x33c6cc][_0x318229]) {
        _0x270685[_0x33c6cc][_0x318229] = _0x331be4[1];
      }
    }
  }
  return _0x270685;
}
function parseLanguage(_0xf8242d) {
  var label = parseLanguageBase(_0xf8242d);
  return /hindi|(^|[^a-z])hin([^a-z]|$)/i.test(String(_0xf8242d || "")) ? label + " (Hindi)" : label;
}
function parseLanguageBase(_0xf8242d) {
  var _0x3212f6 = String(_0xf8242d || "").toLowerCase();
  var _0x3170a9 = ["tamil", "telugu", "bengali", "malayalam", "kannada", "marathi", "punjabi"];
  var _0x39de57 = 0;
  for (var _0x2df865 = 0; _0x2df865 < _0x3170a9.length; _0x2df865++) {
    if (_0x3212f6.indexOf(_0x3170a9[_0x2df865]) !== -1) {
      _0x39de57++;
    }
  }
  if (_0x39de57 >= 1 || _0x3212f6.indexOf("multi") !== -1) {
    return "Multi-Audio";
  }
  if (_0x3212f6.indexOf("dual") !== -1 || _0x3212f6.indexOf("hindi") !== -1 && _0x3212f6.indexOf("english") !== -1) {
    return "Dual-Audio";
  }
  return "Dual-Audio";
}
function buildDropdownMetadata(_0x2540b4, _0x3938c2, _0x3eebc5, _0x39a9a8, _0x492dd4, _0x17f4f6, _0x25a629, _0x58dbe6, _0xef4265) {
  var _0x30c874 = (_0x492dd4 ? _0x2540b4.name : _0x2540b4.title) || "Unknown Title";
  var _0x141c2a = _0x492dd4 ? (_0x2540b4.first_air_date || "").split("-")[0] : (_0x2540b4.release_date || "").split("-")[0];
  var _0x15e228 = _0x141c2a ? " (" + _0x141c2a + ")" : "";
  var _0xb426f5 = (String(_0x58dbe6) + " " + String(_0xef4265)).toLowerCase();
  var _0x3c2e97 = _0x492dd4 ? "🎬 " : "🍿 ";
  var _0x36a88b = _0x3c2e97 + _0x30c874 + _0x15e228;
  if (_0x492dd4 && _0x17f4f6 != null && _0x25a629 != null) {
    _0x36a88b += " | S" + String(_0x17f4f6).padStart(2, "0") + " E" + String(_0x25a629).padStart(2, "0");
  }
  var _0x2db396 = "💎";
  if (_0x3938c2.indexOf("2160") !== -1 || _0x3938c2.indexOf("4k") !== -1) {
    _0x2db396 = "🌟";
  } else if (_0x3938c2.indexOf("1080") !== -1) {
    _0x2db396 = "🔥";
  }
  var _0xe81952 = _0xb426f5.match(/(\d+(?:\.\d+)?\s*(?:gb|mb))/i);
  var _0x7fbdb = _0xe81952 ? _0xe81952[1].toUpperCase() : _0x3eebc5 || "Variable Size";
  var _0xbaf3b1 = _0x2db396 + " " + _0x3938c2 + " | 💾 " + _0x7fbdb;
  var _0x2ab57f = "SDR";
  if (_0xb426f5.indexOf("hdr10+") !== -1) {
    _0x2ab57f = "HDR10+";
  } else if (_0xb426f5.indexOf("hdr10") !== -1) {
    _0x2ab57f = "HDR10";
  } else if (_0xb426f5.indexOf("hdr") !== -1) {
    _0x2ab57f = "HDR";
  }
  var _0x2a4c49 = "";
  if (_0xb426f5.indexOf("10bit") !== -1 || _0xb426f5.indexOf("10-bit") !== -1) {
    _0x2a4c49 = " • 10Bit";
  }
  var _0xf4553e = "🎥 x264";
  if (_0xb426f5.indexOf("hevc") !== -1) {
    _0xf4553e = "⚡ HEVC";
  } else if (_0xb426f5.indexOf("x265") !== -1 || _0xb426f5.indexOf("h265") !== -1) {
    _0xf4553e = "🎥 x265";
  }
  var _0x5b5a90 = _0xef4265.indexOf(".mp4") !== -1 ? "MP4" : "MKV";
  var _0x17a161 = "🌈 " + _0x2ab57f + _0x2a4c49 + " | " + _0xf4553e + " | 📦 " + _0x5b5a90;
  var _0x4798cc = parseLanguage(_0xb426f5);
  var _0x5819bf = [];
  if (_0xb426f5.indexOf("ddp5.1") !== -1 || _0xb426f5.indexOf("ddp 5.1") !== -1) {
    _0x5819bf.push("DDP5.1");
  }
  if (_0xb426f5.indexOf("truehd") !== -1) {
    _0x5819bf.push("TrueHD");
  }
  if (_0xb426f5.indexOf("dd5.1") !== -1 || _0xb426f5.indexOf("5.1") !== -1) {
    if (_0x5819bf.indexOf("DDP5.1") === -1) {
      _0x5819bf.push("DD 5.1");
    }
  }
  if (_0x5819bf.length === 0) {
    _0x5819bf.push("AAC");
  }
  var _0x4f648b = _0x5819bf.join(" • ");
  var _0x19840c = _0xb426f5.indexOf("atmos") !== -1 ? " | 🔊 Atmos" : "";
  var _0x34f959 = "🔈 " + _0x4798cc + " | 🎧 " + _0x4f648b + _0x19840c;
  var _0x4a18c5 = "📥 WEB-DL";
  if (_0xb426f5.indexOf("web-rip") !== -1 || _0xb426f5.indexOf("webrip") !== -1) {
    _0x4a18c5 = "🌐 WEB-RIP";
  } else if (_0xb426f5.indexOf("bluray") !== -1) {
    _0x4a18c5 = "💿 Blu-Ray";
  }
  var _0x491e25 = "🔗 " + (_0x39a9a8 || "FSL") + " | " + _0x4a18c5;
  return _0x36a88b + "\n" + _0xbaf3b1 + "\n" + _0x17a161 + "\n" + _0x34f959 + "\n" + _0x491e25;
}
function getStreams(_0x4eaad3, _0x54ad2f, _0x47391e, _0x3af7cd) {
  return __async(this, null, function* () {
    currentUA = UAS[Math.floor(Math.random() * UAS.length)];
    log("getStreams(" + _0x4eaad3 + ", " + _0x54ad2f + ", " + _0x47391e + ", " + _0x3af7cd + ")");
    var _0x1d261e = _0x54ad2f === "tv" || _0x54ad2f === "series";
    var _0x559f11 = yield getTMDBInfo(_0x4eaad3, _0x54ad2f);
    if (!_0x559f11) {
      log("TMDB fetch failed");
      return [];
    }
    var _0x48efd9 = _0x1d261e ? _0x559f11.name : _0x559f11.title;
    if (!_0x48efd9) {
      log("No title from TMDB");
      return [];
    }
    log("Title: " + _0x48efd9);
    var _0x28eb64 = yield searchSite(_0x48efd9);
    if (!_0x28eb64 || !_0x28eb64.length) {
      log("Search failed");
      return [];
    }
    log("Search results: " + _0x28eb64.length);
    var _0x38c2d1 = matchHits(_0x28eb64, _0x559f11, _0x1d261e);
    if (!_0x38c2d1.length) {
      log("No match found");
      return [];
    }
    if (_0x1d261e && _0x47391e != null) {
      var _sn = parseInt(_0x47391e);
      _0x38c2d1 = _0x38c2d1.filter(function (m) {
        return seasonFitsTitle(m.title, _sn);
      }).sort(function (x, y) {
        return seasonExact(y.title, _sn) - seasonExact(x.title, _sn);
      });
    }
    log("Matches: " + _0x38c2d1.length);
    for (var _0x5a23b5 = 0; _0x5a23b5 < _0x38c2d1.length; _0x5a23b5++) {
      let _0x15d98d = function (_0x11a14c) {
        var _0x8fb4e7 = _0x11a14c.toLowerCase();
        if (_0x8fb4e7.indexOf("2160p") !== -1 || _0x8fb4e7.indexOf("4k") !== -1) {
          return 2160;
        }
        if (_0x8fb4e7.indexOf("1080p") !== -1) {
          return 1080;
        }
        if (_0x8fb4e7.indexOf("720p") !== -1) {
          return 720;
        }
        if (_0x8fb4e7.indexOf("480p") !== -1) {
          return 480;
        }
        return 0;
      };
      var _0xf73bc6 = _0x15d98d;
      var _0x577933 = _0x38c2d1[_0x5a23b5];
      var _0x22a0ab = _0x577933.url;
      if (_0x1d261e && _0x47391e != null && !seasonFitsTitle(_0x577933.title, parseInt(_0x47391e))) {
        log("Skipping (season mismatch): " + _0x577933.title);
        continue;
      }
      log("Trying post: " + _0x22a0ab);
      var _0x1a6162 = yield fetchText(_0x22a0ab, {
        headers: hdrs()
      });
      if (!_0x1a6162) {
        continue;
      }
      var _0x18a46d = [];
      if (_0x1d261e) {
        var _0xc7baca = _0x47391e !== undefined && _0x47391e !== null && _0x47391e !== "undefined" ? parseInt(_0x47391e) : null;
        var _0x17d273 = _0x3af7cd !== undefined && _0x3af7cd !== null && _0x3af7cd !== "undefined" ? parseInt(_0x3af7cd) : null;
        var _0x2240f8 = [];
        if (_0xc7baca) {
          var _0x2a618e = extractSeasonLinks(_0x1a6162);
          if (_0x2a618e[_0xc7baca]) {
            var _0x29427b = Object.keys(_0x2a618e[_0xc7baca]).sort(function (_0xaa4366, _0x109acb) {
              return parseInt(_0x109acb) - parseInt(_0xaa4366);
            });
            _0x29427b.forEach(function (_0x1b2eae) {
              _0x2240f8.push({
                quality: _0x1b2eae,
                url: _0x2a618e[_0xc7baca][_0x1b2eae]
              });
            });
            log("S" + _0xc7baca + " qualities: " + _0x29427b.join(", "));
          }
        }
        if (!_0x2240f8.length) {
          var _0x397b2c = extractAbhilinksUrl(_0x1a6162);
          if (_0x397b2c) {
            _0x2240f8.push({
              quality: "",
              url: _0x397b2c
            });
          }
        }
        if (!_0x2240f8.length) {
          log("No abhilinks URLs, trying next match");
          continue;
        }
        var _0x2f8b07 = [];
        for (var _0xe8c940 = 0; _0xe8c940 < _0x2240f8.length; _0xe8c940++) {
          var _0x508206 = _0x2240f8[_0xe8c940];
          log("Fetching " + (_0x508206.quality || "default") + ": " + _0x508206.url);
          var _0x119a5f = yield fetchText(_0x508206.url, {
            headers: hdrs()
          });
          if (!_0x119a5f) {
            log("  fetch failed");
            continue;
          }
          var _0x3c8677 = extractEpisodes(_0x119a5f);
          if (!_0x3c8677.length) {
            log("  no episodes");
            continue;
          }
          var _0x1aecaf = _0x3c8677;
          if (_0x17d273) {
            _0x1aecaf = _0x3c8677.filter(function (_0x70348b) {
              return _0x70348b.number === _0x17d273;
            });
            if (!_0x1aecaf.length) {
              log("  episode " + _0x17d273 + " not found");
              continue;
            }
          }
          for (var _0x468cdf = 0; _0x468cdf < _0x1aecaf.length; _0x468cdf++) {
            var _0xbf76d9 = _0x1aecaf[_0x468cdf];
            for (var _0x493863 = 0; _0x493863 < _0xbf76d9.links.length; _0x493863++) {
              var _0x51e685 = _0xbf76d9.links[_0x493863];
              _0x2f8b07.push(function (_0x109088, _0x4274d7, _0x2636b4) {
                return function () {
                  return __async(this, null, function* () {
                    var _0x3e6ce7 = null;
                    if (_0x4274d7.type === "hubcloud") {
                      _0x3e6ce7 = yield processHubcloud(_0x4274d7.url);
                    } else if (_0x4274d7.type === "vcloud") {
                      _0x3e6ce7 = yield processVcloud(_0x4274d7.url);
                    }
                    if (_0x3e6ce7) {
                      _0x3e6ce7.forEach(function (_0x4bfed7) {
                        _0x4bfed7.episode = _0x109088;
                        _0x4bfed7.quality = _0x4bfed7.quality || _0x2636b4;
                      });
                    }
                    return _0x3e6ce7;
                  });
                };
              }(_0xbf76d9.number, _0x51e685, _0x508206.quality));
            }
          }
        }
        if (!_0x2f8b07.length) {
          log("No hubcloud/vcloud tasks");
          continue;
        }
        log("Processing " + _0x2f8b07.length + " hubcloud/vcloud links...");
        var _0x2ad642 = yield Promise.all(_0x2f8b07.map(function (_0x17c2e4) {
          return _0x17c2e4();
        }));
        for (var _0x38c39d = 0; _0x38c39d < _0x2ad642.length; _0x38c39d++) {
          if (!_0x2ad642[_0x38c39d]) {
            continue;
          }
          for (var _0x2f1a14 = 0; _0x2f1a14 < _0x2ad642[_0x38c39d].length; _0x2f1a14++) {
            var _0x1be39f = _0x2ad642[_0x38c39d][_0x2f1a14];
            var _0x47b640 = (_0x1be39f.quality || "").toLowerCase();
            if (_0x47b640 === "480p" || _0x47b640 === "hd") {
              continue;
            }
            var _0x59b4d2 = _0x47b640 || "1080p";
            var _0x28ea33 = (_0x1be39f.rawText || "") + " " + _0x1be39f.url;
            var _0x4c389f = parseLanguage(_0x28ea33);
            var _0x8ec37b = buildDropdownMetadata(_0x559f11, _0x59b4d2, "", _0x1be39f.type, true, _0xc7baca, _0x1be39f.episode, _0x28ea33, _0x1be39f.url);
            _0x18a46d.push({
              name: PROVIDER_NAME + " | " + _0x59b4d2 + " | " + _0x4c389f,
              title: _0x8ec37b,
              size: _0x8ec37b,
              description: _0x8ec37b,
              url: _0x1be39f.url,
              quality: "",
              language: "",
              headers: {
                Referer: movieshuntBase + "/",
                "User-Agent": currentUA
              }
            });
          }
        }
      } else {
        var _0xdafffd = extractAbhilinksUrl(_0x1a6162);
        if (!_0xdafffd) {
          log("No abhilinks URL, trying next match");
          continue;
        }
        log("Abhilinks: " + _0xdafffd);
        var _0x119a5f = yield fetchText(_0xdafffd, {
          headers: hdrs()
        });
        if (!_0x119a5f) {
          log("Abhilinks fetch failed");
          continue;
        }
        var _0x1ef9b7 = extractQualityOptions(_0x119a5f);
        if (!_0x1ef9b7.length) {
          log("No quality options found");
          continue;
        }
        log("Quality options: " + _0x1ef9b7.length);
        var _0x509d32 = [];
        for (var _0x253041 = 0; _0x253041 < _0x1ef9b7.length; _0x253041++) {
          var _0x52c1cf = _0x1ef9b7[_0x253041];
          _0x509d32.push(function (_0x4ee6a2) {
            return function () {
              return __async(this, null, function* () {
                if (_0x4ee6a2.type === "hubcloud") {
                  return yield processHubcloud(_0x4ee6a2.url);
                } else if (_0x4ee6a2.type === "vcloud") {
                  var _0x1dda2b = extractVcloudUrl(_0x4ee6a2.url);
                  if (!_0x1dda2b) {
                    return null;
                  }
                  return yield processVcloud(_0x1dda2b);
                }
                return null;
              });
            };
          }(_0x52c1cf));
        }
        var _0x49b302 = yield Promise.all(_0x509d32.map(function (_0x5369f0) {
          return _0x5369f0();
        }));
        for (var _0x1af6e8 = 0; _0x1af6e8 < _0x49b302.length; _0x1af6e8++) {
          if (!_0x49b302[_0x1af6e8]) {
            continue;
          }
          var _0x3d2802 = _0x1ef9b7[_0x1af6e8];
          for (var _0x1a2da9 = 0; _0x1a2da9 < _0x49b302[_0x1af6e8].length; _0x1a2da9++) {
            var _0x1d7dd6 = _0x49b302[_0x1af6e8][_0x1a2da9];
            var _0x50492a = (_0x1d7dd6.quality || _0x3d2802.quality || "").toLowerCase();
            if (_0x50492a === "480p" || _0x50492a === "hd") {
              continue;
            }
            var _0x59b4d2 = _0x50492a || "1080p";
            var _0x4eed6b = _0x3d2802.size || "";
            var _0x28ea33 = (_0x1d7dd6.rawText || "") + " " + _0x1d7dd6.url + " " + _0x4eed6b;
            var _0x4c389f = parseLanguage(_0x28ea33);
            var _0x8ec37b = buildDropdownMetadata(_0x559f11, _0x59b4d2, _0x4eed6b, _0x1d7dd6.type, false, null, null, _0x28ea33, _0x1d7dd6.url);
            _0x18a46d.push({
              name: "🏹 " + PROVIDER_NAME + " | " + _0x59b4d2 + " | " + _0x4c389f,
              title: _0x8ec37b,
              size: _0x8ec37b,
              description: _0x8ec37b,
              url: _0x1d7dd6.url,
              quality: "",
              language: "",
              headers: {
                Referer: movieshuntBase + "/",
                "User-Agent": currentUA
              }
            });
          }
        }
      }
      _0x18a46d = yield dropDeadPixeldrain(dedupe(_0x18a46d));
      _0x18a46d.sort(function (_0x4c9389, _0x8a7a04) {
        return _0x15d98d(_0x8a7a04.name) - _0x15d98d(_0x4c9389.name);
      });
      if (_0x18a46d.length > 0) {
        log("Returning " + _0x18a46d.length + " streams from " + _0x22a0ab);
        return _0x18a46d;
      }
      log("No streams from this post, trying next match");
    }
    log("No streams from any match");
    return [];
  });
}
if (typeof module !== "undefined" && module.exports) {
  module.exports = {
    getStreams: getStreams
  };
} else {
  global.getStreams = getStreams;
}
// --- Morrow: Hindi audio label (shared snippet, keep identical across providers) ---
// Puts "(Hindi)" at the front of every stream whose name/title/language says it carries
// Hindi audio, so viewers can spot Hindi links without trying each one.
(function () {
  var HINDI_RE = /\bhindi\b|\bhin\b|\[\s*hi\s*\]|\(\s*hi\s*\)|🇮🇳|हिन्दी|हिंदी/i;
  function isHindi(stream) {
    if (!stream || typeof stream !== "object") return false;
    var lang = String(stream.language || "").toLowerCase();
    if (lang === "hi" || lang === "hin" || lang.indexOf("hindi") !== -1) return true;
    return HINDI_RE.test(String(stream.name || "") + " " + String(stream.title || "") + " " + String(stream.description || ""));
  }
  function tag(list) {
    if (!Array.isArray(list)) return list;
    list.forEach(function (stream) {
      if (!isHindi(stream)) return;
      var name = String(stream.name || "");
      if (/^[​‌‍﻿]*\(Hindi\)/.test(name)) return;
      // Keep any leading zero-width sort tag in front.
      stream.name = name.replace(/^([​‌‍﻿]*)/, "$1(Hindi) ");
      if (!stream.language) stream.language = "hi";
    });
    return list;
  }
  function wrap(fn) {
    if (typeof fn !== "function" || fn.__morrowHindi) return fn;
    var wrapped = function () {
      return Promise.resolve(fn.apply(this, arguments)).then(tag);
    };
    wrapped.__morrowHindi = true;
    return wrapped;
  }
  if (typeof module !== "undefined" && module.exports && typeof module.exports.getStreams === "function") {
    module.exports.getStreams = wrap(module.exports.getStreams);
  }
  var g = typeof globalThis !== "undefined" ? globalThis : typeof global !== "undefined" ? global : null;
  if (g && typeof g.getStreams === "function") g.getStreams = wrap(g.getStreams);
})();
