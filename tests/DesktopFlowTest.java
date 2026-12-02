import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPasswordField;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * Tests the desktop app's buttons without opening a window. It finds the real buttons and
 * dropdowns on each screen and runs their handlers, then checks the screen and the data.
 *
 * <p>It's fast and runs anywhere, but it calls handlers directly instead of using a real
 * mouse, so it can miss bugs that only show up with real clicks. RealClickTest covers those.
 */
public class DesktopFlowTest {
    private static int checks;

    // Exercises real dashboard button handlers on the Swing thread without opening a window.
    public static void main(String[] args) throws Exception {
        Path temporary = Files.createTempDirectory("cs233-desktop-test-");
        Throwable[] failure = new Throwable[1];
        try (DeliverySystem system = new DeliverySystem(temporary, Path.of("Menu.txt"))) {
            SwingUtilities.invokeAndWait(() -> {
                DeliveryApp app = new DeliveryApp(system);
                try {
                    runFlow(app, system);
                    floatCartFlow(app, system);
                    featureFlow(app, system);
                } catch (Throwable ex) {
                    failure[0] = ex;
                } finally {
                    app.dispose();
                }
            });
            if (failure[0] != null) {
                throw new AssertionError("Desktop flow failed", failure[0]);
            }
            System.out.println("Passed " + checks + " desktop checks without showing a window.");
        } finally {
            try (var paths = Files.walk(temporary)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    // Walks one order through every role's real buttons: customer, store, driver, customer again, and admin.
    private static void runFlow(DeliveryApp app, DeliverySystem system) {
        JComboBox<?> demo = null;
        for (Component component : components(app.getContentPane())) {
            if (component instanceof JComboBox<?> box) {
                demo = box;
            }
        }
        check(demo != null, "The demo account picker exists");
        demo.setSelectedIndex(1);
        check(field(app, "username").getText().equals("customer"), "Demo selection fills in the username");
        check(new String(((JPasswordField) field(app, "password")).getPassword()).equals("customer123"),
                "Demo selection fills in the password");
        button(app, "Sign in").doClick();
        check(system.getCurrentUser() instanceof Customer, "Sign-in opens the customer dashboard");
        check(count(app, "View menu") == 2, "Customers see a card for each approved store");
        button(app, "View menu").doClick();
        check(!button(app, "Place order").isEnabled(), "Checkout is disabled for an empty cart");
        button(app, "+ Add to order").doClick();
        check(button(app, "Place order").isEnabled(), "Adding food enables checkout");
        button(app, "Place order").doClick();
        check(system.getMyOrders().size() == 1, "The checkout button creates an order");
        check(table(app).getRowCount() == 1, "Checkout opens the customer's order history");
        check(table(app).getColumnCount() == 7, "Customer history leaves out the redundant customer column");
        check(!button(app, "Cancel order").isEnabled(), "Cancellation needs a selected order");
        table(app).setRowSelectionInterval(0, 0);
        check(button(app, "Cancel order").isEnabled(), "A new order can be cancelled before the store starts it");
        table(app).clearSelection();
        check(!button(app, "Cancel order").isEnabled(), "Clearing the order selection disables cancellation");
        button(app, "Activity").doClick();
        check(table(app).getRowCount() >= 3, "The customer activity page shows real login, request, and save events");
        button(app, "Log out").doClick();
        check(system.getCurrentUser() == null, "Log out clears the session");

        signIn(app, "store", "store123");
        check(system.getCurrentUser() instanceof Store, "Stores get their own dashboard");
        check(table(app).getRowCount() == 1, "The store sees the new order");
        check(!button(app, "Confirm order").isEnabled(), "Store actions need a selected order");
        table(app).setRowSelectionInterval(0, 0);
        check(button(app, "Confirm order").isEnabled() && !button(app, "Mark ready").isEnabled(),
                "A new order can be confirmed but not yet marked ready");
        button(app, "Confirm order").doClick();
        check(system.getMyOrders().get(0).getKitchen() == Order.Kitchen.PREPARING, "Confirm order starts preparing");
        check(system.getMyOrders().get(0).getDriver().equals("driver1"), "Confirming dispatches a free driver");
        table(app).setRowSelectionInterval(0, 0);
        check(button(app, "Mark ready").isEnabled() && !button(app, "Reject order").isEnabled(),
                "A preparing order can be marked ready but no longer rejected");
        button(app, "Mark ready").doClick();
        check(system.getMyOrders().get(0).getKitchen() == Order.Kitchen.READY, "Mark ready saves the kitchen state");
        button(app, "Menu").doClick();
        check(button(app, "Add item").isEnabled(), "Stores can add menu items");
        table(app).setRowSelectionInterval(1, 1);
        button(app, "Sold out / available").doClick();
        check(system.getMyMenu().stream().anyMatch(item -> item.getName().equals("Fries") && !item.isAvailable()),
                "The store can mark an item sold out");
        table(app).setRowSelectionInterval(1, 1);
        button(app, "Sold out / available").doClick();
        check(system.getMyMenu().stream().allMatch(MenuItem::isAvailable), "The store can make an item available again");
        button(app, "Store settings").doClick();
        button(app, "Close store").doClick();
        check(!((Store) system.getCurrentUser()).isOpen(), "The store can close");
        button(app, "Open store").doClick();
        check(((Store) system.getCurrentUser()).isOpen(), "The store can open again");
        button(app, "Sales").doClick();
        check(hasLabel(app, "Orders delivered"), "Stores have their own sales page");
        button(app, "Log out").doClick();

        signIn(app, "driver1", "driver123");
        check(system.getCurrentUser() instanceof Driver, "Drivers get a different dashboard");
        check(!button(app, "Pick up order").isEnabled(), "Delivery actions need a selected order");
        table(app).setRowSelectionInterval(0, 0);
        check(button(app, "Pick up order").isEnabled(), "Ready food can be picked up");
        button(app, "Pick up order").doClick();
        check(system.getMyOrders().get(0).getStatus() == Order.Status.IN_PROGRESS, "Pick up updates the backend");
        table(app).setRowSelectionInterval(0, 0);
        check(!button(app, "Pick up order").isEnabled(), "An order on its way cannot be picked up again");
        check(button(app, "Mark delivered").isEnabled(), "An order on its way can be delivered");
        button(app, "Mark delivered").doClick();
        check(system.getMyOrders().get(0).getStatus() == Order.Status.DELIVERED, "Mark delivered saves the completed state");
        button(app, "My ratings").doClick();
        check(hasLabel(app, "Tips earned: $0.00"), "Drivers see their tips");
        button(app, "Activity").doClick();
        check(table(app).getRowCount() > 0, "Drivers have their own activity page");
        button(app, "Log out").doClick();

        signIn(app, "customer", "customer123");
        button(app, "My orders").doClick();
        table(app).setRowSelectionInterval(0, 0);
        check(button(app, "Rate delivery").isEnabled(), "A delivered order enables the rating action");
        check(!button(app, "Cancel order").isEnabled(), "Delivered orders cannot be cancelled");
        button(app, "Log out").doClick();

        signIn(app, "admin", "admin123");
        check(system.getCurrentUser() instanceof Admin, "Admins get the all-orders dashboard");
        check(table(app).getRowCount() == 1, "The admin can see the delivered order");
        button(app, "Stores").doClick();
        check(table(app).getRowCount() == 3, "The admin sees every store, including pending ones");
        table(app).setRowSelectionInterval(2, 2);
        check(button(app, "Approve / reinstate").isEnabled(), "A pending store can be approved");
        button(app, "Approve / reinstate").doClick();
        check(system.getStores().stream().allMatch(Store::isActive), "Approving a store saves it");
        table(app).setRowSelectionInterval(2, 2);
        check(button(app, "Suspend").isEnabled() && !button(app, "Approve / reinstate").isEnabled(),
                "An approved store can be suspended");
        button(app, "Suspend").doClick();
        check(system.getStores().stream().anyMatch(store -> !store.isActive()), "Suspending a store saves it");
        button(app, "Drivers").doClick();
        check(table(app).getRowCount() == 2, "The admin can see the driver pool");
        button(app, "Accounts").doClick();
        check(button(app, "Create an account").isEnabled() && button(app, "Add a store").isEnabled(),
                "Admins can create accounts and stores");
        button(app, "Activity").doClick();
        check(table(app).getRowCount() > 20, "Admin activity includes all roles and startup events");
    }

    // Checks that a full cart and checkout use the same float-money calculation.
    private static void floatCartFlow(DeliveryApp app, DeliverySystem system) throws Exception {
        button(app, "Log out").doClick();
        system.login("store", "store123");
        system.addMenuItem("A float bundle", 99.99f, "");
        system.logout();
        signIn(app, "customer", "customer123");
        button(app, "View menu").doClick();
        for (int i = 0; i < 100; i++) {
            button(app, "+ Add to order").doClick(0);
        }
        check(hasLabel(app, "Total  $9999.00"), "The cart displays the correct float total for 100 items");
        button(app, "Place order").doClick();
        check(system.getMyOrders().stream().anyMatch(order -> order.getItems().size() == 100
                && NumberUtil.formatMoney(order.calculateTotalCost()).equals("9999.00")),
                "Checkout keeps the total shown in the cart");
    }

    // Checks store and menu search, price sort, tips and fees, one-store carts, reordering, and both report pages.
    private static void featureFlow(DeliveryApp app, DeliverySystem system) throws Exception {
        button(app, "Log out").doClick();
        signIn(app, "customer", "customer123");
        field(app, "storeSearch").setText("roll");
        button(app, "Search").doClick();
        check(count(app, "View menu") == 1, "Searching for a food finds the store that sells it");
        button(app, "View menu").doClick();
        check(hasLabel(app, "Sakura Sushi"), "The store page shows the store's name");
        field(app, "menuSearch").setText("soup");
        button(app, "Search").doClick();
        check(count(app, "+ Add to order") == 1, "Searching the menu shows only matching food");
        check(button(app, "Clear").isEnabled(), "An active search can be cleared");
        button(app, "Clear").doClick();
        check(count(app, "+ Add to order") == 4, "Clearing the search shows the whole menu again");
        combo(app, "menuSort").setSelectedIndex(1);
        combo(app, "tip").setSelectedIndex(2);
        button(app, "+ Add to order").doClick();
        check(hasLabel(app, "Total  $5.98"), "The cart adds the cheapest item, the delivery fee, and the tip");
        button(app, "Place order").doClick();
        check(system.getMyOrders().stream().anyMatch(order -> order.getStore().equals("sushi")
                && order.getItems().get(0).getName().equals("Green Tea") && order.getTip() == 2.0f),
                "Price sort puts the cheapest food first and the tip is saved");
        int before = system.getMyOrders().size();
        check(!button(app, "Order again").isEnabled(), "Order again needs a selected order");
        table(app).setRowSelectionInterval(0, 0);
        check(button(app, "Order again").isEnabled(), "Selecting an order enables Order again");
        button(app, "Order again").doClick();
        check(system.getMyOrders().size() == before + 1, "Order again places a new order");
        button(app, "Stores").doClick();
        button(app, "Clear").doClick();
        button(app, "View menu").doClick();
        button(app, "+ Add to order").doClick();
        button(app, "All stores").doClick();
        for (Component component : components(app.getContentPane())) {
            if (component instanceof JButton button && button.getText().equals("View menu")) {
                button.doClick();
            }
        }
        button(app, "+ Add to order").doClick();
        check(hasLabel(app, "1 items from Sakura Sushi"), "A cart only holds food from one store");
        check(components(app.getContentPane()).stream().anyMatch(component -> component instanceof javax.swing.JLabel label
                && label.getText().startsWith("Started a new cart")), "Switching stores explains the new cart");
        button(app, "Log out").doClick();
        signIn(app, "driver1", "driver123");
        button(app, "My ratings").doClick();
        check(hasLabel(app, "Deliveries completed: 1"), "Drivers see their completed delivery count");
        button(app, "Log out").doClick();
        signIn(app, "admin", "admin123");
        button(app, "Reports").doClick();
        check(hasLabel(app, "Fees and tips"), "Admins can open the platform report");
        check(components(app.getContentPane()).stream().filter(component -> component instanceof JTable).count() == 4,
                "The report page shows item, status, store, and driver tables");
        button(app, "Log out").doClick();
        signIn(app, "sushi", "store123");
        button(app, "Sales").doClick();
        check(components(app.getContentPane()).stream().filter(component -> component instanceof JTable).count() == 2,
                "The store sales page shows items sold and reviews");
    }

    // Counts the buttons with a given label on the current screen.
    private static int count(DeliveryApp app, String text) {
        int total = 0;
        for (Component component : components(app.getContentPane())) {
            if (component instanceof JButton button && button.getText().equals(text)) {
                total++;
            }
        }
        return total;
    }

    // Returns true when the current screen shows a label with exactly this text.
    private static boolean hasLabel(DeliveryApp app, String text) {
        return components(app.getContentPane()).stream().anyMatch(component -> component instanceof javax.swing.JLabel label
                && label.getText().equals(text));
    }

    // Finds a named drop-down list on the current screen.
    private static JComboBox<?> combo(DeliveryApp app, String name) {
        for (Component component : components(app.getContentPane())) {
            if (component instanceof JComboBox<?> box && name.equals(box.getName())) {
                return box;
            }
        }
        throw new AssertionError("Missing drop-down: " + name);
    }

    // Signs in through the actual login button handler.
    private static void signIn(DeliveryApp app, String username, String password) {
        field(app, "username").setText(username);
        field(app, "password").setText(password);
        button(app, "Sign in").doClick();
    }

    // Finds a named text field in the currently displayed screen.
    private static JTextField field(DeliveryApp app, String name) {
        for (Component component : components(app.getContentPane())) {
            if (component instanceof JTextField field && name.equals(field.getName())) {
                return field;
            }
        }
        throw new AssertionError("Missing field: " + name);
    }

    // Finds a real button by its visible label.
    private static JButton button(DeliveryApp app, String text) {
        for (Component component : components(app.getContentPane())) {
            if (component instanceof JButton button && text.equals(button.getText())) {
                return button;
            }
        }
        throw new AssertionError("Missing button: " + text);
    }

    // Finds the table belonging to the current dashboard page.
    private static JTable table(DeliveryApp app) {
        for (Component component : components(app.getContentPane())) {
            if (component instanceof JTable table) {
                return table;
            }
        }
        throw new AssertionError("Missing dashboard table");
    }

    // Walks nested panels without relying on private fields or reflection.
    private static ArrayList<Component> components(Container root) {
        ArrayList<Component> result = new ArrayList<>();
        for (Component child : root.getComponents()) {
            result.add(child);
            if (child instanceof Container nested) {
                result.addAll(components(nested));
            }
        }
        return result;
    }

    // Counts verified UI behavior and reports a useful failure message.
    private static void check(boolean result, String message) {
        if (!result) {
            throw new AssertionError(message);
        }
        checks++;
    }
}
