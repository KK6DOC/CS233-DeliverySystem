import java.util.Deque;

/**
 * A delivery driver.
 *
 * <p>Besides the normal account fields, a driver tracks three things: whether they're
 * free right now, when they became free, and their last ten customer ratings (in a
 * {@link RatingHistory}).
 *
 * <p>Drivers implement {@link Comparable} so DeliverySystem can keep the free drivers
 * in a PriorityQueue. {@link #compareTo(Driver)} decides who gets the next order:
 * best average rating first, and if two drivers are tied, whoever has been waiting
 * longer.
 */
public class Driver extends User implements Comparable<Driver> {
    /** How many recent ratings count toward a driver's average. */
    public static final int MAX_RATINGS = 10;

    private boolean availability = true;
    private long freeSince;
    private final RatingHistory ratings = new RatingHistory(MAX_RATINGS);

    // Creates a driver who starts out free and has no ratings yet.
    public Driver(String username, String passwordHash, String email) {
        super(username, passwordHash, email);
    }

    // Tells the app to open the driver dashboard.
    @Override
    public String getRole() {
        return "Driver";
    }

    // Prints the driver's numbered menu for the terminal version.
    @Override
    public void viewOptions() {
        System.out.println("\n1. Assigned orders\n2. Pick up order (food must be ready)\n3. Complete delivery"
                + "\n4. Ratings and earnings\n5. Change profile\n9. Activity\n0. Log out");
    }

    // True if the driver is free for a new order, false if they're on a delivery.
    public boolean getAvailability() {
        return availability;
    }

    // DeliverySystem flips this when it assigns an order to the driver and when the delivery is done.
    void setAvailability(boolean availability) {
        this.availability = availability;
    }

    // When the driver last became free. It's a counter, not a clock time:
    // a lower number means they've been waiting longer.
    long getFreeSince() {
        return freeSince;
    }

    // Stamps when the driver became free, so ties in rating go to whoever waited longest.
    void setFreeSince(long freeSince) {
        this.freeSince = freeSince;
    }

    // The driver's average over their recent ratings (0 if nobody has rated them yet).
    public float getAverageRating() {
        return ratings.getAverage();
    }

    // Returns a copy of the recent ratings, oldest first. It's a copy so a screen
    // can't accidentally change the real ratings.
    public Deque<Float> getRatings() {
        return ratings.getRatings();
    }

    // Shows what the ratings would look like with one more added, without actually adding it.
    // We save that snapshot to the file first, and only change the real ratings once the save worked.
    Deque<Float> previewRating(float rating) {
        return ratings.preview(rating);
    }

    // Adds a new rating. Once there are ten, the oldest one drops off.
    void addRating(float rating) {
        ratings.add(rating);
    }

    // Puts back the ratings saved in drivers.txt when the app starts up.
    void restoreRatings(Deque<Float> saved) {
        ratings.restore(saved);
    }

    // True once at least one customer has rated this driver.
    public boolean hasRatings() {
        return !ratings.isEmpty();
    }

    // Decides the order of drivers in the priority queue. A negative result means "this
    // driver goes first."
    //   1. Higher average rating goes first (that's why "other" comes first in the compare).
    //   2. If tied, the one who's been free longer (lower freeSince) goes first, so drivers take turns.
    //   3. If still tied, alphabetical by username, so the result is always the same.
    @Override
    public int compareTo(Driver other) {
        int result = Float.compare(other.getAverageRating(), getAverageRating());
        if (result == 0) {
            result = Long.compare(freeSince, other.freeSince);
        }
        return result == 0 ? getUsername().compareTo(other.getUsername()) : result;
    }
}
