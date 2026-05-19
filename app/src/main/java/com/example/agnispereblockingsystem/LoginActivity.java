package com.example.agnispereblockingsystem;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;

public class LoginActivity extends AppCompatActivity {

    private static final String TAG = "GoogleLogin";

    private SharedPreferences prefs;
    private FirebaseAuth firebaseAuth;
    private GoogleSignInClient googleSignInClient;
    private DatabaseReference usersRef;

    private final ActivityResultLauncher<Intent> googleSignInLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (result.getData() == null) {
                            Toast.makeText(this, "Google sign-in cancelled", Toast.LENGTH_SHORT).show();
                            return;
                        }

                        Task<GoogleSignInAccount> task =
                                GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                        handleSignInResult(task);
                    }
            );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = getSharedPreferences("agnispere", MODE_PRIVATE);
        firebaseAuth = FirebaseAuth.getInstance();
        
        usersRef = FirebaseDatabase
                .getInstance("https://agnispereblockingsystem-9e8be-default-rtdb.asia-southeast1.firebasedatabase.app/")
                .getReference("users");

        if (prefs.getBoolean("logged_in", false)) {
            goToMain();
            return;
        }

        setContentView(R.layout.activity_login);

        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(R.string.default_web_client_id))
                .requestEmail()
                .build();

        googleSignInClient = GoogleSignIn.getClient(this, gso);

        MaterialButton btnGoogleLogin = findViewById(R.id.btnGoogleLogin);
        MaterialButton btnSkip = findViewById(R.id.btnSkipLogin);

        btnGoogleLogin.setOnClickListener(v -> signInWithGoogle());

        btnSkip.setOnClickListener(v -> {
            prefs.edit()
                    .putBoolean("logged_in", true)
                    .putBoolean("is_guest", true)
                    .putString("user_name", "Guest User")
                    .putString("user_email", "guest@agnispere.secure")
                    .putString("user_id", "GUEST_" + System.currentTimeMillis() / 1000)
                    .apply();
            goToMain();
        });
    }

    private void signInWithGoogle() {
        Intent signInIntent = googleSignInClient.getSignInIntent();
        googleSignInLauncher.launch(signInIntent);
    }

    private void handleSignInResult(Task<GoogleSignInAccount> completedTask) {
        try {
            GoogleSignInAccount account = completedTask.getResult(ApiException.class);
            if (account == null) {
                Toast.makeText(this, "Google account not found", Toast.LENGTH_SHORT).show();
                return;
            }
            firebaseAuthWithGoogle(account.getIdToken());
        } catch (ApiException e) {
            Toast.makeText(this, "Google sign-in failed: " + e.getStatusCode(), Toast.LENGTH_LONG).show();
            Log.e(TAG, "Google sign-in failed code: " + e.getStatusCode(), e);
        }
    }

    private void firebaseAuthWithGoogle(String idToken) {
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        firebaseAuth.signInWithCredential(credential)
                .addOnCompleteListener(this, this::handleFirebaseAuthResult);
    }

    private void handleFirebaseAuthResult(@NonNull Task<AuthResult> task) {
        if (!task.isSuccessful()) {
            Toast.makeText(this, "Firebase auth failed", Toast.LENGTH_LONG).show();
            if (task.getException() != null) {
                Log.e(TAG, "Firebase auth failed", task.getException());
            }
            return;
        }

        FirebaseUser user = firebaseAuth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "User not found after login", Toast.LENGTH_SHORT).show();
            return;
        }

        String name = user.getDisplayName() != null ? user.getDisplayName() : "Google User";
        String email = user.getEmail() != null ? user.getEmail() : "No email";
        String userId = user.getUid();

        HashMap<String, Object> userMap = new HashMap<>();
        userMap.put("name", name);
        userMap.put("email", email);
        userMap.put("uid", userId);
        userMap.put("accountType", "Google Account");
        userMap.put("loginTime", System.currentTimeMillis());

        usersRef.child(userId).setValue(userMap)
                .addOnSuccessListener(unused -> {
                    prefs.edit()
                            .putBoolean("logged_in", true)
                            .putBoolean("is_guest", false)
                            .putString("user_name", name)
                            .putString("user_email", email)
                            .putString("user_id", userId)
                            .apply();

                    Toast.makeText(this, "Login successful", Toast.LENGTH_SHORT).show();
                    goToMain();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Database save failed", e);
                    goToMain();
                });
    }

    private void goToMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
