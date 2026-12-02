/**
 * Checks free text people type (store names, food descriptions, reviews) before we save it.
 *
 * <p>Our data files put one record per line and split fields with "|". If someone
 * typed a "|" or a line break into a review, it would break the file the next time
 * the app loads it. So those characters are blocked here, in one place, for everything.
 */
public final class TextUtil {
    // Private so nobody makes a TextUtil object. Everything here is static.
    private TextUtil() {
    }

    // Cleans up one piece of text and returns it trimmed.
    //   text       what the person typed (null counts as empty)
    //   maxLength  the most characters we allow
    //   label      what it is, used in the error message ("review", "store name", ...)
    //   allowBlank whether it's optional
    // Throws IllegalArgumentException with a readable message if it's missing, too long,
    // or has a "|" or line break.
    public static String clean(String text, int maxLength, String label, boolean allowBlank) {
        String value = text == null ? "" : text.trim();
        if (!allowBlank && value.isEmpty()) {
            throw new IllegalArgumentException("Enter a " + label + ".");
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException("Use at most " + maxLength + " characters for the " + label + ".");
        }
        if (value.chars().anyMatch(ch -> ch == '|' || Character.isISOControl(ch))) {
            throw new IllegalArgumentException("The " + label + " cannot contain a vertical bar or line breaks.");
        }
        return value;
    }
}
