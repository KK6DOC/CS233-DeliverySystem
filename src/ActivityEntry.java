/**
 * One line from {@code activity.txt}: when something happened, who did it, and what it was.
 *
 * <p>We log every request, login, file read, and save so the Activity page can show
 * what the app is really doing behind each button. It's read-only once created (all
 * fields are final). Passwords and hashes are never put in here.
 */
public final class ActivityEntry {
    private final String time;
    private final String role;
    private final String username;
    private final String event;
    private final String details;

    // Makes one activity record. FileManager creates these when it reads activity.txt back in.
    public ActivityEntry(String time, String role, String username, String event, String details) {
        this.time = time;
        this.role = role;
        this.username = username;
        this.event = event;
        this.details = details;
    }

    // When it happened, as a UTC timestamp. The desktop app converts it to local time for display.
    public String getTime() {
        return time;
    }

    // The role of whoever did it ("Customer", "Store", and so on).
    public String getRole() {
        return role;
    }

    // The username of whoever did it.
    public String getUsername() {
        return username;
    }

    // What kind of event it was: a request, login, read, or save.
    public String getEvent() {
        return event;
    }

    // A short description, like which order changed. It never has passwords or whole file contents.
    public String getDetails() {
        return details;
    }
}
