import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Our main test file: 246 checks on the backend (DeliverySystem, FileManager, and the models).
 *
 * <p>Every test gets its own temporary data folder, so it never touches the real "data"
 * folder. It goes through the full order flow for all four roles, plus the tricky parts:
 * FIFO dispatch, picking drivers by rating and wait time, the ten-rating window, store
 * approval, money adding up to the cent, restarting the app, broken or old files, and
 * two copies of the app trying to use one folder.
 *
 * <p>Run it with test.bat / test.sh. We didn't use JUnit so nothing extra has to be
 * installed. check() and expectFailure() at the bottom do the asserting.
 */
public class ProjectTest {
    private static final String GRILL = "store";
    private static final String SUSHI = "sushi";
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
            dispatchFairness(temporary.resolve("fairness"));
            waitingAfterRestart(temporary.resolve("waiting"));
            cancellationRules(temporary.resolve("cancellation"));
            interruptedDriverSave(temporary.resolve("interrupted"));
            activityHistory(temporary.resolve("activity"));
            menuNamesAfterRestart(temporary.resolve("menu names"));
            floatValuesAfterRestart(temporary.resolve("float values"));
            storeFlow(temporary.resolve("stores"));
            menuSearchAndSort(temporary.resolve("search"));
            reorderAndQueue(temporary.resolve("reorder"));
            salesReport(temporary.resolve("report"));
            invalidFiles(temporary.resolve("invalid"));
            fileLock(temporary.resolve("lock"));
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

    // Checks all roles, the store-then-driver flow, FIFO dispatch, ownership, menu edits, logs, and restart.
    private static void orderFlow(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            fails(() -> system.getAllOrders(), IllegalArgumentException.class, "Login is required");
            fails(() -> system.register("Admin", "badadmin", "secret12", "bad@example.com"),
                    IllegalArgumentException.class, "Public sign-up cannot create admins");
            fails(() -> system.register("Store", "badstore", "secret12", "bad@example.com"),
                    IllegalArgumentException.class, "Stores must use the store sign-up with a store name");
            fails(() -> system.login("admin", "wrong"), IllegalArgumentException.class, "Wrong password rejected");
            system.register("Customer", "other", "other123", "other@example.com");
            system.login("CUSTOMER", "customer123");
            check(system.getCurrentUser() instanceof Customer, "Customer role is loaded from the account");
            equal(2, system.getStores().size(), "Customers only see approved stores");
            equal(3, system.getMenuItems(GRILL).size(), "The grill's starting menu loads all three foods");
            fails(() -> system.addMenuItem("Freebie", 0.0f, ""), IllegalArgumentException.class,
                    "Customers cannot manage a menu");
            fails(() -> system.getMenuItems("tacos"), IllegalArgumentException.class,
                    "Customers cannot open a store that is waiting for approval");
            Order first = system.placeOrder(GRILL, List.of("Hamburger", "Fries", "Drink", "Drink"));
            equal(17.96f, first.calculateTotalCost(), "Order total includes repeated items");
            equal("", first.getDriver(), "No driver is assigned before the store confirms");
            equal("Waiting for store", first.getStatusLabel(), "A new order waits for the store");
            Order second = system.placeOrder(GRILL, List.of("Drink"));
            Order third = system.placeOrder(GRILL, List.of("Fries"));
            Order cancelled = system.placeOrder(GRILL, List.of("Drink"));
            system.cancelOrder(cancelled.getOrderId());
            Order fifth = system.placeOrder(GRILL, List.of("Hamburger"));
            fails(() -> system.rateDriver(first.getOrderId(), 5), IllegalArgumentException.class,
                    "Undelivered orders cannot be rated");
            fails(() -> system.startDelivery(first.getOrderId()), IllegalArgumentException.class,
                    "Customers cannot use driver actions");
            fails(() -> system.confirmOrder(first.getOrderId()), IllegalArgumentException.class,
                    "Customers cannot use store actions");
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

            system.login(GRILL, "store123");
            equal(5, system.getMyOrders().size(), "A store sees the orders placed with it");
            fails(() -> system.confirmOrder(cancelled.getOrderId()), IllegalArgumentException.class,
                    "Cancelled orders cannot be confirmed");
            system.confirmOrder(first.getOrderId());
            equal("driver1", find(system.getMyOrders(), first.getOrderId()).getDriver(),
                    "Confirming an order dispatches the next free driver");
            system.confirmOrder(second.getOrderId());
            equal("driver2", find(system.getMyOrders(), second.getOrderId()).getDriver(), "Busy drivers are not assigned twice");
            system.confirmOrder(third.getOrderId());
            equal(Order.Status.PLACED, find(system.getMyOrders(), third.getOrderId()).getStatus(),
                    "Confirmed orders wait when every driver is busy");
            equal(1, system.getQueuePosition(third.getOrderId()), "The waiting order is first in line");
            system.confirmOrder(fifth.getOrderId());
            fails(() -> system.cancelOrder(first.getOrderId()), IllegalArgumentException.class,
                    "Stores cannot use customer cancellation");
            system.markOrderReady(second.getOrderId());
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.cancelOrder(first.getOrderId()), IllegalArgumentException.class,
                    "Customers cannot cancel once the store starts preparing");
            system.logout();

            system.login("driver2", "driver123");
            fails(() -> system.startDelivery(first.getOrderId()), IllegalArgumentException.class,
                    "Drivers cannot update another driver's delivery");
            fails(() -> system.completeDelivery(second.getOrderId()), IllegalArgumentException.class,
                    "Delivery cannot skip the pickup step");
            system.startDelivery(second.getOrderId());
            system.completeDelivery(second.getOrderId());
            equal("driver2", find(system.getMyOrders(), third.getOrderId()).getDriver(),
                    "The oldest confirmed order goes to the next free driver");
            fails(() -> system.startDelivery(third.getOrderId()), IllegalArgumentException.class,
                    "Drivers cannot pick up food the store has not marked ready");
            fails(() -> system.getAllOrders(), IllegalArgumentException.class, "Drivers cannot view all customer orders");
            check(system.getActivity().stream().allMatch(entry -> entry.getUsername().equals("driver2")),
                    "Drivers see only their own activity");
            system.logout();
            prepareOnly(system, GRILL, first.getOrderId(), third.getOrderId(), fifth.getOrderId());
            system.login("driver1", "driver123");
            system.startDelivery(first.getOrderId());
            system.completeDelivery(first.getOrderId());
            equal(Order.Status.ACCEPTED, find(system.getMyOrders(), fifth.getOrderId()).getStatus(),
                    "Cancelled orders never enter the driver queue");
            system.startDelivery(fifth.getOrderId());
            system.completeDelivery(fifth.getOrderId());
            system.logout();
            deliver(system, "driver2", third.getOrderId());
            system.login("customer", "customer123");
            system.rateDriver(first.getOrderId(), 2);
            system.rateDriver(second.getOrderId(), 5);
            fails(() -> system.rateDriver(second.getOrderId(), 1), IllegalArgumentException.class,
                    "A driver cannot be rated twice for one order");
            fails(() -> system.rateDriver(third.getOrderId(), 6), IllegalArgumentException.class,
                    "Out-of-range ratings are rejected");
            int sixth = system.placeOrder(GRILL, List.of("Fries")).getOrderId();
            system.logout();
            confirmOnly(system, GRILL, sixth);
            equal("driver2", driverOf(system, sixth), "The highest-rated available driver is chosen");
            system.login("customer", "customer123");
            system.rateDriver(third.getOrderId(), 1);
            int seventh = system.placeOrder(GRILL, List.of("Drink")).getOrderId();
            system.logout();
            confirmOnly(system, GRILL, seventh);
            equal("driver1", driverOf(system, seventh), "Rating a busy driver does not make them available");

            system.login(GRILL, "store123");
            system.updateMenu("Hamburger", 12.50f);
            system.addMenuItem("Onion rings", 4.50f, "Crispy and golden");
            fails(() -> system.addMenuItem("ONION RINGS", 1.0f, ""), IllegalArgumentException.class,
                    "Menu names cannot be duplicated with different capitalization");
            system.removeMenuItem("Drink");
            system.logout();
            system.login("admin", "admin123");
            fails(() -> system.updateMenu("Fries", 1.00f), IllegalArgumentException.class,
                    "Admins cannot change a store's menu");
            equal(17.96f, system.getAllOrders().get(0).calculateTotalCost(),
                    "Menu changes do not rewrite old order totals");
            system.register("Admin", "helper", "helper123", "helper@example.com");
            system.register("Driver", "driver3", "driver3123", "driver3@example.com");
            check(system.getActivity().stream().anyMatch(entry -> entry.getRole().equals("System")),
                    "Admins can see startup file reads");
            check(system.getActivity().stream().anyMatch(entry -> entry.getUsername().equals("driver1")),
                    "Admins can see driver activity");
            check(system.getActivity().stream().anyMatch(entry -> entry.getUsername().equals(GRILL)),
                    "Admins can see store activity");
            system.changeInfo("new-admin@example.com", "changed123");
        }
        try (DeliverySystem restored = open(directory)) {
            fails(() -> restored.login("admin", "admin123"), IllegalArgumentException.class, "Old password stops working");
            restored.login("admin", "changed123");
            equal("new-admin@example.com", restored.getCurrentUser().getEmail(), "Profile changes survive restart");
            equal(7, restored.getAllOrders().size(), "All orders survive restart");
            equal(Order.Status.CANCELLED, find(restored.getAllOrders(), 4).getStatus(), "Cancelled status survives restart");
            equal(12.50f, restored.getMenuItems(GRILL).stream()
                    .filter(item -> item.getName().equals("Hamburger")).findFirst().orElseThrow().getPrice(),
                    "Store price changes survive restart");
            equal("Crispy and golden", restored.getMenuItems(GRILL).stream()
                    .filter(item -> item.getName().equals("Onion rings")).findFirst().orElseThrow().getDescription(),
                    "Menu descriptions survive restart");
            check(restored.getMenuItems(GRILL).stream().noneMatch(item -> item.getName().equals("Drink")),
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
            restored.logout();
            restored.login(GRILL, "store123");
            restored.markOrderReady(6);
            restored.logout();
            restored.login("driver2", "driver123");
            restored.startDelivery(6);
        }
        try (DeliverySystem restored = open(directory)) {
            restored.login("driver2", "driver123");
            equal(Order.Status.IN_PROGRESS, find(restored.getMyOrders(), 6).getStatus(),
                    "An in-progress delivery survives another restart");
            restored.completeDelivery(6);
            check(((Driver) restored.getCurrentUser()).getAvailability(), "Completed drivers return to the available pool");
        }
        String userFile = Files.readString(directory.resolve("admins.txt")) + Files.readString(directory.resolve("stores.txt"));
        check(!userFile.contains("changed123") && !userFile.contains("store123") && userFile.contains("pbkdf2$"),
                "User and store files store hashes instead of passwords");
        String activity = Files.readString(directory.resolve("activity.txt"));
        check(!activity.contains("customer123") && !activity.contains("changed123") && !activity.contains("pbkdf2$"),
                "Activity does not expose passwords or hashes");
        check(Files.readAllLines(directory.resolve("orders.txt")).size() > 20,
                "Order updates append events instead of replacing the transaction log");
    }

    // Checks the ten-rating limit, rating order, heap updates, and restored averages.
    private static void recentRatings(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            for (int i = 1; i <= 11; i++) {
                int id = place(system, GRILL, "Fries");
                prepare(system, GRILL, id);
                equal("driver1", driverOf(system, id), "The rated driver stays first when both drivers are available");
                deliver(system, "driver1", id);
                rate(system, id, i == 1 ? 1 : 5);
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
        RatingHistory window = new RatingHistory(3);
        for (float rating : new float[]{1, 2, 3, 4}) {
            window.add(rating);
        }
        equal(List.of(2.0f, 3.0f, 4.0f), new ArrayList<>(window.getRatings()), "A rating window drops its oldest rating");
        equal(3.0f, window.getAverage(), "A rating window averages only what it keeps");
        equal(List.of(3.0f, 4.0f, 5.0f), new ArrayList<>(window.preview(5)), "A preview shows the next window");
        equal(3, window.size(), "A preview does not change the window");
    }

    // Checks that an available driver's lower average changes their place in the heap.
    private static void updatedDriverPriority(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            int first = place(system, GRILL, "Fries");
            int second = place(system, GRILL, "Fries");
            prepare(system, GRILL, first, second);
            deliver(system, "driver1", first);
            deliver(system, "driver2", second);
            rate(system, first, 5);
            rate(system, second, 4);
            int third = place(system, GRILL, "Fries");
            prepare(system, GRILL, third);
            equal("driver1", driverOf(system, third), "The current highest average is first");
            deliver(system, "driver1", third);
            rate(system, third, 1);
            int fourth = place(system, GRILL, "Fries");
            prepare(system, GRILL, fourth);
            equal("driver2", driverOf(system, fourth), "An available driver is reordered after a rating lowers their average");
        }
    }

    // Checks that equal ratings go to the driver who has waited longest, and that unconfirmed orders take no driver.
    private static void dispatchFairness(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            int first = place(system, GRILL, "Fries");
            int second = place(system, GRILL, "Drink");
            prepare(system, GRILL, first, second);
            equal("driver1", driverOf(system, first), "At startup, equal drivers are taken in account order");
            deliver(system, "driver2", second);
            deliver(system, "driver1", first);
            int third = place(system, GRILL, "Fries");
            equal("", driverOf(system, third), "An order the store has not confirmed does not take a driver");
            system.login("admin", "admin123");
            equal(2L, system.getDrivers().stream().filter(Driver::getAvailability).count(),
                    "Both drivers stay free while the store has not confirmed");
            equal("driver2", system.getDrivers().get(0).getUsername(),
                    "With equal ratings, the driver free the longest is next in line");
            system.logout();
            prepare(system, GRILL, third);
            equal("driver2", driverOf(system, third), "Equal ratings go to the driver who has waited longest");
        }
    }

    // Checks that a restart keeps the confirmed-order queue and that adding a driver clears the next order.
    private static void waitingAfterRestart(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            for (int i = 0; i < 4; i++) {
                place(system, GRILL, "Drink");
            }
            prepare(system, GRILL, 1, 2, 3, 4);
            place(system, GRILL, "Fries");
        }
        try (DeliverySystem system = open(directory)) {
            equal(Order.Status.PLACED, statusOf(system, 3), "Waiting orders survive restart");
            deliver(system, "driver2", 2);
            equal("driver2", driverOf(system, 3), "Restored waiting orders keep FIFO order");
            system.login("admin", "admin123");
            system.register("Driver", "driver3", "driver3123", "driver3@example.com");
            equal("driver3", find(system.getAllOrders(), 4).getDriver(), "A newly added driver takes the next confirmed order");
            system.register("Driver", "driver4", "driver4123", "driver4@example.com");
            equal("", find(system.getAllOrders(), 5).getDriver(), "An unconfirmed order is not queued after restart");
        }
    }

    // Checks customer cancellation, store rejection, ownership, and restart behavior.
    private static void cancellationRules(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.register("Customer", "other", "other123", "other@example.com");
            int first = place(system, GRILL, "Drink");
            int second = place(system, GRILL, "Drink");
            int third = place(system, GRILL, "Fries");
            system.login("other", "other123");
            fails(() -> system.cancelOrder(first), IllegalArgumentException.class, "Another customer cannot cancel an order");
            system.logout();
            system.login("driver1", "driver123");
            fails(() -> system.cancelOrder(first), IllegalArgumentException.class, "A driver cannot use customer cancellation");
            system.logout();
            system.login("customer", "customer123");
            system.cancelOrder(first);
            equal(Order.Status.CANCELLED, find(system.getMyOrders(), first).getStatus(),
                    "A new order can be cancelled before the store starts it");
            fails(() -> system.cancelOrder(first), IllegalArgumentException.class, "An order cannot be cancelled twice");
            fails(() -> system.rateDriver(first, 5), IllegalArgumentException.class, "Cancelled orders cannot be rated");
            system.logout();
            confirmOnly(system, GRILL, second);
            system.login("customer", "customer123");
            fails(() -> system.cancelOrder(second), IllegalArgumentException.class,
                    "Customers cannot cancel once the store is preparing the food");
            system.logout();
            system.login(SUSHI, "store123");
            fails(() -> system.rejectOrder(third), IllegalArgumentException.class,
                    "A store cannot reject another store's order");
            system.logout();
            system.login(GRILL, "store123");
            fails(() -> system.rejectOrder(second), IllegalArgumentException.class,
                    "A store cannot reject an order it already confirmed");
            system.rejectOrder(third);
            equal("Rejected by store", find(system.getMyOrders(), third).getStatusLabel(), "Rejected orders say so");
            fails(() -> system.confirmOrder(third), IllegalArgumentException.class, "Rejected orders cannot be confirmed");
            fails(() -> system.markOrderReady(first), IllegalArgumentException.class, "Cancelled orders cannot be marked ready");
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.cancelOrder(third), IllegalArgumentException.class, "Customers cannot cancel a rejected order");
        }
        try (DeliverySystem restored = open(directory)) {
            restored.login("admin", "admin123");
            equal(Order.Status.CANCELLED, find(restored.getAllOrders(), 1).getStatus(), "A cancellation survives restart");
            equal(Order.Kitchen.REJECTED, find(restored.getAllOrders(), 3).getKitchen(), "A rejection survives restart");
            equal("driver1", find(restored.getAllOrders(), 2).getDriver(), "The confirmed order keeps its driver");
        }
    }

    // Checks recovery when the order log saves but the driver snapshot cannot be replaced.
    private static void interruptedDriverSave(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            int id = place(system, GRILL, "Fries");
            system.login(GRILL, "store123");
            Files.move(directory.resolve("drivers.txt"), directory.resolve("drivers.saved"));
            Files.createDirectory(directory.resolve("drivers.txt"));
            fails(() -> system.confirmOrder(id), IOException.class, "A driver-file write failure is reported");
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
            system.login(GRILL, "store123");
            for (String name : names) {
                system.addMenuItem(name, 3.10f, "");
            }
        }
        try (DeliverySystem system = open(directory)) {
            system.login(GRILL, "store123");
            for (String name : names) {
                check(system.getMyMenu().stream().anyMatch(item -> item.getName().equals(name)
                        && Float.compare(item.getPrice(), 3.10f) == 0), "A quoted or comment-like food name survives restart: " + name);
            }
        }
    }

    // Checks float prices, fees, tips, decimal ratings, driver priority, and persisted numeric values.
    private static void floatValuesAfterRestart(Path directory) throws Exception {
        equal(4.5f, NumberUtil.parseRating("4.5"), "Decimal ratings are accepted");
        equal("0.30", NumberUtil.formatMoney(0.1f + 0.2f), "Float money is displayed with two decimal places");
        equal(9999.0f, new Order(1, "customer", GRILL, java.util.Collections.nCopies(100,
                new MenuItem("Bundle", 99.99f)), 0.0f, 0.0f).calculateTotalCost(),
                "A hundred float-priced items do not accumulate a one-cent total error");
        equal(10000.99f, new Order(1, "customer", GRILL, java.util.Collections.nCopies(100,
                new MenuItem("Bundle", 99.99f)), 1.99f, 0.0f).calculateTotalCost(),
                "The delivery fee is added to the food total to the cent");
        for (float invalid : new float[]{Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) {
            fails(() -> new MenuItem("Invalid", invalid), IllegalArgumentException.class, "Non-finite prices are rejected");
            fails(() -> NumberUtil.requireRating(invalid), IllegalArgumentException.class, "Non-finite ratings are rejected");
        }
        fails(() -> new Order(1, "customer", GRILL, List.of(new MenuItem("Food", 1.0f)), 0, 0,
                Order.Status.DELIVERED, Order.Kitchen.READY, "driver1", 0.5f, 0, ""), IllegalArgumentException.class,
                "A saved nonzero rating must be at least one");
        fails(() -> new Order(1, "customer", GRILL, List.of(new MenuItem("Food", 1.0f)), 0, 0,
                Order.Status.IN_PROGRESS, Order.Kitchen.PREPARING, "driver1", 0, 0, ""), IllegalArgumentException.class,
                "A picked-up order must have been ready");
        Order overflowing = new Order(1, "customer", GRILL, List.of(new MenuItem("Large", Float.MAX_VALUE),
                new MenuItem("Large", Float.MAX_VALUE)), 0, 0);
        fails(overflowing::calculateTotalCost, IllegalArgumentException.class, "An overflowing float total is rejected");
        try (DeliverySystem system = open(directory)) {
            system.login(GRILL, "store123");
            system.addMenuItem("Small", 0.10f, "");
            system.logout();
            system.login("customer", "customer123");
            Order order = system.placeOrder(GRILL, List.of("Small", "Small", "Small"));
            equal(0.30f, order.calculateTotalCost(), "Repeated float prices produce a rounded checkout total");
            Order sushi = system.placeOrder(SUSHI, List.of("California Roll"), 2.00f);
            equal(7.49f, sushi.getSubtotal(), "The subtotal is just the food");
            equal(11.48f, sushi.calculateTotalCost(), "The total adds the store's delivery fee and the tip");
            fails(() -> system.placeOrder(SUSHI, List.of("Green Tea"), 100.01f), IllegalArgumentException.class,
                    "Tips over the limit are rejected");
            system.logout();
            prepare(system, GRILL, order.getOrderId());
            prepare(system, SUSHI, sushi.getOrderId());
            deliver(system, "driver1", order.getOrderId());
            deliver(system, "driver2", sushi.getOrderId());
            rate(system, order.getOrderId(), 4.5f);
            system.login("driver2", "driver123");
            equal(2.00f, system.getTipsEarned(), "Drivers earn the tips from their deliveries");
            system.logout();
            system.login("customer", "customer123");
            equal(4.5f, find(system.getMyOrders(), order.getOrderId()).getRating(), "The order stores a float rating");
        }
        try (DeliverySystem restored = open(directory)) {
            restored.login("driver1", "driver123");
            Driver driver = (Driver) restored.getCurrentUser();
            equal(List.of(4.5f), new ArrayList<>(driver.getRatings()), "Decimal ratings survive restart");
            equal(4.5f, driver.getAverageRating(), "A driver's average stays a float after restart");
            restored.logout();
            restored.login("customer", "customer123");
            equal(0.30f, find(restored.getMyOrders(), 1).calculateTotalCost(), "Float checkout prices survive restart");
            equal(11.48f, find(restored.getMyOrders(), 2).calculateTotalCost(), "Fees and tips survive restart");
            int next = restored.placeOrder(GRILL, List.of("Small")).getOrderId();
            restored.logout();
            prepare(restored, GRILL, next);
            equal("driver1", driverOf(restored, next), "A decimal rating determines the next highest-rated driver");
        }
    }

    // Checks store sign-up and approval, menus, sold-out items, hours, fees, suspension, and store ratings.
    private static void storeFlow(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("admin", "admin123");
            fails(() -> system.addMenuItem("Free", 1.0f, ""), IllegalArgumentException.class, "Admins cannot add menu items");
            equal(3, system.getStores().size(), "Admins see every store, including pending ones");
            system.logout();
            system.registerStore("pizza", "store123", "pizza@example.com", "Pizza Palace", "Pizza", 2.50f);
            system.login("customer", "customer123");
            check(system.getStores().stream().noneMatch(store -> store.getUsername().equals("pizza")),
                    "A new store is hidden until an admin approves it");
            fails(() -> system.registerStore("x2store", "secret12", "x@example.com", "X", "", 0), IllegalArgumentException.class,
                    "A logged-in customer cannot sign up a store");
            system.logout();
            system.login("pizza", "store123");
            check(system.getCurrentUser() instanceof Store store && !store.isActive(), "The new store is waiting for approval");
            check(system.getStores().stream().anyMatch(store -> store.getUsername().equals("pizza")),
                    "A pending store can still see itself");
            system.addMenuItem("Cheese Pizza", 12.00f, "Mozzarella and tomato");
            system.addMenuItem("Garlic Knots", 4.00f, "");
            fails(() -> system.setStoreActive("pizza", true), IllegalArgumentException.class, "A store cannot approve itself");
            system.logout();
            system.login("admin", "admin123");
            system.setStoreActive("pizza", true);
            system.logout();
            system.login("customer", "customer123");
            equal(3, system.getStores().size(), "An approved store appears for customers");
            Order first = system.placeOrder("pizza", List.of("Cheese Pizza"));
            equal(14.50f, first.calculateTotalCost(), "The store's delivery fee is charged");
            system.logout();

            system.login("pizza", "store123");
            system.setStoreOpen(false);
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.placeOrder("pizza", List.of("Garlic Knots")), IllegalArgumentException.class,
                    "Closed stores do not take orders");
            system.logout();
            system.login("pizza", "store123");
            system.setStoreOpen(true);
            system.setItemAvailable("Garlic Knots", false);
            system.updateStoreDetails("Pizza Palace", "Pizza and wings", 3.00f);
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.placeOrder("pizza", List.of("Garlic Knots")), IllegalArgumentException.class,
                    "Sold-out items cannot be ordered");
            Order second = system.placeOrder("pizza", List.of("Cheese Pizza"));
            equal(3.00f, second.getDeliveryFee(), "New orders use the store's new delivery fee");
            equal(2.50f, find(system.getMyOrders(), first.getOrderId()).getDeliveryFee(), "Old orders keep their fee");
            system.logout();

            system.login(SUSHI, "store123");
            fails(() -> system.confirmOrder(first.getOrderId()), IllegalArgumentException.class,
                    "A store cannot confirm another store's order");
            system.logout();
            prepare(system, "pizza", first.getOrderId());
            deliver(system, "driver1", first.getOrderId());
            system.login("customer", "customer123");
            fails(() -> system.rateStore(first.getOrderId(), 6, ""), IllegalArgumentException.class,
                    "Store ratings must be from 1 to 5");
            fails(() -> system.rateStore(first.getOrderId(), 4, "bad | review"), IllegalArgumentException.class,
                    "Reviews cannot contain the file separator");
            system.rateStore(first.getOrderId(), 4, "Great crust, arrived hot");
            fails(() -> system.rateStore(first.getOrderId(), 5, ""), IllegalArgumentException.class,
                    "A store cannot be rated twice for one order");
            fails(() -> system.rateStore(second.getOrderId(), 5, ""), IllegalArgumentException.class,
                    "Undelivered orders cannot be rated");
            fails(() -> system.getStoreReport(), IllegalArgumentException.class, "Customers cannot see a store's report");
            system.logout();
            system.login("admin", "admin123");
            system.setStoreActive("pizza", false);
            system.logout();
            system.login("customer", "customer123");
            check(system.getStores().stream().noneMatch(store -> store.getUsername().equals("pizza")),
                    "A suspended store is hidden from customers");
            fails(() -> system.placeOrder("pizza", List.of("Cheese Pizza")), IllegalArgumentException.class,
                    "Customers cannot order from a suspended store");
            equal(2L, system.getMyOrders().stream().filter(order -> order.getStore().equals("pizza")).count(),
                    "Order history from a suspended store stays visible");
            system.logout();
            system.login("pizza", "store123");
            Store pizza = (Store) system.getCurrentUser();
            equal(4.0f, pizza.getAverageRating(), "The store's average includes the new rating");
            SalesReport report = system.getStoreReport();
            equal(2, report.getTotalOrders(), "A store's report only counts its own orders");
            equal("Great crust, arrived hot", report.getReviews().get(0).getReview(), "Stores can read their reviews");
        }
        try (DeliverySystem restored = open(directory)) {
            restored.login("admin", "admin123");
            Store pizza = restored.getStores().stream().filter(store -> store.getUsername().equals("pizza"))
                    .findFirst().orElseThrow();
            check(!pizza.isActive(), "A suspension survives restart");
            equal(3.00f, pizza.getDeliveryFee(), "A store's delivery fee survives restart");
            equal("Pizza and wings", pizza.getCuisine(), "A store's details survive restart");
            equal(1, pizza.getRatingCount(), "Store ratings are rebuilt from the order log");
            restored.logout();
            restored.login("pizza", "store123");
            check(restored.getMyMenu().stream().anyMatch(item -> item.getName().equals("Garlic Knots") && !item.isAvailable()),
                    "Sold-out items stay sold out after restart");
            equal("Great crust, arrived hot", restored.getStoreReport().getReviews().get(0).getReview(),
                    "Reviews survive restart");
        }
    }

    // Checks menu search, the cheapest-first sort, and store search by name, cuisine, or food.
    private static void menuSearchAndSort(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            fails(() -> system.searchMenu(GRILL, "fr"), IllegalArgumentException.class, "Menu search needs a login");
            system.login(GRILL, "store123");
            system.addMenuItem("Chicken Fries", 3.99f, "");
            system.logout();
            system.login("customer", "customer123");
            equal(List.of("Chicken Fries", "Fries"), names(system.searchMenu(GRILL, "FRIES")),
                    "Search ignores capitalization and matches part of a name");
            equal(4, system.searchMenu(GRILL, "  ").size(), "A blank search returns the whole menu");
            check(system.searchMenu(GRILL, "pizza").isEmpty(), "A search with no matches returns an empty list");
            equal(List.of("Drink", "Chicken Fries", "Fries", "Hamburger"), names(system.getMenuItemsByPrice(GRILL)),
                    "Price sort lists the cheapest first and breaks ties by name");
            equal(List.of("Sakura Sushi"), storeNames(system.searchStores("roll")), "Store search finds stores by their food");
            equal(List.of("Main Street Grill"), storeNames(system.searchStores("burg")), "Store search matches the cuisine");
            check(system.searchStores("taco").isEmpty(), "Store search hides stores waiting for approval");
            equal(2, system.searchStores("").size(), "A blank store search lists every approved store");
        }
    }

    // Checks reordering at current prices, sold-out and removed items, and driver-queue positions.
    private static void reorderAndQueue(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            int first = place(system, GRILL, "Hamburger", "Drink");
            int second = place(system, GRILL, "Fries");
            int third = place(system, GRILL, "Drink");
            int fourth = place(system, GRILL, "Fries", "Fries");
            system.login("customer", "customer123");
            equal(0, system.getQueuePosition(third), "Orders the store has not confirmed are not in the driver line");
            system.logout();
            confirmOnly(system, GRILL, first, second, third, fourth);
            system.login("customer", "customer123");
            equal(0, system.getQueuePosition(first), "An assigned order is not in the driver line");
            equal(1, system.getQueuePosition(third), "The oldest confirmed order is first in line");
            equal(2, system.getQueuePosition(fourth), "Newer confirmed orders are further back");
            system.logout();
            prepareOnly(system, GRILL, second);
            deliver(system, "driver2", second);
            system.login("customer", "customer123");
            equal(1, system.getQueuePosition(fourth), "A freed driver moves later orders up the line");
            system.logout();
            system.register("Customer", "stranger", "stranger1", "stranger@example.com");
            system.login("stranger", "stranger1");
            fails(() -> system.getQueuePosition(fourth), IllegalArgumentException.class,
                    "Customers cannot check another customer's place in line");
            fails(() -> system.reorder(first), IllegalArgumentException.class,
                    "Customers cannot repeat another customer's order");
            system.logout();
            system.login(SUSHI, "store123");
            fails(() -> system.getQueuePosition(fourth), IllegalArgumentException.class,
                    "Stores cannot check another store's orders");
            system.logout();
            system.login("admin", "admin123");
            equal(1, system.getQueuePosition(fourth), "Admins can check any order's place in line");
            equal(1, system.getWaitingCount(), "The admin sees how many orders are waiting for a driver");
            system.logout();
            system.login(GRILL, "store123");
            equal(1, system.getQueuePosition(fourth), "A store can check its own order's place in line");
            system.updateMenu("Hamburger", 10.49f);
            system.logout();
            system.login("customer", "customer123");
            Order repeated = system.reorder(first);
            equal(12.98f, repeated.calculateTotalCost(), "A reorder uses the current menu prices");
            equal(11.48f, find(system.getMyOrders(), first).calculateTotalCost(), "The original order keeps its checkout total");
            equal(names(find(system.getMyOrders(), first).getItems()), names(repeated.getItems()), "A reorder copies the same items");
            equal("Waiting for store", repeated.getStatusLabel(), "A reorder waits for the store to confirm it");
            Order sushi = system.placeOrder(SUSHI, List.of("Miso Soup"), 3.00f);
            equal(3.00f, system.reorder(sushi.getOrderId()).getTip(), "A reorder keeps the earlier tip");
            system.logout();
            system.login(GRILL, "store123");
            system.setItemAvailable("Drink", false);
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.reorder(first), IllegalArgumentException.class, "An order with a sold-out item cannot be repeated");
            system.logout();
            system.login(GRILL, "store123");
            system.removeMenuItem("Drink");
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.reorder(first), IllegalArgumentException.class, "An order with a removed item cannot be repeated");
            fails(() -> system.reorder(999), IllegalArgumentException.class, "Unknown orders cannot be repeated");
        }
    }

    // Checks the admin and store reports: food sales, fees, tips, statuses, best sellers, stores, and drivers.
    private static void salesReport(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("admin", "admin123");
            SalesReport empty = system.getSalesReport();
            equal(0.0f, empty.getRevenue(), "An empty report has no revenue");
            equal("", empty.getBestSeller(), "An empty report has no best seller");
            fails(() -> system.getStoreReport(), IllegalArgumentException.class, "The admin report is separate from store reports");
            system.logout();
            system.login("customer", "customer123");
            fails(() -> system.getSalesReport(), IllegalArgumentException.class, "Customers cannot see the sales report");
            int first = system.placeOrder(GRILL, List.of("Fries", "Fries", "Drink")).getOrderId();
            int second = system.placeOrder(SUSHI, List.of("California Roll"), 2.00f).getOrderId();
            int cancelled = system.placeOrder(GRILL, List.of("Hamburger", "Hamburger")).getOrderId();
            system.cancelOrder(cancelled);
            system.logout();
            prepare(system, GRILL, first);
            prepare(system, SUSHI, second);
            deliver(system, "driver1", first);
            deliver(system, "driver2", second);
            for (String driver : new String[]{"driver1", "driver2"}) {
                system.login(driver, "driver123");
                fails(() -> system.getSalesReport(), IllegalArgumentException.class, "Drivers cannot see the sales report");
                equal(1, system.getCompletedDeliveries(), "Each driver counts their own completed deliveries");
                system.logout();
            }
            system.login("customer", "customer123");
            system.rateDriver(first, 5);
            system.rateDriver(second, 4);
            system.rateStore(first, 4, "Hot and fast");
            system.rateStore(second, 5, "");
            system.logout();
            system.login("admin", "admin123");
            SalesReport report = system.getSalesReport();
            equal(3, report.getTotalOrders(), "The report counts every order");
            equal(17.96f, report.getRevenue(), "Food sales include only delivered orders");
            equal(1.99f, report.getDeliveryFees(), "Delivery fees are reported separately");
            equal(2.00f, report.getTips(), "Tips are reported separately");
            equal(21.95f, report.getGrossSales(), "Gross sales add food, fees, and tips");
            equal(8.98f, report.getAverageOrderValue(), "The average food order uses delivered orders");
            equal(4.5f, report.getAverageRating(), "The report averages driver ratings");
            equal(4.5f, report.getAverageStoreRating(), "The report averages store ratings");
            equal(2, report.getCount(Order.Status.DELIVERED), "Delivered orders are counted by status");
            equal(1, report.getCount(Order.Status.CANCELLED), "Cancelled orders are counted by status");
            equal("Fries", report.getBestSeller(), "The best seller has the highest delivered quantity");
            equal(List.of("Fries", "California Roll", "Drink"), new ArrayList<>(report.getItemsSold().keySet()),
                    "Items sold are listed from most to least, with names breaking ties");
            equal(List.of(GRILL, SUSHI), new ArrayList<>(report.getSalesByStore().keySet()), "Food sales are split by store");
            equal(7.49f, report.getSalesByStore().get(SUSHI), "Each store's food sales are totaled");
            equal(List.of("driver1", "driver2"), new ArrayList<>(report.getDeliveriesByDriver().keySet()),
                    "Driver totals are listed alphabetically");
            fails(() -> report.getItemsSold().clear(), UnsupportedOperationException.class,
                    "The report cannot be changed after it is built");
            system.logout();
            system.login(GRILL, "store123");
            SalesReport grill = system.getStoreReport();
            equal(2, grill.getTotalOrders(), "A store report only counts that store's orders");
            equal(10.47f, grill.getRevenue(), "A store report shows that store's food sales");
            equal(List.of("Hot and fast"), grill.getReviews().stream().map(Order::getReview).toList(),
                    "A store report lists that store's reviews");
        }
    }

    // Makes sure malformed, missing, or old-format data is reported instead of silently reset.
    private static void invalidFiles(Path directory) throws Exception {
        try (DeliverySystem system = open(directory)) {
            system.login("customer", "customer123");
            system.placeOrder(GRILL, List.of("Fries"));
        }
        String original = Files.readString(directory.resolve("orders.txt"));
        Files.writeString(directory.resolve("orders.txt"), "broken order\n", StandardOpenOption.APPEND);
        fails(() -> open(directory), IOException.class, "Malformed orders stop startup");
        check(Files.readString(directory.resolve("orders.txt")).startsWith(original), "Malformed data is not overwritten");
        Files.writeString(directory.resolve("orders.txt"), original.replace("|PLACED|NEW|", "|DELIVERED|NEW|"));
        fails(() -> open(directory), IOException.class, "A log that skips the store and driver steps is rejected");
        Files.writeString(directory.resolve("orders.txt"), original);
        Files.delete(directory.resolve("customers.txt"));
        fails(() -> open(directory), IOException.class, "Missing user data is not replaced with demo users");
        Path old = Files.createDirectories(directory.resolveSibling("old version"));
        Files.writeString(old.resolve("Menu.txt"), "\"Fries\", 3.99\n");
        Files.writeString(old.resolve("customers.txt"), "");
        try {
            open(old).close();
            throw new AssertionError("Old single-restaurant data should not open");
        } catch (IOException ex) {
            check(ex.getMessage().contains("older"), "Old single-restaurant data gets a clear message");
        }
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

    // Checks values that could break prices, saved fields, store details, and order sizes.
    private static void inputValidation() throws Exception {
        fails(() -> new MenuItem("Bad|name", 1.0f), IllegalArgumentException.class, "Saved field separators are rejected");
        fails(() -> new MenuItem("Bad\nname\nagain", 1.0f), IllegalArgumentException.class, "Multiline names cannot corrupt saved files");
        fails(() -> new MenuItem("Food", 1.001f), IllegalArgumentException.class, "Fractions of cents are rejected");
        fails(() -> new MenuItem("Food", -1f), IllegalArgumentException.class, "Negative prices are rejected");
        fails(() -> new MenuItem("Food", 1f, "bad|description", true), IllegalArgumentException.class,
                "Descriptions cannot contain the file separator");
        fails(() -> new Order(1, "customer", GRILL, List.of(), 0, 0), IllegalArgumentException.class, "Empty orders are rejected");
        fails(() -> new Order(1, "customer", GRILL, List.of(new MenuItem("Food", 1f)), 0, 100.01f),
                IllegalArgumentException.class, "Tips over the limit are rejected");
        fails(() -> User.normalizeUsername("bad|user"), IllegalArgumentException.class, "Invalid usernames are rejected");
        String hash = PasswordUtil.hash("store123");
        fails(() -> new Store("newstore", hash, "s@example.com", " ", "", 0, true, true), IllegalArgumentException.class,
                "A store needs a name");
        fails(() -> new Store("newstore", hash, "s@example.com", "Shop", "", 50.01f, true, true), IllegalArgumentException.class,
                "Delivery fees over $50 are rejected");
        equal(new ArrayDeque<Float>().size(), new RatingHistory(1).size(), "A new rating history is empty");
        fails(() -> new RatingHistory(0), IllegalArgumentException.class, "A rating history needs room for a rating");
    }

    // Lists store names so tests can compare search results.
    private static List<String> storeNames(List<Store> stores) {
        return stores.stream().map(Store::getStoreName).toList();
    }

    // Opens a test system using the project's starting menu.
    private static DeliverySystem open(Path directory) throws IOException {
        return new DeliverySystem(directory, Path.of("Menu.txt"));
    }

    // Logs in as the demo customer, places one order, and logs out.
    private static int place(DeliverySystem system, String store, String... items) throws Exception {
        system.login("customer", "customer123");
        int id = system.placeOrder(store, List.of(items)).getOrderId();
        system.logout();
        return id;
    }

    // Logs in as a store, confirms and readies the orders, and logs out.
    private static void prepare(DeliverySystem system, String store, int... ids) throws Exception {
        system.login(store, "store123");
        for (int id : ids) {
            system.confirmOrder(id);
            system.markOrderReady(id);
        }
        system.logout();
    }

    // Logs in as a store and only confirms the orders.
    private static void confirmOnly(DeliverySystem system, String store, int... ids) throws Exception {
        system.login(store, "store123");
        for (int id : ids) {
            system.confirmOrder(id);
        }
        system.logout();
    }

    // Logs in as a store and marks already confirmed orders ready.
    private static void prepareOnly(DeliverySystem system, String store, int... ids) throws Exception {
        system.login(store, "store123");
        for (int id : ids) {
            system.markOrderReady(id);
        }
        system.logout();
    }

    // Logs in as a driver, picks up and delivers the orders, and logs out.
    private static void deliver(DeliverySystem system, String driver, int... ids) throws Exception {
        system.login(driver, "driver123");
        for (int id : ids) {
            system.startDelivery(id);
            system.completeDelivery(id);
        }
        system.logout();
    }

    // Logs in as the demo customer, rates the driver, and logs out.
    private static void rate(DeliverySystem system, int id, float rating) throws Exception {
        system.login("customer", "customer123");
        system.rateDriver(id, rating);
        system.logout();
    }

    // Looks up an order's driver as the admin.
    private static String driverOf(DeliverySystem system, int id) throws Exception {
        system.login("admin", "admin123");
        String driver = find(system.getAllOrders(), id).getDriver();
        system.logout();
        return driver;
    }

    // Looks up an order's delivery status as the admin.
    private static Order.Status statusOf(DeliverySystem system, int id) throws Exception {
        system.login("admin", "admin123");
        Order.Status status = find(system.getAllOrders(), id).getStatus();
        system.logout();
        return status;
    }

    // Finds one order by number without assuming its position in a list.
    private static Order find(List<Order> orders, int id) {
        return orders.stream().filter(order -> order.getOrderId() == id).findFirst().orElseThrow();
    }

    // Lists item names so tests can compare menus and orders.
    private static List<String> names(List<MenuItem> items) {
        ArrayList<String> names = new ArrayList<>();
        for (MenuItem item : items) {
            names.add(item.getName());
        }
        return names;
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
