import java.util.Deque;

/**
 * A delivery driver. Each driver keeps a rolling window of their ten most
 * recent customer ratings in a {@link RatingHistory} (a deque underneath).
 * Drivers implement {@link Comparable} so the {@link DeliverySystem} can keep
 * available drivers in a priority queue with the highest average at the head.
 */
public class Driver extends User implements Comparable<Driver> {
    /** How many recent ratings count toward a driver's average. */
    public static final int MAX_RATINGS = 10;

    private boolean availability = true;
    private long freeSince;
    private final RatingHistory ratings = new RatingHistory(MAX_RATINGS);

    // Creates a driver with no deliveries or ratings yet.
    public Driver(String username, String passwordHash, String email) {
        super(username, passwordHash, email);
    }

    // Identifies the driver dashboard.
    @Override
    public String getRole() {
        return "Driver";
    }

    // Shows the options a driver can use.
    @Override
    public void viewOptions() {
        System.out.println("\n1. Assigned orders\n2. Pick up order (food must be ready)\n3. Complete delivery"
                + "\n4. Ratings and earnings\n5. Change profile\n9. Activity\n0. Log out");
    }

    // Returns whether this driver can take another order.
    public boolean getAvailability() {
        return availability;
    }

    // Updates availability when an order starts or finishes.
    void setAvailability(boolean availability) {
        this.availability = availability;
    }

    // Returns when this driver last became free, as a sequence number (lower = waiting longer).
    long getFreeSince() {
        return freeSince;
    }

    // Records when this driver became free so equal ratings go to whoever waited longest.
    void setFreeSince(long freeSince) {
        this.freeSince = freeSince;
    }

    // Returns the average of the stored ratings, or zero when there are none.
    public float getAverageRating() {
        return ratings.getAverage();
    }

    // Returns a copy so callers cannot change the driver's ratings.
    public Deque<Float> getRatings() {
        return ratings.getRatings();
    }

    // Returns what the ratings would be after one more, without changing them.
    Deque<Float> previewRating(float rating) {
        return ratings.preview(rating);
    }

    // Adds a rating and drops the oldest one once the rolling window is full.
    void addRating(float rating) {
        ratings.add(rating);
    }

    // Restores a saved rating snapshot in oldest-to-newest order.
    void restoreRatings(Deque<Float> saved) {
        ratings.restore(saved);
    }

    // Returns true once at least one customer has rated this driver.
    public boolean hasRatings() {
        return !ratings.isEmpty();
    }

    // Puts the highest-rated driver first. Equal ratings go to the driver who has
    // been free the longest, and the username settles any remaining tie.
    @Override
    public int compareTo(Driver other) {
        int result = Float.compare(other.getAverageRating(), getAverageRating());
        if (result == 0) {
            result = Long.compare(freeSince, other.freeSince);
        }
        return result == 0 ? getUsername().compareTo(other.getUsername()) : result;
    }
}
