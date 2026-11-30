package edu.uga.cs.letsgo;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import android.content.Intent;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

/**
 * Handles email/password authentication and the signed-in home screen.
 */
public class MainActivity extends AppCompatActivity {

    private static final long INITIAL_RIDE_POINTS = 20L;

    private FirebaseAuth auth;
    private EditText emailInput;
    private EditText passwordInput;
    private TextView statusText;

    private DatabaseReference currentProfileRef;
    private ValueEventListener profileListener;
    private TextView pointsText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        auth = FirebaseAuth.getInstance();

        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) {
            showLoginScreen();
        } else {
            loadOrCreateProfile(currentUser);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        attachProfileListener();
    }

    @Override
    protected void onStop() {
        removeProfileListener();
        super.onStop();
    }

    private void showLoginScreen() {
        setContentView(R.layout.activity_main);

        emailInput = findViewById(R.id.emailInput);
        passwordInput = findViewById(R.id.passwordInput);
        statusText = findViewById(R.id.statusText);

        Button loginButton = findViewById(R.id.loginButton);
        Button registerButton = findViewById(R.id.registerButton);

        loginButton.setOnClickListener(view -> logIn());
        registerButton.setOnClickListener(view -> register());
    }

    private void logIn() {
        String email = emailInput.getText().toString().trim();
        String password = passwordInput.getText().toString();

        if (email.isEmpty() || password.isEmpty()) {
            showMessage("Enter your email and password.", true);
            return;
        }

        auth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        loadOrCreateProfile(auth.getCurrentUser());
                    } else {
                        showAuthError(task.getException());
                    }
                });
    }

    private void register() {
        String email = emailInput.getText().toString().trim();
        String password = passwordInput.getText().toString();

        if (email.isEmpty() || password.isEmpty()) {
            showMessage("Enter your email and password.", true);
            return;
        }

        auth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        loadOrCreateProfile(auth.getCurrentUser());
                    } else {
                        showAuthError(task.getException());
                    }
                });
    }

    /**
     * Loads the user's profile or creates one with the starting point balance.
     */
    private void loadOrCreateProfile(FirebaseUser user) {
        if (user == null) {
            showLoginScreen();
            return;
        }

        DatabaseReference profileRef = FirebaseDatabase.getInstance()
                .getReference("users")
                .child(user.getUid());

        profileRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    createProfile(user, profileRef);
                } else if (!snapshot.hasChild("ridePoints")) {
                    profileRef.child("ridePoints")
                            .setValue(INITIAL_RIDE_POINTS)
                            .addOnCompleteListener(MainActivity.this, task -> {
                                if (task.isSuccessful()) {
                                    showHomeScreen(user, profileRef);
                                } else {
                                    showMessage(
                                            "Couldn't save your ride points. Check your database rules.",
                                            true
                                    );
                                }
                            });
                } else {
                    showHomeScreen(user, profileRef);
                }
            }

            @Override
            public void onCancelled(DatabaseError error) {
                showMessage(
                        "Couldn't load your profile. Check your database rules.",
                        true
                );
            }
        });
    }

    private void createProfile(FirebaseUser user, DatabaseReference profileRef) {
        Map<String, Object> profile = new HashMap<>();
        profile.put("email", user.getEmail());
        profile.put("ridePoints", INITIAL_RIDE_POINTS);

        profileRef.setValue(profile)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        showHomeScreen(user, profileRef);
                    } else {
                        showMessage(
                                "Couldn't create your profile. Check your database rules.",
                                true
                        );
                    }
                });
    }

    private void showHomeScreen(FirebaseUser user, DatabaseReference profileRef) {
        removeProfileListener();

        setContentView(R.layout.activity_home);

        TextView welcomeText = findViewById(R.id.welcomeText);
        TextView emailText = findViewById(R.id.emailText);
        pointsText = findViewById(R.id.pointsText);
        Button logoutButton = findViewById(R.id.logoutButton);

        Button browseOffersButton = findViewById(R.id.browseOffersButton);
        Button browseRequestsButton = findViewById(R.id.browseRequestsButton);

        browseOffersButton.setOnClickListener(
                view -> openRideList(Ride.TYPE_OFFER)
        );
        browseRequestsButton.setOnClickListener(
                view -> openRideList(Ride.TYPE_REQUEST)
        );

        Button offerRideButton = findViewById(R.id.offerRideButton);
        Button requestRideButton = findViewById(R.id.requestRideButton);

        offerRideButton.setOnClickListener(
                view -> openRideForm(Ride.TYPE_OFFER)
        );
        requestRideButton.setOnClickListener(
                view -> openRideForm(Ride.TYPE_REQUEST)
        );

        welcomeText.setText("Welcome!");
        emailText.setText(user.getEmail());

        currentProfileRef = profileRef;
        attachProfileListener();

        logoutButton.setOnClickListener(view -> {
            removeProfileListener();
            currentProfileRef = null;
            auth.signOut();
            showLoginScreen();
        });

        Button myRidesButton = findViewById(R.id.myRidesButton);
        myRidesButton.setOnClickListener(view -> {
            Intent intent = new Intent(this, MyRidesActivity.class);
            startActivity(intent);
        });
    }

    private void openRideList(String rideType) {
        Intent intent = new Intent(this, RideListActivity.class);
        intent.putExtra(RideListActivity.EXTRA_RIDE_TYPE, rideType);
        startActivity(intent);
    }

    private void openRideForm(String rideType) {
        Intent intent = new Intent(this, RideFormActivity.class);
        intent.putExtra(RideFormActivity.EXTRA_RIDE_TYPE, rideType);
        startActivity(intent);
    }

    private void attachProfileListener() {
        if (currentProfileRef == null || pointsText == null || profileListener != null) {
            return;
        }

        profileListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                Long points = snapshot.child("ridePoints").getValue(Long.class);
                pointsText.setText((points == null ? 0L : points) + " points");
            }

            @Override
            public void onCancelled(DatabaseError error) {
                pointsText.setText("Couldn't load points");
            }
        };

        currentProfileRef.addValueEventListener(profileListener);
    }

    private void removeProfileListener() {
        if (currentProfileRef != null && profileListener != null) {
            currentProfileRef.removeEventListener(profileListener);
            profileListener = null;
        }
    }

    private void showAuthError(Exception exception) {
        if (exception instanceof FirebaseAuthUserCollisionException) {
            showMessage("An account with this email already exists.", true);
        } else if (exception instanceof FirebaseAuthWeakPasswordException) {
            showMessage("Choose a password with at least 6 characters.", true);
        } else if (exception instanceof FirebaseAuthInvalidCredentialsException) {
            showMessage("Check that your email and password are valid.", true);
        } else {
            showMessage(
                    "Couldn't complete that request. Check your connection and try again.",
                    true
            );
        }
    }

    private void showMessage(String message, boolean isError) {
        if (statusText == null) {
            showLoginScreen();
        }

        statusText.setText(message);
        statusText.setTextColor(
                Color.parseColor(isError ? "#B3261E" : "#146C2E")
        );
        statusText.setVisibility(View.VISIBLE);
    }
}