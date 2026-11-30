package edu.uga.cs.letsgo;

/**
 * Represents a ride offer or ride request stored in Firebase.
 */
public class Ride {

    public static final String TYPE_OFFER = "OFFER";
    public static final String TYPE_REQUEST = "REQUEST";

    public static final String STATUS_AVAILABLE = "AVAILABLE";
    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_COMPLETED = "COMPLETED";

    public String id;
    public String type;
    public String ownerUid;
    public String ownerEmail;
    public String fromLocation;
    public String destination;
    public long rideTimeMillis;

    public String status;
    public String driverUid;
    public String driverEmail;
    public String riderUid;
    public String riderEmail;

    public int pointsCost;
    public boolean driverConfirmed;
    public boolean riderConfirmed;
    public boolean pointsAwarded;

    /**
     * Required by Firebase when it converts database data into a Ride.
     */
    public Ride() {
    }
}