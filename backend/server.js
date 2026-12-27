// Nearli local server. Run with Node.js 18 or later: node server.js
const http = require("node:http");
const fs = require("node:fs");
const path = require("node:path");
const crypto = require("node:crypto");

const root = __dirname;
const dataFile = process.env.NEARLI_DATA_FILE || path.join(root, "nearli-data.json");
fs.mkdirSync(path.dirname(dataFile), {recursive:true});
const categories = new Set(["markets", "pharmacies", "food", "florists", "services"]);
const now = () => Date.now() / 1000;
const data = fs.existsSync(dataFile) ? JSON.parse(fs.readFileSync(dataFile, "utf8")) : {
  owners: [], sessions: [], places: []
};
function save() {
  const tmp = `${dataFile}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(data, null, 2));
  fs.renameSync(tmp, dataFile);
}
function publicPlace(p) {
  if (!p) return null;
  const {ownerId, demoAge, ...result} = p;
  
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
  return `nearli_session=${token}; Path=/; HttpOnly; SameSite=Lax; Max-Age=1209600`;
}
function digest(password, salt) { return crypto.pbkdf2Sync(password, salt, 240000, 32, "sha256").toString("hex"); }
function validHours(h) {
  const time = /^(?:[01]\d|2[0-3]):[0-5]\d$/;
  return Array.isArray(h) && h.length === 7 && h.every(d => d && typeof d.closed === "boolean" && time.test(d.open) && time.test(d.close));
}
function handlePost(req, res, route, body) {
  if (!body || typeof body !== "object" || Array.isArray(body)) return reply(res, 400, {error:"Invalid request."});
  if (route === "/api/register" || route === "/api/login") {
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
        !['open','closed'].includes(body.status) || !validHours(body.hours))
      return reply(res, 400, {error:"Check the shop details and weekly hours."});
    const values = {name, address, lat, lng, category:body.category, hours:body.hours, status:body.status, confirmed:now(), demo:false};
    if (shop) Object.assign(shop, values);
    else data.places.push({id:Math.max(0, ...data.places.map(p => p.id))+1, ownerId:owner.id, ...values});
    save(); return reply(res, 200, {ok:true});
  }
  return reply(res, 404, {error:"Not found."});
}
const server = http.createServer((req, res) => {
  const url = new URL(req.url, "http://localhost"), route = url.pathname;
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
    let raw = "", size = 0;
    req.on("data", chunk => { size += chunk.length; if (size <= 32000) raw += chunk.toString(); });
    req.on("end", () => {
      if (size > 32000) return reply(res, 400, {error:"Request too large."});
      try { handlePost(req, res, route, JSON.parse(raw)); }
      catch { if (!res.headersSent) reply(res, 400, {error:"Could not save your changes."}); }
    });
    return;
  }
  reply(res, 404, {error:"Not found."});
});
const args = process.argv.slice(2);
const port = args.includes("--port") ? Number(args[args.indexOf("--port")+1]) : Number(process.env.PORT || 8765);
const host = args.includes("--host") ? args[args.indexOf("--host")+1] : (process.env.HOST || (process.env.PORT ? "0.0.0.0" : "127.0.0.1"));
server.listen(port, host, () => console.log(`Nearli is running at http://${host}:${port}`));
