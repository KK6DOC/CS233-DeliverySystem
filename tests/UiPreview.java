import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import javax.swing.SwingUtilities;

/**
 * Saves a PNG of every main screen (all four roles) into build/previews, using temporary
 * demo data. We used it to check layouts and to make the screenshots in docs/screenshots.
 */
public class UiPreview {
    // Renders the actual screens for all four roles using temporary demo data and no visible window.
    public static void main(String[] args) throws Exception {
        Path output = args.length == 0 ? Path.of("build", "previews") : Path.of(args[0]);
        Files.createDirectories(output);
        Path temporary = Files.createTempDirectory("cs233-ui-preview-");
        Exception[] failure = new Exception[1];
        try (DeliverySystem system = new DeliverySystem(temporary, Path.of("Menu.txt"))) {
            SwingUtilities.invokeAndWait(() -> {
                DeliveryApp app = new DeliveryApp(system);
                try {
                    app.writePreview(output.resolve("login.png"), "");
                    system.login("customer", "customer123");
                    app.writePreview(output.resolve("customer.png"), "Stores");
                    app.previewStore("sushi", "California Roll", "California Roll", "Miso Soup");
                    app.writePreview(output.resolve("customer-menu.png"), "Store menu");
                    system.placeOrder("store", List.of("Hamburger", "Fries", "Drink"));
                    system.placeOrder("sushi", List.of("California Roll", "Miso Soup"), 2.00f);
                    system.placeOrder("store", List.of("Fries"));
                    system.logout();
                    system.login("store", "store123");
                    system.confirmOrder(1);
                    system.markOrderReady(1);
                    system.logout();
                    system.login("sushi", "store123");
                    system.confirmOrder(2);
                    system.markOrderReady(2);
                    system.logout();
                    system.login("store", "store123");
                    system.confirmOrder(3);
                    app.writePreview(output.resolve("store-orders.png"), "Orders");
                    app.writePreview(output.resolve("store-menu.png"), "Menu");
                    system.logout();
                    system.login("driver1", "driver123");
                    system.startDelivery(1);
                    app.writePreview(output.resolve("driver.png"), "Deliveries");
                    system.completeDelivery(1);
                    system.logout();
                    system.login("driver2", "driver123");
                    system.startDelivery(2);
                    system.completeDelivery(2);
                    system.logout();
                    system.login("customer", "customer123");
                    system.rateDriver(1, 5);
                    system.rateStore(1, 4.5f, "Burger was hot and the fries were crispy");
                    system.rateDriver(2, 4.5f);
                    system.rateStore(2, 5, "Fresh rolls, fast delivery");
                    app.writePreview(output.resolve("customer-orders.png"), "My orders");
                    app.writePreview(output.resolve("customer-activity.png"), "Activity");
                    system.logout();
                    system.login("driver2", "driver123");
                    app.writePreview(output.resolve("driver-ratings.png"), "My ratings");
                    system.logout();
                    system.login("store", "store123");
                    app.writePreview(output.resolve("store-sales.png"), "Sales");
                    app.writePreview(output.resolve("store-settings.png"), "Store settings");
                    system.logout();
                    system.login("admin", "admin123");
                    app.writePreview(output.resolve("admin.png"), "All orders");
                    app.writePreview(output.resolve("admin-stores.png"), "Stores");
                    app.writePreview(output.resolve("admin-reports.png"), "Reports");
                    app.writePreview(output.resolve("admin-activity.png"), "Activity");
                } catch (Exception ex) {
                    failure[0] = ex;
                } finally {
                    app.dispose();
                }
            });
            if (failure[0] != null) {
                throw failure[0];
            }
            System.out.println("Rendered login, customer, store, driver, and admin screens in " + output + ".");
        } finally {
            try (var paths = Files.walk(temporary)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }
}
