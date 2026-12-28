// Nearli local server. Run with Node.js 18 or later: node server.js
const http = require("node:http");
const fs = require("node:fs");
const path = require("node:path");
const crypto = require("node:crypto");

const root = __dirname;
const dataFile = process.env.NEARLI_DATA_FILE || path.join(root, "nearli-data.json");
fs.mkdirSync(path.dirname(dataFile), {recursive:true});
const categories = new Set(["markets", "pharmacies", "food", "florists", "services", "hospitals", "atms", "fuel", "malls", "shops"]);
const now = () => Date.now() / 1000;
const data = fs.existsSync(dataFile) ? JSON.parse(fs.readFileSync(dataFile, "utf8")) : {
  owners: [], sessions: [], places: []
};
data.reviews ||= []; data.reports ||= []; data.photos ||= {};
const attempts = new Map();
function limited(req, bucket, max = 8) {
  const key = bucket + ":" + (req.socket.remoteAddress || "unknown");
  const t = now(), previous = attempts.get(key);
  const entry = previous && t - previous.start < 600 ? previous : {start:t, count:0};
  entry.count++; attempts.set(key, entry);
  if (attempts.size > 10000) for (const [k,v] of attempts) if (t-v.start >= 600) attempts.delete(k);
  return entry.count > max;
}
function validKey(key) {
  return typeof key === "string" && (/^osm:(node|way|relation):[1-9]\d{0,17}$/.test(key) ||
    (/^shop:[1-9]\d{0,14}$/.test(key) && data.places.some(p => !p.demo && p.id === Number(key.slice(5)))));
}
function admin(req) {
  const secret = process.env.NEARLI_ADMIN_TOKEN || "";
  const supplied = (req.headers.authorization || "").replace(/^Bearer /, "");
  const a = Buffer.from(secret), b = Buffer.from(supplied);
  return a.length >= 32 && a.length === b.length && crypto.timingSafeEqual(a,b);
}
function save() {
  const tmp = `${dataFile}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(data, null, 2));
  fs.renameSync(tmp, dataFile);
}
function publicPlace(p) {
  if (!p) return null;
  const {ownerId, demoAge, ...result} = p;
  result.hasPhoto = !!data.photos["shop:" + p.id];
  return result;
}
function reply(res, code, payload, cookie) {
  const headers = {"Content-Type":"application/json; charset=utf-8", "Cache-Control":"no-store"};
  if (cookie) headers["Set-Cookie"] = cookie;
  res.writeHead(code, headers); res.end(JSON.stringify(payload));
}
function cookieToken(req) {
  return (req.headers.cookie || "").split(";").map(s => s.trim()).find(s => s.startsWith("nearli_session="))?.slice(15) || "";
}
function currentOwner(req) {
  const s = data.sessions.find(s => s.token === cookieToken(req) && s.expires > now());
  return s && data.owners.find(o => o.id === s.ownerId);
}
function makeSession(ownerId) {
  const token = crypto.randomBytes(32).toString("hex");
  data.sessions = data.sessions.filter(s => s.expires > now());
  data.sessions.push({token, ownerId, expires:now()+1209600});
  return `nearli_session=${token}; Path=/; HttpOnly; SameSite=Lax; Max-Age=1209600${process.env.NEARLI_SECURE_COOKIES === "1" ? "; Secure" : ""}`;
}
function digest(password, salt) { return crypto.pbkdf2Sync(password, salt, 240000, 32, "sha256").toString("hex"); }
function validHours(h) {
  const time = /^(?:[01]\d|2[0-3]):[0-5]\d$/;
  return Array.isArray(h) && h.length === 7 && h.every(d => d && typeof d.closed === "boolean" && time.test(d.open) && time.test(d.close));
}
function validExceptions(h) {
  return Array.isArray(h) && h.length <= 60 && new Set(h.map(x => x.date)).size === h.length &&
    h.every(x => x && /^\d{4}-\d{2}-\d{2}$/.test(x.date) &&
      !Number.isNaN(Date.parse(x.date)) && new Date(x.date).toISOString().slice(0,10) === x.date &&
      validHours(Array(7).fill(x)));
}
function validZone(zone) {
  try { return typeof zone === "string" && zone.length <= 80 &&
    !!new Intl.DateTimeFormat("en", {timeZone:zone}).format(); } catch { return false; }
}
function validJpeg(bytes) {
  if (bytes.length < 12 || bytes[0] !== 255 || bytes[1] !== 216 ||
      bytes[bytes.length-2] !== 255 || bytes[bytes.length-1] !== 217) return false;
  let at = 2, dimensions = false;
  while (at+4 <= bytes.length) {
    if (bytes[at++] !== 255) return false;
    while (at < bytes.length && bytes[at] === 255) at++;
    const marker = bytes[at++];
    if (marker === 0xda) return dimensions;
    if (marker === 0xd8 || marker === 0xd9 || marker === 0 || (marker >= 0xd0 && marker <= 0xd7)) return false;
    if (at+2 > bytes.length) return false;
    const length = bytes.readUInt16BE(at);
    if (length < 2 || at+length > bytes.length) return false;
    if ([0xc0,0xc1,0xc2].includes(marker)) {
      if (length < 8) return false;
      const height = bytes.readUInt16BE(at+3), width = bytes.readUInt16BE(at+5);
      if (!width || !height || width > 4096 || height > 4096) return false;
      dimensions = true;
    }
    at += length;
  }
  return false;
}
function handlePost(req, res, route, body) {
  if (!body || typeof body !== "object" || Array.isArray(body)) return reply(res, 400, {error:"Invalid request."});
  if (route === "/api/admin/resolve-report") {
    if (!admin(req)) return reply(res, 401, {error:"Unauthorized."});
    const report = data.reports.find(r => r.id === body.id);
    if (!report) return reply(res, 404, {error:"Report not found."});
    report.resolved = true; save(); return reply(res, 200, {ok:true});
  }
  if (route === "/api/admin/remove-review") {
    if (!admin(req)) return reply(res, 401, {error:"Unauthorized."});
    const index = data.reviews.findIndex(r => r.id === body.id);
    if (index < 0) return reply(res, 404, {error:"Review not found."});
    data.reviews.splice(index, 1); save(); return reply(res, 200, {ok:true});
  }
  if (route === "/api/review" || route === "/api/report") {
    if (limited(req, route)) return reply(res, 429, {error:"Please try again later."});
    const key = body.key, text = String(body.text || "").trim();
    if (!validKey(key) || !text || text.length > 500) return reply(res, 400, {error:"Check your submission."});
    if (route === "/api/review") {
      if (!Number.isInteger(body.rating) || body.rating < 1 || body.rating > 5)
        return reply(res, 400, {error:"Choose a rating from 1 to 5."});
      data.reviews.push({id:crypto.randomUUID(), key, text, rating:body.rating, created:now()});
    } else {
      if (!["closed","open","hours","address","other"].includes(body.reason))
        return reply(res, 400, {error:"Choose a report reason."});
      data.reports.push({id:crypto.randomUUID(), key, text, reason:body.reason, created:now(), resolved:false});
    }
    save(); return reply(res, 200, {ok:true});
  }
  if (route === "/api/register" || route === "/api/login") {
    if (limited(req, "auth", 30)) return reply(res, 429, {error:"Please try again later."});
    const email = String(body.email || "").trim().toLowerCase(), password = String(body.password || "");
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || email.length > 254 || password.length < 8 || password.length > 128)
      return reply(res, 400, {error:"Enter a valid email and a password of 8–128 characters."});
    let owner = data.owners.find(o => o.email === email);
    if (route === "/api/register") {
      if (owner) return reply(res, 409, {error:"An account with this email already exists."});
      const salt = crypto.randomBytes(16).toString("hex");
      owner = {id:Math.max(0, ...data.owners.map(o => o.id))+1, email, salt, digest:digest(password, salt)};
      data.owners.push(owner);
    } else if (!owner || digest(password, owner.salt) !== owner.digest) {
      return reply(res, 401, {error:"Email or password is incorrect."});
    }
    const cookie = makeSession(owner.id); save(); return reply(res, 200, {ok:true}, cookie);
  }
  if (route === "/api/logout") {
    data.sessions = data.sessions.filter(s => s.token !== cookieToken(req)); save();
    return reply(res, 200, {ok:true}, "nearli_session=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0");
  }
  const owner = currentOwner(req);
  if (!owner) return reply(res, 401, {error:"Please sign in as a shop owner."});
  const shop = data.places.find(p => p.ownerId === owner.id);
  if (route === "/api/resolve-report") {
    const report = data.reports.find(r => r.id === body.id && shop && r.key === "shop:"+shop.id);
    if (!report) return reply(res, 404, {error:"Report not found."});
    report.resolved = true; save(); return reply(res, 200, {ok:true});
  }
  if (route === "/api/shop-photo") {
    if (!shop) return reply(res, 404, {error:"Add your shop first."});
    const key = "shop:" + shop.id;
    if (body.remove === true) { delete data.photos[key]; save(); return reply(res, 200, {ok:true}); }
    const encoded = String(body.jpeg || "");
    if (encoded.length > 600000 || !/^[A-Za-z0-9+/]+={0,2}$/.test(encoded))
      return reply(res, 400, {error:"Invalid photo."});
    const bytes = Buffer.from(encoded, "base64");
    if (!validJpeg(bytes))
      return reply(res, 400, {error:"Invalid JPEG photo."});
    data.photos[key] = encoded; save(); return reply(res, 200, {ok:true});
  }
  if (route === "/api/status") {
    if (!['open','closed'].includes(body.status)) return reply(res, 400, {error:"Choose open or closed."});
    if (!shop) return reply(res, 404, {error:"Add your shop first."});
    shop.status = body.status; shop.confirmed = now(); save(); return reply(res, 200, {ok:true});
  }
  if (route === "/api/shop") {
    const name = String(body.name || "").trim(), address = String(body.address || "").trim();
    const lat = Number(body.lat), lng = Number(body.lng);
    if (!name || name.length > 80 || address.length > 160 || body.lat == null || body.lng == null || !categories.has(body.category) ||
        !Number.isFinite(lat) || lat < -85 || lat > 85 || !Number.isFinite(lng) || lng < -180 || lng > 180 ||
        !['open','closed'].includes(body.status) || !validHours(body.hours) ||
        (body.exceptions !== undefined && !validExceptions(body.exceptions)) ||
        (body.zone !== undefined && !validZone(body.zone)))
      return reply(res, 400, {error:"Check the shop details and weekly hours."});
    const values = {name, address, lat, lng, category:body.category, hours:body.hours,
      exceptions:body.exceptions || [], zone:body.zone || "Asia/Damascus", status:body.status, confirmed:now(), demo:false};
    if (shop) Object.assign(shop, values);
    else data.places.push({id:Math.max(0, ...data.places.map(p => p.id))+1, ownerId:owner.id, ...values});
    save(); return reply(res, 200, {ok:true});
  }
  return reply(res, 404, {error:"Not found."});
}
const server = http.createServer((req, res) => {
  const url = new URL(req.url, "http://localhost"), route = url.pathname;
  if (req.method === "GET" && route === "/api/admin/reports") {
    if (!admin(req)) return reply(res, 401, {error:"Unauthorized."});
    return reply(res, 200, {reports:data.reports.filter(r => !r.resolved).slice(-200).reverse()});
  }
  if (req.method === "GET" && route === "/api/admin/reviews") {
    if (!admin(req)) return reply(res, 401, {error:"Unauthorized."});
    return reply(res, 200, {reviews:data.reviews.slice(-200).reverse()});
  }
  if (req.method === "GET" && route === "/api/community") {
    const key = url.searchParams.get("key");
    if (!validKey(key)) return reply(res, 400, {error:"Invalid place."});
    const reviews = data.reviews.filter(r => r.key === key).slice(-50).reverse();
    const all = data.reviews.filter(r => r.key === key);
    return reply(res, 200, {reviews, count:all.length,
      average:all.length ? all.reduce((s,r) => s+r.rating,0)/all.length : 0,
      jpeg:data.photos[key] || ""});
  }
  if (req.method === "GET" && route === "/api/owner-reports") {
    const owner = currentOwner(req), shop = owner && data.places.find(p => p.ownerId === owner.id);
    if (!owner) return reply(res, 401, {error:"Please sign in as a shop owner."});
    return reply(res, 200, {reports:shop ? data.reports.filter(r => r.key === "shop:"+shop.id && !r.resolved).slice(-50).reverse() : []});
  }
  if (req.method === "GET" && route === "/api/places") {
    let places = data.places.filter(p => !p.demo);
    if (url.searchParams.has("lat") && url.searchParams.has("lng")) {
      const lat = Number(url.searchParams.get("lat")), lng = Number(url.searchParams.get("lng"));
      if (!Number.isFinite(lat) || Math.abs(lat) > 85 || !Number.isFinite(lng) || Math.abs(lng) > 180)
        return reply(res, 400, {error:"Invalid request."});
      const rad = Math.PI / 180;
      places = places.filter(p => {
        const a = Math.sin((p.lat-lat)*rad/2)**2 +
          Math.cos(lat*rad)*Math.cos(p.lat*rad)*Math.sin((p.lng-lng)*rad/2)**2;
        return 12742*Math.asin(Math.sqrt(Math.min(1,Math.max(0,a)))) <= 20;
      });
    }
    return reply(res, 200, {places:places.map(publicPlace)});
  }
  if (req.method === "GET" && route === "/api/me") {
    const owner = currentOwner(req), shop = owner && data.places.find(p => p.ownerId === owner.id);
    return reply(res, 200, {owner:owner ? {email:owner.email} : null, shop:publicPlace(shop)});
  }
  if (req.method === "POST" && route.startsWith("/api/")) {
    if (!(req.headers["content-type"] || "").startsWith("application/json")) return reply(res, 400, {error:"Invalid request."});
    const limit = route === "/api/shop-photo" ? 610000 : 32000;
    const chunks = []; let size = 0;
    req.on("data", chunk => { size += chunk.length; if (size <= limit) chunks.push(chunk); });
    req.on("end", () => {
      if (size > limit) return reply(res, 400, {error:"Request too large."});
      try { handlePost(req, res, route, JSON.parse(Buffer.concat(chunks).toString("utf8"))); }
      catch { if (!res.headersSent) reply(res, 400, {error:"Could not save your changes."}); }
    });
    return;
  }
  reply(res, 404, {error:"Not found."});
});
const args = process.argv.slice(2);
const port = args.includes("--port") ? Number(args[args.indexOf("--port")+1]) : Number(process.env.PORT || 8765);
const host = args.includes("--host") ? args[args.indexOf("--host")+1] : (process.env.HOST || (process.env.PORT ? "0.0.0.0" : "127.0.0.1"));
server.listen(port, host, () => console.log(`Nearli is running at http://${host}:${server.address().port}`));
