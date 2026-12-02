import java.util.Locale;
import java.util.List;

/**
 * Helpers for money and ratings that every part of the app shares.
 *
 * <p>The desktop app, the terminal app, and the file loader all read prices and
 * ratings. Putting the rules here means they all accept and reject the same things
 * with the same error messages.
 *
 * <p>About money: the assignment uses float for prices, and floats can't hold most
 * cents exactly (0.10 is really 0.1000000015...). Adding a lot of them can drift by
 * a cent. To avoid that, the totals here turn every amount into whole cents first,
 * add those, and only then divide by 100.
 */
public final class NumberUtil {
    // Private so nobody makes a NumberUtil object. Everything here is static.
    private NumberUtil() {
    }

    // Turns typed text like "8.99" into a price. Throws IllegalArgumentException with a
    // friendly message if it isn't a number, is negative, or has more than two decimals.
    public static float parsePrice(String text) {
        try {
            return requirePrice(Float.parseFloat(text.trim()));
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Enter a price such as 8.99.");
        }
    }

    // Makes sure a number is a valid price: a real number (not NaN or infinity), not negative,
    // and no fractions of a cent (8.999 is rejected). Returns the same price if it's fine.
    public static float requirePrice(float price) {
        if (!Float.isFinite(price) || price < 0) {
            throw new IllegalArgumentException("Price must be a finite number of zero or more.");
        }
        if (Float.compare(price, roundMoney(price)) != 0) {
            throw new IllegalArgumentException("Use no more than two decimal places for prices.");
        }
        return price;
    }

    // Rounds an amount to the nearest cent and keeps it a float.
    public static float roundMoney(float amount) {
        return Float.parseFloat(formatMoney(amount));
    }

    // Adds up a list of food prices. Each price is turned into whole cents first, so the
    // total doesn't drift (for example, ten $0.10 items come out as exactly $1.00).
    public static float totalCost(List<MenuItem> items) {
        float cents = 0.0f;
        for (MenuItem item : items) {
            cents += (float) Math.rint(item.getPrice() * 100.0f);
        }
        return roundMoney(cents / 100.0f);
    }

    // Same idea as totalCost() but for loose amounts. We use it for subtotal + delivery fee + tip.
    public static float sumMoney(float... amounts) {
        float cents = 0.0f;
        for (float amount : amounts) {
            cents += (float) Math.rint(amount * 100.0f);
        }
        return roundMoney(cents / 100.0f);
    }

    // Formats money with exactly two decimals, like "8.90". Locale.ROOT makes it always use a
    // "." even on computers set to a country that writes "8,90", so saved files stay readable.
    public static String formatMoney(float amount) {
        if (!Float.isFinite(amount) || amount < 0) {
            throw new IllegalArgumentException("The money amount is outside the supported float range.");
        }
        return String.format(Locale.ROOT, "%.2f", amount);
    }

    // Turns typed text like "4.5" into a rating and checks it's from 1 to 5.
    public static float parseRating(String text) {
        try {
            float rating = Float.parseFloat(text.trim());
            requireRating(rating);
            return rating;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Enter a rating from 1 to 5, such as 4.5.");
        }
    }

    // Throws if a rating isn't a real number from 1 to 5. This also catches "NaN" and
    // "Infinity", which Java will happily parse as floats.
    public static void requireRating(float rating) {
        if (!Float.isFinite(rating) || rating < 1 || rating > 5) {
            throw new IllegalArgumentException("Ratings must be a number from 1 to 5.");
        }
    }
}
