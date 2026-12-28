const test = require("node:test");
const assert = require("node:assert/strict");
const {spawn} = require("node:child_process");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");

test("shared shop, reviews, reports and photo validation", async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "nearli-test-"));
  const token = "test-admin-token-".repeat(3);
  const child = spawn(process.execPath, [path.join(__dirname, "server.js")], {
    env:{...process.env, PORT:"0", HOST:"127.0.0.1", NEARLI_DATA_FILE:path.join(dir,"data.json"), NEARLI_ADMIN_TOKEN:token},
    stdio:["ignore","pipe","pipe"]
  });
  try {
    const base = await new Promise((resolve,reject) => {
      let output = "";
      child.stdout.on("data", chunk => {
        output += chunk; const m = output.match(/http:\/\/127\.0\.0\.1:(\d+)/);
        if (m) resolve(m[0]);
      });
      child.once("exit", code => reject(new Error("Server exited "+code)));
      child.once("error", reject);
    });
    async function call(route, body, cookie, auth) {
      const headers = {};
      if (body !== undefined) headers["Content-Type"] = "application/json";
      if (cookie) headers.Cookie = cookie;
      if (auth) headers.Authorization = "Bearer "+auth;
      const r = await fetch(base+"/api/"+route, {method:body === undefined ? "GET" : "POST",
        headers, body:body === undefined ? undefined : JSON.stringify(body)});
      return {status:r.status, data:await r.json(), cookie:r.headers.get("set-cookie")?.split(";")[0]};
    }
    const account = await call("register",{email:"owner@example.com",password:"long-password"});
    assert.equal(account.status,200); assert.ok(account.cookie);
    const hours = Array.from({length:7},()=>({closed:false,open:"08:00",close:"23:00"}));
    const shop = {name:"Test pharmacy",category:"pharmacies",lat:33.51,lng:36.29,address:"Test street",
      status:"open",hours,zone:"Asia/Damascus",exceptions:[{date:"2027-01-01",closed:true,open:"08:00",close:"23:00"}]};
    assert.equal((await call("shop",shop)).status,401);
    assert.equal((await call("shop",{...shop,exceptions:[{...shop.exceptions[0],date:"2027-02-31"}]},account.cookie)).status,400);
    assert.equal((await call("shop",shop,account.cookie)).status,200);
    const places = await call("places?lat=33.51&lng=36.29");
    assert.equal(places.data.places.length,1);
    const key = "shop:"+places.data.places[0].id;
    assert.equal(places.data.places[0].exceptions[0].date,"2027-01-01");
    assert.equal((await call("status",{status:"closed"},account.cookie)).status,200);
    assert.equal((await call("shop-photo",{jpeg:"not-an-image"},account.cookie)).status,400);
    const jpeg = "/9j/4AAQSkZJRgABAgAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0aHBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/2wBDAQkJCQwLDBgNDRgyIRwhMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjIyMjL/wAARCAACAAIDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwD5/ooooA//2Q==";
    assert.equal((await call("shop-photo",{jpeg},account.cookie)).status,200);
    assert.equal((await call("community?key="+key)).data.jpeg,jpeg);
    const other = await call("register",{email:"other@example.com",password:"long-password"});
    assert.equal((await call("shop-photo",{remove:true},other.cookie)).status,404);
    assert.equal((await call("review",{key,rating:5,text:"Helpful"})).status,200);
    assert.equal((await call("review",{key,rating:9,text:"Invalid"})).status,400);
    assert.equal((await call("report",{key,reason:"hours",text:"Hours changed"})).status,200);
    const community = await call("community?key="+key);
    assert.equal(community.data.count,1); assert.equal(community.data.average,5);
    const reports = await call("owner-reports",undefined,account.cookie);
    assert.equal(reports.data.reports.length,1);
    assert.equal((await call("resolve-report",{id:reports.data.reports[0].id},account.cookie)).status,200);
    assert.equal((await call("admin/reviews")).status,401);
    const moderation = await call("admin/reviews",undefined,undefined,token);
    assert.equal((await call("admin/remove-review",{id:moderation.data.reviews[0].id},undefined,token)).status,200);
    assert.equal((await call("community?key="+key)).data.count,0);
    assert.equal((await call("review",{key:"osm:node:123",rating:4,text:"Good"})).status,200);
  } finally {
    child.kill();
    if (path.dirname(dir) === os.tmpdir() && path.basename(dir).startsWith("nearli-test-"))
      fs.rmSync(dir,{recursive:true,force:true});
  }
});
