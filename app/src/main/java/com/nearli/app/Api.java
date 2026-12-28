package com.nearli.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class Api {
    interface Callback { void done(JSONObject result, String error); }
    private final SharedPreferences prefs;
    private final String defaultBase;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    Api(Context context) {
        prefs=context.getSharedPreferences("nearli",Context.MODE_PRIVATE);
        defaultBase=context.getString(R.string.nearli_server_url);
    }
    String base(){return prefs.getString("server",defaultBase);}
    boolean configured(){return !base().isEmpty();}
    void setBase(String base) { prefs.edit().putString("server",base.replaceAll("/+$", "")).remove("cookie").apply(); }
    boolean signedIn() { return !prefs.getString("cookie", "").isEmpty(); }
    void close(){worker.shutdownNow();}
    void request(String route, JSONObject body, Callback callback) {
        String base = base(), cookie = prefs.getString("cookie", "");
        if(base.isEmpty()){
            main.post(()->callback.done(null,"Cannot reach the Nearli server. Check the connection settings."));return;
        }
        worker.execute(() -> {
            JSONObject result = null; String error = null;
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection)new URL(base + "/api/" + route).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(7000); c.setReadTimeout(10000);
                if (!cookie.isEmpty()) c.setRequestProperty("Cookie", cookie);
                if (body != null) {
                    c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json");
                    try (OutputStream out = c.getOutputStream()) { out.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                }
                int code = c.getResponseCode();
                String set = c.getHeaderField("Set-Cookie");
                if (set != null) prefs.edit().putString("cookie",set.split(";",2)[0].endsWith("=") ? "" : set.split(";",2)[0]).apply();
                try (InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream()) {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream(); byte[] buf = new byte[4096]; int n;
                    if (in != null) while ((n=in.read(buf))!=-1) {
                        if(bytes.size()+n>2*1024*1024)throw new java.io.IOException("Response too large");
                        bytes.write(buf,0,n);
                    }
                    result = new JSONObject(bytes.toString("UTF-8"));
                }
                if (code >= 400) error = result.optString("error", "Request failed.");
            } catch (Exception e) { error = "Cannot reach the Nearli server. Check the connection settings."; }
            finally { if (c != null) c.disconnect(); }
            JSONObject r = result; String err = error;
            main.post(() -> callback.done(r, err));
        });
    }
}
