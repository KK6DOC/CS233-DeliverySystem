import java.util.ArrayDeque;
import java.util.Deque;

/**
 * A rolling window of the most recent 1-to-5 ratings, shared by drivers and
 * stores. Ratings are kept in an {@link ArrayDeque}: the newest rating is added
 * at the back, and once the window is full the oldest is removed from the
 * front. Both operations take constant time, and the average only ever looks
 * at the ratings still in the window, so old mistakes eventually stop counting.
 * This mirrors how delivery platforms average a fixed number of recent ratings.
 */
public final class RatingHistory {
    private final int capacity;
    private final Deque<Float> ratings = new ArrayDeque<>();
    private float average;

    // Creates an empty history that keeps at most the given number of ratings.
    public RatingHistory(int capacity) {
        if (capacity < 1) {
            throw new IllegalArgumentException("A rating history must keep at least one rating.");
        }
        this.capacity = capacity;
    }

    // Returns how many ratings the window keeps.
    public int getCapacity() {
        return capacity;
    }

    // Adds the newest rating and drops the oldest one once the window is full.
    public void add(float rating) {
        NumberUtil.requireRating(rating);
        if (ratings.size() == capacity) {
            ratings.removeFirst();
        }
        ratings.addLast(rating);
        recalculate();
    }

    // Replaces the window with saved ratings, oldest first.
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

    // Returns what the window would hold after one more rating, without changing it.
    public Deque<Float> preview(float rating) {
        NumberUtil.requireRating(rating);
        Deque<Float> next = getRatings();
        if (next.size() == capacity) {
            next.removeFirst();
        }
        next.addLast(rating);
        return next;
    }

    // Returns a copy so callers cannot change the stored ratings.
    public Deque<Float> getRatings() {
        return new ArrayDeque<>(ratings);
    }

    // Returns the average of the kept ratings, or zero when there are none.
    public float getAverage() {
        return average;
    }

    // Returns how many ratings are currently kept.
    public int size() {
        return ratings.size();
    }

    // Returns true when no ratings have been received yet.
    public boolean isEmpty() {
        return ratings.isEmpty();
    }

    // Recalculates the average after the window changes.
    private void recalculate() {
        float total = 0;
        for (float rating : ratings) {
            total += rating;
        }
        average = ratings.isEmpty() ? 0.0f : total / ratings.size();
    }
}
