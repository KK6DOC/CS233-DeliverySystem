import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ProjectTest {
    private static int checks;

    @FunctionalInterface
    private interface CheckedAction {
        // Lets a test run an operation that may fail while reading or saving files.
        void run() throws Exception;
    }

    // Runs real file-backed tests without changing the app's normal data folder.
    public static void main(String[] args) throws Exception {
        Path temporary = Files.createTempDirectory("cs233-tests-");
        try {
            orderFlow(temporary.resolve("orders"));
            recentRatings(temporary.resolve("ratings"));
            updatedDriverPriority(temporary.resolve("priority"));
            waitingAfterRestart(temporary.resolve("waiting"));
            acceptedCancellation(temporary.resolve("cancellation"));
            interruptedCancellationSave(temporary.resolve("cancel interrupted"));
            interruptedDriverSave(temporary.resolve("interrupted"));
            activityHistory(temporary.resolve("activity"));
            menuNamesAfterRestart(temporary.resolve("menu names"));
            floatValuesAfterRestart(temporary.resolve("float values"));
            invalidFiles(temporary.resolve("invalid"));
            fileLock(temporary.resolve("lock"));
            menuSearchAndSort(temporary.resolve("search"));
            reorderAndQueue(temporary.resolve("reorder"));
            salesReport(temporary.resolve("report"));
            inputValidation();
            System.out.println("Passed " + checks + " checks.");
        } finally {
            try (var paths = Files.walk(temporary)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    // Checks all roles, FIFO assignment, ownership, menu edits, logs, and restart behavior.
    private static void orderFlow(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            fails(() -> system.getAllOrders(), IllegalArgumentException.class, "Login is required");
            fails(() -> system.register("Admin", "badadmin", "secret12", "bad@example.com"),
                    IllegalArgumentException.class, "Public sign-up cannot create admins");
            fails(() -> system.login("admin", "wrong"), IllegalArgumentException.class, "Wrong password rejected");
            system.register("Customer", "other", "other123", "other@example.com");
            system.login("CUSTOMER", "customer123");
            check(system.getCurrentUser() instanceof Customer, "Customer role is loaded from the account");
            check(system.getMenuItems().size() == 3, "Menu configuration loads all three foods");
            fails(() -> system.addMenuItem("Freebie", 0.0f), IllegalArgumentException.class,
                    "Customers cannot manage the menu");
            Order first = system.placeOrder(List.of("Hamburger", "Fries", "Drink", "Drink"));
            equal(17.96f, first.calculateTotalCost(), "Order total includes repeated items");
            equal("driver1", first.getDriver(), "Equal ratings use a deterministic username tie-break");
            Order second = system.placeOrder(List.of("Drink"));
            equal("driver2", second.getDriver(), "Busy drivers are not assigned twice");
            Order third = system.placeOrder(List.of("Fries"));
            equal(Order.Status.PLACED, third.getStatus(), "Orders wait when every driver is busy");
            Order cancelled = system.placeOrder(List.of("Drink"));
            system.cancelOrder(cancelled.getOrderId());
            Order fifth = system.placeOrder(List.of("Hamburger"));
            check(first.canCancel(), "An accepted order can be cancelled before delivery starts");
            fails(() -> system.rateDriver(first.getOrderId(), 5), IllegalArgumentException.class,
                    "Undelivered orders cannot be rated");
            fails(() -> system.startDelivery(first.getOrderId()), IllegalArgumentException.class,
                    "Customers cannot use driver actions");
            check(system.getActivity().stream().allMatch(entry -> entry.getUsername().equals("customer")),
                    "Customers see only their own activity");
            check(system.getActivity().stream().anyMatch(entry -> entry.getDetails().contains("orders.txt")),
                    "Activity shows actual order-file writes");
            first.getItems().clear();
            equal(4, system.getMyOrders().get(0).getItems().size(), "Returned item lists are defensive copies");
            system.logout();
            system.login("other", "other123");
            equal(0, system.getMyOrders().size(), "A customer cannot see another customer's orders");
            fails(() -> system.cancelOrder(third.getOrderId()), IllegalArgumentException.class,
                    "A customer cannot cancel another customer's order");
            system.logout();
            system.login("driver2", "driver123");
            fails(() -> system.startDelivery(first.getOrderId()), IllegalArgumentException.class,
                    "Drivers cannot update another driver's delivery");
            fails(() -> system.completeDelivery(second.getOrderId()), IllegalArgumentException.class,
                    "Delivery cannot skip the in-progress step");
            system.startDelivery(second.getOrderId());
            system.completeDelivery(second.getOrderId());
            equal("driver2", find(system.getMyOrders(), third.getOrderId()).getDriver(), "The oldest waiting order goes next");
            fails(() -> system.getAllOrders(), IllegalArgumentException.class, "Drivers cannot view all customer orders");
            check(system.getActivity().stream().allMatch(entry -> entry.getUsername().equals("driver2")),
                    "Drivers see only their own activity");
            system.logout();
            system.login("driver1", "driver123");
            system.startDelivery(first.getOrderId());
            system.completeDelivery(first.getOrderId());
            equal(Order.Status.ACCEPTED, find(system.getMyOrders(), fifth.getOrderId()).getStatus(),
                    "Cancelled orders are skipped in the waiting queue");
            system.startDelivery(fifth.getOrderId());
            system.completeDelivery(fifth.getOrderId());
            system.logout();
            system.login("driver2", "driver123");
            system.startDelivery(third.getOrderId());
            system.completeDelivery(third.getOrderId());
            system.logout();
            system.login("customer", "customer123");
            system.rateDriver(first.getOrderId(), 2);
            system.rateDriver(second.getOrderId(), 5);
            fails(() -> system.rateDriver(second.getOrderId(), 1), IllegalArgumentException.class,
                    "A delivery cannot be rated twice");
            fails(() -> system.rateDriver(third.getOrderId(), 6), IllegalArgumentException.class,
                    "Out-of-range ratings are rejected");
            Order sixth = system.placeOrder(List.of("Fries"));
            equal("driver2", sixth.getDriver(), "The highest-rated available driver is chosen");
            system.rateDriver(third.getOrderId(), 1);
            Order seventh = system.placeOrder(List.of("Drink"));
            equal("driver1", seventh.getDriver(), "Rating a busy driver does not make them available");
            system.logout();
            system.login("admin", "admin123");
            system.updateMenu("Hamburger", 12.50f);
            equal(17.96f, system.getAllOrders().get(0).calculateTotalCost(),
                    "Menu changes do not rewrite old order totals");
            system.addMenuItem("Onion rings", 4.50f);
            fails(() -> system.addMenuItem("ONION RINGS", 1.0f), IllegalArgumentException.class,
                    "Menu names cannot be duplicated with different capitalization");
            system.removeMenuItem("Drink");
            system.register("Admin", "helper", "helper123", "helper@example.com");
            system.register("Driver", "driver3", "driver3123", "driver3@example.com");
            check(system.getActivity().stream().anyMatch(entry -> entry.getRole().equals("System")),
                    "Admins can see startup file reads");
            check(system.getActivity().stream().anyMatch(entry -> entry.getUsername().equals("driver1")),
                    "Admins can see driver activity");
            system.changeInfo("new-admin@example.com", "changed123");
        }
        try (DeliverySystem restored = open(directory)) {
            fails(() -> restored.login("admin", "admin123"), IllegalArgumentException.class, "Old password stops working");
            restored.login("admin", "changed123");
            equal("new-admin@example.com", restored.getCurrentUser().getEmail(), "Profile changes survive restart");
            equal(7, restored.getAllOrders().size(), "All orders survive restart");
            equal(Order.Status.CANCELLED, find(restored.getAllOrders(), 4).getStatus(), "Cancelled status survives restart");
            equal(12.50f, restored.getMenuItems().stream()
                    .filter(item -> item.getName().equals("Hamburger")).findFirst().orElseThrow().getPrice(),
                    "Admin price changes survive restart");
            check(restored.getMenuItems().stream().noneMatch(item -> item.getName().equals("Drink")),
                    "Menu removal survives restart");
            check(restored.getDrivers().stream().filter(driver -> driver.getUsername().equals("driver1"))
                    .noneMatch(Driver::getAvailability), "An assigned driver stays busy after restart");
            restored.logout();
            restored.login("helper", "helper123");
            check(restored.getCurrentUser() instanceof Admin, "New admin accounts persist");
            restored.logout();
            restored.login("driver3", "driver3123");
            check(((Driver) restored.getCurrentUser()).getAvailability(), "New unassigned drivers persist as available");
            restored.logout();
            restored.login("driver2", "driver123");
            equal(List.of(5.0f, 1.0f), new ArrayList<>(((Driver) restored.getCurrentUser()).getRatings()),
                    "Ratings restore in the order they were received");
            restored.startDelivery(6);
        }
        try (DeliverySystem restored = open(directory)) {
            restored.login("driver2", "driver123");
            equal(Order.Status.IN_PROGRESS, find(restored.getMyOrders(), 6).getStatus(),
                    "An in-progress delivery survives another restart");
            restored.completeDelivery(6);
            check(((Driver) restored.getCurrentUser()).getAvailability(), "Completed drivers return to the available pool");
        }
        String userFile = Files.readString(directory.resolve("admins.txt"));
        check(!userFile.contains("changed123") && userFile.contains("pbkdf2$"), "User files store hashes instead of passwords");
        String activity = Files.readString(directory.resolve("activity.txt"));
        check(!activity.contains("customer123") && !activity.contains("changed123") && !activity.contains("pbkdf2$"),
                "Activity does not expose passwords or hashes");
        check(Files.readAllLines(directory.resolve("orders.txt")).size() > 8,
                "Order updates append events instead of replacing the transaction log");
    }

    // Checks the ten-rating limit, rating order, heap updates, and restored averages.
    private static void recentRatings(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            for (int i = 1; i <= 11; i++) {
                system.login("customer", "customer123");
                Order order = system.placeOrder(List.of("Fries"));
                equal("driver1", order.getDriver(), "The rated driver stays first when both drivers are available");
                system.logout();
                system.login("driver1", "driver123");
                system.startDelivery(order.getOrderId());
                system.completeDelivery(order.getOrderId());
                system.logout();
                system.login("customer", "customer123");
                system.rateDriver(order.getOrderId(), i == 1 ? 1 : 5);
                system.logout();
            }
            system.login("driver1", "driver123");
            Driver driver = (Driver) system.getCurrentUser();
            equal(10, driver.getRatings().size(), "Only ten ratings are kept");
            equal(5.0f, driver.getAverageRating(), "The 11th rating replaces the oldest rating in the average");
            driver.getRatings().clear();
            equal(10, driver.getRatings().size(), "Rating lists cannot be changed through getters");
        }
        try (DeliverySystem system = open(directory)) {
            system.login("driver1", "driver123");
            Driver driver = (Driver) system.getCurrentUser();
            equal(10, driver.getRatings().size(), "The rating limit survives restart");
            equal(5.0f, driver.getAverageRating(), "The recalculated average survives restart");
        }
    }

    // Checks that an available driver's lower average changes their place in the heap.
    private static void updatedDriverPriority(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("customer", "customer123");
            system.placeOrder(List.of("Fries"));
            system.placeOrder(List.of("Fries"));
            system.logout();
            for (int i = 1; i <= 2; i++) {
                system.login("driver" + i, "driver123");
                system.startDelivery(i);
                system.completeDelivery(i);
                system.logout();
            }
            system.login("customer", "customer123");
            system.rateDriver(1, 5);
            system.rateDriver(2, 4);
            equal("driver1", system.placeOrder(List.of("Fries")).getDriver(), "The current highest average is first");
            system.logout();
            system.login("driver1", "driver123");
            system.startDelivery(3);
            system.completeDelivery(3);
            system.logout();
            system.login("customer", "customer123");
            system.rateDriver(3, 1);
            equal("driver2", system.placeOrder(List.of("Fries")).getDriver(),
                    "An available driver is reordered after a rating lowers their average");
        }
    }

    // Checks that a restart keeps FIFO order and that adding a driver clears the next waiting order.
    private static void waitingAfterRestart(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("customer", "customer123");
            for (int i = 0; i < 4; i++) {
                system.placeOrder(List.of("Drink"));
            }
        }
        try (DeliverySystem system = open(directory)) {
            system.login("customer", "customer123");
            equal(Order.Status.PLACED, find(system.getMyOrders(), 3).getStatus(), "Waiting orders survive restart");
            system.logout();
            system.login("driver2", "driver123");
            system.startDelivery(2);
            system.completeDelivery(2);
            equal(Order.Status.ACCEPTED, find(system.getMyOrders(), 3).getStatus(), "Restored waiting orders keep FIFO order");
            system.logout();
            system.login("admin", "admin123");
            system.register("Driver", "driver3", "driver3123", "driver3@example.com");
            equal("driver3", find(system.getAllOrders(), 4).getDriver(), "A newly added driver takes the next waiting order");
        }
    }

    // Checks accepted cancellations, driver reuse, FIFO order, ownership, and restart behavior.
    private static void acceptedCancellation(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.register("Customer", "other", "other123", "other@example.com");
            system.login("customer", "customer123");
            for (int i = 0; i < 4; i++) {
                system.placeOrder(List.of("Drink"));
            }
            system.logout();
            system.login("other", "other123");
            fails(() -> system.cancelOrder(1), IllegalArgumentException.class,
                    "Another customer cannot cancel an accepted order");
            system.logout();
            system.login("driver1", "driver123");
            fails(() -> system.cancelOrder(1), IllegalArgumentException.class,
                    "A driver cannot use customer cancellation");
            system.logout();
            system.login("customer", "customer123");
            system.cancelOrder(1);
            equal(Order.Status.CANCELLED, find(system.getMyOrders(), 1).getStatus(),
                    "An assigned order can be cancelled before delivery starts");
            equal("driver1", find(system.getMyOrders(), 1).getDriver(),
                    "Cancelled orders keep the assigned driver in their history");
            equal("driver1", find(system.getMyOrders(), 3).getDriver(),
                    "The released driver takes the oldest waiting order");
            equal(Order.Status.PLACED, find(system.getMyOrders(), 4).getStatus(),
                    "Cancellation does not assign the same driver twice");
            fails(() -> system.cancelOrder(1), IllegalArgumentException.class,
                    "An order cannot be cancelled twice");
            fails(() -> system.rateDriver(1, 5), IllegalArgumentException.class,
                    "Cancelled orders cannot be rated");
            system.logout();
            system.login("driver1", "driver123");
            fails(() -> system.startDelivery(1), IllegalArgumentException.class,
                    "Drivers cannot start cancelled orders");
            system.startDelivery(3);
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.cancelOrder(3), IllegalArgumentException.class,
                    "Customers cannot cancel a delivery already in progress");
            system.logout();
            system.login("driver1", "driver123");
            system.completeDelivery(3);
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.cancelOrder(3), IllegalArgumentException.class,
                    "Customers cannot cancel a delivered order");
            system.cancelOrder(2);
            system.logout();
            system.login("admin", "admin123");
            check(system.getDrivers().stream().filter(driver -> driver.getUsername().equals("driver2"))
                    .allMatch(Driver::getAvailability), "Cancelling with no waiting orders leaves the driver available");
        }
        try (DeliverySystem restored = open(directory)) {
            restored.login("admin", "admin123");
            equal(Order.Status.CANCELLED, find(restored.getAllOrders(), 1).getStatus(),
                    "An accepted cancellation survives restart");
            equal("driver1", find(restored.getAllOrders(), 1).getDriver(),
                    "The cancelled order's driver history survives restart");
            equal("driver1", find(restored.getAllOrders(), 4).getDriver(),
                    "Reassigned waiting orders survive restart");
            check(restored.getDrivers().stream().filter(driver -> driver.getUsername().equals("driver1"))
                    .noneMatch(Driver::getAvailability), "A driver remains busy with the next assigned order");
            restored.logout();
            restored.login("customer", "customer123");
            equal("driver2", restored.placeOrder(List.of("Fries")).getDriver(),
                    "The cancelled order's free driver can take another order after restart");
        }
    }

    // Checks that a saved cancellation frees the driver even if the driver-file save fails.
    private static void interruptedCancellationSave(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("customer", "customer123");
            system.placeOrder(List.of("Drink"));
            Files.move(directory.resolve("drivers.txt"), directory.resolve("drivers.saved"));
            Files.createDirectory(directory.resolve("drivers.txt"));
            fails(() -> system.cancelOrder(1), IOException.class, "A cancellation driver-file failure is reported");
        }
        Files.delete(directory.resolve("drivers.txt"));
        Files.move(directory.resolve("drivers.saved"), directory.resolve("drivers.txt"));
        try (DeliverySystem restored = open(directory)) {
            restored.login("customer", "customer123");
            equal(Order.Status.CANCELLED, find(restored.getMyOrders(), 1).getStatus(),
                    "The cancellation append survives a later driver save failure");
            equal("driver1", restored.placeOrder(List.of("Drink")).getDriver(),
                    "Log replay frees the cancelled order's driver despite a stale driver file");
        }
    }

    // Checks recovery when the order log saves but the driver snapshot cannot be replaced.
    private static void interruptedDriverSave(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("customer", "customer123");
            Files.move(directory.resolve("drivers.txt"), directory.resolve("drivers.saved"));
            Files.createDirectory(directory.resolve("drivers.txt"));
            fails(() -> system.placeOrder(List.of("Fries")), IOException.class, "A driver-file write failure is reported");
        }
        Files.delete(directory.resolve("drivers.txt"));
        Files.move(directory.resolve("drivers.saved"), directory.resolve("drivers.txt"));
        try (DeliverySystem system = open(directory)) {
            system.login("driver1", "driver123");
            equal(Order.Status.ACCEPTED, system.getMyOrders().get(0).getStatus(), "The successful order append survives a later save failure");
            check(!((Driver) system.getCurrentUser()).getAvailability(), "Busy state is recovered from orders even with a stale driver file");
        }
    }

    // Checks that the Activity page limit does not delete older saved events.
    private static void activityHistory(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("customer", "customer123");
            for (int i = 0; i < 105; i++) {
                system.changeInfo("customer@example.com", "");
            }
            equal(200, system.getActivity().size(), "The Activity page returns the most recent 200 matching events");
            check(Files.readAllLines(directory.resolve("activity.txt")).size() > 210, "Older activity stays in the persistent file");
        }
        try (DeliverySystem system = open(directory)) {
            system.login("customer", "customer123");
            equal(200, system.getActivity().size(), "Filtered activity history survives restart");
        }
    }

    // Checks food names that could otherwise be mistaken for file comments or quoting.
    private static void menuNamesAfterRestart(Path directory) throws Exception {
        List<String> names = List.of("#1 Special", "'Chef's special'", "\"Daily special\"");
        try (DeliverySystem system = open(directory)) {
            system.login("admin", "admin123");
            for (String name : names) {
                system.addMenuItem(name, 3.10f);
            }
        }
        try (DeliverySystem system = open(directory)) {
            system.login("admin", "admin123");
            for (String name : names) {
                check(system.getMenuItems().stream().anyMatch(item -> item.getName().equals(name)
                        && Float.compare(item.getPrice(), 3.10f) == 0), "A quoted or comment-like food name survives restart: " + name);
            }
        }
    }

    // Checks float prices, decimal ratings, driver priority, and persisted numeric values.
    private static void floatValuesAfterRestart(Path directory) throws Exception {
        equal(4.5f, NumberUtil.parseRating("4.5"), "Decimal ratings are accepted");
        equal("0.30", NumberUtil.formatMoney(0.1f + 0.2f), "Float money is displayed with two decimal places");
        equal(9999.0f, new Order(1, "customer", java.util.Collections.nCopies(100,
                new MenuItem("Bundle", 99.99f))).calculateTotalCost(),
                "A hundred float-priced items do not accumulate a one-cent total error");
        for (float invalid : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
            fails(() -> new MenuItem("Invalid", invalid), IllegalArgumentException.class, "Non-finite prices are rejected");
            fails(() -> NumberUtil.requireRating(invalid), IllegalArgumentException.class, "Non-finite ratings are rejected");
        }
        fails(() -> new Order(1, "customer", List.of(new MenuItem("Food", 1.0f)),
                Order.Status.DELIVERED, "driver1", 0.5f), IllegalArgumentException.class,
                "A saved nonzero rating must be at least one");
        Order overflowing = new Order(1, "customer", List.of(new MenuItem("Large", Float.MAX_VALUE),
                new MenuItem("Large", Float.MAX_VALUE)));
        fails(overflowing::calculateTotalCost, IllegalArgumentException.class, "An overflowing float total is rejected");
        try (DeliverySystem system = open(directory)) {
            system.login("admin", "admin123");
            system.addMenuItem("Small", 0.10f);
            system.logout();
            system.login("customer", "customer123");
            Order order = system.placeOrder(List.of("Small", "Small", "Small"));
            equal(0.30f, order.calculateTotalCost(), "Repeated float prices produce a rounded checkout total");
            system.logout();
            system.login("driver1", "driver123");
            system.startDelivery(order.getOrderId());
            system.completeDelivery(order.getOrderId());
            system.logout();
            system.login("customer", "customer123");
            system.rateDriver(order.getOrderId(), 4.5f);
            equal(4.5f, system.getMyOrders().get(0).getRating(), "The order stores a float rating");
        }
        try (DeliverySystem restored = open(directory)) {
            restored.login("driver1", "driver123");
            Driver driver = (Driver) restored.getCurrentUser();
            equal(List.of(4.5f), new ArrayList<>(driver.getRatings()), "Decimal ratings survive restart");
            equal(4.5f, driver.getAverageRating(), "A driver's average stays a float after restart");
            restored.logout();
            restored.login("customer", "customer123");
            equal(0.30f, restored.getMyOrders().get(0).calculateTotalCost(), "Float checkout prices survive restart");
            equal("driver1", restored.placeOrder(List.of("Small")).getDriver(),
                    "A decimal rating determines the next highest-rated driver");
        }
    }

    // Makes sure malformed or missing data is reported instead of silently reset.
    private static void invalidFiles(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("customer", "customer123");
            system.placeOrder(List.of("Fries"));
        }
        String original = Files.readString(directory.resolve("orders.txt"));
        Files.writeString(directory.resolve("orders.txt"), "broken order\n", StandardOpenOption.APPEND);
        fails(() -> open(directory), IOException.class, "Malformed orders stop startup");
        check(Files.readString(directory.resolve("orders.txt")).startsWith(original), "Malformed data is not overwritten");
        Files.writeString(directory.resolve("orders.txt"), original);
        Files.delete(directory.resolve("customers.txt"));
        fails(() -> open(directory), IOException.class, "Missing user data is not replaced with demo users");
    }

    // Makes sure two application instances cannot overwrite the same data folder.
    private static void fileLock(Path directory) throws Exception {
        try (DeliverySystem first = open(directory)) {
            check(first.getCurrentUser() == null, "A newly opened system starts logged out");
            fails(() -> open(directory), IOException.class, "A second app cannot open the same data folder");
        }
        try (DeliverySystem reopened = open(directory)) {
            check(reopened.getCurrentUser() == null, "Closing the app releases its data-folder lock");
        }
    }

    // Checks values that could break prices, saved fields, and order sizes.
    private static void inputValidation() throws Exception {
        fails(() -> new MenuItem("Bad|name", 1.0f), IllegalArgumentException.class, "Saved field separators are rejected");
        fails(() -> new MenuItem("Bad\nname\nagain", 1.0f), IllegalArgumentException.class, "Multiline names cannot corrupt saved files");
        fails(() -> new MenuItem("Food", 1.001f), IllegalArgumentException.class, "Fractions of cents are rejected");
        fails(() -> new MenuItem("Food", -1f), IllegalArgumentException.class, "Negative prices are rejected");
        fails(() -> new Order(1, "customer", List.of()), IllegalArgumentException.class, "Empty orders are rejected");
        fails(() -> User.normalizeUsername("bad|user"), IllegalArgumentException.class, "Invalid usernames are rejected");
    }

    // Checks case-insensitive menu search and the cheapest-first sort.
    private static void menuSearchAndSort(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            fails(() -> system.searchMenu("fr"), IllegalArgumentException.class, "Menu search needs a login");
            system.login("admin", "admin123");
            system.addMenuItem("Chicken Fries", 3.99f);
            system.logout();
            system.login("customer", "customer123");
            equal(List.of("Chicken Fries", "Fries"), names(system.searchMenu("FRIES")),
                    "Search ignores capitalization and matches part of a name");
            equal(4, system.searchMenu("  ").size(), "A blank search returns the whole menu");
            check(system.searchMenu("pizza").isEmpty(), "A search with no matches returns an empty list");
            equal(List.of("Drink", "Chicken Fries", "Fries", "Hamburger"), names(system.getMenuItemsByPrice()),
                    "Price sort lists the cheapest first and breaks ties by name");
        }
    }

    // Checks reordering at current prices, removed items, and FIFO queue positions.
    private static void reorderAndQueue(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("customer", "customer123");
            Order first = system.placeOrder(List.of("Hamburger", "Drink"));
            Order second = system.placeOrder(List.of("Fries"));
            Order third = system.placeOrder(List.of("Drink"));
            Order fourth = system.placeOrder(List.of("Fries", "Fries"));
            equal(0, system.getQueuePosition(first.getOrderId()), "An assigned order is not in the waiting line");
            equal(1, system.getQueuePosition(third.getOrderId()), "The oldest waiting order is first in line");
            equal(2, system.getQueuePosition(fourth.getOrderId()), "Newer waiting orders are further back");
            system.cancelOrder(third.getOrderId());
            equal(1, system.getQueuePosition(fourth.getOrderId()), "Cancelling moves later orders up the line");
            system.logout();
            system.register("Customer", "stranger", "stranger1", "stranger@example.com");
            system.login("stranger", "stranger1");
            fails(() -> system.getQueuePosition(fourth.getOrderId()), IllegalArgumentException.class,
                    "Customers cannot check another customer's place in line");
            fails(() -> system.reorder(first.getOrderId()), IllegalArgumentException.class,
                    "Customers cannot repeat another customer's order");
            system.logout();
            system.login("admin", "admin123");
            equal(1, system.getQueuePosition(fourth.getOrderId()), "Admins can check any order's place in line");
            equal(1, system.getWaitingCount(), "The admin sees how many orders are waiting");
            system.updateMenu("Hamburger", 10.49f);
            system.logout();
            system.login("customer", "customer123");
            Order repeated = system.reorder(first.getOrderId());
            equal(12.98f, repeated.calculateTotalCost(), "A reorder uses the current menu prices");
            equal(11.48f, system.getMyOrders().get(0).calculateTotalCost(), "The original order keeps its checkout total");
            equal(names(first.getItems()), names(repeated.getItems()), "A reorder copies the same items");
            equal(Order.Status.PLACED, repeated.getStatus(), "A reorder joins the back of the waiting line");
            equal(2, system.getQueuePosition(repeated.getOrderId()), "The reorder waits behind the older order");
            system.logout();
            system.login("admin", "admin123");
            system.removeMenuItem("Drink");
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.reorder(first.getOrderId()), IllegalArgumentException.class,
                    "An order with a removed item cannot be repeated");
            fails(() -> system.reorder(999), IllegalArgumentException.class, "Unknown orders cannot be repeated");
        }
    }

    // Checks the admin report's revenue, status counts, best sellers, and driver totals.
    private static void salesReport(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("admin", "admin123");
            SalesReport empty = system.getSalesReport();
            equal(0.0f, empty.getRevenue(), "An empty report has no revenue");
            equal("", empty.getBestSeller(), "An empty report has no best seller");
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.getSalesReport(), IllegalArgumentException.class, "Customers cannot see the sales report");
            system.placeOrder(List.of("Fries", "Fries", "Drink"));
            system.placeOrder(List.of("Hamburger"));
            Order cancelled = system.placeOrder(List.of("Hamburger", "Hamburger"));
            system.cancelOrder(cancelled.getOrderId());
            system.logout();
            for (int i = 1; i <= 2; i++) {
                system.login("driver" + i, "driver123");
                fails(() -> system.getSalesReport(), IllegalArgumentException.class, "Drivers cannot see the sales report");
                system.startDelivery(i);
                system.completeDelivery(i);
                equal(1, system.getCompletedDeliveries(), "Each driver counts their own completed deliveries");
                system.logout();
            }
            system.login("customer", "customer123");
            system.rateDriver(1, 5);
            system.rateDriver(2, 4);
            system.logout();
            system.login("admin", "admin123");
            SalesReport report = system.getSalesReport();
            equal(3, report.getTotalOrders(), "The report counts every order");
            equal(19.46f, report.getRevenue(), "Revenue includes only delivered orders");
            equal(9.73f, report.getAverageOrderValue(), "The average order value uses delivered orders");
            equal(4.5f, report.getAverageRating(), "The report averages rated deliveries");
            equal(2, report.getCount(Order.Status.DELIVERED), "Delivered orders are counted by status");
            equal(1, report.getCount(Order.Status.CANCELLED), "Cancelled orders are counted by status");
            equal("Fries", report.getBestSeller(), "The best seller has the highest delivered quantity");
            equal(List.of("Fries", "Drink", "Hamburger"), new ArrayList<>(report.getItemsSold().keySet()),
                    "Items sold are listed from most to least, with names breaking ties");
            equal(List.of("driver1", "driver2"), new ArrayList<>(report.getDeliveriesByDriver().keySet()),
                    "Driver totals are listed alphabetically");
            fails(() -> report.getItemsSold().clear(), UnsupportedOperationException.class,
                    "The report cannot be changed after it is built");
        }
    }

    // Lists item names so tests can compare menus and orders.
    private static List<String> names(List<MenuItem> items) {
        ArrayList<String> names = new ArrayList<>();
        for (MenuItem item : items) {
            names.add(item.getName());
        }
        return names;
    }

    // Opens a test system using the project's starting menu.
    private static DeliverySystem open(Path directory) throws IOException {
        return new DeliverySystem(directory, Path.of("Menu.txt"));
    }

    // Finds one order by number without assuming its position in a list.
    private static Order find(List<Order> orders, int id) {
        return orders.stream().filter(order -> order.getOrderId() == id).findFirst().orElseThrow();
    }

    // Checks one expected result and counts it for the test summary.
    private static void check(boolean result, String message) {
        if (!result) {
            throw new AssertionError(message);
        }
        checks++;
    }

    // Compares expected and actual values with a useful failure message.
    private static void equal(Object expected, Object actual, String message) {
        check(expected.equals(actual), message + ": expected " + expected + ", got " + actual);
    }

    // Checks that an invalid operation fails with the expected kind of error.
    private static void fails(CheckedAction action, Class<? extends Exception> type, String message) throws Exception {
        try {
            action.run();
        } catch (Exception ex) {
            check(type.isInstance(ex), message + ": unexpected " + ex);
            return;
        }
        throw new AssertionError(message + ": the operation succeeded unexpectedly");
    }
}
