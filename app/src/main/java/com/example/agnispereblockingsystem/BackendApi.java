package com.example.agnispereblockingsystem;

import android.content.Context;
import android.util.Log;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;

import org.json.JSONObject;

public final class BackendApi {
    private static final String TAG = "BackendApi";
    private static final String BASE_URL = "http://10.0.2.2:8787";

    private BackendApi() { }

    public static void upsertUser(Context context, String id, String name, String email, String accountType) {
        try {
            JSONObject body = new JSONObject();
            body.put("id", id);
            body.put("name", name);
            body.put("email", email == null ? JSONObject.NULL : email);
            body.put("account_type", accountType);
            post(context, "/api/users", body);
        } catch (Exception exception) { Log.e(TAG, "User sync failed", exception); }
    }

    public static void saveScan(Context context, String userId, String url, String result, String sourceApp, String senderName) {
        try {
            JSONObject body = new JSONObject();
            body.put("user_id", userId);
            body.put("url", url);
            body.put("result", result);
            body.put("source_app", sourceApp == null ? JSONObject.NULL : sourceApp);
            body.put("sender_name", senderName == null ? JSONObject.NULL : senderName);
            post(context, "/api/scans", body);
        } catch (Exception exception) { Log.e(TAG, "Scan sync failed", exception); }
    }

    public static void saveReport(Context context, String userId, String url, String reason) {
        try {
            JSONObject body = new JSONObject();
            body.put("user_id", userId);
            body.put("url", url);
            body.put("reason", reason);
            post(context, "/api/reports", body);
        } catch (Exception exception) { Log.e(TAG, "Report sync failed", exception); }
    }

    private static void post(Context context, String path, JSONObject body) {
        RequestQueue queue = Volley.newRequestQueue(context.getApplicationContext());
        JsonObjectRequest request = new JsonObjectRequest(Request.Method.POST, BASE_URL + path, body,
                response -> Log.d(TAG, "Backend request succeeded: " + path),
                error -> Log.e(TAG, "Backend request failed: " + path, error));
        queue.add(request);
    }
}

