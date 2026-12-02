import java.util.ArrayDeque;
import java.util.Deque;

/**
 * A delivery driver. Each driver keeps a rolling window of their most recent
 * customer ratings in a {@link Deque}: new ratings are added at the back and the
 * oldest rating is removed from the front once the window is full, so both
 * operations run in constant time. Drivers implement {@link Comparable} so the
 * {@link DeliverySystem} can keep available drivers in a priority queue ordered
 * by average rating.
 */
public class Driver extends User implements Comparable<Driver> {
    /** How many recent ratings count toward a driver's average. */
    public static final int MAX_RATINGS = 10;

    private boolean availability = true;
    private final Deque<Float> ratings = new ArrayDeque<>();
    private float averageRating;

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
        System.out.println("\n1. Assigned orders\n2. Start delivery\n3. Complete delivery"
                + "\n4. View ratings\n5. Change profile\n9. Activity\n0. Log out");
    }

    // Returns whether this driver can take another order.
    public boolean getAvailability() {
        return availability;
    }

    // Updates availability when an order starts or finishes.
    void setAvailability(boolean availability) {
        this.availability = availability;
    }

    // Returns the average of the stored ratings, or zero when there are none.
    public float getAverageRating() {
        return averageRating;
    }

    // Returns a copy so callers cannot change the driver's ratings.
    public Deque<Float> getRatings() {
        return new ArrayDeque<>(ratings);
    }

    // Adds a rating and drops the oldest one once the rolling window is full.
    void addRating(float rating) {
        NumberUtil.requireRating(rating);
        if (ratings.size() == MAX_RATINGS) {
            ratings.removeFirst();
        }
        ratings.addLast(rating);
        calculateAvgRating();
    }

    // Restores a saved rating snapshot in oldest-to-newest order.
    void restoreRatings(Deque<Float> saved) {
        if (saved.size() > MAX_RATINGS) {
            throw new IllegalArgumentException("A driver cannot have more than " + MAX_RATINGS + " ratings.");
        }
        for (float rating : saved) {
            NumberUtil.requireRating(rating);
        }
        ratings.clear();
        ratings.addAll(saved);
        calculateAvgRating();
    }

    // Returns true once at least one customer has rated this driver.
    public boolean hasRatings() {
        return !ratings.isEmpty();
    }

    // Recalculates the average after the rating list changes.
    private void calculateAvgRating() {
        float total = 0;
        for (float rating : ratings) {
            total += rating;
        }
        averageRating = ratings.isEmpty() ? 0.0f : total / ratings.size();
    }

    // Puts the highest-rated driver first, with username breaking ties.
    @Override
    public int compareTo(Driver other) {
        int result = Float.compare(other.averageRating, averageRating);
        return result == 0 ? getUsername().compareTo(other.getUsername()) : result;
    }
}
