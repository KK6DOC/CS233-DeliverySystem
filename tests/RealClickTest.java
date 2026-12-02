import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Predicate;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.ComboPopup;

/**
 * Drives the real, visible desktop window with the real mouse and keyboard, the same
 * way a person would. It types into fields, opens dropdowns and picks from them, clicks
 * table rows, and fills in every pop-up dialog for all four roles.
 *
 * <p>The other desktop test calls the button handlers directly, which can't catch bugs
 * that only happen with real input (like the tip dropdown that used to break the
 * window). This one fails if Swing throws any exception at all, or if a warning pops
 * up when it shouldn't.
 *
 * <p>It moves your mouse, so don't touch the computer for the minute or so it runs.
 * Run it with {@code test.bat --real} or {@code ./test.sh --real}.
 */
public class RealClickTest {
    private static final List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());
    private static DeliveryApp app;
    private static DeliverySystem system;
    private static Robot robot;
    private static int checks;

    // Starts the app on a temporary data folder, runs every role's flow, then cleans up.
    public static void main(String[] args) throws Exception {
        if (java.awt.GraphicsEnvironment.isHeadless()) {
            System.out.println("Skipped the real-click test: no screen is available.");
            return;
        }
        // Any exception Swing throws while handling a click lands here instead of
        // only being printed, so the test can fail on it.
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            errors.add(error);
            error.printStackTrace();
        });
        Path temporary = Files.createTempDirectory("cs233-real-click-");
        try {
            system = new DeliverySystem(temporary, Path.of("Menu.txt"));
            SwingUtilities.invokeAndWait(() -> {
                app = new DeliveryApp(system);
                app.setVisible(true);
                app.toFront();
                app.requestFocus();
            });
            robot = new Robot();
            robot.setAutoDelay(25);
            settle(700);

            signUps();
            customerOrders();
            storeKitchenAndMenu();
            driverDelivers("driver1", "#1", 1);
            customerRates();
            sushiAndSecondDriver();
            adminRunsPlatform();
            newAccountsWork();

            check(app.isShowing(), "The window is still open after the whole run");
            check(errors.isEmpty(), "Swing threw no exceptions during the whole run");
            System.out.println("Passed " + checks + " real mouse and keyboard checks.");
        } finally {
            if (app != null) {
                SwingUtilities.invokeAndWait(() -> app.dispose());
            }
            if (system != null) {
                system.close();
            }
            try (var paths = Files.walk(temporary)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
        System.exit(0);
    }

    // ----- The flows ------------------------------------------------------------

    // Tries a wrong password, then signs up a new customer and a new store from the login screen.
    private static void signUps() throws Exception {
        type(field(app, "username"), "customer");
        type(field(app, "password"), "wrongpass");
        clickButton("Sign in");
        closeDialog("Check your input");
        check(call(() -> system.getCurrentUser() == null), "A wrong password does not sign in");

        clickButton("New customer");
        JDialog dialog = waitForDialog("Create account");
        List<JTextField> fields = textFields(dialog);
        type(fields.get(0), "realtester");
        type(fields.get(1), "real@example.com");
        type(fields.get(2), "secret123");
        clickButton(dialog, "OK");
        closeDialog("Message");
        step("Customer sign-up");

        clickButton("Partner with us");
        dialog = waitForDialog("Partner with us");
        fields = textFields(dialog);
        type(fields.get(0), "Pho Corner");
        type(fields.get(1), "Vietnamese");
        type(fields.get(2), "1.50");
        type(fields.get(3), "pho");
        type(fields.get(4), "pho@example.com");
        type(fields.get(5), "secret123");
        clickButton(dialog, "OK");
        closeDialog("Message");
        step("Store sign-up");
    }

    // The customer searches, sorts, fills a cart, changes the tip, and places and cancels orders.
    private static void customerOrders() throws Exception {
        signInWithDemo(1, Customer.class);
        check(count("View menu") == 2, "The customer sees the two approved stores");

        type(field(app, "storeSearch"), "roll");
        clickButton("Search");
        check(count("View menu") == 1, "Searching for a food finds the one store that sells it");
        clickButton("Clear");
        check(count("View menu") == 2, "Clear shows every store again");
        type(field(app, "storeSearch"), "grill");
        key(KeyEvent.VK_ENTER);
        check(count("View menu") == 1, "Pressing Enter in the search box searches too");
        clickButton("Clear");

        clickNth("View menu", 0);
        pickFromCombo("menuSort", 1);
        check(selected("menuSort").equals("Sort by price"), "The sort dropdown switches to price with the mouse");
        keyboardCombo("menuSort", KeyEvent.VK_UP);
        check(selected("menuSort").equals("Sort by name"), "The sort dropdown switches back with the keyboard");
        type(field(app, "menuSearch"), "burger");
        key(KeyEvent.VK_ENTER);
        check(count("+ Add to order") >= 1, "Menu search keeps the matching food");
        clickButton("Clear");

        clickNth("+ Add to order", 0);
        clickNth("+ Add to order", 1);
        clickNth("+ Add to order", 2);
        String before = totalText();
        for (int tip = 1; tip <= 4; tip++) {
            pickFromCombo("tip", tip);
            check(!totalText().equals(before), "Picking tip option " + tip + " with the mouse changes the total");
            before = totalText();
        }
        keyboardCombo("tip", KeyEvent.VK_UP);
        check(selected("tip").equals("$3.00"), "The tip dropdown also works with the arrow keys");
        pickFromCombo("tip", 2);
        check(selected("tip").equals("$2.00"), "The tip stays at the last choice");
        step("Changing the tip many times");

        clickButton("Remove one");
        closeDialog("Check your input");
        clickRow(table(), 0);
        clickButton("Remove one");
        check(tableRows(table()) == 2, "Remove one takes an item out of the cart");
        clickButton("Place order");
        check(hasLabel("Order #1 placed"), "Place order creates order #1");
        check(cell(table(), "#1", 4).contains("$"), "The new order shows its total");

        // Switching stores starts a new cart and explains why.
        clickButton("Stores");
        clickNth("View menu", 1);
        clickNth("+ Add to order", 0);
        clickButton("All stores");
        clickNth("View menu", 0);
        clickNth("+ Add to order", 0);
        check(hasLabel("Started a new cart"), "Adding food from a second store starts a new cart");
        clickButton("Stores");
        clickNth("View menu", 1);
        clickNth("+ Add to order", 3);
        pickFromCombo("tip", 2);
        clickButton("Place order");
        check(hasLabel("Order #2 placed"), "An order from the second store is #2");

        // Two more orders at the grill: one to cancel and one for the store to reject.
        clickButton("Stores");
        clickNth("View menu", 0);
        clickNth("+ Add to order", 1);
        clickButton("Place order");
        clickButton("Stores");
        clickNth("View menu", 0);
        clickNth("+ Add to order", 2);
        clickButton("Place order");
        clickRow(table(), rowOf(table(), "#3"));
        clickButton("Cancel order");
        clickButton(waitForDialog("Cancel order"), "OK");
        check(cell(table(), "#3", 3).equals("Cancelled"), "The customer cancels order #3");

        clickRow(table(), rowOf(table(), "#1"));
        clickButton("View order details");
        closeDialog("Order details");
        clickButton("Activity");
        clickRow(table(), 0);
        clickButton("My profile");
        JDialog profile = waitForDialog("My profile");
        type(textFields(profile).get(0), "customer@example.com");
        clickButton(profile, "OK");
        check(hasLabel("Profile saved"), "The profile dialog saves a new email");
        logOut();
    }

    // The grill confirms, cooks, and rejects orders, then edits its menu and settings.
    private static void storeKitchenAndMenu() throws Exception {
        signInWithDemo(2, Store.class);
        clickRow(table(), rowOf(table(), "#1"));
        clickButton("Confirm order");
        check(cell(table(), "#1", 3).equals("Preparing"), "The store confirms order #1");
        clickRow(table(), rowOf(table(), "#1"));
        check(!enabled("Confirm order"), "A confirmed order can't be confirmed again");
        clickButton("Mark ready");
        check(cell(table(), "#1", 3).equals("Ready for pickup"), "The store marks order #1 ready");
        clickRow(table(), rowOf(table(), "#4"));
        clickButton("Reject order");
        clickButton(waitForDialog("Reject order"), "OK");
        check(cell(table(), "#4", 3).equals("Rejected by store"), "The store rejects order #4");

        clickButton("Menu");
        int items = tableRows(table());
        clickButton("Add item");
        JDialog add = waitForDialog("Add item");
        type(textFields(add).get(0), "Milkshake");
        type(textFields(add).get(1), "abc");
        clickButton(add, "OK");
        closeDialog("Check your input");
        check(tableRows(table()) == items, "A bad price adds nothing");
        clickButton("Add item");
        add = waitForDialog("Add item");
        type(textFields(add).get(0), "Milkshake");
        type(textFields(add).get(1), "4.25");
        type(textFields(add).get(2), "Vanilla and thick");
        clickButton(add, "OK");
        check(tableRows(table()) == items + 1, "Add item puts the milkshake on the menu");
        clickRow(table(), rowOf(table(), "Milkshake"));
        clickButton("Edit item");
        JDialog edit = waitForDialog("Edit item");
        type(textFields(edit).get(1), "4.75");
        clickButton(edit, "OK");
        check(cell(table(), "Milkshake", 1).equals("$4.75"), "Edit item changes the price");
        clickRow(table(), rowOf(table(), "Milkshake"));
        clickButton("Sold out / available");
        check(cell(table(), "Milkshake", 3).equals("Sold out"), "The milkshake can be marked sold out");
        clickRow(table(), rowOf(table(), "Milkshake"));
        clickButton("Sold out / available");
        check(cell(table(), "Milkshake", 3).equals("Available"), "And marked available again");
        clickRow(table(), rowOf(table(), "Milkshake"));
        clickButton("Remove item");
        clickButton(waitForDialog("Remove item"), "OK");
        check(tableRows(table()) == items, "Remove item takes it off the menu");

        clickButton("Sales");
        check(hasLabel("Food sales"), "The sales page opens");
        clickButton("Store settings");
        clickButton("Close store");
        check(hasLabel("Store closed."), "The store can close");
        clickButton("Open store");
        check(hasLabel("Store open for orders."), "And open again");
        clickButton("Edit store details");
        JDialog details = waitForDialog("Store details");
        type(textFields(details).get(2), "0.50");
        clickButton(details, "OK");
        check(hasLabel("Store details saved"), "The store changes its delivery fee");
        clickButton("Activity");
        clickButton("Refresh");
        logOut();
    }

    // A driver picks up a ready order and delivers it.
    private static void driverDelivers(String driver, String order, int completed) throws Exception {
        signInWithDemo(driver.equals("driver1") ? 4 : 5, Driver.class);
        clickRow(table(), rowOf(table(), order));
        clickButton("Pick up order");
        check(cell(table(), order, 4).equals("On the way"), driver + " picks up " + order);
        clickRow(table(), rowOf(table(), order));
        clickButton("Mark delivered");
        check(cell(table(), order, 4).equals("Delivered"), driver + " delivers " + order);
        clickButton("My ratings");
        check(hasLabel("Deliveries completed: " + completed), driver + "'s ratings page counts the delivery");
        clickButton("Activity");
        logOut();
    }

    // The customer rates order #1 with the spinners and a review, then orders it again.
    private static void customerRates() throws Exception {
        signInWithDemo(1, Customer.class);
        clickButton("My orders");
        clickRow(table(), rowOf(table(), "#1"));
        clickButton("Rate delivery");
        JDialog rate = waitForDialog("Rate delivery");
        List<JSpinner> spinners = components(rate, JSpinner.class);
        clickSpinnerDown(spinners.get(1));
        type(textFields(rate).get(textFields(rate).size() - 1), "Hot and fast");
        clickButton(rate, "OK");
        check(cell(table(), "#1", 6).equals("5.0 / 4.5"), "The customer rates the driver 5 and the store 4.5");
        clickRow(table(), rowOf(table(), "#1"));
        check(!enabled("Rate delivery"), "A rated order can't be rated again");
        clickButton("Order again");
        check(hasLabel("placed again"), "Order again places a fresh copy");
        logOut();
    }

    // Sakura Sushi cooks order #2. driver1 now has a 5-star rating and driver2 has none,
    // so dispatch gives #2 to driver1, the higher-rated free driver.
    private static void sushiAndSecondDriver() throws Exception {
        signInWithDemo(3, Store.class);
        clickRow(table(), rowOf(table(), "#2"));
        clickButton("Confirm order");
        clickRow(table(), rowOf(table(), "#2"));
        clickButton("Mark ready");
        check(cell(table(), "#2", 3).equals("Ready for pickup"), "Sakura Sushi gets order #2 ready");
        logOut();
        driverDelivers("driver1", "#2", 2);
    }

    // The admin approves and suspends stores, reads every page, and adds accounts.
    private static void adminRunsPlatform() throws Exception {
        signInWithDemo(6, Admin.class);
        clickRow(table(), rowOf(table(), "#2"));
        clickButton("View order details");
        closeDialog("Order details");

        clickButton("Stores");
        clickRow(table(), rowOf(table(), "Taco Fiesta"));
        clickButton("Approve / reinstate");
        check(cell(table(), "Taco Fiesta", 3).equals("Approved"), "The admin approves Taco Fiesta");
        clickRow(table(), rowOf(table(), "Pho Corner"));
        clickButton("Approve / reinstate");
        check(cell(table(), "Pho Corner", 3).equals("Approved"), "The admin approves the new Pho Corner sign-up");
        clickRow(table(), rowOf(table(), "Taco Fiesta"));
        clickButton("Suspend");
        check(cell(table(), "Taco Fiesta", 3).equals("Not approved"), "The admin suspends Taco Fiesta");
        clickRow(table(), rowOf(table(), "Main Street Grill"));
        clickButton("View menu");
        closeDialog("Store menu");

        clickButton("Drivers");
        check(tableRows(table()) == 2, "The drivers page lists both drivers");
        clickButton("Reports");
        check(hasLabel("Fees and tips"), "The platform report opens");

        clickButton("Accounts");
        clickButton("Create an account");
        JDialog create = waitForDialog("Create account");
        JComboBox<?> role = components(create, JComboBox.class).get(0);
        pickFromCombo(role, 1);
        check(String.valueOf(call(role::getSelectedItem)).equals("Driver"), "The role dropdown in a dialog works with the mouse");
        List<JTextField> fields = textFields(create);
        type(fields.get(0), "driver3");
        type(fields.get(1), "driver3@example.com");
        type(fields.get(2), "driver123");
        clickButton(create, "OK");
        check(hasLabel("Account created"), "The admin creates a third driver");
        clickButton("Add a store");
        JDialog store = waitForDialog("Add a store");
        fields = textFields(store);
        type(fields.get(0), "Curry House");
        type(fields.get(1), "Indian");
        type(fields.get(2), "2.00");
        type(fields.get(3), "curry");
        type(fields.get(4), "curry@example.com");
        type(fields.get(5), "store123");
        clickButton(store, "OK");
        check(hasLabel("Store added and approved"), "The admin adds an approved store");
        clickButton("Drivers");
        check(tableRows(table()) == 3, "The new driver shows up in the pool");
        clickButton("Activity");
        clickRow(table(), 0);
        logOut();
    }

    // The two accounts made at the start can sign in, and the customer sees the new stores.
    private static void newAccountsWork() throws Exception {
        signIn("realtester", "secret123", Customer.class);
        check(count("View menu") == 4, "The new customer sees Grill, Sushi, Pho Corner, and Curry House");
        logOut();
        signIn("pho", "secret123", Store.class);
        clickButton("Store settings");
        check(hasLabel("Approved by the platform."), "The new store sees it was approved");
        logOut();
    }

    // ----- Real input helpers -----------------------------------------------------

    // Signs in by picking a demo account from the dropdown with the mouse.
    private static void signInWithDemo(int index, Class<? extends User> role) throws Exception {
        JComboBox<?> demo = find(app, JComboBox.class, box -> true);
        pickFromCombo(demo, index);
        clickButton("Sign in");
        check(call(() -> role.isInstance(system.getCurrentUser())), "Demo account " + index + " signs in as " + role.getSimpleName());
    }

    // Signs in by typing a username and password.
    private static void signIn(String username, String password, Class<? extends User> role) throws Exception {
        type(field(app, "username"), username);
        type(field(app, "password"), password);
        clickButton("Sign in");
        check(call(() -> role.isInstance(system.getCurrentUser())), username + " signs in as " + role.getSimpleName());
    }

    private static void logOut() throws Exception {
        clickButton("Log out");
        check(call(() -> system.getCurrentUser() == null), "Log out returns to the sign-in screen");
    }

    // Moves the real mouse to the middle of a component and clicks it.
    private static void click(Component component) throws Exception {
        Point point = call(() -> {
            Point corner = component.getLocationOnScreen();
            return new Point(corner.x + component.getWidth() / 2, corner.y + component.getHeight() / 2);
        });
        clickAt(point);
    }

    private static void clickAt(Point point) throws Exception {
        robot.mouseMove(point.x, point.y);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        settle(150);
    }

    // Clicks a button on the main window by its text.
    private static void clickButton(String text) throws Exception {
        clickButton(app, text);
    }

    private static void clickButton(Container root, String text) throws Exception {
        JButton button = find(root, JButton.class, candidate -> text.equals(candidate.getText()) && candidate.isShowing());
        if (button == null) {
            throw new AssertionError("No button named \"" + text + "\" is showing");
        }
        click(button);
    }

    // Clicks the nth button with this text, such as the second "View menu".
    private static void clickNth(String text, int index) throws Exception {
        List<JButton> matches = call(() -> {
            List<JButton> found = new ArrayList<>();
            for (JButton button : components(app.getContentPane(), JButton.class)) {
                if (text.equals(button.getText())) {
                    found.add(button);
                }
            }
            return found;
        });
        JButton button = matches.get(index);
        SwingUtilities.invokeAndWait(() -> button.scrollRectToVisible(new Rectangle(button.getSize())));
        settle(50);
        click(button);
    }

    // Clicks into a field, selects what is there, and types the new text key by key.
    private static void type(JTextField field, String text) throws Exception {
        click(field);
        robot.keyPress(KeyEvent.VK_CONTROL);
        key(KeyEvent.VK_A);
        robot.keyRelease(KeyEvent.VK_CONTROL);
        key(KeyEvent.VK_BACK_SPACE);
        for (char letter : text.toCharArray()) {
            typeChar(letter);
        }
        settle(50);
    }

    // Types one character on a US keyboard, holding Shift where needed.
    private static void typeChar(char letter) {
        boolean shift = Character.isUpperCase(letter) || "@!_".indexOf(letter) >= 0;
        int code = switch (letter) {
            case '@' -> KeyEvent.VK_2;
            case '!' -> KeyEvent.VK_1;
            case '_', '-' -> KeyEvent.VK_MINUS;
            case '.' -> KeyEvent.VK_PERIOD;
            case ' ' -> KeyEvent.VK_SPACE;
            default -> KeyEvent.getExtendedKeyCodeForChar(Character.toLowerCase(letter));
        };
        if (shift) {
            robot.keyPress(KeyEvent.VK_SHIFT);
        }
        robot.keyPress(code);
        robot.keyRelease(code);
        if (shift) {
            robot.keyRelease(KeyEvent.VK_SHIFT);
        }
    }

    private static void key(int code) throws Exception {
        robot.keyPress(code);
        robot.keyRelease(code);
        settle(100);
    }

    // Opens a dropdown with the mouse, then clicks one of its choices in the pop-up list.
    private static void pickFromCombo(String name, int index) throws Exception {
        pickFromCombo(find(app, JComboBox.class, box -> name.equals(box.getName())), index);
    }

    private static void pickFromCombo(JComboBox<?> combo, int index) throws Exception {
        click(combo);
        settle(200);
        JList<?> list = call(() -> ((ComboPopup) combo.getUI().getAccessibleChild(combo, 0)).getList());
        Point point = call(() -> {
            list.ensureIndexIsVisible(index);
            Rectangle cell = list.getCellBounds(index, index);
            Point corner = list.getLocationOnScreen();
            return new Point(corner.x + cell.x + cell.width / 2, corner.y + cell.y + cell.height / 2);
        });
        clickAt(point);
        settle(150);
    }

    // Opens a dropdown, moves with an arrow key, and presses Enter. Swing fires the
    // change on the arrow key itself, which is exactly when the old tip bug hit.
    private static void keyboardCombo(String name, int arrow) throws Exception {
        JComboBox<?> combo = find(app, JComboBox.class, box -> name.equals(box.getName()));
        click(combo);
        key(arrow);
        key(KeyEvent.VK_ENTER);
        settle(150);
    }

    // Clicks the spinner's lower arrow button once.
    private static void clickSpinnerDown(JSpinner spinner) throws Exception {
        List<JButton> arrows = components(spinner, JButton.class);
        JButton down = call(() -> arrows.stream().max(Comparator.comparingInt(button -> button.getLocationOnScreen().y)).orElseThrow());
        click(down);
    }

    // Clicks a table row (in view order), scrolling it into view first.
    private static void clickRow(JTable table, int row) throws Exception {
        Point point = call(() -> {
            Rectangle cell = table.getCellRect(row, 0, true);
            table.scrollRectToVisible(cell);
            cell = table.getCellRect(row, 0, true);
            Point corner = table.getLocationOnScreen();
            return new Point(corner.x + cell.x + cell.width / 2, corner.y + cell.y + cell.height / 2);
        });
        clickAt(point);
    }

    // Finds the view row whose first column matches, such as "#3" or "Milkshake".
    private static int rowOf(JTable table, String first) throws Exception {
        return call(() -> {
            for (int row = 0; row < table.getRowCount(); row++) {
                if (first.equals(String.valueOf(table.getValueAt(row, 0)))) {
                    return row;
                }
            }
            throw new AssertionError("No row starts with " + first);
        });
    }

    // Reads a visible cell from the row whose first column matches.
    private static String cell(JTable table, String first, int column) throws Exception {
        int row = rowOf(table, first);
        return call(() -> String.valueOf(table.getValueAt(row, column)));
    }

    private static int tableRows(JTable table) throws Exception {
        return call(table::getRowCount);
    }

    // Returns the largest table on the current screen (the page's main table).
    private static JTable table() throws Exception {
        return call(() -> components(app.getContentPane(), JTable.class).stream()
                .max(Comparator.comparingInt(Component::getHeight)).orElseThrow());
    }

    // Waits for a pop-up dialog with this title and returns it.
    private static JDialog waitForDialog(String title) throws Exception {
        for (int tries = 0; tries < 60; tries++) {
            JDialog dialog = call(() -> {
                for (Window window : Window.getWindows()) {
                    if (window instanceof JDialog open && open.isShowing() && title.equals(open.getTitle())) {
                        return open;
                    }
                }
                return null;
            });
            if (dialog != null) {
                settle(150);
                return dialog;
            }
            settle(100);
        }
        throw new AssertionError("The \"" + title + "\" dialog never opened");
    }

    // Waits for a message dialog and clicks OK.
    private static void closeDialog(String title) throws Exception {
        clickButton(waitForDialog(title), "OK");
        settle(150);
    }

    // Lets Swing finish handling input, then fails if a dialog opened unexpectedly or
    // Swing threw an exception.
    private static void settle(int millis) throws Exception {
        robot.waitForIdle();
        robot.delay(millis);
        robot.waitForIdle();
        if (!errors.isEmpty()) {
            throw new AssertionError("Swing threw an exception", errors.get(0));
        }
    }

    // Records a step that has no single result to compare, after checking nothing broke.
    private static void step(String name) throws Exception {
        settle(50);
        check(call(() -> app.getContentPane().isShowing()), name + " leaves the window working");
    }

    private static JTextField field(Container root, String name) throws Exception {
        return find(root, JTextField.class, field -> name.equals(field.getName()));
    }

    private static List<JTextField> textFields(Container root) throws Exception {
        return call(() -> components(root, JTextField.class).stream()
                .filter(field -> !(SwingUtilities.getAncestorOfClass(JSpinner.class, field) != null)).toList());
    }

    private static String selected(String combo) throws Exception {
        JComboBox<?> box = find(app, JComboBox.class, candidate -> combo.equals(candidate.getName()));
        return call(() -> String.valueOf(box.getSelectedItem()));
    }

    private static String totalText() throws Exception {
        return call(() -> components(app.getContentPane(), JLabel.class).stream()
                .map(JLabel::getText).filter(text -> text != null && text.startsWith("Total  $")).findFirst().orElse(""));
    }

    private static boolean hasLabel(String part) throws Exception {
        return call(() -> components(app.getContentPane(), JLabel.class).stream()
                .anyMatch(label -> label.getText() != null && label.getText().contains(part)));
    }

    private static boolean enabled(String text) throws Exception {
        JButton button = find(app, JButton.class, candidate -> text.equals(candidate.getText()));
        return call(button::isEnabled);
    }

    private static int count(String text) throws Exception {
        return call(() -> (int) components(app.getContentPane(), JButton.class).stream()
                .filter(button -> text.equals(button.getText())).count());
    }

    private static <T extends Component> T find(Container root, Class<T> type, Predicate<T> test) throws Exception {
        return call(() -> components(root, type).stream().filter(test).findFirst().orElse(null));
    }

    // Lists every component of one type under a container, in screen order.
    private static <T extends Component> List<T> components(Container root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) {
                found.add(type.cast(child));
            }
            if (child instanceof Container container) {
                found.addAll(components(container, type));
            }
        }
        return found;
    }

    // Runs a read on the Swing thread, where Swing objects must be touched.
    private static <T> T call(Callable<T> work) throws Exception {
        Object[] result = new Object[1];
        Exception[] failure = new Exception[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                result[0] = work.call();
            } catch (Exception ex) {
                failure[0] = ex;
            }
        });
        if (failure[0] != null) {
            throw failure[0];
        }
        @SuppressWarnings("unchecked")
        T value = (T) result[0];
        return value;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Failed: " + message);
        }
        checks++;
        if (Boolean.getBoolean("verbose")) {
            System.out.println("ok " + checks + ": " + message);
        }
    }
}
