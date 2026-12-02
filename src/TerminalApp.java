import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Scanner;

/**
 * The terminal version of the app (run it with {@code --cli}).
 *
 * <p>It shows numbered options for whoever is logged in, reads what they type one
 * line at a time, and passes each action to the same {@link DeliverySystem} the
 * desktop window uses. So both versions follow the same rules, and the terminal
 * code only has to deal with typing and printing.
 */
public class TerminalApp {
    private final DeliverySystem system;
    private final Scanner input = new Scanner(System.in);

    // Hooks the terminal up to the shared DeliverySystem.
    public TerminalApp(DeliverySystem system) {
        this.system = system;
    }

    // The main loop. If nobody is logged in it shows the sign-in menu. Otherwise it shows
    // that role's options (through user.viewOptions(), which is polymorphism) and hands the
    // choice to the matching xxxOption method. Option 9 is Activity for every role.
    // A mistake like a wrong password or a bad number just prints the message and loops
    // again, so the program doesn't crash.
    public void run() throws IOException {
        System.out.println("CS233 Delivery System");
        try {
            while (true) {
                try {
                    User user = system.getCurrentUser();
                    if (user == null) {
                        System.out.println("\n1. Log in\n2. Create customer account\n3. Partner with us (store sign-up)\n0. Exit");
                        String option = read("Choose: ");
                        if (option.equals("0")) {
                            break;
                        } else if (option.equals("1")) {
                            system.login(read("Username: "), read("Password: "));
                        } else if (option.equals("2")) {
                            addUser("Customer");
                        } else if (option.equals("3")) {
                            addStore();
                            System.out.println("Thanks! An admin will review your store before customers can see it.");
                        } else {
                            System.out.println("Choose one of the listed options.");
                        }
                    } else {
                        System.out.println("\n" + user.getRole() + ": " + user.getUsername());
                        user.viewOptions();
                        String option = read("Choose: ");
                        if (option.equals("0")) {
                            system.logout();
                        } else if (option.equals("9")) {
                            for (ActivityEntry entry : system.getActivity()) {
                                System.out.println(entry.getTime() + " | " + entry.getUsername() + " | "
                                        + entry.getEvent() + " | " + entry.getDetails());
                            }
                        } else if (user instanceof Admin) {
                            adminOption(option);
                        } else if (user instanceof Customer) {
                            customerOption(option);
                        } else if (user instanceof Store) {
                            storeOption(option);
                        } else {
                            driverOption(option);
                        }
                    }
                } catch (IllegalArgumentException ex) {
                    System.out.println(ex.getMessage());
                }
            }
        } catch (NoSuchElementException ex) {
            // When the input runs out (like when our tests pipe commands in), just quit normally.
        }
        System.out.println("Goodbye.");
    }

    // Runs whichever admin option was picked (1-10): stores, approvals, orders, accounts, drivers, reports.
    private void adminOption(String option) throws IOException {
        switch (option) {
            case "1" -> showStores(system.getStores());
            case "2" -> {
                system.setStoreActive(read("Store username to approve or reinstate: "), true);
                System.out.println("Store approved. Customers can see it now.");
            }
            case "3" -> {
                system.setStoreActive(read("Store username to suspend: "), false);
                System.out.println("Store suspended. Customers can no longer see it.");
            }
            case "4" -> showMenu(read("Store username: "));
            case "5" -> showOrders(system.getAllOrders());
            case "6" -> {
                String role = read("Role (Admin, Customer, Driver, Store): ").trim();
                if (role.equalsIgnoreCase("Store")) {
                    addStore();
                    System.out.println("Store created and approved.");
                } else {
                    addUser(role);
                }
            }
            case "7" -> {
                for (Driver driver : system.getDrivers()) {
                    System.out.printf("%s | available: %s | rating: %.2f (%d ratings)%n",
                            driver.getUsername(), driver.getAvailability(), driver.getAverageRating(), driver.getRatings().size());
                }
            }
            case "8" -> changeProfile();
            case "10" -> showReport(system.getSalesReport());
            default -> System.out.println("Choose one of the listed options.");
        }
    }

    // Prints a sales report. The admin's covers every store, and a store's covers just its own orders.
    private void showReport(SalesReport report) {
        System.out.println("\nSales report");
        System.out.print("Orders placed: " + report.getTotalOrders());
        if (system.getCurrentUser() instanceof Admin) {
            System.out.print(" | Waiting for a driver: " + system.getWaitingCount());
        }
        System.out.println();
        System.out.println("Food sales: $" + NumberUtil.formatMoney(report.getRevenue())
                + " | Delivery fees: $" + NumberUtil.formatMoney(report.getDeliveryFees())
                + " | Tips: $" + NumberUtil.formatMoney(report.getTips())
                + " | Average food order: $" + NumberUtil.formatMoney(report.getAverageOrderValue()));
        System.out.println("Average driver rating: " + average(report.getAverageRating(), report.getRatedOrders())
                + " | Average store rating: " + average(report.getAverageStoreRating(), report.getStoreRatedOrders()));
        System.out.println("Orders by status: " + report.getStatusCounts());
        System.out.println("Items sold (best first): " + (report.getItemsSold().isEmpty() ? "none yet" : report.getItemsSold()));
        if (system.getCurrentUser() instanceof Admin) {
            System.out.println("Food sales by store: " + (report.getSalesByStore().isEmpty() ? "none yet" : report.getSalesByStore()));
            System.out.println("Deliveries by driver: " + (report.getDeliveriesByDriver().isEmpty() ? "none yet" : report.getDeliveriesByDriver()));
        } else {
            System.out.println("Reviews (newest first):");
            if (report.getReviews().isEmpty()) {
                System.out.println("  none yet");
            }
            for (Order order : report.getReviews()) {
                System.out.println("  #" + order.getOrderId() + " " + order.getStoreRating() + "/5 "
                        + (order.getReview().isEmpty() ? "" : "\"" + order.getReview() + "\""));
            }
        }
    }

    // Formats a rating like "4.50 / 5 from 3", or says "no ratings yet".
    private static String average(float value, int count) {
        return count == 0 ? "no ratings yet" : String.format(Locale.ROOT, "%.2f / 5 from %d", value, count);
    }

    // Runs whichever customer option was picked (1-8): browse, order, history, rate, cancel,
    // profile, search, order again. To order, you type the store's username, then the food
    // separated by commas (type an item twice to get two), then an optional tip.
    private void customerOption(String option) throws IOException {
        switch (option) {
            case "1" -> {
                showStores(system.getStores());
                String store = read("Store username to see its menu (blank to go back): ").trim();
                if (!store.isEmpty()) {
                    showMenu(store);
                }
            }
            case "2" -> {
                showStores(system.getStores());
                String store = read("Store username: ").trim();
                showMenu(store);
                String[] names = read("Items, separated by commas (repeat an item for more than one): ").split(",", -1);
                ArrayList<String> items = new ArrayList<>();
                for (String name : names) {
                    items.add(name.trim());
                }
                String tipText = read("Tip for your driver (press Enter for none): ").trim();
                float tip = tipText.isEmpty() ? 0.0f : NumberUtil.parsePrice(tipText);
                Order order = system.placeOrder(store, items, tip);
                System.out.println("Order #" + order.getOrderId() + " placed. Total: $" + NumberUtil.formatMoney(order.calculateTotalCost())
                        + " (food $" + NumberUtil.formatMoney(order.getSubtotal()) + " + delivery $"
                        + NumberUtil.formatMoney(order.getDeliveryFee()) + " + tip $" + NumberUtil.formatMoney(order.getTip()) + ")");
            }
            case "3" -> showOrders(system.getMyOrders());
            case "4" -> rateOrder();
            case "5" -> {
                system.cancelOrder(number("Order number: "));
                System.out.println("Order cancelled.");
            }
            case "6" -> changeProfile();
            case "7" -> {
                String keyword = read("Search stores and food: ");
                List<Store> stores = system.searchStores(keyword);
                if (stores.isEmpty()) {
                    System.out.println("No stores or food match that search.");
                }
                for (Store store : stores) {
                    System.out.println(store.getStoreName() + " (" + store.getUsername() + ")");
                    for (MenuItem item : system.searchMenu(store.getUsername(), keyword)) {
                        System.out.println("  " + item.getName() + " - $" + NumberUtil.formatMoney(item.getPrice()));
                    }
                }
            }
            case "8" -> {
                Order order = system.reorder(number("Order number to repeat: "));
                System.out.println("Order #" + order.getOrderId() + " placed. Total: $" + NumberUtil.formatMoney(order.calculateTotalCost()));
            }
            default -> System.out.println("Choose one of the listed options.");
        }
    }

    // Rates a delivered order: first the driver, then the store with an optional review.
    // Press Enter to skip either one and come back to it later.
    private void rateOrder() throws IOException {
        int id = number("Order number: ");
        String driverText = read("Driver rating (1-5, decimals allowed, Enter to skip): ").trim();
        if (!driverText.isEmpty()) {
            system.rateDriver(id, NumberUtil.parseRating(driverText));
            System.out.println("Driver rating saved.");
        }
        String storeText = read("Store rating (1-5, Enter to skip): ").trim();
        if (!storeText.isEmpty()) {
            float rating = NumberUtil.parseRating(storeText);
            system.rateStore(id, rating, read("Review (optional): "));
            System.out.println("Store rating saved.");
        }
    }

    // Runs whichever store option was picked (1-14): incoming orders, confirm, ready, reject,
    // menu changes, open/close, store details, and sales. On store details, pressing Enter
    // keeps the current value.
    private void storeOption(String option) throws IOException {
        switch (option) {
            case "1" -> showOrders(system.getMyOrders());
            case "2" -> {
                system.confirmOrder(number("Order number: "));
                System.out.println("Order confirmed. A driver will be assigned when one is free.");
            }
            case "3" -> {
                system.markOrderReady(number("Order number: "));
                System.out.println("Order marked ready for pickup.");
            }
            case "4" -> {
                system.rejectOrder(number("Order number: "));
                System.out.println("Order rejected.");
            }
            case "5" -> showMenu(system.getCurrentUser().getUsername());
            case "6" -> {
                system.addMenuItem(read("Food name: "), NumberUtil.parsePrice(read("Price: ")),
                        read("Description (optional): "));
                System.out.println("Item added.");
            }
            case "7" -> {
                String name = read("Food name: ");
                system.updateMenuItem(name, NumberUtil.parsePrice(read("New price: ")), read("New description (optional): "));
                System.out.println("Item updated.");
            }
            case "8" -> {
                String name = read("Food name: ");
                boolean available = read("Type S for sold out or A for available: ").trim().equalsIgnoreCase("A");
                system.setItemAvailable(name, available);
                System.out.println(available ? "Item is available." : "Item marked sold out.");
            }
            case "10" -> {
                system.removeMenuItem(read("Food name: "));
                System.out.println("Item removed.");
            }
            case "11" -> {
                Store store = (Store) system.getCurrentUser();
                system.setStoreOpen(!store.isOpen());
                System.out.println(store.isOpen() ? "Store closed." : "Store open for orders.");
            }
            case "12" -> {
                Store store = (Store) system.getCurrentUser();
                System.out.println("Now: " + store.getStoreName() + " | " + store.getCuisine() + " | delivery fee $"
                        + NumberUtil.formatMoney(store.getDeliveryFee()));
                String name = read("Store name (Enter to keep): ").trim();
                String cuisine = read("Cuisine (Enter to keep): ").trim();
                String fee = read("Delivery fee (Enter to keep): ").trim();
                system.updateStoreDetails(name.isEmpty() ? store.getStoreName() : name,
                        cuisine.isEmpty() ? store.getCuisine() : cuisine,
                        fee.isEmpty() ? store.getDeliveryFee() : NumberUtil.parsePrice(fee));
                System.out.println("Store details saved.");
            }
            case "13" -> showReport(system.getStoreReport());
            case "14" -> changeProfile();
            default -> System.out.println("Choose one of the listed options.");
        }
    }

    // Runs whichever driver option was picked: see orders, pick up, deliver, ratings and tips, profile.
    private void driverOption(String option) throws IOException {
        switch (option) {
            case "1" -> showOrders(system.getMyOrders());
            case "2" -> system.startDelivery(number("Order number: "));
            case "3" -> system.completeDelivery(number("Order number: "));
            case "4" -> {
                Driver driver = (Driver) system.getCurrentUser();
                System.out.printf("Average: %.2f | Deliveries completed: %d | Tips earned: $%s | Last ratings: %s%n",
                        driver.getAverageRating(), system.getCompletedDeliveries(),
                        NumberUtil.formatMoney(system.getTipsEarned()), driver.getRatings());
            }
            case "5" -> changeProfile();
            default -> System.out.println("Choose one of the listed options.");
        }
    }

    // Prints each store on one line: name, username, cuisine, rating, delivery fee, and open or closed.
    private void showStores(List<Store> stores) {
        System.out.println("\nStores");
        if (stores.isEmpty()) {
            System.out.println("No stores yet.");
        }
        for (Store store : stores) {
            String state = !store.isActive() ? "waiting for approval or suspended" : store.isOpen() ? "open" : "closed";
            System.out.printf("%s (%s) | %s | %s | delivery $%s | %s%n", store.getStoreName(), store.getUsername(),
                    store.getCuisine().isEmpty() ? "-" : store.getCuisine(),
                    store.getRatingCount() == 0 ? "new" : String.format(Locale.ROOT, "%.1f stars", store.getAverageRating()),
                    NumberUtil.formatMoney(store.getDeliveryFee()), state);
        }
    }

    // Prints one store's menu, with "(sold out)" next to anything sold out.
    private void showMenu(String store) {
        Store details = system.getStore(store);
        System.out.println("\n" + details.getStoreName() + " menu");
        List<MenuItem> items = system.getMenuItems(store);
        if (items.isEmpty()) {
            System.out.println("No items yet.");
        }
        for (MenuItem item : items) {
            System.out.println(item.getName() + " - $" + NumberUtil.formatMoney(item.getPrice())
                    + (item.isAvailable() ? "" : " (sold out)")
                    + (item.getDescription().isEmpty() ? "" : " - " + item.getDescription()));
        }
    }

    // Prints one line per order. The list comes from getMyOrders() (or getAllOrders() for an
    // admin), so people only ever see their own orders. If an order is waiting for a driver,
    // it also shows its place in line.
    private void showOrders(List<Order> orders) {
        if (orders.isEmpty()) {
            System.out.println("No orders yet.");
        }
        for (Order order : orders) {
            StringBuilder items = new StringBuilder();
            for (MenuItem item : order.getItems()) {
                if (!items.isEmpty()) {
                    items.append(", ");
                }
                items.append(item.getName());
            }
            String status = order.getStatusLabel();
            int position = system.getCurrentUser() instanceof Driver ? 0 : system.getQueuePosition(order.getOrderId());
            if (position > 0) {
                status += " (#" + position + " in line for a driver)";
            }
            System.out.printf("#%d | %s | %s | %s | %s | $%s | driver: %s | driver rating: %s | store rating: %s%n",
                    order.getOrderId(), order.getCustomer(), order.getStore(), items, status,
                    NumberUtil.formatMoney(order.calculateTotalCost()),
                    order.getDriver().isEmpty() ? "not assigned" : order.getDriver(),
                    order.getRating() == 0 ? "-" : order.getRating(),
                    order.getStoreRating() == 0 ? "-" : order.getStoreRating());
        }
    }

    // Asks for a username, password, and email, then creates the account.
    private void addUser(String role) throws IOException {
        system.register(role, read("Username: "), read("Password (6+ characters): "), read("Email: "));
        System.out.println("Account created.");
    }

    // Asks for a new store's login and its public details, then creates the store.
    private void addStore() throws IOException {
        String username = read("Username: ");
        String password = read("Password (6+ characters): ");
        String email = read("Email: ");
        String name = read("Store name: ");
        String cuisine = read("Cuisine (for example Pizza): ");
        String fee = read("Delivery fee (Enter for 0.00): ").trim();
        system.registerStore(username, password, email, name, cuisine, fee.isEmpty() ? 0.0f : NumberUtil.parsePrice(fee));
    }

    // Lets the logged-in user change their email, and their password too if they type one.
    private void changeProfile() throws IOException {
        system.changeInfo(read("Email: "), read("New password (leave blank to keep): "));
        System.out.println("Profile saved.");
    }

    // Shows a prompt and reads the whole line, so things like "California Roll" can have spaces.
    private String read(String prompt) {
        System.out.print(prompt);
        return input.nextLine();
    }

    // Reads a whole number like an order number. Anything else gets a friendly error
    // instead of a NumberFormatException crash.
    private int number(String prompt) {
        try {
            return Integer.parseInt(read(prompt).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Enter a whole number.");
        }
    }
}
