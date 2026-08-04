package com.example.agnispereblockingsystem;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.android.material.button.MaterialButton;

public class LoginActivity extends AppCompatActivity {
    private static final String GOOGLE_WEB_CLIENT_ID = "628960620345-seopkk18343kv66scclkqd0j8hifn3pd.apps.googleusercontent.com";
    private SharedPreferences prefs;
    private GoogleSignInClient googleSignInClient;

    private final ActivityResultLauncher<Intent> googleSignInLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getData() == null) {
                    Toast.makeText(this, "Google sign-in cancelled", Toast.LENGTH_SHORT).show();
                    return;
                }
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                handleSignInResult(task);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("agnispere", MODE_PRIVATE);
        if (prefs.getBoolean("logged_in", false)) { goToMain(); return; }
        setContentView(R.layout.activity_login);

        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(GOOGLE_WEB_CLIENT_ID)
                .requestEmail()
                .build();
        googleSignInClient = GoogleSignIn.getClient(this, gso);

        MaterialButton btnGoogleLogin = findViewById(R.id.btnGoogleLogin);
        MaterialButton btnSkip = findViewById(R.id.btnSkipLogin);
        btnGoogleLogin.setOnClickListener(v -> googleSignInLauncher.launch(googleSignInClient.getSignInIntent()));
        btnSkip.setOnClickListener(v -> {
            String userId = "GUEST_" + System.currentTimeMillis() / 1000;
            prefs.edit().putBoolean("logged_in", true).putBoolean("is_guest", true)
                    .putString("user_name", "Guest User").putString("user_email", "guest@agnispere.secure")
                    .putString("user_id", userId).apply();
            BackendApi.upsertUser(this, userId, "Guest User", "guest@agnispere.secure", "Guest");
            goToMain();
        });
    }

    private void handleSignInResult(Task<GoogleSignInAccount> task) {
        try {
            GoogleSignInAccount account = task.getResult(ApiException.class);
            if (account == null) { Toast.makeText(this, "Google account not found", Toast.LENGTH_SHORT).show(); return; }
            String name = account.getDisplayName() == null ? "Google User" : account.getDisplayName();
            String email = account.getEmail() == null ? "" : account.getEmail();
            String userId = account.getId() == null ? "GOOGLE_" + System.currentTimeMillis() : account.getId();
            prefs.edit().putBoolean("logged_in", true).putBoolean("is_guest", false)
                    .putString("user_name", name).putString("user_email", email).putString("user_id", userId).apply();
            BackendApi.upsertUser(this, userId, name, email, "Google Account");
            Toast.makeText(this, "Login successful", Toast.LENGTH_SHORT).show();
            goToMain();
        } catch (ApiException exception) {
            Toast.makeText(this, "Google sign-in failed: " + exception.getStatusCode(), Toast.LENGTH_LONG).show();
        }
    }

    private void goToMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}

