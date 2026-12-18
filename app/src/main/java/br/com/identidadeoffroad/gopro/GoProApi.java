package br.com.identidadeoffroad.gopro;

import android.net.Network;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** Comandos por Wi-Fi da HERO5 à HERO7 (gpControl). Só chamar fora da thread da tela. */
final class GoProApi {
    static final String IP = "10.5.5.9";
    private final Network net;
    JSONObject schema;

    GoProApi(Network n) { net = n; }

    String get(String path) throws IOException {
        HttpURLConnection c = (HttpURLConnection) net.openConnection(new URL("http://" + IP + path));
        c.setConnectTimeout(3000);
        c.setReadTimeout(5000);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode() + " em " + path);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            }
            return o.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    JSONObject status() throws Exception { return new JSONObject(get("/gp/gpControl/status")); }
    void command(String c) throws IOException { get("/gp/gpControl/command/" + c); }
    void setting(int id, int v) throws IOException { get("/gp/gpControl/setting/" + id + "/" + v); }
    void stream(String what) throws IOException { get("/gp/gpControl/execute?p1=gpStream&a1=proto_v2&c1=" + what); }
    void loadSchema() throws Exception { schema = new JSONObject(get("/gp/gpControl")); }

    static final class Mode {
        final int mode, sub; final String name;
        Mode(int m, int s, String n) { mode = m; sub = s; name = n; }
    }

    /** Modos informados pela câmera; se ela não informar, usa uma lista básica. */
    List<Mode> modes() {
        List<Mode> r = new ArrayList<>();
        JSONArray ms = schema == null ? null : schema.optJSONArray("modes");
        for (int i = 0; ms != null && i < ms.length(); i++) {
            JSONObject m = ms.optJSONObject(i);
            int v = m.optInt("value", 99);
            if (v > 2) continue;
            JSONArray ss = m.optJSONArray("settings");
            for (int j = 0; ss != null && j < ss.length(); j++) {
                JSONObject s = ss.optJSONObject(j);
                if (!"current_sub_mode".equals(s.optString("path_segment"))) continue;
                JSONArray os = s.optJSONArray("options");
                for (int k = 0; os != null && k < os.length(); k++)
                    r.add(new Mode(v, os.optJSONObject(k).optInt("value"), os.optJSONObject(k).optString("display_name")));
            }
        }
        if (r.isEmpty()) {
            r.add(new Mode(0, 0, "Video"));
            r.add(new Mode(0, 1, "Time Lapse Video"));
            r.add(new Mode(0, 3, "Looping"));
            r.add(new Mode(1, 1, "Photo"));
            r.add(new Mode(1, 2, "Night"));
            r.add(new Mode(2, 0, "Burst"));
            r.add(new Mode(2, 1, "Time Lapse Photo"));
            r.add(new Mode(2, 2, "Night Lapse Photo"));
        }
        return r;
    }

    /** Itens internos da câmera; os do ao vivo (60 a 64) ficam no menu "Qualidade do ao vivo". */
    private static final List<Integer> HIDDEN = java.util.Arrays.asList(60, 61, 62, 64, 92);

    /** Ajustes do modo atual (0 a 2) ou os gerais da câmera (-1). */
    List<JSONObject> settings(int mode) {
        List<JSONObject> r = new ArrayList<>();
        JSONArray ms = schema == null ? null : schema.optJSONArray("modes");
        for (int i = 0; ms != null && i < ms.length(); i++) {
            JSONObject m = ms.optJSONObject(i);
            if (mode < 0 ? !"setup".equals(m.optString("path_segment")) : m.optInt("value", 99) != mode) continue;
            JSONArray ss = m.optJSONArray("settings");
            for (int j = 0; ss != null && j < ss.length(); j++) {
                JSONObject s = ss.optJSONObject(j);
                JSONArray os = s.optJSONArray("options");
                if (!HIDDEN.contains(s.optInt("id")) && !s.optString("path_segment").endsWith("_sub_mode") && os != null && os.length() > 1) r.add(s);
            }
        }
        return r;
    }

    /** Opções que a câmera aceita agora, aplicando as regras de combinação que ela mesma publica. */
    List<JSONObject> options(JSONObject setting, JSONObject current) {
        List<Integer> blocked = new ArrayList<>();
        JSONArray fs = schema.optJSONArray("filters");
        int id = setting.optInt("id");
        for (int i = 0; fs != null && i < fs.length(); i++) {
            JSONObject f = fs.optJSONObject(i), b = f.optJSONObject("blacklist");
            JSONArray by = f.optJSONArray("activated_by");
            if (b == null || by == null || b.optInt("setting_id", -1) != id) continue;
            boolean on = true;
            for (int j = 0; j < by.length(); j++) {
                JSONObject a = by.optJSONObject(j);
                if (current.optInt("" + a.optInt("setting_id"), -999) != a.optInt("setting_value")) on = false;
            }
            JSONArray vs = b.optJSONArray("values");
            for (int j = 0; on && vs != null && j < vs.length(); j++) blocked.add(vs.optInt(j));
        }
        List<JSONObject> r = new ArrayList<>();
        JSONArray os = setting.optJSONArray("options");
        for (int i = 0; i < os.length(); i++)
            if (!blocked.contains(os.optJSONObject(i).optInt("value"))) r.add(os.optJSONObject(i));
        return r;
    }
}
