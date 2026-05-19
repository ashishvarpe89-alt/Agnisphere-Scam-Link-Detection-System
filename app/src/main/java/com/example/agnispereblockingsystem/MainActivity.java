package com.example.agnispereblockingsystem;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.app.PendingIntent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.telephony.SmsManager;
import android.text.InputType;
import android.util.Base64;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.VolleyError;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final String API_KEY = BuildConfig.GEMINI_API_KEY;
    private static final String SAFE_BROWSING_URL = "https://safebrowsing.googleapis.com/v4/threatMatches:find?key=" + API_KEY;
    private static final String GEMINI_MODEL = "gemini-2.5-flash";
    private static final String GEMINI_GENERATE_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/" + GEMINI_MODEL + ":generateContent";
    private static final int REQUEST_CODE_POST_NOTIFICATIONS = 101;
    private static final int REQUEST_CODE_EMERGENCY_PERMISSIONS = 102;
    private static final String HISTORY_FILE = "scan_history.json";
    private static final String REPORTS_FILE = "reported_links.json";
    private static final String PREFS_NAME = "agnispere_stats";
    private static final String PREF_EMERGENCY_CONTACTS = "emergency_contacts";
    private static final int MAX_EMERGENCY_CONTACTS = 50;
    private static final String EMERGENCY_ALERT_MESSAGE =
            "माझा मोबाईल हॅक झाला आहे. कृपया माझ्याकडून येणारे कोणतेही फोन कॉल, मेसेज, OTP, लिंक किंवा पैशांची मागणी स्वीकारू नका. माझ्याशी प्रत्यक्ष संपर्क झाल्याशिवाय कोणतीही माहिती शेअर करू नका.";
    private static final String[] AI_CALL_SERVER_URLS = {
            "http://10.0.2.2:8787/api/emergency/call-all",
            "http://10.144.92.173:8787/api/emergency/call-all"
    };
    
    // UI Components
    private EditText etLink;
    private MaterialButton btnPaste, btnScan, btnQrScan, btnOpenAnyway, btnReportScamResult, btnSendAiQuery;
    private MaterialButton btnAiScrollUp, btnAiScrollDown;
    private MaterialButton btnAddEmergencyContact, btnEmergencyAlert, btnAiServerCallAll;
    private CardView resultBox, cardAiAssistant, cardDeepScanAi;
    private LinearLayout historyListHome, historyListMain, reportListProfile, llScamActions, emergencyContactsList;
    private TextView tvResult, tvScore, tvNoHistoryHome, tvNoHistoryMain, tvNoReportsProfile, tvSecurityScore;
    private TextView tvUserName, tvProfileName, tvProfileEmail, tvProfileUserId;
    private TextView tvNoEmergencyContacts, tvEmergencyAlertMessage, tvAiServerCallStatus;
    private ImageView ivProfileTop, ivProfileLarge;
    private TextView statTotal, statBlocked, statSuspicious, statReports;
    private BottomNavigationView bottomNav;
    private LinearLayout layoutHome, layoutScan, layoutHistory, layoutProfile, layoutAiChat;
    private TextView tvAiChatHistory;
    private ScrollView svAiChat;
    private EditText etAiQuery;

    // Firebase & Networking
    private RequestQueue requestQueue;
    private FirebaseAuth mAuth;
    private DatabaseReference scansRef, reportsRef;

    // Data and Stats
    private int countBlocked = 0;
    private int countSafe = 0;
    private int countSuspicious = 0;
    private int countTotal = 0;
    private int countReports = 0;
    private final ArrayList<String[]> historyItems = new ArrayList<>();
    private final ArrayList<String> reportedLinks = new ArrayList<>();
    private final ArrayList<EmergencyContact> emergencyContacts = new ArrayList<>();
    private final Map<String, String> securityKnowledgeBase = new HashMap<>();

    private boolean isFromExternalIntent = false;
    private int pendingEmergencyCallIndex = -1;

    // Activity Launchers
    private final ActivityResultLauncher<Intent> pickImageLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri imageUri = result.getData().getData();
                    if (imageUri != null) {
                        try {
                            InputStream is = getContentResolver().openInputStream(imageUri);
                            Bitmap bitmap = BitmapFactory.decodeStream(is);
                            saveProfilePhoto(bitmap);
                        } catch (Exception e) {
                            Log.e(TAG, "Error picking image", e);
                        }
                    }
                }
            }
    );

    private final ActivityResultLauncher<Intent> qrScanLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String scannedValue = result.getData().getStringExtra("scanned_value");
                    if (scannedValue != null) processScannedValue(scannedValue);
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initializeKnowledgeBase();
        requestNotificationPermission();
        mAuth = FirebaseAuth.getInstance();
        FirebaseUser currentUser = mAuth.getCurrentUser();
        
        // UI Components
        ivProfileTop = findViewById(R.id.ivProfileTop);
        tvUserName = findViewById(R.id.tvUserName);
        etLink = findViewById(R.id.etLink);
        btnPaste = findViewById(R.id.btnPaste);
        btnScan = findViewById(R.id.btnScan);
        btnQrScan = findViewById(R.id.btnQrScan);
        resultBox = findViewById(R.id.resultBox);
        historyListHome = findViewById(R.id.historyListHome); 
        tvResult = findViewById(R.id.tvResult);
        tvScore = findViewById(R.id.tvScore);
        tvNoHistoryHome = findViewById(R.id.tvNoHistoryHome);
        tvSecurityScore = findViewById(R.id.tvSecurityScore);
        
        statTotal = findViewById(R.id.statTotal);
        statBlocked = findViewById(R.id.statBlocked);
        statSuspicious = findViewById(R.id.statSuspicious);
        statReports = findViewById(R.id.statReports);
        bottomNav = findViewById(R.id.bottomNav);
        
        layoutHome = findViewById(R.id.layoutHome);
        layoutScan = findViewById(R.id.layoutScan);
        layoutHistory = findViewById(R.id.layoutHistory);
        layoutProfile = findViewById(R.id.layoutProfile);
        layoutAiChat = findViewById(R.id.layoutAiChat);

        // Scam Actions
        llScamActions = findViewById(R.id.llScamActions);
        btnOpenAnyway = findViewById(R.id.btnOpenAnyway);
        btnReportScamResult = findViewById(R.id.btnReportScamResult);

        // New Elements
        tvProfileName = findViewById(R.id.tvProfileName);
        tvProfileEmail = findViewById(R.id.tvProfileEmail);
        tvProfileUserId = findViewById(R.id.tvProfileUserId);
        ivProfileLarge = findViewById(R.id.ivProfileLarge);
        historyListMain = findViewById(R.id.historyListMain); 
        tvNoHistoryMain = findViewById(R.id.tvNoHistoryMain);
        reportListProfile = findViewById(R.id.reportListProfile);
        tvNoReportsProfile = findViewById(R.id.tvNoReportsProfile);
        emergencyContactsList = findViewById(R.id.emergencyContactsList);
        tvNoEmergencyContacts = findViewById(R.id.tvNoEmergencyContacts);
        tvEmergencyAlertMessage = findViewById(R.id.tvEmergencyAlertMessage);
        tvAiServerCallStatus = findViewById(R.id.tvAiServerCallStatus);
        btnAddEmergencyContact = findViewById(R.id.btnAddEmergencyContact);
        btnEmergencyAlert = findViewById(R.id.btnEmergencyAlert);
        btnAiServerCallAll = findViewById(R.id.btnAiServerCallAll);

        // AI Assistant
        tvAiChatHistory = findViewById(R.id.tvAiChatHistory);
        etAiQuery = findViewById(R.id.etAiQuery);
        btnSendAiQuery = findViewById(R.id.btnSendAiQuery);
        btnAiScrollUp = findViewById(R.id.btnAiScrollUp);
        btnAiScrollDown = findViewById(R.id.btnAiScrollDown);
        svAiChat = findViewById(R.id.svAiChat);
        cardAiAssistant = findViewById(R.id.cardAiAssistant);
        cardDeepScanAi = findViewById(R.id.cardDeepScanAi);

        if (currentUser != null) {
            String name = currentUser.getDisplayName() != null ? currentUser.getDisplayName() : "User";
            tvUserName.setText(name);
            tvProfileName.setText(name);
            tvProfileEmail.setText(currentUser.getEmail());
            tvProfileUserId.setText(currentUser.getUid().substring(0, 12).toUpperCase());
            scansRef = FirebaseDatabase.getInstance("https://agnispereblockingsystem-9e8be-default-rtdb.asia-southeast1.firebasedatabase.app/").getReference("users").child(currentUser.getUid()).child("scans");
            reportsRef = FirebaseDatabase.getInstance("https://agnispereblockingsystem-9e8be-default-rtdb.asia-southeast1.firebasedatabase.app/").getReference("users").child(currentUser.getUid()).child("reports");
        } else {
            tvUserName.setText("Guest User");
            tvProfileName.setText("Guest User");
            tvProfileUserId.setText("GUEST-" + System.currentTimeMillis() % 10000);
        }

        loadProfilePhoto();
        requestQueue = Volley.newRequestQueue(this);
        loadStats();
        loadLocalHistory();
        loadReportedLinks();
        loadEmergencyContacts();
        startPulsatingShield();

        btnPaste.setOnClickListener(v -> pasteFromClipboard());
        btnScan.setOnClickListener(v -> {
            String link = etLink.getText().toString().trim();
            if (!link.isEmpty()) {
                isFromExternalIntent = false;
                startScan(link, true);
            }
        });
        btnQrScan.setOnClickListener(v -> qrScanLauncher.launch(new Intent(this, QrScanActivity.class)));
        cardAiAssistant.setOnClickListener(v -> switchSection(layoutAiChat));
        cardDeepScanAi.setOnClickListener(v -> switchSection(layoutScan));
        btnSendAiQuery.setOnClickListener(v -> handleAiAssistantQuery());
        btnAiScrollUp.setOnClickListener(v -> scrollAiChatToTop());
        btnAiScrollDown.setOnClickListener(v -> scrollAiChatToBottom());
        btnAddEmergencyContact.setOnClickListener(v -> showAddEmergencyContactDialog());
        btnEmergencyAlert.setOnClickListener(v -> triggerEmergencyAlert());
        btnAiServerCallAll.setOnClickListener(v -> triggerAiServerCallAll());

        ivProfileLarge.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            pickImageLauncher.launch(intent);
        });

        findViewById(R.id.btnLogout).setOnClickListener(v -> {
            mAuth.signOut();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });

        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) switchSection(layoutHome);
            else if (id == R.id.nav_scan) switchSection(layoutScan);
            else if (id == R.id.nav_history) switchSection(layoutHistory);
            else if (id == R.id.nav_profile) switchSection(layoutProfile);
            return true;
        });

        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncomingIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingEmergencyCallIndex >= 0) {
            continueEmergencyCallFlow();
        }
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        
        String action = intent.getAction();
        Uri data = intent.getData();

        if (Intent.ACTION_VIEW.equals(action) && data != null) {
            String url = data.toString();
            switchSection(layoutScan);
            etLink.setText(url);
            isFromExternalIntent = true;
            startScan(url, true);
        } else if (Intent.ACTION_SEND.equals(action) && "text/plain".equals(intent.getType())) {
            String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (sharedText != null) {
                switchSection(layoutScan);
                etLink.setText(sharedText);
                isFromExternalIntent = true;
                startScan(sharedText, true);
            }
        } else if (intent.hasExtra("scanned_url")) {
            String url = intent.getStringExtra("scanned_url");
            if (url != null) {
                switchSection(layoutScan);
                etLink.setText(url);
                isFromExternalIntent = false;
                startScan(url, true);
            }
        }
    }

    private void saveProfilePhoto(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int dimension = Math.min(width, height);
        Bitmap cropped = Bitmap.createBitmap(bitmap, (width - dimension) / 2, (height - dimension) / 2, dimension, dimension);
        Bitmap resized = Bitmap.createScaledBitmap(cropped, 400, 400, true);
        ivProfileTop.setImageBitmap(resized);
        ivProfileLarge.setImageBitmap(resized);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        resized.compress(Bitmap.CompressFormat.JPEG, 90, baos);
        String encoded = Base64.encodeToString(baos.toByteArray(), Base64.DEFAULT);
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putString("profile_photo", encoded).apply();
        Toast.makeText(this, "Profile photo updated", Toast.LENGTH_SHORT).show();
    }

    private void loadProfilePhoto() {
        String encoded = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString("profile_photo", null);
        if (encoded != null) {
            byte[] decoded = Base64.decode(encoded, Base64.DEFAULT);
            Bitmap bitmap = BitmapFactory.decodeByteArray(decoded, 0, decoded.length);
            ivProfileTop.setImageBitmap(bitmap);
            ivProfileLarge.setImageBitmap(bitmap);
        }
    }

    private void switchSection(View visibleLayout) {
        layoutHome.setVisibility(View.GONE);
        layoutScan.setVisibility(View.GONE);
        layoutHistory.setVisibility(View.GONE);
        layoutProfile.setVisibility(View.GONE);
        layoutAiChat.setVisibility(View.GONE);
        visibleLayout.setVisibility(View.VISIBLE);
    }

    private void initializeKnowledgeBase() {
        securityKnowledgeBase.put("hack", "Actions for hacked mobile:\n1. Disconnect Internet immediately.\n2. Uninstall recent apps.\n3. Reset main account passwords.\n4. Factory reset if needed.");
        securityKnowledgeBase.put("upi", "UPI fraud:\nUPI PIN is only for sending money. Never tap Pay to receive money. Report fraud at 1930.");
        securityKnowledgeBase.put("link", "Suspicious links:\nDo not click unknown links. Use Agnispere Secure Scan to analyze first.");
    }

    private void handleAiAssistantQuery() {
        String query = etAiQuery.getText().toString().trim();
        if (query.isEmpty()) return;

        appendAiChat("You: " + query + "\n\n");
        etAiQuery.setText("");
        appendAiChat("AI: Thinking...\n\n");

        if (!hasGeminiKey()) {
            String fallback = getLocalSecurityAnswer(query);
            replaceThinkingWith(
                    "AI Assistant:\n" + fallback + "\n\n" +
                    "System: Gemini API key is missing, so offline security guidance is active.\n\n"
            );
            return;
        }

        String prompt = "You are Agnispere AI, a cybersecurity assistant for normal mobile users. "
                + "Never answer in one line. Give a detailed but simple answer with at least five clear sections: Risk, What to check, What to do now, What not to do, and When to report. "
                + "Use short paragraphs and numbered practical steps so the user can follow it inside a mobile chat. "
                + "Focus on mobile scams, phishing, payment fraud, OTP safety, suspicious links, and WhatsApp scams.\n\n"
                + "User question: " + query;

        requestGeminiText(prompt,
                aiResponse -> replaceThinkingWith("AI Assistant:\n" + formatDetailedAssistantAnswer(query, aiResponse) + "\n\n"),
                errorMessage -> {
                    String fallback = getLocalSecurityAnswer(query);
                    replaceThinkingWith(
                            "AI Assistant:\n" + fallback + "\n\n" +
                            "System: Gemini unavailable right now. " + errorMessage + "\n\n"
                    );
                });
    }

    private void appendAiChat(String message) {
        tvAiChatHistory.append(message);
        scrollAiChatToBottom();
    }

    private void scrollAiChatToTop() {
        svAiChat.post(() -> svAiChat.smoothScrollTo(0, 0));
    }

    private void scrollAiChatToBottom() {
        svAiChat.post(() -> svAiChat.fullScroll(View.FOCUS_DOWN));
    }

    private void replaceThinkingWith(String replacement) {
        String currentText = tvAiChatHistory.getText().toString();
        tvAiChatHistory.setText(currentText.replace("AI: Thinking...\n\n", ""));
        appendAiChat(replacement);
    }

    private void showAddEmergencyContactDialog() {
        if (emergencyContacts.size() >= MAX_EMERGENCY_CONTACTS) {
            Toast.makeText(this, "You can add up to 50 emergency contacts only.", Toast.LENGTH_SHORT).show();
            return;
        }

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int padding = dpToPx(20);
        container.setPadding(padding, padding, padding, 0);

        EditText etName = new EditText(this);
        etName.setHint("Contact name");
        etName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        container.addView(etName);

        EditText etPhone = new EditText(this);
        etPhone.setHint("Mobile number");
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        container.addView(etPhone);

        new AlertDialog.Builder(this)
                .setTitle("Add Emergency Contact")
                .setView(container)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = etName.getText().toString().trim();
                    String number = sanitizePhoneNumber(etPhone.getText().toString());

                    if (name.isEmpty()) {
                        Toast.makeText(this, "Enter a contact name.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!isValidEmergencyNumber(number)) {
                        Toast.makeText(this, "Enter a valid phone number.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    emergencyContacts.add(new EmergencyContact(name, number));
                    saveEmergencyContacts();
                    updateEmergencyContactsUI();
                    Toast.makeText(this, "Emergency contact added.", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void triggerEmergencyAlert() {
        if (emergencyContacts.isEmpty()) {
            Toast.makeText(this, "Add at least one emergency contact first.", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!hasEmergencyPermissions()) {
            requestEmergencyPermissions();
            return;
        }

        sendEmergencySmsToAllContacts();
        pendingEmergencyCallIndex = -1;
        showEmergencySmsConfirmation();
    }

    private void triggerAiServerCallAll() {
        if (emergencyContacts.isEmpty()) {
            Toast.makeText(this, "Add at least one emergency contact first.", Toast.LENGTH_SHORT).show();
            updateAiServerStatus("AI call status: Add contacts before creating a call campaign.", false);
            return;
        }

        try {
            JSONObject payload = buildAiCallCampaignPayload();

            if (AI_CALL_SERVER_URLS.length == 0 || AI_CALL_SERVER_URLS[0].trim().isEmpty()) {
                updateAiServerStatus(
                        "AI call status: Backend not connected yet. Payload prepared for "
                                + emergencyContacts.size() + " contacts.",
                        false
                );
                showAiServerPayloadPreview(payload);
                return;
            }

            updateAiServerStatus("AI call status: Sending campaign to AI call server...", true);
            sendAiCallCampaignRequest(0, payload);
        } catch (Exception e) {
            updateAiServerStatus("AI call status: Could not prepare campaign payload.", false);
            Toast.makeText(this, "Unable to prepare AI call payload.", Toast.LENGTH_LONG).show();
            Log.e(TAG, "AI call payload preparation failed", e);
        }
    }

    private void sendAiCallCampaignRequest(int index, JSONObject payload) {
        if (index >= AI_CALL_SERVER_URLS.length) {
            updateAiServerStatus(
                    "AI call status: Server request failed on all known addresses. If you use a real phone, keep it on the same Wi-Fi as this PC.",
                    false
            );
            Toast.makeText(this, "AI call server request failed.", Toast.LENGTH_LONG).show();
            return;
        }

        String serverUrl = AI_CALL_SERVER_URLS[index];
        updateAiServerStatus("AI call status: Trying " + serverUrl, true);

        JsonObjectRequest request = new JsonObjectRequest(
                Request.Method.POST,
                serverUrl,
                payload,
                response -> {
                    String campaignId = response.optString("campaign_id", "pending");
                    updateAiServerStatus(
                            "AI call status: Campaign created for " + emergencyContacts.size()
                                    + " contacts. Campaign ID: " + campaignId,
                            true
                    );
                    Toast.makeText(this, "AI call campaign created.", Toast.LENGTH_LONG).show();
                },
                error -> {
                    String message = formatVolleyError(error);
                    if (shouldTryNextAiServer(error) && index + 1 < AI_CALL_SERVER_URLS.length) {
                        sendAiCallCampaignRequest(index + 1, payload);
                    } else {
                        updateAiServerStatus("AI call status: Server request failed. " + message, false);
                        Toast.makeText(this, "AI call server request failed.", Toast.LENGTH_LONG).show();
                    }
                }
        );

        request.setRetryPolicy(new DefaultRetryPolicy(
                12000,
                0,
                DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
        ));
        requestQueue.add(request);
    }

    private boolean shouldTryNextAiServer(VolleyError error) {
        return error == null || error.networkResponse == null;
    }

    private JSONObject buildAiCallCampaignPayload() throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("source", "agnispere_android");
        payload.put("campaign_type", "parallel_emergency_voice_alert");
        payload.put("triggered_at", System.currentTimeMillis());
        payload.put("message_text", EMERGENCY_ALERT_MESSAGE);
        payload.put("message_language", "mr-IN");
        payload.put("voice_mode", "tts_or_ai_voice");
        payload.put("parallel_call", true);
        payload.put("contact_count", emergencyContacts.size());

        if (mAuth.getCurrentUser() != null) {
            payload.put("user_id", mAuth.getCurrentUser().getUid());
            payload.put("user_name", tvProfileName.getText().toString().trim());
        } else {
            payload.put("user_id", tvProfileUserId.getText().toString().trim());
            payload.put("user_name", tvProfileName.getText().toString().trim());
        }

        JSONArray contacts = new JSONArray();
        for (EmergencyContact contact : emergencyContacts) {
            JSONObject item = new JSONObject();
            item.put("name", contact.name);
            item.put("phone", contact.number);
            item.put("message_text", EMERGENCY_ALERT_MESSAGE);
            contacts.put(item);
        }
        payload.put("contacts", contacts);
        return payload;
    }

    private void showAiServerPayloadPreview(JSONObject payload) {
        String previewText;
        try {
            previewText = payload.toString(2);
        } catch (Exception e) {
            previewText = payload.toString();
        }

        new AlertDialog.Builder(this)
                .setTitle("AI Call Payload Ready")
                .setMessage("The Android app is now packaging the emergency call campaign for the backend.\n\nContacts: "
                        + emergencyContacts.size()
                        + "\nMode: Parallel voice alert\nLanguage: Marathi\n\nNext step: connect your AI calling server URL in the app.\n\nPreview:\n"
                        + previewText)
                .setPositiveButton("OK", null)
                .show();
    }

    private void updateAiServerStatus(String status, boolean active) {
        if (tvAiServerCallStatus == null) return;
        tvAiServerCallStatus.setText(status);
        tvAiServerCallStatus.setTextColor(active
                ? Color.parseColor("#0F8A4B")
                : Color.parseColor("#78909C"));
    }

    private void showEmergencySmsConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle("Emergency SMS Sent")
                .setMessage("Agnispere queued the Marathi warning message for all saved contacts.\n\nMessage:\n" + EMERGENCY_ALERT_MESSAGE + "\n\nCalling flow is kept for a later update.")
                .setPositiveButton("OK", null)
                .show();
    }

    private void showEmergencyCallPreparation() {
        new AlertDialog.Builder(this)
                .setTitle("Emergency Alert Ready")
                .setMessage("Agnispere has sent the Marathi warning message to all saved contacts. It will now start calling them one by one.\n\nMessage:\n" + EMERGENCY_ALERT_MESSAGE)
                .setPositiveButton("Start Calling", (dialog, which) -> callEmergencyContactAt(pendingEmergencyCallIndex))
                .setNegativeButton("Cancel", (dialog, which) -> pendingEmergencyCallIndex = -1)
                .show();
    }

    private void continueEmergencyCallFlow() {
        if (pendingEmergencyCallIndex < 0 || pendingEmergencyCallIndex >= emergencyContacts.size()) {
            pendingEmergencyCallIndex = -1;
            return;
        }

        EmergencyContact contact = emergencyContacts.get(pendingEmergencyCallIndex);
        int remaining = emergencyContacts.size() - pendingEmergencyCallIndex - 1;
        String message = "Last call target: " + contact.name + " (" + contact.number + ").\n\n"
                + "Read this during the call if needed:\n"
                + EMERGENCY_ALERT_MESSAGE
                + "\n\nRemaining contacts after this: " + remaining;

        new AlertDialog.Builder(this)
                .setTitle("Continue Emergency Calls")
                .setMessage(message)
                .setPositiveButton(remaining > 0 ? "Call Next Contact" : "Finish", (dialog, which) -> {
                    pendingEmergencyCallIndex++;
                    if (pendingEmergencyCallIndex < emergencyContacts.size()) {
                        callEmergencyContactAt(pendingEmergencyCallIndex);
                    } else {
                        pendingEmergencyCallIndex = -1;
                        Toast.makeText(this, "Emergency call flow completed.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Stop", (dialog, which) -> pendingEmergencyCallIndex = -1)
                .show();
    }

    private void callEmergencyContactAt(int index) {
        if (index < 0 || index >= emergencyContacts.size()) {
            pendingEmergencyCallIndex = -1;
            return;
        }

        EmergencyContact contact = emergencyContacts.get(index);
        Intent intent = new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + contact.number));
        try {
            startActivity(intent);
        } catch (SecurityException e) {
            pendingEmergencyCallIndex = -1;
            Toast.makeText(this, "Call permission denied.", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            pendingEmergencyCallIndex = -1;
            Toast.makeText(this, "Unable to start call.", Toast.LENGTH_SHORT).show();
            Log.e(TAG, "Emergency call failed", e);
        }
    }

    private void sendEmergencySmsToAllContacts() {
        int sentCount = 0;
        try {
            SmsManager smsManager = SmsManager.getDefault();
            for (EmergencyContact contact : emergencyContacts) {
                ArrayList<String> parts = smsManager.divideMessage(EMERGENCY_ALERT_MESSAGE);
                ArrayList<PendingIntent> sentIntents = new ArrayList<>();
                for (int i = 0; i < parts.size(); i++) {
                    Intent sentIntent = new Intent("com.example.agnispereblockingsystem.EMERGENCY_SMS_SENT");
                    sentIntent.putExtra("contact_name", contact.name);
                    sentIntent.putExtra("contact_number", contact.number);
                    PendingIntent pendingIntent = PendingIntent.getBroadcast(
                            this,
                            (contact.number + "_" + i).hashCode(),
                            sentIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                    );
                    sentIntents.add(pendingIntent);
                }
                smsManager.sendMultipartTextMessage(contact.number, null, parts, sentIntents, null);
                sentCount++;
            }
            Toast.makeText(this, "Emergency SMS queued for " + sentCount + " contact(s).", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Log.e(TAG, "Emergency SMS failed", e);
            Toast.makeText(this, "Could not send emergency SMS. Check SIM, SMS permission, and mobile network.", Toast.LENGTH_LONG).show();
        }
    }

    private boolean hasEmergencyPermissions() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestEmergencyPermissions() {
        ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.SEND_SMS},
                REQUEST_CODE_EMERGENCY_PERMISSIONS
        );
    }

    private void loadEmergencyContacts() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String raw = prefs.getString(PREF_EMERGENCY_CONTACTS, "[]");
        emergencyContacts.clear();
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.getJSONObject(i);
                String name = object.optString("name").trim();
                String number = sanitizePhoneNumber(object.optString("number"));
                if (!name.isEmpty() && isValidEmergencyNumber(number)) {
                    emergencyContacts.add(new EmergencyContact(name, number));
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error loading emergency contacts", e);
        }
        updateEmergencyContactsUI();
    }

    private void saveEmergencyContacts() {
        JSONArray array = new JSONArray();
        try {
            for (EmergencyContact contact : emergencyContacts) {
                JSONObject object = new JSONObject();
                object.put("name", contact.name);
                object.put("number", contact.number);
                array.put(object);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error preparing emergency contacts", e);
        }
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putString(PREF_EMERGENCY_CONTACTS, array.toString())
                .apply();
    }

    private void updateEmergencyContactsUI() {
        if (emergencyContactsList == null || tvNoEmergencyContacts == null) return;

        emergencyContactsList.removeAllViews();
        tvNoEmergencyContacts.setVisibility(emergencyContacts.isEmpty() ? View.VISIBLE : View.GONE);

        for (int i = 0; i < emergencyContacts.size(); i++) {
            EmergencyContact contact = emergencyContacts.get(i);
            View row = getLayoutInflater().inflate(R.layout.item_emergency_contact, emergencyContactsList, false);
            TextView nameView = row.findViewById(R.id.tvEmergencyContactName);
            TextView numberView = row.findViewById(R.id.tvEmergencyContactNumber);
            MaterialButton deleteButton = row.findViewById(R.id.btnDeleteEmergencyContact);

            nameView.setText((i + 1) + ". " + contact.name);
            numberView.setText(contact.number);
            deleteButton.setOnClickListener(v -> {
                emergencyContacts.remove(contact);
                saveEmergencyContacts();
                updateEmergencyContactsUI();
                Toast.makeText(this, "Emergency contact deleted.", Toast.LENGTH_SHORT).show();
            });

            emergencyContactsList.addView(row);
        }

        if (tvEmergencyAlertMessage != null) {
            tvEmergencyAlertMessage.setText("Emergency message: " + EMERGENCY_ALERT_MESSAGE);
        }
        updateAiServerStatus("AI call status: Waiting for backend connection.", false);
    }

    private boolean isValidEmergencyNumber(String number) {
        return number.length() >= 10 && number.length() <= 15;
    }

    private String sanitizePhoneNumber(String number) {
        if (number == null) return "";
        String trimmed = number.trim();
        boolean hasPlus = trimmed.startsWith("+");
        String digitsOnly = trimmed.replaceAll("[^0-9]", "");
        return hasPlus ? "+" + digitsOnly : digitsOnly;
    }

    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }

    private String getLocalSecurityAnswer(String query) {
        String lower = query.toLowerCase();

        if (lower.contains("whatsapp")) {
            return buildWhatsAppScamAnswer();
        }

        if (lower.contains("hack") || lower.contains("hacked")) {
            return buildHackedPhoneAnswer();
        }

        if (lower.contains("otp")) {
            return buildOtpAnswer();
        }

        if (lower.contains("phishing") || lower.contains("fake")) {
            return buildPhishingAnswer();
        }

        if (lower.contains("otp") || lower.contains("bank") || lower.contains("payment")) {
            return buildPaymentFraudAnswer();
        }

        if (lower.contains("link") || lower.contains("url") || lower.contains("scan")) {
            return buildLinkSafetyAnswer();
        }

        for (Map.Entry<String, String> entry : securityKnowledgeBase.entrySet()) {
            if (lower.contains(entry.getKey())) {
                return entry.getValue();
            }
        }

        return "Risk:\n"
                + "Most mobile scams try to steal OTPs, passwords, bank details, or make you open a harmful link.\n\n"
                + "What to check:\n"
                + "1. Does the message create urgency or fear?\n"
                + "2. Does it offer free money, jobs, rewards, refunds, or account verification?\n"
                + "3. Does the link use a shortener like bit.ly or a strange domain?\n"
                + "4. Is someone asking for OTP, UPI PIN, CVV, password, screen sharing, or remote access?\n\n"
                + "What to do now:\n"
                + "Do not open suspicious links. Scan the link first, verify the sender from another trusted channel, and report dangerous links.\n\n"
                + "What not to do:\n"
                + "Do not share OTP, UPI PIN, passwords, Aadhaar details, card details, or install APK files from chat links.\n\n"
                + "When to report:\n"
                + "Report immediately if money was lost, OTP was shared, or the link asks for banking or identity details.";
    }

    private String formatDetailedAssistantAnswer(String query, String aiResponse) {
        String cleaned = aiResponse != null ? aiResponse.trim() : "";
        boolean tooShort = cleaned.length() < 220;
        boolean oneLine = !cleaned.contains("\n");
        boolean missingSections = !cleaned.toLowerCase().contains("risk")
                && !cleaned.toLowerCase().contains("what to check")
                && !cleaned.toLowerCase().contains("what to do");

        if (cleaned.isEmpty() || tooShort || oneLine || missingSections) {
            return getLocalSecurityAnswer(query)
                    + "\n\nWhy you are seeing this detailed answer:\n"
                    + (cleaned.isEmpty()
                    ? "Gemini did not return enough text, so Agnispere is showing full built-in security guidance."
                    : "Gemini gave a short reply: " + cleaned + "\nAgnispere expanded it with full security guidance so you get useful steps.");
        }

        return cleaned;
    }

    private String buildPhishingAnswer() {
        return "Risk:\n"
                + "Phishing is a fake message, website, or login page made to steal passwords, OTPs, bank details, or personal data.\n\n"
                + "What to check:\n"
                + "1. The domain should exactly match the real company website.\n"
                + "2. Fake pages often use urgent words like verify now, account blocked, prize, refund, KYC, or security alert.\n"
                + "3. Look for spelling mistakes, strange popups, and short links.\n"
                + "4. A real bank or company will not ask for OTP, UPI PIN, CVV, or password through chat.\n\n"
                + "What to do now:\n"
                + "Close the page, do not enter details, scan the link, and open the official app or website manually.\n\n"
                + "What not to do:\n"
                + "Do not login from the suspicious link and do not download APK files from it.\n\n"
                + "When to report:\n"
                + "Report it if the link asks for money, OTP, card details, passwords, or personal documents.";
    }

    private String buildPaymentFraudAnswer() {
        return "Risk:\n"
                + "Payment scams try to make you send money, reveal OTP, share UPI PIN, or approve a fake collect request.\n\n"
                + "What to check:\n"
                + "1. UPI PIN is only needed to send money, never to receive money.\n"
                + "2. Do not approve collect requests from unknown people.\n"
                + "3. Be careful with refund, lottery, job, courier, KYC, and investment messages.\n"
                + "4. Never install remote access apps when someone says they will help with payment.\n\n"
                + "What to do now:\n"
                + "Open your banking or UPI app directly, check transaction history, and contact the official bank helpline if money is lost.\n\n"
                + "What not to do:\n"
                + "Do not share OTP, UPI PIN, CVV, card number, net banking password, or screen sharing access.\n\n"
                + "When to report:\n"
                + "In India, call 1930 quickly for cyber fraud and report on cybercrime.gov.in.";
    }

    private String buildOtpAnswer() {
        return "Risk:\n"
                + "OTP theft can let someone login, transfer money, reset passwords, or take over accounts.\n\n"
                + "What to check:\n"
                + "1. No real bank, police officer, delivery agent, or company employee needs your OTP.\n"
                + "2. OTP messages usually say the purpose. If you did not request it, treat it as suspicious.\n"
                + "3. Fraudsters may call immediately after triggering an OTP request.\n\n"
                + "What to do now:\n"
                + "Do not share the OTP. Change the account password from a safe device and enable two-factor authentication.\n\n"
                + "What not to do:\n"
                + "Do not read OTP aloud, forward it, screenshot it, or type it into a link sent by chat.";
    }

    private String buildLinkSafetyAnswer() {
        return "Risk:\n"
                + "A suspicious link can open a fake login page, download malware, steal details, or redirect to a fake payment page.\n\n"
                + "What to check:\n"
                + "1. Avoid short links unless you trust the sender.\n"
                + "2. Check if the domain is real, for example company.com and not company-security-login.xyz.\n"
                + "3. HTTPS is good, but HTTPS alone does not mean safe.\n"
                + "4. Watch for words like free, win, claim, urgent, gift, hacked, blocked, KYC, or refund.\n\n"
                + "What to do now:\n"
                + "Paste the link in Agnispere scanner before opening. If it looks suspicious, do not click and report it.\n\n"
                + "What not to do:\n"
                + "Do not enter passwords, OTP, bank details, or download APK files from unknown links.";
    }

    private String buildHackedPhoneAnswer() {
        return "Risk:\n"
                + "A hacked phone may leak messages, OTPs, photos, banking data, location, or account access.\n\n"
                + "What to check:\n"
                + "1. Unknown apps, fast battery drain, popups, overheating, or data usage spikes.\n"
                + "2. Accessibility permissions given to unknown apps.\n"
                + "3. Device admin apps you do not recognize.\n"
                + "4. WhatsApp, Gmail, or banking logins from unknown devices.\n\n"
                + "What to do now:\n"
                + "Turn off internet, uninstall suspicious apps, remove unknown permissions, change passwords from another safe device, and enable two-factor authentication.\n\n"
                + "What not to do:\n"
                + "Do not keep using banking apps until the device is checked.\n\n"
                + "When to reset:\n"
                + "If you see unknown admin apps, remote control apps, or repeated account takeover signs, back up important files and factory reset.";
    }

    private String buildWhatsAppScamAnswer() {
        return "Risk:\n"
                + "WhatsApp scams often use trusted names, group messages, fake offers, investment links, job links, delivery updates, or account takeover tricks.\n\n"
                + "What to check:\n"
                + "1. Check the sender name and phone number.\n"
                + "2. Be careful if the message is forwarded or pressuring you to act fast.\n"
                + "3. Watch for short links, strange domains, APK files, or payment requests.\n"
                + "4. Any request for OTP, UPI PIN, screen sharing, or verification code is dangerous.\n\n"
                + "What to do now:\n"
                + "Do not click suspicious links. Call the person directly if the message claims to be urgent. Use Agnispere to scan the link.\n\n"
                + "What not to do:\n"
                + "Do not send money or OTP only because the message appears from a known contact. Their account may be compromised.";
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_CODE_POST_NOTIFICATIONS);
            }
        }
    }

    private void pasteFromClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null && clipboard.hasPrimaryClip()) {
            ClipData clip = clipboard.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0) {
                CharSequence text = clip.getItemAt(0).coerceToText(this);
                if (text != null) etLink.setText(text.toString());
            }
        }
    }

    private void processScannedValue(String value) {
        etLink.setText(value);
        isFromExternalIntent = false;
        startScan(value, true);
    }

    private void startScan(String url, boolean isExplicit) {
        resultBox.setVisibility(View.VISIBLE);
        llScamActions.setVisibility(View.GONE);
        tvResult.setText("Analyzing...");
        tvResult.setTextColor(Color.parseColor("#FFAA00"));
        tvScore.setText("Checking with deep scan engine...");
        
        if (url.startsWith("upi://")) {
            runOfflineCheck(url, isExplicit);
        } else {
            // Stronger AI: Always try Deep Analysis if not a known protocol
            runDeepAiAnalysis(url);
        }
    }

    private void checkWithSafeBrowsing(String url, boolean isExplicit) {
        try {
            JSONObject clientInfo = new JSONObject();
            clientInfo.put("clientId", "agnispere");
            clientInfo.put("clientVersion", "3.0");
            JSONObject threatEntry = new JSONObject();
            threatEntry.put("url", url);
            JSONObject threatInfo = new JSONObject();
            threatInfo.put("threatTypes", new JSONArray().put("MALWARE").put("SOCIAL_ENGINEERING"));
            threatInfo.put("platformTypes", new JSONArray().put("ANY_PLATFORM"));
            threatInfo.put("threatEntryTypes", new JSONArray().put("URL"));
            threatInfo.put("threatEntries", new JSONArray().put(threatEntry));
            JSONObject requestBody = new JSONObject();
            requestBody.put("client", clientInfo);
            requestBody.put("threatInfo", threatInfo);
            JsonObjectRequest request = new JsonObjectRequest(Request.Method.POST, SAFE_BROWSING_URL, requestBody, response -> handleSafeBrowsingResponse(url, response, isExplicit), error -> runOfflineCheck(url, isExplicit));
            requestQueue.add(request);
        } catch (Exception e) {
            tvResult.setText("Scan Error");
            tvScore.setText(e.getMessage());
        }
    }

    private void handleSafeBrowsingResponse(String url, JSONObject response, boolean isExplicit) {
        try {
            if (response.has("matches")) {
                saveHistory(url, "BLOCKED");
                showResult(false, "Dangerous Link", "Confirmed threat detected.");
                showScamAlertModal(url, "Cloud Database Match");
                showScamActions(url, "Cloud Database Match");
                reportDangerousLink(url, "Cloud Database Match");
            } else {
                runOfflineCheck(url, isExplicit);
            }
        } catch (Exception e) { tvResult.setText("Error"); }
    }

    private void runOfflineCheck(String url, boolean isExplicit) {
        String lower = url.toLowerCase();
        
        // Comprehensive Security Keywords
        boolean suspicious = lower.contains("bit.ly") || lower.contains("tinyurl") || lower.contains("t.co") || 
                             lower.contains("win") || lower.contains("gift") || lower.contains("prize") || 
                             lower.contains("lottery") || lower.contains("hacked") || lower.contains("blocked") || 
                             lower.contains("urgent") || lower.contains(".xyz") || lower.contains(".top") ||
                             (!url.startsWith("https") && url.startsWith("http"));

        if (url.startsWith("upi://")) {
            countSafe++; countTotal++;
            saveHistory(url, "SAFE");
            showResult(true, "Secure Payment Link", "Verified UPI protocol.");
            updateStats(); 
            if (isExplicit) openInChrome(url);
            return;
        }

        countTotal++;
        if (suspicious) { 
            countSuspicious++; 
            saveHistory(url, "SUSPICIOUS"); 
            showResult(false, "Suspicious", "Found high risk factors."); 
            showScamAlertModal(url, "Suspicious Pattern Found");
            showScamActions(url, "Suspicious Pattern");
            reportDangerousLink(url, "Suspicious Pattern");
        }
        else { 
            countSafe++; 
            saveHistory(url, "SAFE"); 
            showResult(true, "Secure Link", "No immediate threats found."); 
            updateStats();
            if (isExplicit) {
                openInChrome(url);
                if (isFromExternalIntent) new Handler(Looper.getMainLooper()).postDelayed(this::finish, 1000);
            }
        }
    }

    private void runDeepAiAnalysis(String url) {
        tvScore.setText("Agnispere AI is scrutinizing the link...");

        if (!hasGeminiKey()) {
            runOfflineCheck(url, true);
            return;
        }

        String prompt = "Analyze this link for potential security threats like phishing, malware, or scams. " +
                        "Look for suspicious patterns, weird top-level domains, or brand impersonation. " +
                        "Link: " + url + "\n\n" +
                        "Respond ONLY in this format:\n" +
                        "RESULT: [SAFE/SUSPICIOUS/DANGEROUS]\n" +
                        "SCORE: [0-100]\n" +
                        "REASON: [Short explanation]";

        requestGeminiText(prompt,
                aiResponse -> {
                    String normalized = aiResponse.toUpperCase();
                    if (normalized.contains("DANGEROUS") || normalized.contains("SUSPICIOUS")) {
                        boolean isDangerous = normalized.contains("DANGEROUS");
                        String reason = "AI Analysis: " + extractReason(aiResponse);
                        showResult(false, isDangerous ? "Dangerous (AI)" : "Suspicious (AI)", reason);
                        showScamAlertModal(url, "AI Threat Detection: " + reason);
                        showScamActions(url, "AI Detection");
                        saveHistory(url, isDangerous ? "BLOCKED" : "SUSPICIOUS");
                    } else {
                        showResult(true, "Verified Safe (AI)", "Our AI confirms this link appears secure.");
                        saveHistory(url, "SAFE");
                    }
                },
                errorMessage -> {
                    Log.e(TAG, "Gemini deep scan failed: " + errorMessage);
                    runOfflineCheck(url, true);
                });
    }

    private boolean hasGeminiKey() {
        return API_KEY != null && !API_KEY.trim().isEmpty() && !API_KEY.equals("YOUR_KEY_HERE");
    }

    private void requestGeminiText(String prompt, GeminiSuccessCallback successCallback, GeminiErrorCallback errorCallback) {
        try {
            AtomicBoolean completed = new AtomicBoolean(false);
            Handler timeoutHandler = new Handler(Looper.getMainLooper());
            Runnable timeoutRunnable = () -> {
                if (completed.compareAndSet(false, true)) {
                    errorCallback.onError("Gemini request timed out. Check internet or API access.");
                }
            };
            timeoutHandler.postDelayed(timeoutRunnable, 12000);

            JSONObject textPart = new JSONObject();
            textPart.put("text", prompt);

            JSONArray parts = new JSONArray();
            parts.put(textPart);

            JSONObject content = new JSONObject();
            content.put("parts", parts);

            JSONArray contents = new JSONArray();
            contents.put(content);

            JSONObject generationConfig = new JSONObject();
            generationConfig.put("temperature", 0.2);
            generationConfig.put("maxOutputTokens", 350);

            JSONObject requestBody = new JSONObject();
            requestBody.put("contents", contents);
            requestBody.put("generationConfig", generationConfig);

            JsonObjectRequest request = new JsonObjectRequest(
                    Request.Method.POST,
                    GEMINI_GENERATE_URL,
                    requestBody,
                    response -> {
                        if (!completed.compareAndSet(false, true)) return;
                        timeoutHandler.removeCallbacks(timeoutRunnable);
                        String text = extractGeminiResponseText(response);
                        if (text.isEmpty()) {
                            errorCallback.onError("Gemini returned an empty response.");
                        } else {
                            successCallback.onSuccess(text);
                        }
                    },
                    error -> {
                        if (!completed.compareAndSet(false, true)) return;
                        timeoutHandler.removeCallbacks(timeoutRunnable);
                        errorCallback.onError(formatVolleyError(error));
                    }
            ) {
                @Override
                public Map<String, String> getHeaders() {
                    Map<String, String> headers = new HashMap<>();
                    headers.put("Content-Type", "application/json");
                    headers.put("x-goog-api-key", API_KEY);
                    return headers;
                }
            };

            request.setRetryPolicy(new DefaultRetryPolicy(
                    10000,
                    0,
                    DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
            ));
            requestQueue.add(request);
        } catch (Exception e) {
            errorCallback.onError(e.getMessage() != null ? e.getMessage() : "Gemini request creation failed.");
        }
    }

    private String extractGeminiResponseText(JSONObject response) {
        try {
            JSONArray candidates = response.getJSONArray("candidates");
            if (candidates.length() == 0) return "";

            JSONObject content = candidates.getJSONObject(0).getJSONObject("content");
            JSONArray parts = content.getJSONArray("parts");
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.getJSONObject(i);
                if (part.has("text")) {
                    builder.append(part.getString("text"));
                }
            }
            return builder.toString().trim();
        } catch (Exception e) {
            Log.e(TAG, "Unable to parse Gemini response", e);
            return "";
        }
    }

    private String formatVolleyError(VolleyError error) {
        if (error == null) return "Unknown network error.";
        if (error.networkResponse != null) {
            String details = "";
            try {
                if (error.networkResponse.data != null && error.networkResponse.data.length > 0) {
                    String body = new String(error.networkResponse.data);
                    JSONObject object = new JSONObject(body);
                    details = object.optString("error", "");
                    JSONArray missingEnv = object.optJSONArray("missingEnv");
                    if (missingEnv != null && missingEnv.length() > 0) {
                        details = details + " Missing: " + missingEnv.join(", ");
                    }
                }
            } catch (Exception ignored) {
            }
            return "HTTP " + error.networkResponse.statusCode + (details.isEmpty() ? "." : ". " + details);
        }
        if (error.getMessage() != null) {
            return error.getMessage();
        }
        return error.getClass().getSimpleName();
    }

    private interface GeminiSuccessCallback {
        void onSuccess(String text);
    }

    private interface GeminiErrorCallback {
        void onError(String message);
    }

    private String extractReason(String aiResponse) {
        try {
            int index = aiResponse.indexOf("REASON:");
            if (index != -1) return aiResponse.substring(index + 7).trim();
        } catch (Exception e) {}
        return "Unknown threat pattern detected.";
    }

    private void showScamAlertModal(String url, String reason) {
        new AlertDialog.Builder(this)
                .setTitle("🚨 Agnispere: Scam Alert!")
                .setMessage("Dangerous link detected!\nReason: " + reason + "\n\nURL: " + url + "\n\nOpening this link may steal your data or money.")
                .setPositiveButton("Keep Me Safe", null)
                .setNegativeButton("Open Anyway", (dialog, which) -> openInChrome(url))
                .setIcon(android.R.drawable.ic_dialog_alert)
                .show();
    }

    private void showScamActions(String url, String reason) {
        llScamActions.setVisibility(View.VISIBLE);
        btnOpenAnyway.setOnClickListener(v -> openInChrome(url));
        btnReportScamResult.setOnClickListener(v -> {
            reportDangerousLink(url, reason);
            Toast.makeText(this, "Link reported successfully", Toast.LENGTH_SHORT).show();
        });
    }

    private void openInChrome(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.setPackage("com.android.chrome");
            startActivity(intent);
        } catch (Exception e) {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        }
    }

    private void showResult(boolean safe, String title, String details) {
        resultBox.setVisibility(View.VISIBLE);
        tvResult.setText(title);
        tvResult.setTextColor(safe ? Color.parseColor("#00E676") : Color.parseColor("#FF5252"));
        tvScore.setText(details);
    }

    private void startPulsatingShield() {
        View shield = findViewById(R.id.viewShieldGlow);
        if (shield != null) {
            android.view.animation.Animation pulse = android.view.animation.AnimationUtils.loadAnimation(this, R.anim.pulsate);
            shield.startAnimation(pulse);
        }
    }

    private void updateStats() {
        statTotal.setText(String.valueOf(countTotal));
        statBlocked.setText(String.valueOf(countBlocked));
        statSuspicious.setText(String.valueOf(countSuspicious));
        statReports.setText(String.valueOf(countReports));
        
        // Update Security Score visually
        updateSecurityScore();
        saveStats();
    }

    private void updateSecurityScore() {
        if (tvSecurityScore != null) {
            int score = calculateSecurityScore();
            tvSecurityScore.setText(score + "%");
            if (score < 50) tvSecurityScore.setTextColor(Color.parseColor("#FF5252"));
            else if (score < 80) tvSecurityScore.setTextColor(Color.parseColor("#FFB300"));
            else tvSecurityScore.setTextColor(Color.parseColor("#00E676"));
        }
    }

    private int calculateSecurityScore() {
        if (countTotal == 0) return 100;
        double riskRatio = (double) (countBlocked + countSuspicious) / countTotal;
        int score = (int) (100 - (riskRatio * 100));
        return Math.max(0, Math.min(100, score));
    }

    private void saveStats() {
        SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
        editor.putInt("total", countTotal); editor.putInt("blocked", countBlocked);
        editor.putInt("suspicious", countSuspicious); editor.putInt("safe", countSafe);
        editor.putInt("reports", countReports); editor.apply();
    }

    private void loadStats() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        countTotal = prefs.getInt("total", 0); countBlocked = prefs.getInt("blocked", 0);
        countSuspicious = prefs.getInt("suspicious", 0); countSafe = prefs.getInt("safe", 0);
        countReports = prefs.getInt("reports", 0); updateStats();
    }

    private void saveHistory(String url, String result) {
        historyItems.add(0, new String[]{url, result});
        updateHistoryUI();
        saveScanToFirebase(url, result);
        saveLocalHistory();
    }

    private void reportDangerousLink(String url, String reason) {
        if (!reportedLinks.contains(url)) {
            countReports++;
            updateStats();
            reportedLinks.add(0, url + " (" + reason + ")");
            updateReportListUI();
            saveReportedLinks();
            if (reportsRef != null) {
                HashMap<String, Object> data = new HashMap<>();
                data.put("url", url);
                data.put("reason", reason);
                data.put("timestamp", System.currentTimeMillis());
                reportsRef.push().setValue(data);
            }
        }
    }

    private void updateReportListUI() {
        if (reportListProfile == null) return;
        reportListProfile.removeAllViews();
        if (reportedLinks.isEmpty()) {
            tvNoReportsProfile.setVisibility(View.VISIBLE);
            return;
        }
        tvNoReportsProfile.setVisibility(View.GONE);
        for (String link : reportedLinks) {
            View view = getLayoutInflater().inflate(R.layout.item_history, null);
            ((TextView)view.findViewById(R.id.tvHistoryUrl)).setText(link);
            TextView status = view.findViewById(R.id.tvHistoryStatus);
            status.setText("REPORTED");
            status.setTextColor(Color.parseColor("#FF5252"));
            reportListProfile.addView(view);
        }
    }

    private void saveReportedLinks() {
        try {
            JSONArray array = new JSONArray();
            for (String link : reportedLinks) array.put(link);
            FileOutputStream fos = openFileOutput(REPORTS_FILE, Context.MODE_PRIVATE);
            fos.write(array.toString().getBytes()); fos.close();
        } catch (Exception e) { Log.e(TAG, "Error saving reported links", e); }
    }

    private void loadReportedLinks() {
        try {
            FileInputStream fis = openFileInput(REPORTS_FILE);
            BufferedReader reader = new BufferedReader(new InputStreamReader(fis));
            StringBuilder sb = new StringBuilder(); String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            fis.close();
            JSONArray array = new JSONArray(sb.toString()); 
            reportedLinks.clear();
            for (int i = 0; i < array.length(); i++) reportedLinks.add(array.getString(i));
            updateReportListUI();
        } catch (Exception e) {}
    }

    private void saveLocalHistory() {
        try {
            JSONArray array = new JSONArray();
            for (String[] item : historyItems) {
                JSONObject obj = new JSONObject();
                obj.put("url", item[0]); obj.put("result", item[1]);
                array.put(obj);
            }
            FileOutputStream fos = openFileOutput(HISTORY_FILE, Context.MODE_PRIVATE);
            fos.write(array.toString().getBytes()); fos.close();
        } catch (Exception e) { Log.e(TAG, "Error saving local history", e); }
    }

    private void loadLocalHistory() {
        try {
            FileInputStream fis = openFileInput(HISTORY_FILE);
            BufferedReader reader = new BufferedReader(new InputStreamReader(fis));
            StringBuilder sb = new StringBuilder(); String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            fis.close();
            JSONArray array = new JSONArray(sb.toString()); historyItems.clear();
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                historyItems.add(new String[]{obj.getString("url"), obj.getString("result")});
            }
            updateHistoryUI();
        } catch (java.io.FileNotFoundException e) {} catch (Exception e) { Log.e(TAG, "Error loading local history", e); }
    }

    private void saveScanToFirebase(String url, String result) {
        if (scansRef != null) {
            HashMap<String, Object> scanData = new HashMap<>();
            scanData.put("url", url); scanData.put("result", result);
            scanData.put("timestamp", System.currentTimeMillis()); scansRef.push().setValue(scanData);
        }
    }

    private void updateHistoryUI() {
        if (historyListHome != null) historyListHome.removeAllViews();
        if (historyListMain != null) historyListMain.removeAllViews();

        if (historyItems.isEmpty()) {
            if (tvNoHistoryHome != null) tvNoHistoryHome.setVisibility(View.VISIBLE);
            if (tvNoHistoryMain != null) tvNoHistoryMain.setVisibility(View.VISIBLE);
            return;
        }
        if (tvNoHistoryHome != null) tvNoHistoryHome.setVisibility(View.GONE);
        if (tvNoHistoryMain != null) tvNoHistoryMain.setVisibility(View.GONE);

        for (String[] item : historyItems) {
            if (historyListHome != null) {
                View viewHome = getLayoutInflater().inflate(R.layout.item_history, null);
                setupHistoryItem(viewHome, item);
                historyListHome.addView(viewHome);
            }
            if (historyListMain != null) {
                View viewMain = getLayoutInflater().inflate(R.layout.item_history, null);
                setupHistoryItem(viewMain, item);
                historyListMain.addView(viewMain);
            }
        }
    }

    private void setupHistoryItem(View view, String[] item) {
        TextView urlView = view.findViewById(R.id.tvHistoryUrl);
        TextView statusView = view.findViewById(R.id.tvHistoryStatus);
        urlView.setText(item[0]); statusView.setText(item[1]);
        if (item[1].equals("BLOCKED")) statusView.setTextColor(Color.parseColor("#FF5252"));
        else if (item[1].equals("SUSPICIOUS")) statusView.setTextColor(Color.parseColor("#FFB300"));
        else statusView.setTextColor(Color.parseColor("#00C853"));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQUEST_CODE_EMERGENCY_PERMISSIONS) {
            boolean granted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    granted = false;
                    break;
                }
            }

            if (granted) {
                triggerEmergencyAlert();
            } else {
                Toast.makeText(this, "SMS permission is required for emergency alerts.", Toast.LENGTH_LONG).show();
            }
        }
    }

    private static class EmergencyContact {
        private final String name;
        private final String number;

        private EmergencyContact(String name, String number) {
            this.name = name;
            this.number = number;
        }
    }

}
