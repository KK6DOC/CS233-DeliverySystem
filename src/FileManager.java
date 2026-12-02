import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Everything that reads or writes our text files goes through here.
 *
 * <p>The files live in one data folder: menus.txt, stores.txt, customers.txt,
 * drivers.txt, admins.txt, orders.txt, and activity.txt. Each line is one record,
 * with fields split by "|".
 *
 * <p>A few things I did to keep the data safe:
 * <ul>
 *   <li><b>Whole-file saves are crash-safe.</b> Menus and users are written to a temp
 *       file first and then moved over the real one in one step, so a crash can't
 *       leave a half-written file.</li>
 *   <li><b>Orders are a log.</b> Every change adds a new full line for that order
 *       instead of editing old lines. On startup the log is replayed, and the last line
 *       for each order is its current state.</li>
 *   <li><b>The log is checked while replaying.</b> Each new line has to be something a
 *       real {@link Order} method could have produced from the line before it. So if
 *       someone edits orders.txt to jump from "placed" straight to "delivered", it gets rejected.</li>
 *   <li><b>One copy at a time.</b> A lock file stops two copies of the app from
 *       using the same folder and overwriting each other.</li>
 * </ul>
 */
public final class FileManager implements AutoCloseable {
    /** How many recent activity entries a dashboard shows. */
    public static final int ACTIVITY_LIMIT = 200;

    private static final String[] DATA_FILES = {"menus.txt", "customers.txt", "drivers.txt", "admins.txt",
        "stores.txt", "orders.txt", "activity.txt"};
    private static final String[] ROLES = {"Admin", "Customer", "Driver", "Store"};

    private final Path directory;
    private final FileChannel lockChannel;
    private final FileLock lock;
    private String actor = "system";
    private String actorRole = "System";

    // Opens (or creates) the data folder and locks it. If another copy of the app already
    // has it open, this throws instead of letting both write at the same time. On a brand
    // new folder it also creates the demo data.
    public FileManager(Path directory, Path startingMenu) throws IOException {
        this.directory = directory.toAbsolutePath();
        Files.createDirectories(this.directory);
        lockChannel = FileChannel.open(this.directory.resolve(".lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        FileLock acquired;
        try {
            acquired = lockChannel.tryLock();
        } catch (OverlappingFileLockException ex) {
            acquired = null;
        } catch (IOException ex) {
            lockChannel.close();
            throw ex;
        }
        if (acquired == null) {
            lockChannel.close();
            throw new IOException("This data folder is already open in another copy of the app.");
        }
        lock = acquired;
        try {
            initializeFiles(startingMenu);
        } catch (IOException | RuntimeException ex) {
            close();
            throw ex;
        }
    }

    // Sets up a brand new data folder with demo accounts, three stores, and their menus.
    //   - All files already there: nothing to do.
    //   - It's an old single-restaurant folder (it has Menu.txt but no stores.txt): stop
    //     with a clear message, since that data won't load.
    //   - Only some files are there: stop, because something got deleted, and I don't
    //     want to quietly replace real data with demo data.
    //   - No files at all: create the demo data.
    private void initializeFiles(Path startingMenu) throws IOException {
        int existing = 0;
        for (String name : DATA_FILES) {
            if (Files.exists(directory.resolve(name))) {
                existing++;
            }
        }
        if (existing == DATA_FILES.length) {
            return;
        }
        if (Files.exists(directory.resolve("Menu.txt")) && !Files.exists(directory.resolve("stores.txt"))) {
            throw new IOException("The data in " + directory + " was saved by the older single-restaurant version. "
                    + "Start with a new folder (--data-dir) or move that folder away.");
        }
        if (existing != 0) {
            throw new IOException("Some data files are missing in " + directory + ". Restore them before starting.");
        }
        Menu grill = readStartingMenu(startingMenu);
        Files.writeString(directory.resolve("activity.txt"), "# UTC time|role|username|event|details\n",
                StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        ArrayList<User> users = new ArrayList<>();
        users.add(new Admin("admin", PasswordUtil.hash("admin123"), "admin@example.com"));
        users.add(new Customer("customer", PasswordUtil.hash("customer123"), "customer@example.com"));
        users.add(new Driver("driver1", PasswordUtil.hash("driver123"), "driver1@example.com"));
        users.add(new Driver("driver2", PasswordUtil.hash("driver123"), "driver2@example.com"));
        String storeHash = PasswordUtil.hash("store123");
        users.add(new Store("store", storeHash, "grill@example.com", "Main Street Grill", "Burgers", 0.0f, true, true));
        users.add(new Store("sushi", storeHash, "sushi@example.com", "Sakura Sushi", "Japanese", 1.99f, true, true));
        users.add(new Store("tacos", storeHash, "tacos@example.com", "Taco Fiesta", "Mexican", 0.99f, true, false));
        LinkedHashMap<String, Menu> menus = new LinkedHashMap<>();
        menus.put("store", grill);
        menus.put("sushi", starterMenu(new MenuItem("California Roll", 7.49f, "Crab, avocado, and cucumber", true),
                new MenuItem("Salmon Nigiri", 5.99f, "Two pieces of salmon over rice", true),
                new MenuItem("Miso Soup", 2.99f, "Tofu, seaweed, and green onion", true),
                new MenuItem("Green Tea", 1.99f, "", true)));
        menus.put("tacos", starterMenu(new MenuItem("Carne Asada Taco", 3.49f, "Grilled steak, onion, and cilantro", true),
                new MenuItem("Chips and Salsa", 2.99f, "", true)));
        saveMenus(menus);
        for (String role : ROLES) {
            saveUsers(users, role);
        }
        writeFile("orders.txt", "# id|customer|store|status|kitchen|driver|driver rating|driver ratings"
                + "|store rating|delivery fee|tip|review|item count|name|price...\n");
    }

    // Quick helper to build a demo menu from a list of items.
    private static Menu starterMenu(MenuItem... items) {
        Menu menu = new Menu();
        for (MenuItem item : items) {
            menu.addMenuItem(item);
        }
        return menu;
    }

    // Reads the Menu.txt in the project folder (Main Street Grill's starting menu).
    // Each line is "name, price", and the name can be in quotes. Lines starting with #
    // are comments. If a line is bad, it says which line.
    private Menu readStartingMenu(Path path) throws IOException {
        Menu menu = new Menu();
        int lineNumber = 0;
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            lineNumber++;
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            try {
                int comma = line.lastIndexOf(',');
                if (comma < 1) {
                    throw new IllegalArgumentException("Expected a name and price separated by a comma.");
                }
                String name = line.substring(0, comma).trim();
                if (name.length() >= 2 && ((name.startsWith("'") && name.endsWith("'"))
                        || (name.startsWith("\"") && name.endsWith("\"")))) {
                    name = name.substring(1, name.length() - 1);
                }
                menu.addMenuItem(new MenuItem(name, NumberUtil.parsePrice(line.substring(comma + 1))));
            } catch (RuntimeException ex) {
                throw badRecord(path, lineNumber, ex);
            }
        }
        return menu;
    }

    // Loads menus.txt into one Menu per store.
    // Line format: store|name|price|available|description
    // Every store starts with an empty menu, so a store with no food still has one.
    public LinkedHashMap<String, Menu> loadMenus(Map<String, User> users) throws IOException {
        LinkedHashMap<String, Menu> menus = new LinkedHashMap<>();
        for (User user : users.values()) {
            if (user instanceof Store) {
                menus.put(user.getUsername(), new Menu());
            }
        }
        Path path = directory.resolve("menus.txt");
        int lineNumber = 0;
        int count = 0;
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            lineNumber++;
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            try {
                String[] parts = line.split("\\|", -1);
                if (parts.length != 5 || !(parts[3].equals("true") || parts[3].equals("false"))) {
                    throw new IllegalArgumentException("The menu record has the wrong fields.");
                }
                Menu menu = menus.get(parts[0]);
                if (menu == null) {
                    throw new IllegalArgumentException("The menu item belongs to a missing store.");
                }
                menu.addMenuItem(new MenuItem(parts[1], NumberUtil.parsePrice(parts[2]), parts[4],
                        Boolean.parseBoolean(parts[3])));
                count++;
            } catch (RuntimeException ex) {
                throw badRecord(path, lineNumber, ex);
            }
        }
        log("READ", "Loaded menus.txt: " + count + " items from " + menus.size() + " stores.");
        return menus;
    }

    // Writes all the menus back to menus.txt. Old orders aren't affected, since orders
    // keep their own copies of items and prices.
    public void saveMenus(Map<String, Menu> menus) throws IOException {
        StringBuilder text = new StringBuilder("# store|name|price|available|description\n");
        for (Map.Entry<String, Menu> entry : menus.entrySet()) {
            for (MenuItem item : entry.getValue().getItems()) {
                text.append(entry.getKey()).append('|').append(item.getName()).append('|')
                        .append(NumberUtil.formatMoney(item.getPrice())).append('|').append(item.isAvailable())
                        .append('|').append(item.getDescription()).append('\n');
            }
        }
        writeFile("menus.txt", text.toString());
    }

    // Loads admins, customers, drivers, and stores into one map by username.
    // A username can only exist once across all four files.
    public LinkedHashMap<String, User> loadUsers() throws IOException {
        LinkedHashMap<String, User> users = new LinkedHashMap<>();
        for (String role : ROLES) {
            Path path = directory.resolve(userFile(role));
            int lineNumber = 0;
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                lineNumber++;
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                try {
                    User user = parseUser(role, line.split("\\|", -1));
                    if (users.putIfAbsent(user.getUsername(), user) != null) {
                        throw new IllegalArgumentException("There are duplicate usernames.");
                    }
                } catch (RuntimeException ex) {
                    throw badRecord(path, lineNumber, ex);
                }
            }
        }
        log("READ", "Loaded admins.txt, customers.txt, drivers.txt, and stores.txt.");
        return users;
    }

    // Turns one line from a user file into the right object. Each role has its own number of fields:
    //   admins/customers: username|hash|email
    //   drivers:          username|hash|email|available|ratings
    //   stores:           username|hash|email|store name|cuisine|fee|open|approved
    private User parseUser(String role, String[] parts) {
        int expected = switch (role) {
            case "Driver" -> 5;
            case "Store" -> 8;
            default -> 3;
        };
        if (parts.length != expected) {
            throw new IllegalArgumentException("The user record has the wrong number of fields.");
        }
        if (role.equals("Store")) {
            return new Store(parts[0], parts[1], parts[2], parts[3], parts[4], NumberUtil.parsePrice(parts[5]),
                    parseBoolean(parts[6]), parseBoolean(parts[7]));
        }
        User user = DeliverySystem.createUser(role, parts[0], parts[1], parts[2]);
        if (user instanceof Driver driver) {
            driver.setAvailability(parseBoolean(parts[3]));
            driver.restoreRatings(parseRatings(parts[4]));
        }
        return user;
    }

    // Reads exactly "true" or "false". Java's Boolean.parseBoolean would quietly treat
    // a typo like "ture" as false, so this throws instead.
    private static boolean parseBoolean(String text) {
        if (!text.equals("true") && !text.equals("false")) {
            throw new IllegalArgumentException("Expected true or false.");
        }
        return Boolean.parseBoolean(text);
    }

    // Rewrites one role's file (like drivers.txt) from all the users of that role.
    public void saveUsers(Collection<User> users, String role) throws IOException {
        StringBuilder text = new StringBuilder("# username|password hash|email");
        if (role.equals("Driver")) {
            text.append("|available|ratings (oldest first)");
        } else if (role.equals("Store")) {
            text.append("|store name|cuisine|delivery fee|open|approved");
        }
        text.append('\n');
        for (User user : users) {
            if (!user.getRole().equals(role)) {
                continue;
            }
            text.append(user.getUsername()).append('|').append(user.getPasswordHash())
                    .append('|').append(user.getEmail());
            if (user instanceof Driver driver) {
                text.append('|').append(driver.getAvailability()).append('|')
                        .append(formatRatings(driver.getRatings()));
            } else if (user instanceof Store store) {
                text.append('|').append(store.getStoreName()).append('|').append(store.getCuisine())
                        .append('|').append(NumberUtil.formatMoney(store.getDeliveryFee()))
                        .append('|').append(store.isOpen()).append('|').append(store.isActive());
            }
            text.append('\n');
        }
        writeFile(userFile(role), text.toString());
    }

    // Reads orders.txt from top to bottom to rebuild every order.
    // For each line it checks that:
    //   - the customer, store, and driver all exist
    //   - a new order number starts as PLACED / NEW and is bigger than the last one
    //   - an update to an existing order is a valid next step (see validateTransition)
    //   - a driver rating comes with the driver's full rating list, ending in that rating
    // Store ratings get rebuilt by adding them again in order. For drivers, the last saved
    // rating list wins. A bad line stops loading with its line number.
    public LinkedHashMap<Integer, Order> loadOrders(LinkedHashMap<String, User> users) throws IOException {
        LinkedHashMap<Integer, Order> orders = new LinkedHashMap<>();
        LinkedHashMap<String, Deque<Float>> ratingSnapshots = new LinkedHashMap<>();
        Path path = directory.resolve("orders.txt");
        int lineNumber = 0;
        int highestId = 0;
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            lineNumber++;
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            try {
                Order order = parseOrder(line.split("\\|", -1));
                if (!(users.get(order.getCustomer()) instanceof Customer)
                        || !(users.get(order.getStore()) instanceof Store)
                        || (!order.getDriver().isEmpty() && !(users.get(order.getDriver()) instanceof Driver))) {
                    throw new IllegalArgumentException("The order refers to a missing customer, store, or driver.");
                }
                Order previous = orders.get(order.getOrderId());
                if (previous == null) {
                    if (order.getStatus() != Order.Status.PLACED || order.getKitchen() != Order.Kitchen.NEW
                            || order.getOrderId() <= highestId) {
                        throw new IllegalArgumentException("A new order must start as placed with a new number.");
                    }
                    highestId = order.getOrderId();
                } else {
                    validateTransition(previous, order);
                }
                Deque<Float> savedRatings = parseRatings(line.split("\\|", -1)[7]);
                boolean newDriverRating = order.getRating() > 0 && (previous == null || previous.getRating() == 0);
                if (newDriverRating) {
                    if (savedRatings.isEmpty() || savedRatings.getLast() != order.getRating()) {
                        throw new IllegalArgumentException("The order's rating does not match the driver's ratings.");
                    }
                    ratingSnapshots.put(order.getDriver(), savedRatings);
                } else if (!savedRatings.isEmpty()) {
                    throw new IllegalArgumentException("Only a new driver rating can contain a rating snapshot.");
                }
                if (order.getStoreRating() > 0 && (previous == null || previous.getStoreRating() == 0)) {
                    ((Store) users.get(order.getStore())).addRating(order.getStoreRating());
                }
                orders.put(order.getOrderId(), order);
            } catch (RuntimeException ex) {
                throw badRecord(path, lineNumber, ex);
            }
        }
        for (String username : ratingSnapshots.keySet()) {
            ((Driver) users.get(username)).restoreRatings(ratingSnapshots.get(username));
        }
        log("READ", "Replayed orders.txt: " + orders.size() + " orders restored.");
        return orders;
    }

    // Turns one orders.txt line into an Order. The item count is at index 12, followed by
    // name|price pairs, so the field count has to match exactly.
    private Order parseOrder(String[] parts) {
        int count = Integer.parseInt(parts[12]);
        if (count < 1 || count > 100 || parts.length != 13 + count * 2) {
            throw new IllegalArgumentException("The saved item count is not valid.");
        }
        ArrayList<MenuItem> items = new ArrayList<>();
        for (int i = 13; i < parts.length; i += 2) {
            items.add(new MenuItem(parts[i], NumberUtil.parsePrice(parts[i + 1])));
        }
        return new Order(Integer.parseInt(parts[0]), parts[1], parts[2], items, NumberUtil.parsePrice(parts[9]),
                NumberUtil.parsePrice(parts[10]), Order.Status.valueOf(parts[3]), Order.Kitchen.valueOf(parts[4]),
                parts[5], Float.parseFloat(parts[6]), Float.parseFloat(parts[8]), parts[11]);
    }

    // Checks that the change between two lines for the same order is valid.
    // It tries every real Order action (assign driver, confirm, mark ready, ...) on a copy of
    // the previous version. If one of them produces exactly the new line, it's accepted.
    // That way the loader uses the same rules as the app, so I didn't have to write them twice.
    private void validateTransition(Order previous, Order next) {
        List<Consumer<Order>> actions = List.of(
                order -> order.assignDriver(next.getDriver().isEmpty() ? "-" : next.getDriver()),
                Order::confirmByStore, Order::markReady, Order::reject, Order::startDelivery,
                Order::completeDelivery, Order::cancel,
                order -> order.rate(next.getRating()),
                order -> order.rateStore(next.getStoreRating(), next.getReview()));
        for (Consumer<Order> action : actions) {
            Order candidate = previous.copy();
            try {
                action.accept(candidate);
            } catch (IllegalArgumentException ex) {
                continue;
            }
            if (sameOrder(candidate, next)) {
                return;
            }
        }
        throw new IllegalArgumentException("The saved order has an invalid change.");
    }

    // True if every saved field of the two orders matches (items, statuses, driver, ratings, money).
    private static boolean sameOrder(Order first, Order second) {
        if (first.getItems().size() != second.getItems().size()) {
            return false;
        }
        for (int i = 0; i < first.getItems().size(); i++) {
            MenuItem a = first.getItems().get(i);
            MenuItem b = second.getItems().get(i);
            if (!a.getName().equals(b.getName()) || Float.compare(a.getPrice(), b.getPrice()) != 0) {
                return false;
            }
        }
        return first.getOrderId() == second.getOrderId() && first.getCustomer().equals(second.getCustomer())
                && first.getStore().equals(second.getStore()) && first.getStatus() == second.getStatus()
                && first.getKitchen() == second.getKitchen() && first.getDriver().equals(second.getDriver())
                && Float.compare(first.getRating(), second.getRating()) == 0
                && Float.compare(first.getStoreRating(), second.getStoreRating()) == 0
                && first.getReview().equals(second.getReview())
                && Float.compare(first.getDeliveryFee(), second.getDeliveryFee()) == 0
                && Float.compare(first.getTip(), second.getTip()) == 0;
    }

    // Adds one line to the end of orders.txt with the order's full current state.
    // "ratings" is the driver's new rating list when this change is a driver rating, and empty otherwise.
    // Adding to the end can't damage the lines that are already there.
    public void appendOrder(Order order, Deque<Float> ratings) throws IOException {
        StringBuilder text = new StringBuilder();
        text.append(order.getOrderId()).append('|').append(order.getCustomer()).append('|')
                .append(order.getStore()).append('|').append(order.getStatus()).append('|')
                .append(order.getKitchen()).append('|').append(order.getDriver()).append('|')
                .append(order.getRating()).append('|').append(formatRatings(ratings)).append('|')
                .append(order.getStoreRating()).append('|').append(NumberUtil.formatMoney(order.getDeliveryFee()))
                .append('|').append(NumberUtil.formatMoney(order.getTip())).append('|').append(order.getReview())
                .append('|').append(order.getItems().size());
        for (MenuItem item : order.getItems()) {
            text.append('|').append(item.getName()).append('|').append(NumberUtil.formatMoney(item.getPrice()));
        }
        text.append('\n');
        Files.writeString(directory.resolve("orders.txt"), text, StandardCharsets.UTF_8,
                StandardOpenOption.APPEND);
        log("SAVE", "Appended order #" + order.getOrderId() + " to orders.txt: " + order.getStatusLabel()
                + ", total $" + NumberUtil.formatMoney(order.calculateTotalCost()) + ".");
    }

    // Reads a list of ratings like "5.0,4.5,3.0" (oldest first). Empty means none.
    // Each one has to be 1 to 5, and there can be at most 10.
    private Deque<Float> parseRatings(String text) {
        Deque<Float> ratings = new ArrayDeque<>();
        if (!text.isEmpty()) {
            for (String value : text.split(",", -1)) {
                float rating = NumberUtil.parseRating(value);
                if (ratings.size() == Driver.MAX_RATINGS) {
                    throw new IllegalArgumentException("Saved ratings must be 1 to 5, with at most "
                            + Driver.MAX_RATINGS + " ratings.");
                }
                ratings.addLast(rating);
            }
        }
        return ratings;
    }

    // Writes ratings as "5.0,4.5,3.0", keeping them oldest first.
    private String formatRatings(Deque<Float> ratings) {
        StringBuilder text = new StringBuilder();
        for (float rating : ratings) {
            if (!text.isEmpty()) {
                text.append(',');
            }
            text.append(rating);
        }
        return text.toString();
    }

    // Which file each role is saved in.
    private String userFile(String role) {
        return switch (role) {
            case "Admin" -> "admins.txt";
            case "Customer" -> "customers.txt";
            case "Driver" -> "drivers.txt";
            case "Store" -> "stores.txt";
            default -> throw new IllegalArgumentException("Unknown user role.");
        };
    }

    // Safe save: write everything to a temp file, then move it over the real file in one step.
    // If the computer crashes halfway, the old file is still there in one piece.
    // (A few file systems can't do a one-step move, so then it does a normal replace.)
    private void writeFile(String name, String text) throws IOException {
        Path temporary = Files.createTempFile(directory, name, ".tmp");
        try {
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, directory.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
            log("SAVE", "Saved " + name + ".");
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    // Builds the error for a bad line, like "Cannot read orders.txt at line 12: ...",
    // so whoever is fixing it knows exactly where to look.
    private IOException badRecord(Path path, int line, RuntimeException cause) {
        return new IOException("Cannot read " + path.getFileName() + " at line " + line + ": " + cause.getMessage(), cause);
    }

    // Remembers who is logged in so the activity log says who did each thing (null means the system).
    public void setActor(User user) {
        actor = user == null ? "system" : user.getUsername();
        actorRole = user == null ? "System" : user.getRole();
    }

    // Adds one line to activity.txt: time|role|username|event|details.
    // Any "|" or line break in the details gets replaced so it can't break the file.
    // We never pass passwords or hashes in here.
    public void log(String event, String details) throws IOException {
        String safeDetails = details.replace('|', '/').replace('\n', ' ').replace('\r', ' ');
        String line = Instant.now() + "|" + actorRole + "|" + actor + "|" + event + "|" + safeDetails + "\n";
        Files.writeString(directory.resolve("activity.txt"), line, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    // Reads the last 200 activity entries this user is allowed to see. Admins see everything,
    // everyone else only their own. I used a deque so once it hits 200, the oldest drops
    // off the front as new ones are added. That way the whole log never has to sit in memory.
    public ArrayList<ActivityEntry> loadActivity(User user) throws IOException {
        ArrayDeque<ActivityEntry> recent = new ArrayDeque<>();
        Path path = directory.resolve("activity.txt");
        int lineNumber = 0;
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            lineNumber++;
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\\|", -1);
            if (parts.length != 5) {
                throw new IOException("Cannot read activity.txt at line " + lineNumber + ".");
            }
            if (user instanceof Admin || parts[2].equals(user.getUsername())) {
                if (recent.size() == ACTIVITY_LIMIT) {
                    recent.removeFirst();
                }
                recent.addLast(new ActivityEntry(parts[0], parts[1], parts[2], parts[3], parts[4]));
            }
        }
        return new ArrayList<>(recent);
    }

    // Releases the folder lock so the app can open this folder again later.
    @Override
    public void close() throws IOException {
        try {
            if (lock.isValid()) {
                lock.release();
            }
        } finally {
            lockChannel.close();
        }
    }
}
