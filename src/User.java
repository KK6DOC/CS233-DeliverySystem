import java.util.Locale;

/**
 * The parent class for every kind of account in our app.
 *
 * <p>Every role (Admin, Customer, Driver, and Store) needs a username, a password,
 * and an email, so I put those here once instead of copying them into four classes.
 * The checks for those fields also live here, so a bad username or email is caught
 * the same way no matter which role is being created.
 *
 * <p>I made the class abstract because a plain "User" doesn't make sense on its own.
 * Each subclass has to fill in {@link #getRole()} (which dashboard to open) and
 * {@link #viewOptions()} (its terminal menu). The terminal just calls
 * {@code user.viewOptions()} and Java runs the right version, which is our main
 * example of polymorphism.
 */
public abstract class User {
    private final String username;
    private String passwordHash;
    private String email;

    // Sets up the fields every account shares. Subclasses call this through super(...).
    // The username gets cleaned up (trimmed, lower case) and the email is checked, and
    // it throws IllegalArgumentException if any of them are invalid. We only ever store
    // a salted hash of the password, never the password itself.
    protected User(String username, String passwordHash, String email) {
        this.username = normalizeUsername(username);
        if (!PasswordUtil.isValidHash(passwordHash)) {
            throw new IllegalArgumentException("The saved password is not valid.");
        }
        this.passwordHash = passwordHash;
        setEmail(email);
    }

    // Checks whether the password someone typed is right for this account.
    // It compares against the saved hash, so the hash never has to leave this class.
    public boolean login(String password) {
        return PasswordUtil.matches(password, passwordHash);
    }

    // The username is the account's ID. Orders and the saved files point to users by it.
    public String getUsername() {
        return username;
    }

    // Returns the account's email address.
    public String getEmail() {
        return email;
    }

    // Only FileManager needs the hash (to save it), so this is package-private on purpose.
    String getPasswordHash() {
        return passwordHash;
    }

    // Swaps in a new password hash. DeliverySystem checks the new password before calling this.
    void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    // Saves a new email after making sure it looks like name@site.domain.
    // A "|" is not allowed because we use "|" to separate fields in the text files.
    final void setEmail(String email) {
        if (email == null || !email.trim().matches("[^\\s@|]+@[^\\s@|]+\\.[^\\s@|]+")) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        this.email = email.trim();
    }

    // Turns whatever someone typed into the one standard form we store: trimmed and lower case.
    // That way "Customer" and "customer " log into the same account. Usernames must be
    // 3 to 30 letters, numbers, underscores, or hyphens, otherwise this throws.
    public static String normalizeUsername(String username) {
        if (username == null || !username.trim().matches("[A-Za-z0-9_-]{3,30}")) {
            throw new IllegalArgumentException("Use 3 to 30 letters, numbers, underscores, or hyphens for usernames.");
        }
        return username.trim().toLowerCase(Locale.ROOT);
    }

    // Each role returns its name ("Admin", "Customer", "Driver", or "Store").
    // The desktop app uses it to pick which sidebar pages to show.
    public abstract String getRole();

    // Each role prints its own numbered menu for the terminal version.
    public abstract void viewOptions();
}
