package edu.uga.cs.letsgo;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;

/**
 * Displays available ride offers or requests and lets a user accept one.
 */
public class RideListActivity extends AppCompatActivity {

    public static final String EXTRA_RIDE_TYPE = "rideType";

    private ListView ridesList;
    private ProgressBar loadingProgress;
    private TextView listTitle;
    private TextView listSubtitle;
    private TextView listStatus;

    private final ArrayList<Ride> displayedRides = new ArrayList<>();
    private final ArrayList<String> displayRows = new ArrayList<>();

    private ArrayAdapter<String> adapter;
    private DatabaseReference ridesReference;
    private ValueEventListener ridesListener;
    private String rideType;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ride_list);

        listTitle = findViewById(R.id.listTitle);
        listSubtitle = findViewById(R.id.listSubtitle);
        listStatus = findViewById(R.id.listStatus);
        loadingProgress = findViewById(R.id.loadingProgress);
        ridesList = findViewById(R.id.ridesList);
        Button backButton = findViewById(R.id.backButton);

        rideType = getIntent().getStringExtra(EXTRA_RIDE_TYPE);
        if (!Ride.TYPE_REQUEST.equals(rideType)) {
            rideType = Ride.TYPE_OFFER;
        }

        if (Ride.TYPE_REQUEST.equals(rideType)) {
            listTitle.setText("Available Ride Requests");
            listSubtitle.setText("Tap a request to accept it as a driver.");
        } else {
            listTitle.setText("Available Ride Offers");
            listSubtitle.setText("Tap an offer to accept it as a rider.");
        }

        adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_list_item_1,
                displayRows
        );
        ridesList.setAdapter(adapter);

        ridesList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < displayedRides.size()) {
                confirmAccept(displayedRides.get(position));
            }
        });

        backButton.setOnClickListener(view -> finish());

        ridesReference = FirebaseDatabase.getInstance()
                .getReference("rides");
    }

    @Override
    protected void onStart() {
        super.onStart();
        attachRidesListener();
    }

    @Override
    protected void onStop() {
        removeRidesListener();
        super.onStop();
    }

    private void attachRidesListener() {
        if (ridesListener != null) {
            return;
        }

        loadingProgress.setVisibility(View.VISIBLE);
        listStatus.setVisibility(View.GONE);

        ridesListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                updateRideList(snapshot);
            }

            @Override
            public void onCancelled(DatabaseError error) {
                loadingProgress.setVisibility(View.GONE);
                listStatus.setText("Couldn't load rides. Check your database rules.");
                listStatus.setVisibility(View.VISIBLE);
            }
        };

        ridesReference.addValueEventListener(ridesListener);
    }

    private void removeRidesListener() {
        if (ridesListener != null && ridesReference != null) {
            ridesReference.removeEventListener(ridesListener);
            ridesListener = null;
        }
    }

    private void updateRideList(DataSnapshot snapshot) {
        displayedRides.clear();
        displayRows.clear();

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();

        for (DataSnapshot rideSnapshot : snapshot.getChildren()) {
            Ride ride = rideSnapshot.getValue(Ride.class);

            if (ride == null || ride.id == null) {
                continue;
            }

            boolean isAvailable = Ride.STATUS_AVAILABLE.equals(ride.status);
            boolean isCorrectType = rideType.equals(ride.type);
            boolean isNotMyOwnRide = currentUser == null
                    || !currentUser.getUid().equals(ride.ownerUid);

            if (isAvailable && isCorrectType && isNotMyOwnRide) {
                displayedRides.add(ride);
            }
        }

        Collections.sort(
                displayedRides,
                Comparator.comparingLong(ride -> ride.rideTimeMillis)
        );

        for (Ride ride : displayedRides) {
            displayRows.add(formatRide(ride));
        }

        adapter.notifyDataSetChanged();
        loadingProgress.setVisibility(View.GONE);

        if (displayedRides.isEmpty()) {
            listStatus.setText("No available rides right now.");
            listStatus.setVisibility(View.VISIBLE);
        } else {
            listStatus.setVisibility(View.GONE);
        }
    }

    private String formatRide(Ride ride) {
        SimpleDateFormat dateFormat = new SimpleDateFormat(
                "EEE, MMM d, yyyy 'at' h:mm a",
                Locale.getDefault()
        );

        return ride.fromLocation + " → " + ride.destination
                + "\n" + dateFormat.format(new Date(ride.rideTimeMillis))
                + "\nPosted by: " + ride.ownerEmail
                + " · " + ride.pointsCost + " points";
    }

    private void confirmAccept(Ride ride) {
        new AlertDialog.Builder(this)
                .setTitle("Accept this ride?")
                .setMessage(
                        ride.fromLocation + " → " + ride.destination
                                + "\n" + formatRide(ride).split("\n")[1]
                                + "\nCost: " + ride.pointsCost + " points"
                )
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Accept", (dialog, which) -> acceptRide(ride))
                .show();
    }

    private void acceptRide(Ride ride) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();

        if (currentUser == null) {
            Toast.makeText(this, "Please log in again.", Toast.LENGTH_SHORT).show();
            return;
        }

        DatabaseReference rideReference =
                ridesReference.child(ride.id);

        rideReference.runTransaction(new Transaction.Handler() {
            @Override
            public Transaction.Result doTransaction(MutableData currentData) {
                Ride currentRide = currentData.getValue(Ride.class);

                if (currentRide == null
                        || !Ride.STATUS_AVAILABLE.equals(currentRide.status)
                        || currentUser.getUid().equals(currentRide.ownerUid)) {
                    return Transaction.abort();
                }

                currentRide.status = Ride.STATUS_ACCEPTED;

                if (Ride.TYPE_OFFER.equals(currentRide.type)) {
                    currentRide.riderUid = currentUser.getUid();
                    currentRide.riderEmail = currentUser.getEmail();
                } else {
                    currentRide.driverUid = currentUser.getUid();
                    currentRide.driverEmail = currentUser.getEmail();
                }

                currentData.setValue(currentRide);
                return Transaction.success(currentData);
            }

            @Override
            public void onComplete(
                    DatabaseError error,
                    boolean committed,
                    DataSnapshot currentData
            ) {
                if (error != null) {
                    Toast.makeText(
                            RideListActivity.this,
                            "Couldn't accept the ride. Check your connection.",
                            Toast.LENGTH_SHORT
                    ).show();
                } else if (committed) {
                    Toast.makeText(
                            RideListActivity.this,
                            "Ride accepted.",
                            Toast.LENGTH_SHORT
                    ).show();
                } else {
                    Toast.makeText(
                            RideListActivity.this,
                            "That ride is no longer available.",
                            Toast.LENGTH_SHORT
                    ).show();
                }
            }
        });
    }
}