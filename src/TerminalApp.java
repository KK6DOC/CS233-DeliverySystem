import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;

/**
 * The text-based interface, started with {@code --cli}. It reads one line at a
 * time, shows each role its own numbered options, and sends every action to the
 * same {@link DeliverySystem} used by the desktop app, so both interfaces follow
 * the same rules.
 */
public class TerminalApp {
    private final DeliverySystem system;
    private final Scanner input = new Scanner(System.in);

    // Shares the same delivery system used by the desktop app.
    public TerminalApp(DeliverySystem system) {
        this.system = system;
    }

    // Runs the login menu and sends each user to their own dashboard.
    public void run() throws IOException {
        System.out.println("CS233 Delivery System");
        try {
            while (true) {
                try {
                    User user = system.getCurrentUser();
                    if (user == null) {
                        System.out.println("\n1. Log in\n2. Create customer account\n0. Exit");
                        String option = read("Choose: ");
                        if (option.equals("0")) {
                            break;
                        } else if (option.equals("1")) {
                            system.login(read("Username: "), read("Password: "));
                        } else if (option.equals("2")) {
                            addUser("Customer");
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
                        } else {
                            driverOption(option);
                        }
                    }
                } catch (IllegalArgumentException ex) {
                    System.out.println(ex.getMessage());
                }
            }
        } catch (NoSuchElementException ex) {
            // End of input also closes the program when commands are piped in.
        }
        System.out.println("Goodbye.");
    }

    // Handles the admin's menu and account options.
    private void adminOption(String option) throws IOException {
        switch (option) {
            case "1" -> showMenu();
            case "2" -> system.addMenuItem(read("Food name: "), NumberUtil.parsePrice(read("Price: ")));
            case "3" -> system.updateMenu(read("Food name: "), NumberUtil.parsePrice(read("New price: ")));
            case "4" -> system.removeMenuItem(read("Food name: "));
            case "5" -> showOrders(system.getAllOrders());
            case "6" -> addUser(read("Role (Admin, Customer, Driver): "));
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

    // Prints the admin's sales report.
    private void showReport(SalesReport report) {
        System.out.println("\nSales report");
        System.out.printf("Orders placed: %d | Waiting for a driver: %d%n", report.getTotalOrders(), system.getWaitingCount());
        System.out.println("Revenue from delivered orders: $" + NumberUtil.formatMoney(report.getRevenue())
                + " | Average delivered order: $" + NumberUtil.formatMoney(report.getAverageOrderValue()));
        System.out.println("Average customer rating: " + (report.getRatedOrders() == 0 ? "no ratings yet"
                : String.format(java.util.Locale.ROOT, "%.2f / 5 from %d ratings", report.getAverageRating(), report.getRatedOrders())));
        System.out.println("Orders by status: " + report.getStatusCounts());
        System.out.println("Items sold (best first): " + (report.getItemsSold().isEmpty() ? "none yet" : report.getItemsSold()));
        System.out.println("Deliveries by driver: " + (report.getDeliveriesByDriver().isEmpty() ? "none yet" : report.getDeliveriesByDriver()));
    }

    // Handles ordering, order history, and customer ratings.
    private void customerOption(String option) throws IOException {
        switch (option) {
            case "1" -> showMenu();
            case "2" -> {
                showMenu();
                String[] names = read("Items, separated by commas (repeat an item for more than one): ").split(",", -1);
                ArrayList<String> items = new ArrayList<>();
                for (String name : names) {
                    items.add(name.trim());
                }
                Order order = system.placeOrder(items);
                System.out.println("Order #" + order.getOrderId() + " placed. Total: $" + NumberUtil.formatMoney(order.calculateTotalCost()));
            }
            case "3" -> showOrders(system.getMyOrders());
            case "4" -> {
                system.rateDriver(number("Order number: "), NumberUtil.parseRating(read("Rating (1-5, decimals allowed): ")));
                System.out.println("Rating saved.");
            }
            case "5" -> {
                system.cancelOrder(number("Order number: "));
                System.out.println("Order cancelled.");
            }
            case "6" -> changeProfile();
            case "7" -> {
                List<MenuItem> matches = system.searchMenu(read("Search for: "));
                if (matches.isEmpty()) {
                    System.out.println("No menu items match that search.");
                }
                for (MenuItem item : matches) {
                    System.out.println(item.getName() + " - $" + NumberUtil.formatMoney(item.getPrice()));
                }
            }
            case "8" -> {
                Order order = system.reorder(number("Order number to repeat: "));
                System.out.println("Order #" + order.getOrderId() + " placed. Total: $" + NumberUtil.formatMoney(order.calculateTotalCost()));
            }
            default -> System.out.println("Choose one of the listed options.");
        }
    }

    // Handles the driver's assigned orders and delivery updates.
    private void driverOption(String option) throws IOException {
        switch (option) {
            case "1" -> showOrders(system.getMyOrders());
            case "2" -> system.startDelivery(number("Order number: "));
            case "3" -> system.completeDelivery(number("Order number: "));
            case "4" -> {
                Driver driver = (Driver) system.getCurrentUser();
                System.out.printf("Average: %.2f | Deliveries completed: %d | Last ratings: %s%n",
                        driver.getAverageRating(), system.getCompletedDeliveries(), driver.getRatings());
            }
            case "5" -> changeProfile();
            default -> System.out.println("Choose one of the listed options.");
        }
    }

    // Lists the food available for a new order.
    private void showMenu() {
        System.out.println("\nMenu");
        for (MenuItem item : system.getMenuItems()) {
            System.out.println(item.getName() + " - $" + NumberUtil.formatMoney(item.getPrice()));
        }
    }

    // Prints order details without exposing another customer's history.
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
            String status = order.getStatus().toString();
            if (order.getStatus() == Order.Status.PLACED && !(system.getCurrentUser() instanceof Driver)) {
                status += " (#" + system.getQueuePosition(order.getOrderId()) + " in line)";
            }
            System.out.printf("#%d | %s | %s | %s | $%s | driver: %s | rating: %s%n",
                    order.getOrderId(), order.getCustomer(), items, status, NumberUtil.formatMoney(order.calculateTotalCost()),
                    order.getDriver().isEmpty() ? "waiting" : order.getDriver(),
                    order.getRating() == 0 ? "not rated" : order.getRating());
        }
    }

    // Collects the information for a new customer or an admin-created user.
    private void addUser(String role) throws IOException {
        system.register(role, read("Username: "), read("Password (6+ characters): "), read("Email: "));
        System.out.println("Account created.");
    }

    // Updates the current user's email and optional password.
    private void changeProfile() throws IOException {
        system.changeInfo(read("Email: "), read("New password (leave blank to keep): "));
        System.out.println("Profile saved.");
    }

    // Reads a full line so names and paths can contain spaces.
    private String read(String prompt) {
        System.out.print(prompt);
        return input.nextLine();
    }

    // Reads a whole number and gives a clear error for invalid input.
    private int number(String prompt) {
        try {
            return Integer.parseInt(read(prompt).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Enter a whole number.");
        }
    }
}
