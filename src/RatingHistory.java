import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Keeps only the most recent ratings (1 to 5) and averages them. Drivers and stores both use it.
 *
 * <p>I used an {@link ArrayDeque} because it does exactly what a "rolling window"
 * needs: add the newest rating at the back and drop the oldest from the front, both
 * in constant time. Drivers keep 10 and stores keep 20. Because old ratings fall
 * off, one bad night doesn't follow a driver forever, which is roughly how real
 * delivery apps do it.
 */
public final class RatingHistory {
    private final int capacity;
    private final Deque<Float> ratings = new ArrayDeque<>();
    private float average;

    // Makes an empty history that holds at most "capacity" ratings (at least 1).
    public RatingHistory(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("A rating history must keep at least one rating.");
        }
        this.capacity = capacity;
    }

    // How many ratings this window holds when full (10 for drivers, 20 for stores).
    public int getCapacity() {
        return capacity;
    }

    // Adds a new rating at the back. If the window is already full, the oldest rating
    // at the front gets removed first. Throws if the rating isn't between 1 and 5.
    public void add(float rating) {
        NumberUtil.requireRating(rating);
        if (ratings.size() == capacity) {
            ratings.removeFirst();
        }
        ratings.addLast(rating);
        recalculate();
    }

    // Replaces everything with ratings loaded from a file (oldest first).
    // Every value is checked first, so a bad file can't sneak in a rating like 9.
    public void restore(Deque<Float> saved) {
        if (saved.size() > capacity) {
            throw new IllegalArgumentException("At most " + capacity + " ratings can be kept.");
        }
        for (float rating : saved) {
            NumberUtil.requireRating(rating);
        }
        ratings.clear();
        ratings.addAll(saved);
        recalculate();
    }

    // Shows what the window would look like after adding one more rating, without changing
    // anything. We use it to save the new ratings first and only update memory once that worked.
    public Deque<Float> preview(float rating) {
        NumberUtil.requireRating(rating);
        Deque<Float> next = getRatings();
        if (next.size() == capacity) {
            next.removeFirst();
        }
        next.addLast(rating);
        return next;
    }

    // Returns a copy of the ratings, oldest first, so nobody outside can change the real list.
    public Deque<Float> getRatings() {
        return new ArrayDeque<>(ratings);
    }

    // The average of the ratings in the window, or 0 if there aren't any yet.
    // It's kept up to date in recalculate(), so reading it is instant.
    public float getAverage() {
        return average;
    }

    // How many ratings are in the window right now.
    public int size() {
        return ratings.size();
    }

    // True if nobody has rated yet.
    public boolean isEmpty() {
        return ratings.isEmpty();
    }

    // Redoes the average whenever the window changes. The window is at most 20 ratings,
    // so adding them all up again is cheap.
    private void recalculate() {
        float total = 0;
        for (float rating : ratings) {
            total += rating;
        }
        average = ratings.isEmpty() ? 0.0f : total / ratings.size();
    }
}
