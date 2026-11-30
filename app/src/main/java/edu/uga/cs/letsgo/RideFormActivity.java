package edu.uga.cs.letsgo;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * Lets a signed-in user post or edit a ride offer or request.
 */
public class RideFormActivity extends AppCompatActivity {

    public static final String EXTRA_RIDE_TYPE = "rideType";
    public static final String EXTRA_RIDE_ID = "rideId";

    private static final String STATE_TIME = "selectedRideTime";
    private static final String STATE_DATE_CHOSEN = "dateChosen";
    private static final String STATE_TIME_CHOSEN = "timeChosen";

    private EditText fromInput;
    private EditText destinationInput;
    private Button dateButton;
    private Button timeButton;
    private Button saveRideButton;
    private TextView formTitle;
    private TextView formStatusText;

    private Calendar selectedRideTime;
    private boolean dateChosen;
    private boolean timeChosen;
    private boolean restoringState;

    private String rideType;
    private String rideId;
    private DatabaseReference ridesReference;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ride_form);

        fromInput = findViewById(R.id.fromInput);
        destinationInput = findViewById(R.id.destinationInput);
        dateButton = findViewById(R.id.dateButton);
        timeButton = findViewById(R.id.timeButton);
        formTitle = findViewById(R.id.formTitle);
        formStatusText = findViewById(R.id.formStatusText);
        saveRideButton = findViewById(R.id.saveRideButton);
        Button cancelButton = findViewById(R.id.cancelButton);

        rideType = getIntent().getStringExtra(EXTRA_RIDE_TYPE);
        rideId = getIntent().getStringExtra(EXTRA_RIDE_ID);

        if (!Ride.TYPE_REQUEST.equals(rideType)) {
            rideType = Ride.TYPE_OFFER;
        }

        ridesReference = FirebaseDatabase.getInstance().getReference("rides");
        selectedRideTime = Calendar.getInstance();

        restoringState = savedInstanceState != null;
        if (restoringState) {
            selectedRideTime.setTimeInMillis(
                    savedInstanceState.getLong(
                            STATE_TIME,
                            System.currentTimeMillis()
                    )
            );
            dateChosen = savedInstanceState.getBoolean(STATE_DATE_CHOSEN);
            timeChosen = savedInstanceState.getBoolean(STATE_TIME_CHOSEN);
            updateDateAndTimeLabels();
        }

        updateFormLabels();

        dateButton.setOnClickListener(view -> openDatePicker());
        timeButton.setOnClickListener(view -> openTimePicker());
        saveRideButton.setOnClickListener(view -> saveRide());
        cancelButton.setOnClickListener(view -> finish());

        if (rideId != null) {
            saveRideButton.setEnabled(false);
            loadExistingRide();
        }
    }

    private void updateFormLabels() {
        if (Ride.TYPE_REQUEST.equals(rideType)) {
            formTitle.setText(
                    rideId == null ? "Request a Ride" : "Edit Ride Request"
            );
            saveRideButton.setText(
                    rideId == null ? "Post Request" : "Save Changes"
            );
        } else {
            formTitle.setText(
                    rideId == null ? "Offer a Ride" : "Edit Ride Offer"
            );
            saveRideButton.setText(
                    rideId == null ? "Post Offer" : "Save Changes"
            );
        }
    }

    private void loadExistingRide() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            showError("Please log in again.");
            return;
        }

        ridesReference.child(rideId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(DataSnapshot snapshot) {
                        Ride ride = snapshot.getValue(Ride.class);

                        if (ride == null
                                || !user.getUid().equals(ride.ownerUid)
                                || !Ride.STATUS_AVAILABLE.equals(ride.status)) {
                            showError("Only your unaccepted rides can be edited.");
                            return;
                        }

                        rideType = ride.type;
                        updateFormLabels();

                        if (!restoringState) {
                            fromInput.setText(ride.fromLocation);
                            destinationInput.setText(ride.destination);

                            selectedRideTime.setTimeInMillis(
                                    ride.rideTimeMillis
                            );
                            dateChosen = true;
                            timeChosen = true;
                            updateDateAndTimeLabels();
                        }

                        saveRideButton.setEnabled(true);
                    }

                    @Override
                    public void onCancelled(DatabaseError error) {
                        showError("Couldn't load this ride.");
                    }
                });
    }

    private void openDatePicker() {
        int year = selectedRideTime.get(Calendar.YEAR);
        int month = selectedRideTime.get(Calendar.MONTH);
        int day = selectedRideTime.get(Calendar.DAY_OF_MONTH);

        DatePickerDialog dialog = new DatePickerDialog(
                this,
                (picker, selectedYear, selectedMonth, selectedDay) -> {
                    selectedRideTime.set(Calendar.YEAR, selectedYear);
                    selectedRideTime.set(Calendar.MONTH, selectedMonth);
                    selectedRideTime.set(Calendar.DAY_OF_MONTH, selectedDay);
                    dateChosen = true;
                    updateDateAndTimeLabels();
                },
                year,
                month,
                day
        );

        dialog.getDatePicker().setMinDate(System.currentTimeMillis());
        dialog.show();
    }

    private void openTimePicker() {
        int hour = selectedRideTime.get(Calendar.HOUR_OF_DAY);
        int minute = selectedRideTime.get(Calendar.MINUTE);

        new TimePickerDialog(
                this,
                (picker, selectedHour, selectedMinute) -> {
                    selectedRideTime.set(Calendar.HOUR_OF_DAY, selectedHour);
                    selectedRideTime.set(Calendar.MINUTE, selectedMinute);
                    selectedRideTime.set(Calendar.SECOND, 0);
                    selectedRideTime.set(Calendar.MILLISECOND, 0);
                    timeChosen = true;
                    updateDateAndTimeLabels();
                },
                hour,
                minute,
                false
        ).show();
    }

    private void updateDateAndTimeLabels() {
        if (dateChosen) {
            SimpleDateFormat dateFormat =
                    new SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault());
            dateButton.setText(dateFormat.format(selectedRideTime.getTime()));
        }

        if (timeChosen) {
            SimpleDateFormat timeFormat =
                    new SimpleDateFormat("h:mm a", Locale.getDefault());
            timeButton.setText(timeFormat.format(selectedRideTime.getTime()));
        }
    }

    private void saveRide() {
        String from = fromInput.getText().toString().trim();
        String destination = destinationInput.getText().toString().trim();

        if (from.isEmpty() || destination.isEmpty()) {
            showError("Enter both a starting point and a destination.");
            return;
        }

        if (!dateChosen || !timeChosen) {
            showError("Choose both a date and a time.");
            return;
        }

        if (selectedRideTime.getTimeInMillis() <= System.currentTimeMillis()) {
            showError("Choose a future date and time.");
            return;
        }

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            showError("You are signed out. Please log in again.");
            return;
        }

        if (rideId == null) {
            createRide(user, from, destination);
        } else {
            updateRide(user, from, destination);
        }
    }

    private void createRide(
            FirebaseUser user,
            String from,
            String destination
    ) {
        String newRideId = ridesReference.push().getKey();
        if (newRideId == null) {
            showError("Couldn't create the ride. Please try again.");
            return;
        }

        Ride ride = new Ride();
        ride.id = newRideId;
        ride.type = rideType;
        ride.ownerUid = user.getUid();
        ride.ownerEmail = user.getEmail();
        ride.fromLocation = from;
        ride.destination = destination;
        ride.rideTimeMillis = selectedRideTime.getTimeInMillis();
        ride.status = Ride.STATUS_AVAILABLE;
        ride.pointsCost = 10;

        if (Ride.TYPE_OFFER.equals(rideType)) {
            ride.driverUid = user.getUid();
            ride.driverEmail = user.getEmail();
        } else {
            ride.riderUid = user.getUid();
            ride.riderEmail = user.getEmail();
        }

        ridesReference.child(newRideId).setValue(ride)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        Toast.makeText(
                                this,
                                "Ride posted.",
                                Toast.LENGTH_SHORT
                        ).show();
                        finish();
                    } else {
                        showError("Couldn't save the ride. Try again.");
                    }
                });
    }

    private void updateRide(
            FirebaseUser user,
            String from,
            String destination
    ) {
        ridesReference.child(rideId)
                .runTransaction(new Transaction.Handler() {
                    @Override
                    public Transaction.Result doTransaction(MutableData data) {
                        Ride ride = data.getValue(Ride.class);

                        if (ride == null
                                || !user.getUid().equals(ride.ownerUid)
                                || !Ride.STATUS_AVAILABLE.equals(ride.status)) {
                            return Transaction.abort();
                        }

                        ride.fromLocation = from;
                        ride.destination = destination;
                        ride.rideTimeMillis =
                                selectedRideTime.getTimeInMillis();

                        data.setValue(ride);
                        return Transaction.success(data);
                    }

                    @Override
                    public void onComplete(
                            DatabaseError error,
                            boolean committed,
                            DataSnapshot snapshot
                    ) {
                        if (error != null) {
                            showError("Couldn't update the ride. Try again.");
                        } else if (committed) {
                            Toast.makeText(
                                    RideFormActivity.this,
                                    "Ride updated.",
                                    Toast.LENGTH_SHORT
                            ).show();
                            finish();
                        } else {
                            showError(
                                    "This ride can only be edited before someone accepts it."
                            );
                        }
                    }
                });
    }

    private void showError(String message) {
        formStatusText.setText(message);
        formStatusText.setVisibility(TextView.VISIBLE);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putLong(
                STATE_TIME,
                selectedRideTime.getTimeInMillis()
        );
        outState.putBoolean(STATE_DATE_CHOSEN, dateChosen);
        outState.putBoolean(STATE_TIME_CHOSEN, timeChosen);
        super.onSaveInstanceState(outState);
    }
}