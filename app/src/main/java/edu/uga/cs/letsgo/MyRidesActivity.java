package edu.uga.cs.letsgo;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.database.ServerValue;
import java.util.HashMap;
import java.util.Map;

import android.content.Intent;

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
 * Shows rides involving the signed-in user.
 */
public class MyRidesActivity extends AppCompatActivity {

    private ListView myRidesList;
    private ProgressBar myRidesProgress;
    private TextView myRidesStatus;

    private final ArrayList<Ride> displayedRides = new ArrayList<>();
    private final ArrayList<String> displayRows = new ArrayList<>();

    private ArrayAdapter<String> adapter;
    private DatabaseReference ridesReference;
    private ValueEventListener ridesListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_rides);

        myRidesList = findViewById(R.id.myRidesList);
        myRidesProgress = findViewById(R.id.myRidesProgress);
        myRidesStatus = findViewById(R.id.myRidesStatus);
        Button backButton = findViewById(R.id.myRidesBackButton);

        adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_list_item_1,
                displayRows
        );
        myRidesList.setAdapter(adapter);

        myRidesList.setOnItemClickListener((parent, view, position, id) -> {
            if (position < displayedRides.size()) {
                showRideAction(displayedRides.get(position));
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

        myRidesProgress.setVisibility(View.VISIBLE);
        myRidesStatus.setVisibility(View.GONE);

        ridesListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                updateRideList(snapshot);
            }

            @Override
            public void onCancelled(DatabaseError error) {
                myRidesProgress.setVisibility(View.GONE);
                myRidesStatus.setText("Couldn't load your rides.");
                myRidesStatus.setVisibility(View.VISIBLE);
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
        if (currentUser == null) {
            myRidesProgress.setVisibility(View.GONE);
            myRidesStatus.setText("Please log in again.");
            myRidesStatus.setVisibility(View.VISIBLE);
            adapter.notifyDataSetChanged();
            return;
        }

        String currentUid = currentUser.getUid();

        for (DataSnapshot rideSnapshot : snapshot.getChildren()) {
            Ride ride = rideSnapshot.getValue(Ride.class);

            if (ride == null || ride.id == null) {
                continue;
            }

            boolean involvesUser =
                    currentUid.equals(ride.ownerUid)
                            || currentUid.equals(ride.driverUid)
                            || currentUid.equals(ride.riderUid);

            boolean isRelevantStatus =
                    Ride.STATUS_AVAILABLE.equals(ride.status)
                            || Ride.STATUS_ACCEPTED.equals(ride.status)
                            || Ride.STATUS_COMPLETED.equals(ride.status);

            if (involvesUser && isRelevantStatus) {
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
        myRidesProgress.setVisibility(View.GONE);

        if (displayedRides.isEmpty()) {
            myRidesStatus.setText("You don't have any rides yet.");
            myRidesStatus.setVisibility(View.VISIBLE);
        } else {
            myRidesStatus.setVisibility(View.GONE);
        }
    }

    private String formatRide(Ride ride) {
        SimpleDateFormat dateFormat = new SimpleDateFormat(
                "EEE, MMM d, yyyy 'at' h:mm a",
                Locale.getDefault()
        );

        String rideTypeText = Ride.TYPE_REQUEST.equals(ride.type)
                ? "REQUEST"
                : "OFFER";

        String statusText;
        if (Ride.STATUS_AVAILABLE.equals(ride.status)) {
            statusText = "Available";
        } else if (Ride.STATUS_ACCEPTED.equals(ride.status)) {
            statusText = "Accepted";
        } else {
            statusText = "Completed";
        }

        return rideTypeText + " · " + statusText
                + "\n" + ride.fromLocation + " → " + ride.destination
                + "\n" + dateFormat.format(new Date(ride.rideTimeMillis))
                + "\n" + ride.pointsCost + " points";
    }

    private void showRideAction(Ride ride) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            return;
        }

        boolean isOwner = currentUser.getUid().equals(ride.ownerUid);

        if (isOwner && Ride.STATUS_AVAILABLE.equals(ride.status)) {
            new AlertDialog.Builder(this)
                    .setTitle("Manage your ride")
                    .setMessage(ride.fromLocation + " → " + ride.destination)
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Delete", (dialog, which) -> deleteRide(ride))
                    .setPositiveButton("Edit", (dialog, which) -> openEditRide(ride))
                    .show();

        } else if (Ride.STATUS_ACCEPTED.equals(ride.status)) {
            boolean isDriver = currentUser.getUid().equals(ride.driverUid);
            boolean isRider = currentUser.getUid().equals(ride.riderUid);

            if (!isDriver && !isRider) {
                return;
            }

            boolean alreadyConfirmed = isDriver
                    ? ride.driverConfirmed
                    : ride.riderConfirmed;

            if (alreadyConfirmed) {
                new AlertDialog.Builder(this)
                        .setTitle("Confirmation saved")
                        .setMessage("You confirmed this ride. Waiting for the other participant.")
                        .setPositiveButton("OK", null)
                        .show();
            } else {
                new AlertDialog.Builder(this)
                        .setTitle("Confirm completed ride?")
                        .setMessage(
                                formatRide(ride)
                                        + "\n\nPoints transfer after both participants confirm."
                        )
                        .setNegativeButton("Not yet", null)
                        .setPositiveButton(
                                "Confirm",
                                (dialog, which) -> confirmRide(ride)
                        )
                        .show();
            }

        } else {
            new AlertDialog.Builder(this)
                    .setTitle("Ride details")
                    .setMessage(formatRide(ride))
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    private void openEditRide(Ride ride) {
        Intent intent = new Intent(this, RideFormActivity.class);
        intent.putExtra(RideFormActivity.EXTRA_RIDE_TYPE, ride.type);
        intent.putExtra(RideFormActivity.EXTRA_RIDE_ID, ride.id);
        startActivity(intent);
    }

    private void confirmRide(Ride selectedRide) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            return;
        }

        DatabaseReference rideReference =
                ridesReference.child(selectedRide.id);

        final boolean[] shouldTransferPoints = {false};
        final String[] abortMessage = {null};

        rideReference.runTransaction(new Transaction.Handler() {
            @Override
            public Transaction.Result doTransaction(MutableData data) {
                shouldTransferPoints[0] = false;
                abortMessage[0] = null;

                Ride currentRide = data.getValue(Ride.class);

                if (currentRide == null
                        || !Ride.STATUS_ACCEPTED.equals(currentRide.status)) {
                    abortMessage[0] = "This ride is no longer awaiting confirmation.";
                    return Transaction.abort();
                }

                boolean isDriver = user.getUid().equals(currentRide.driverUid);
                boolean isRider = user.getUid().equals(currentRide.riderUid);

                if (!isDriver && !isRider) {
                    abortMessage[0] = "Only the driver and rider can confirm.";
                    return Transaction.abort();
                }

                if (isDriver && currentRide.driverConfirmed) {
                    abortMessage[0] = "You already confirmed this ride.";
                    return Transaction.abort();
                }

                if (isRider && currentRide.riderConfirmed) {
                    abortMessage[0] = "You already confirmed this ride.";
                    return Transaction.abort();
                }

                if (isDriver) {
                    currentRide.driverConfirmed = true;
                } else {
                    currentRide.riderConfirmed = true;
                }

                if (currentRide.driverConfirmed && currentRide.riderConfirmed) {
                    currentRide.status = Ride.STATUS_COMPLETED;
                    shouldTransferPoints[0] = !currentRide.pointsAwarded;
                }

                data.setValue(currentRide);
                return Transaction.success(data);
            }

            @Override
            public void onComplete(
                    DatabaseError error,
                    boolean committed,
                    DataSnapshot snapshot
            ) {
                if (error != null) {
                    Toast.makeText(
                            MyRidesActivity.this,
                            "Couldn't confirm the ride. Check your connection.",
                            Toast.LENGTH_SHORT
                    ).show();
                } else if (!committed) {
                    String message = abortMessage[0] == null
                            ? "The ride couldn't be confirmed."
                            : abortMessage[0];

                    Toast.makeText(
                            MyRidesActivity.this,
                            message,
                            Toast.LENGTH_SHORT
                    ).show();
                } else if (shouldTransferPoints[0]) {
                    transferRidePoints(snapshot.getValue(Ride.class));
                } else {
                    Toast.makeText(
                            MyRidesActivity.this,
                            "Confirmation saved. Waiting for the other participant.",
                            Toast.LENGTH_LONG
                    ).show();
                }
            }
        });
    }

    private void transferRidePoints(Ride ride) {
        if (ride == null || ride.pointsAwarded) {
            return;
        }

        Map<String, Object> updates = new HashMap<>();
        updates.put(
                "users/" + ride.riderUid + "/ridePoints",
                ServerValue.increment(-((long) ride.pointsCost))
        );
        updates.put(
                "users/" + ride.driverUid + "/ridePoints",
                ServerValue.increment((long) ride.pointsCost)
        );
        updates.put(
                "rides/" + ride.id + "/pointsAwarded",
                true
        );

        FirebaseDatabase.getInstance()
                .getReference()
                .updateChildren(updates)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        Toast.makeText(
                                MyRidesActivity.this,
                                "Both confirmed. Points transferred.",
                                Toast.LENGTH_LONG
                        ).show();
                    } else {
                        Toast.makeText(
                                MyRidesActivity.this,
                                "Ride completed, but the point transfer failed.",
                                Toast.LENGTH_LONG
                        ).show();
                    }
                });
    }

    private void deleteRide(Ride ride) {
        DatabaseReference rideReference =
                ridesReference.child(ride.id);

        rideReference.runTransaction(new Transaction.Handler() {
            @Override
            public Transaction.Result doTransaction(MutableData currentData) {
                Ride currentRide = currentData.getValue(Ride.class);
                FirebaseUser currentUser =
                        FirebaseAuth.getInstance().getCurrentUser();

                if (currentRide == null
                        || currentUser == null
                        || !currentUser.getUid().equals(currentRide.ownerUid)
                        || !Ride.STATUS_AVAILABLE.equals(currentRide.status)) {
                    return Transaction.abort();
                }

                currentData.setValue(null);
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
                            MyRidesActivity.this,
                            "Couldn't delete the ride.",
                            Toast.LENGTH_SHORT
                    ).show();
                } else if (committed) {
                    Toast.makeText(
                            MyRidesActivity.this,
                            "Ride deleted.",
                            Toast.LENGTH_SHORT
                    ).show();
                } else {
                    Toast.makeText(
                            MyRidesActivity.this,
                            "Only your unaccepted rides can be deleted.",
                            Toast.LENGTH_SHORT
                    ).show();
                }
            }
        });
    }
}