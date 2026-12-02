/**
 * Checks free text such as store names, food descriptions, and reviews before
 * it is stored. The data files separate fields with a vertical bar and records
 * with new lines, so those characters are rejected here, once, for every caller.
 */
public final class TextUtil {
    // Keeps this helper class from being used as an object.
    private TextUtil() {
    }

    // Trims the text and checks its length and characters.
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
