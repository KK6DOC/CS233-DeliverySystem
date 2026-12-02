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
 * Reads and writes every data file in one folder. Menu and user files are
 * rewritten in full through a temporary file and an atomic move, so a crash
 * never leaves a half-written file. Orders are stored as an append-only log:
 * each change adds a full snapshot line, and loading replays the log so the
 * latest snapshot of each order wins. While replaying, every change is checked
 * by running the same {@link Order} method the app would have used, so a log
 * that skips a step is rejected. A file lock stops two copies of the app from
 * editing the same folder at once.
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

    // Opens the data folder and keeps two copies of the app from editing it at once.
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

    // Creates the demo accounts, stores, and menus only when none of the data files exist yet.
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

    // Builds a demo menu from a few items.
    private static Menu starterMenu(MenuItem... items) {
        Menu menu = new Menu();
        for (MenuItem item : items) {
            menu.addMenuItem(item);
        }
        return menu;
    }

    // Reads the project's starting Menu.txt: one "name, price" per line, names optionally quoted.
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

    // Loads every store's menu; each line is store|name|price|available|description.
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

    // Saves every store's menu without changing prices inside old orders.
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

    // Loads all four user files into one username lookup.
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

    // Turns one saved line into the right kind of user.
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

    // Reads "true" or "false" and rejects anything else.
    private static boolean parseBoolean(String text) {
        if (!text.equals("true") && !text.equals("false")) {
            throw new IllegalArgumentException("Expected true or false.");
        }
        return Boolean.parseBoolean(text);
    }

    // Writes one role's file, including the extra fields drivers and stores need.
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

    // Replays the order log, keeps each order's latest saved version, and rebuilds ratings.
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

    // Builds an order from the fields of one log line.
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

    // Accepts a saved change only if one real order action turns the previous snapshot into the next one.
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

    // Compares every saved field of two orders.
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

    // Appends a full order snapshot each time an order is placed or updated.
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

    // Reads a driver's saved ratings in the order they were received.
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

    // Joins ratings without changing their oldest-to-newest order.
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

    // Chooses the file for a user role.
    private String userFile(String role) {
        return switch (role) {
            case "Admin" -> "admins.txt";
            case "Customer" -> "customers.txt";
            case "Driver" -> "drivers.txt";
            case "Store" -> "stores.txt";
            default -> throw new IllegalArgumentException("Unknown user role.");
        };
    }

    // Replaces a text file only after its new contents have been written.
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

    // Includes the file and line number when saved data cannot be read.
    private IOException badRecord(Path path, int line, RuntimeException cause) {
        return new IOException("Cannot read " + path.getFileName() + " at line " + line + ": " + cause.getMessage(), cause);
    }

    // Tags later file activity with the user who requested it.
    public void setActor(User user) {
        actor = user == null ? "system" : user.getUsername();
        actorRole = user == null ? "System" : user.getRole();
    }

    // Records activity without saving credentials or full user-file contents.
    public void log(String event, String details) throws IOException {
        String safeDetails = details.replace('|', '/').replace('\n', ' ').replace('\r', ' ');
        String line = Instant.now() + "|" + actorRole + "|" + actor + "|" + event + "|" + safeDetails + "\n";
        Files.writeString(directory.resolve("activity.txt"), line, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    // Returns recent activity, limited to the current user unless they are an admin.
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

    // Releases the data folder when the app closes.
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
