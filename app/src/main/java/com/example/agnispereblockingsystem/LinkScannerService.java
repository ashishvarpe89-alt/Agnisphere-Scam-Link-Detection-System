package com.example.agnispereblockingsystem;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;

import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LinkScannerService extends AccessibilityService implements SensorEventListener {

    private static final String TAG = "AgnispereService";
    private static final String API_KEY = BuildConfig.GEMINI_API_KEY;
    private static final String SAFE_BROWSING_URL =
            "https://safebrowsing.googleapis.com/v4/threatMatches:find?key=" + API_KEY;

    private static final String CHANNEL_ID_ALERTS = "scam_alerts_high_v4";
    private static final String CHANNEL_ID_SHIELD = "agnispere_shield_active";
    private static final int SHIELD_NOTIF_ID = 888;
    private static final int SHAKE_THRESHOLD = 10;

    private RequestQueue requestQueue;
    private final Map<String, Long> lastAlertedTime = new HashMap<>();
    private NotificationManager notificationManager;
    private int notifId = 8000;
    private TextRecognizer textRecognizer;

    private FirebaseAuth mAuth;
    private DatabaseReference scansRef;

    private SensorManager sensorManager;
    private float acceleration;
    private float currentAcceleration;
    private float lastAcceleration;
    private long lastShakeTime;

    @Override
    public void onServiceConnected() {
        Log.d(TAG, "Security System Connected and Initializing...");

        AccessibilityServiceInfo info = new AccessibilityServiceInfo();
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                | AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
                | AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
        info.notificationTimeout = 200;
        info.flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
        setServiceInfo(info);

        requestQueue = Volley.newRequestQueue(this);
        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        createNotificationChannels();
        startShieldForeground();

        mAuth = FirebaseAuth.getInstance();
        updateFirebaseRef();

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            Sensor accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
        }
        acceleration = 0f;
        currentAcceleration = SensorManager.GRAVITY_EARTH;
        lastAcceleration = SensorManager.GRAVITY_EARTH;

        checkOverlayPermission();
    }

    private void startShieldForeground() {
        Intent intent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID_SHIELD)
                .setContentTitle("Agnispere Shield is ON")
                .setContentText("Your device is protected against scam links.")
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                    SHIELD_NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            );
        } else {
            startForeground(SHIELD_NOTIF_ID, notification);
        }
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel alerts = new NotificationChannel(
                    CHANNEL_ID_ALERTS,
                    "Scam Alerts",
                    NotificationManager.IMPORTANCE_MAX
            );
            alerts.enableVibration(true);
            alerts.setVibrationPattern(new long[]{0, 500, 200, 500});
            alerts.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            notificationManager.createNotificationChannel(alerts);

            NotificationChannel shield = new NotificationChannel(
                    CHANNEL_ID_SHIELD,
                    "Shield Active",
                    NotificationManager.IMPORTANCE_LOW
            );
            notificationManager.createNotificationChannel(shield);
        }
    }

    private void checkOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        }
    }

    private void updateFirebaseRef() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser != null) {
            scansRef = FirebaseDatabase
                    .getInstance("https://agnispereblockingsystem-9e8be-default-rtdb.asia-southeast1.firebasedatabase.app/")
                    .getReference("users")
                    .child(currentUser.getUid())
                    .child("scans");
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];
        lastAcceleration = currentAcceleration;
        currentAcceleration = (float) Math.sqrt(x * x + y * y + z * z);
        float delta = Math.abs(currentAcceleration - lastAcceleration);
        acceleration = acceleration * 0.9f + delta;
        if (acceleration > SHAKE_THRESHOLD) {
            long now = System.currentTimeMillis();
            if (now - lastShakeTime > 2000) {
                lastShakeTime = now;
                openAgnispereApp();
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private void openAgnispereApp() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;

        String sourceApp = getAppName(event.getPackageName());
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (sourceApp.equalsIgnoreCase("WhatsApp") || sourceApp.equalsIgnoreCase("Gallery")) {
                performDeepVisionScan(sourceApp);
            }
        }

        AccessibilityNodeInfo rootNode = getRootInActiveWindow();
        if (rootNode == null) return;

        String senderName = extractSenderName(rootNode, sourceApp);
        extractAndScanLinks(rootNode, sourceApp, senderName);
        rootNode.recycle();
    }

    private String getAppName(CharSequence packageName) {
        if (packageName == null) return "System";
        String pkg = packageName.toString();
        if (pkg.contains("whatsapp")) return "WhatsApp";
        if (pkg.contains("messaging") || pkg.contains("sms")) return "Messages";

        PackageManager pm = getPackageManager();
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Exception e) {
            return pkg;
        }
    }

    private void extractAndScanLinks(AccessibilityNodeInfo node, String sourceApp, String senderName) {
        if (node == null) return;

        CharSequence text = node.getText();
        if (text != null) {
            String textValue = text.toString();
            String url = extractUrl(textValue);
            if (url != null) {
                long currentTime = System.currentTimeMillis();
                if (!lastAlertedTime.containsKey(url)
                        || (currentTime - lastAlertedTime.get(url) > 30000)) {
                    lastAlertedTime.put(url, currentTime);
                    Log.d(TAG, "Link Found in " + sourceApp + ": " + url);
                    analyzeWithAI(url, textValue, sourceApp, senderName);
                }
            }
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            extractAndScanLinks(child, sourceApp, senderName);
            if (child != null) child.recycle();
        }
    }

    private String extractUrl(String text) {
        Pattern pattern = Pattern.compile(
                "(?i)\\b((?:https?://|www\\d{0,3}[.]|[a-z0-9.\\-]+[.][a-z]{2,4}/)"
                        + "(?:[^\\s()<>]+|\\(([^\\s()<>]+|(\\([^\\s()<>]+\\)))*\\))+"
                        + "(?:\\(([^\\s()<>]+|(\\([^\\s()<>]+\\)))*\\)|[^\\s`!()\\[\\]{};:'\".,<>?]))",
                Pattern.CASE_INSENSITIVE
        );
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group() : null;
    }

    private String extractSenderName(AccessibilityNodeInfo rootNode, String sourceApp) {
        String senderById = findSenderByViewId(rootNode, sourceApp);
        if (senderById != null) {
            return senderById;
        }

        List<String> visibleTexts = new ArrayList<>();
        collectVisibleTexts(rootNode, visibleTexts, 40);
        for (String candidate : visibleTexts) {
            if (isLikelySenderName(candidate, sourceApp)) {
                return candidate.trim();
            }
        }
        return null;
    }

    private String findSenderByViewId(AccessibilityNodeInfo node, String sourceApp) {
        if (node == null) return null;

        String viewId = node.getViewIdResourceName();
        CharSequence text = node.getText();
        if (viewId != null && text != null) {
            String lowerId = viewId.toLowerCase();
            String candidate = text.toString().trim();

            if (sourceApp.equalsIgnoreCase("WhatsApp")) {
                if (lowerId.contains("conversation_contact_name")
                        || lowerId.contains("contact_name")
                        || lowerId.contains("name_in_group")
                        || lowerId.endsWith("/title")) {
                    if (isLikelySenderName(candidate, sourceApp)) {
                        return candidate;
                    }
                }
            } else if (sourceApp.equalsIgnoreCase("Messages")) {
                if (lowerId.contains("conversation")
                        || lowerId.contains("recipient")
                        || lowerId.endsWith("/title")) {
                    if (isLikelySenderName(candidate, sourceApp)) {
                        return candidate;
                    }
                }
            }
        }

        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            String result = findSenderByViewId(child, sourceApp);
            if (child != null) child.recycle();
            if (result != null) return result;
        }
        return null;
    }

    private void collectVisibleTexts(AccessibilityNodeInfo node, List<String> texts, int limit) {
        if (node == null || texts.size() >= limit) return;

        CharSequence text = node.getText();
        if (text != null) {
            String value = text.toString().trim();
            if (!value.isEmpty()) {
                texts.add(value);
            }
        }

        for (int i = 0; i < node.getChildCount() && texts.size() < limit; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            collectVisibleTexts(child, texts, limit);
            if (child != null) child.recycle();
        }
    }

    private boolean isLikelySenderName(String candidate, String sourceApp) {
        if (candidate == null) return false;
        String value = candidate.trim();
        if (value.isEmpty() || value.length() > 40) return false;

        String lower = value.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")) return false;
        if (lower.contains(".com") || lower.contains(".in") || lower.contains(".org")) return false;
        if (lower.contains("typing") || lower.contains("online")) return false;
        if (lower.contains("today") || lower.contains("yesterday")) return false;
        if (lower.contains("forwarded") || lower.contains("message")) return false;
        if (lower.contains("secure") || lower.contains("scan")) return false;
        if (lower.matches(".*\\d{5,}.*")) return false;

        if (sourceApp.equalsIgnoreCase("WhatsApp") || sourceApp.equalsIgnoreCase("Messages")) {
            return value.matches("[A-Za-z][A-Za-z ._-]{1,39}");
        }
        return false;
    }

    private void checkCloudSafeBrowsing(String url, String sourceApp, String senderName) {
        try {
            JSONObject requestBody = new JSONObject();
            JSONObject threatInfo = new JSONObject();
            threatInfo.put("threatTypes", new JSONArray().put("MALWARE").put("SOCIAL_ENGINEERING"));
            threatInfo.put("platformTypes", new JSONArray().put("ANY_PLATFORM"));
            threatInfo.put("threatEntryTypes", new JSONArray().put("URL"));
            threatInfo.put("threatEntries", new JSONArray().put(new JSONObject().put("url", url)));
            requestBody.put("client", new JSONObject().put("clientId", "agnispere").put("clientVersion", "3.0"));
            requestBody.put("threatInfo", threatInfo);

            JsonObjectRequest request = new JsonObjectRequest(
                    Request.Method.POST,
                    SAFE_BROWSING_URL,
                    requestBody,
                    response -> {
                        if (response.has("matches")) {
                            String sourceLabel = buildSourceLabel(sourceApp, senderName);
                            showNotification(
                                    "Cloud Threat Alert",
                                    "Blocked in " + sourceLabel,
                                    "Confirmed scam URL: " + url,
                                    url,
                                    sourceApp,
                                    senderName
                            );
                            showOverlayAlert(sourceApp, senderName, "Cloud Block", url);
                            saveToFirebase(url, "BLOCKED", sourceApp, senderName);
                        }
                    },
                    error -> Log.e(TAG, "Safe Browsing check failed", error)
            );
            requestQueue.add(request);
        } catch (Exception e) {
            Log.e(TAG, "Safe Browsing request error", e);
        }
    }

    private String buildSourceLabel(String sourceApp, String senderName) {
        if (senderName != null && !senderName.isEmpty()) {
            return sourceApp + " - " + senderName;
        }
        return sourceApp;
    }

    private void showNotification(String title, String smallText, String bigText, String url, String sourceApp, String senderName) {
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra("scanned_url", url);
        intent.putExtra("scanned_source_app", sourceApp);
        intent.putExtra("scanned_sender_name", senderName);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                (int) System.currentTimeMillis(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID_ALERTS)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(title)
                .setContentText(smallText)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(bigText))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setColor(Color.RED)
                .setContentIntent(pendingIntent)
                .setFullScreenIntent(pendingIntent, true)
                .build();

        notificationManager.notify(notifId++, notification);
    }

    private void showOverlayAlert(String app, String senderName, String reason, String url) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) return;

        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                WindowManager windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
                View overlay = LayoutInflater.from(this).inflate(R.layout.layout_scam_overlay, null);

                TextView titleView = overlay.findViewById(R.id.tvOverlayTitle);
                TextView detailView = overlay.findViewById(R.id.tvOverlayDetail);
                titleView.setText("Scam Alert in " + app);

                String sourceLine = senderName != null && !senderName.isEmpty()
                        ? "From: " + senderName + " on " + app
                        : "From: " + app;
                detailView.setText(sourceLine + "\nReason: " + reason + "\nScam link: " + url);

                WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                        PixelFormat.TRANSLUCENT
                );
                params.gravity = Gravity.TOP;
                params.y = 100;

                windowManager.addView(overlay, params);
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    try {
                        if (overlay.isAttachedToWindow()) {
                            windowManager.removeView(overlay);
                        }
                    } catch (Exception ignored) {
                    }
                }, 10000);

                overlay.setOnClickListener(v -> {
                    try {
                        if (overlay.isAttachedToWindow()) {
                            windowManager.removeView(overlay);
                        }
                    } catch (Exception ignored) {
                    }
                    openAgnispereApp();
                });
            } catch (Exception e) {
                Log.e(TAG, "Overlay Error", e);
            }
        });
    }

    private void performDeepVisionScan(String sourceApp) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                    @Override
                    public void onSuccess(@NonNull ScreenshotResult screenshotResult) {
                        try {
                            Bitmap bitmap = Bitmap.wrapHardwareBuffer(
                                    screenshotResult.getHardwareBuffer(),
                                    screenshotResult.getColorSpace()
                            );
                            if (bitmap != null) {
                                textRecognizer.process(InputImage.fromBitmap(bitmap, 0))
                                        .addOnSuccessListener(text -> {
                                            String url = extractUrl(text.getText());
                                            if (url != null) {
                                                analyzeWithAI(url, "OCR Detection", sourceApp + " (Image)", null);
                                            }
                                        });
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Vision Scan Error", e);
                        }
                    }

                    @Override
                    public void onFailure(int errorCode) {
                        Log.e(TAG, "Screenshot failed: " + errorCode);
                    }
                });
            }
        } catch (Exception e) {
            Log.e(TAG, "Screenshot Exception", e);
        }
    }

    private void analyzeWithAI(String url, String fullContext, String sourceApp, String senderName) {
        if (API_KEY == null || API_KEY.isEmpty() || API_KEY.equals("YOUR_KEY_HERE")) {
            runLegacyCheck(url, sourceApp, senderName);
            return;
        }

        String lowerUrl = url.toLowerCase();
        boolean isScam = lowerUrl.contains("bit.ly")
                || lowerUrl.contains("tiny.cc")
                || lowerUrl.contains(".xyz")
                || lowerUrl.contains("gift")
                || lowerUrl.contains("win")
                || lowerUrl.contains("prize")
                || lowerUrl.contains("hacked")
                || lowerUrl.contains("urgent")
                || url.startsWith("http://");

        if (isScam) {
            Log.d(TAG, "SCAM DETECTED: " + url);
            String sourceLabel = buildSourceLabel(sourceApp, senderName);
            showNotification(
                    "Agnispere Scam Alert",
                    "Scam found in " + sourceLabel,
                    "Dangerous link: " + url,
                    url,
                    sourceApp,
                    senderName
            );
            showOverlayAlert(sourceApp, senderName, "AI Pattern Match", url);
            saveToFirebase(url, "SCAM", sourceApp, senderName);
        } else {
            checkCloudSafeBrowsing(url, sourceApp, senderName);
        }
    }

    private void runLegacyCheck(String url, String sourceApp, String senderName) {
        String lowerUrl = url.toLowerCase();
        if (lowerUrl.contains("bit.ly") || lowerUrl.contains("tiny.cc") || url.startsWith("http://")) {
            String sourceLabel = buildSourceLabel(sourceApp, senderName);
            showNotification(
                    "Agnispere Security",
                    "Potential threat in " + sourceLabel,
                    "Suspicious link found: " + url,
                    url,
                    sourceApp,
                    senderName
            );
        }
    }

    private void saveToFirebase(String url, String result, String app, String senderName) {
        if (scansRef != null) {
            HashMap<String, Object> data = new HashMap<>();
            data.put("url", url);
            data.put("result", result);
            data.put("sourceApp", app);
            data.put("senderName", senderName != null ? senderName : "");
            data.put("timestamp", System.currentTimeMillis());
            scansRef.push().setValue(data);
        }
    }

    @Override
    public void onInterrupt() {
    }
}
