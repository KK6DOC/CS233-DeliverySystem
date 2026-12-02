import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableModel;

/**
 * The desktop window, built with Swing.
 *
 * <p>Each role gets its own sidebar of pages: customers get Stores, My orders, and
 * Activity; stores get Orders, Menu, Sales, and Settings; drivers get Deliveries and
 * My ratings; admins get everything about running the platform. The buttons don't
 * have any rules of their own. They just call {@link DeliverySystem}, the same one
 * the terminal version uses.
 *
 * <p>I kept the screen logic simple. Every time something changes, the whole page is
 * rebuilt from the system's current data, so the screen can never show stale info.
 *
 * <p>The file is long, so it's split into sections: login, the dashboard frame,
 * customer pages, order pages, store pages, admin pages, dialogs, and small helpers
 * at the bottom that keep the styling the same everywhere.
 */
public final class DeliveryApp extends JFrame {
    private static final long serialVersionUID = 1L;
    private static final Color GREEN = new Color(27, 68, 58);
    private static final Color BACKGROUND = new Color(245, 246, 241);
    private static final Color TEXT = new Color(31, 48, 42);
    private static final Color MUTED = new Color(103, 117, 109);
    private static final Color LINE = new Color(222, 229, 220);
    private static final Color ORANGE = new Color(227, 137, 87);
    private static final String[] TIPS = {"No tip", "$1.00", "$2.00", "$3.00", "$5.00"};
    private static final float[] TIP_VALUES = {0.0f, 1.0f, 2.0f, 3.0f, 5.0f};
    private final transient DeliverySystem system;
    private final LinkedHashMap<String, Integer> cart = new LinkedHashMap<>();
    private String cartStore = "";
    private String viewStore = "";
    private int tipChoice;
    private String notice = "";
    private String menuSearch = "";
    private String storeSearch = "";
    private boolean menuByPrice;
    private boolean replacing;

    @FunctionalInterface
    private interface Action {
        // A button action that's allowed to throw IOException or ParseException.
        // attempt() catches those and shows a message instead of crashing.
        void run() throws IOException, java.text.ParseException;
    }

    // Creates the window (1120x740, centered), sets the dialog fonts, and opens the sign-in screen.
    // Closing the window lets go of the data folder so the app can be opened again.
    public DeliveryApp(DeliverySystem system) {
        super("CS233 Delivery System");
        this.system = system;
        UIManager.put("OptionPane.messageFont", font(14, false));
        UIManager.put("OptionPane.buttonFont", font(14, false));
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(1000, 680));
        setSize(1120, 740);
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            // Runs when the window's X is clicked: unlock the data folder.
            @Override
            public void windowClosing(WindowEvent event) {
                try {
                    system.close();
                } catch (IOException ex) {
                    System.err.println("Could not release the data folder: " + ex.getMessage());
                }
            }
        });
        showLogin();
    }

    // ----- Login ----------------------------------------------------------

    // The sign-in screen: username and password, sign-up buttons for customers ("New customer")
    // and restaurants ("Partner with us"), and a demo picker that fills in a test account so
    // nobody has to remember passwords during a demo.
    private void showLogin() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BACKGROUND);
        JPanel intro = vertical(GREEN, 48);
        intro.setPreferredSize(new Dimension(360, 0));
        intro.add(label("CS 233  /  GROUP PROJECT", 12, false, new Color(179, 208, 186)));
        intro.add(Box.createVerticalGlue());
        intro.add(label("Delivery", 46, true, Color.WHITE));
        intro.add(label("System", 46, true, Color.WHITE));
        intro.add(Box.createVerticalStrut(24));
        intro.add(label("Your next meal starts here.", 18, false, Color.WHITE));
        intro.add(Box.createVerticalStrut(12));
        intro.add(label("Order from local stores.", 14, false, new Color(192, 214, 198)));
        intro.add(label("Follow your food from kitchen to door.", 14, false, new Color(192, 214, 198)));
        intro.add(label("Rate your driver and the store.", 14, false, new Color(192, 214, 198)));
        intro.add(Box.createVerticalGlue());
        intro.add(label("NOBODY LOVES JAVA", 12, true, new Color(179, 208, 186)));
        root.add(intro, BorderLayout.WEST);

        JPanel space = new JPanel(new java.awt.GridBagLayout());
        space.setBackground(BACKGROUND);
        JPanel form = card(30);
        form.setPreferredSize(new Dimension(400, 580));
        form.add(label("Welcome back", 30, true, TEXT));
        form.add(Box.createVerticalStrut(8));
        form.add(label("Sign in to your account to get started.", 14, false, MUTED));
        form.add(Box.createVerticalStrut(24));
        JTextField username = field();
        username.setName("username");
        JPasswordField password = new JPasswordField();
        styleField(password);
        password.setName("password");
        addField(form, "Username", username);
        addField(form, "Password", password);
        JButton signIn = button("Sign in", GREEN, Color.WHITE);
        signIn.setAlignmentX(Component.LEFT_ALIGNMENT);
        signIn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        signIn.addActionListener(event -> attempt(() -> {
            system.login(username.getText(), new String(password.getPassword()));
            notice = "";
            showDashboard(defaultSection());
        }));
        form.add(signIn);
        form.add(Box.createVerticalStrut(10));
        JPanel signUps = new JPanel(new GridLayout(1, 2, 8, 0));
        signUps.setOpaque(false);
        signUps.setAlignmentX(Component.LEFT_ALIGNMENT);
        signUps.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        JButton signUp = button("New customer", Color.WHITE, GREEN);
        signUp.addActionListener(event -> attempt(() -> createAccount(false)));
        JButton partner = button("Partner with us", Color.WHITE, GREEN);
        partner.setToolTipText("Sign up your restaurant. An admin approves new stores.");
        partner.addActionListener(event -> attempt(() -> createStore(false)));
        signUps.add(signUp);
        signUps.add(partner);
        form.add(signUps);
        form.add(Box.createVerticalStrut(22));
        form.add(label("Trying the project? Pick a demo account.", 12, false, MUTED));
        form.add(Box.createVerticalStrut(8));
        String[] demoNames = {"Choose an account", "Customer", "Store: Main Street Grill", "Store: Sakura Sushi",
            "Driver 1", "Driver 2", "Admin"};
        String[] users = {"", "customer", "store", "sushi", "driver1", "driver2", "admin"};
        String[] passwords = {"", "customer123", "store123", "store123", "driver123", "driver123", "admin123"};
        JComboBox<String> demo = new JComboBox<>(demoNames);
        demo.setFont(font(13, false));
        demo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        demo.setAlignmentX(Component.LEFT_ALIGNMENT);
        demo.addActionListener(event -> {
            int selected = demo.getSelectedIndex();
            if (selected > 0) {
                username.setText(users[selected]);
                password.setText(passwords[selected]);
            }
        });
        form.add(demo);
        space.add(form);
        root.add(space, BorderLayout.CENTER);
        getRootPane().setDefaultButton(signIn);
        replaceContent(root);
    }

    // Which page to open right after signing in: Stores for customers, Orders for stores,
    // Deliveries for drivers, and All orders for admins.
    private String defaultSection() {
        User user = system.getCurrentUser();
        if (user instanceof Customer) {
            return "Stores";
        }
        if (user instanceof Store) {
            return "Orders";
        }
        return user instanceof Driver ? "Deliveries" : "All orders";
    }

    // ----- Dashboard frame ------------------------------------------------

    // Builds the whole dashboard: the green sidebar (this role's pages, My profile, Log out),
    // the page title with a short explanation, any notice from the last action (like
    // "Order #3 placed"), and the page itself. "selected" is which sidebar page to show.
    // Every action calls this again, so the screen always shows fresh data.
    private void showDashboard(String selected) {
        User user = system.getCurrentUser();
        JPanel root = new JPanel(new BorderLayout());
        JPanel sidebar = vertical(GREEN, 24);
        sidebar.setPreferredSize(new Dimension(210, 0));
        sidebar.add(label("DELIVERY", 25, true, Color.WHITE));
        sidebar.add(label("SYSTEM", 25, true, Color.WHITE));
        sidebar.add(Box.createVerticalStrut(12));
        sidebar.add(label(user.getRole() + " dashboard", 13, false, new Color(190, 212, 197)));
        sidebar.add(Box.createVerticalStrut(32));
        String[] sections = switch (user.getRole()) {
            case "Admin" -> new String[]{"All orders", "Stores", "Drivers", "Reports", "Accounts", "Activity"};
            case "Customer" -> new String[]{"Stores", "My orders", "Activity"};
            case "Store" -> new String[]{"Orders", "Menu", "Sales", "Store settings", "Activity"};
            default -> new String[]{"Deliveries", "My ratings", "Activity"};
        };
        String highlighted = selected.equals("Store menu") ? "Stores" : selected;
        for (String section : sections) {
            JButton navigation = button(section, highlighted.equals(section) ? new Color(62, 104, 86) : GREEN, Color.WHITE);
            navigation.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            navigation.setAlignmentX(Component.LEFT_ALIGNMENT);
            navigation.addActionListener(event -> {
                notice = "";
                showDashboard(section);
            });
            sidebar.add(navigation);
            sidebar.add(Box.createVerticalStrut(8));
        }
        sidebar.add(Box.createVerticalGlue());
        sidebar.add(label(user.getUsername(), 17, true, Color.WHITE));
        sidebar.add(Box.createVerticalStrut(10));
        JButton profile = button("My profile", GREEN, new Color(195, 218, 202));
        profile.setAlignmentX(Component.LEFT_ALIGNMENT);
        profile.addActionListener(event -> attempt(() -> changeProfile(selected)));
        sidebar.add(profile);
        JButton logout = button("Log out", GREEN, Color.WHITE);
        logout.setAlignmentX(Component.LEFT_ALIGNMENT);
        logout.addActionListener(event -> attempt(() -> {
            system.logout();
            cart.clear();
            cartStore = "";
            viewStore = "";
            tipChoice = 0;
            notice = "";
            menuSearch = "";
            storeSearch = "";
            menuByPrice = false;
            showLogin();
        }));
        sidebar.add(logout);
        root.add(sidebar, BorderLayout.WEST);

        JPanel main = new JPanel(new BorderLayout(0, 20));
        main.setBackground(BACKGROUND);
        main.setBorder(BorderFactory.createEmptyBorder(28, 28, 24, 28));
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JPanel heading = vertical(BACKGROUND, 0);
        heading.add(label(title(selected), 29, true, TEXT));
        heading.add(Box.createVerticalStrut(7));
        heading.add(label(subtitle(selected), 13, false, MUTED));
        if (!notice.isEmpty()) {
            heading.add(Box.createVerticalStrut(10));
            heading.add(label(notice, 13, true, GREEN));
        }
        header.add(heading, BorderLayout.CENTER);
        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        tools.setOpaque(false);
        if (selected.equals("Store menu")) {
            JButton back = button("All stores", Color.WHITE, GREEN);
            back.addActionListener(event -> {
                notice = "";
                showDashboard("Stores");
            });
            tools.add(back);
        }
        JButton refresh = button("Refresh", Color.WHITE, GREEN);
        refresh.addActionListener(event -> showDashboard(selected));
        tools.add(refresh);
        header.add(tools, BorderLayout.EAST);
        JPanel top = new JPanel(new BorderLayout(0, 20));
        top.setOpaque(false);
        top.add(header, BorderLayout.NORTH);
        if (selected.equals("All orders") || selected.equals("My orders") || selected.equals("Deliveries")
                || selected.equals("Orders")) {
            top.add(orderSummary(user instanceof Admin ? system.getAllOrders() : system.getMyOrders()), BorderLayout.SOUTH);
        }
        main.add(top, BorderLayout.NORTH);
        main.add(page(selected, user), BorderLayout.CENTER);
        root.add(main, BorderLayout.CENTER);
        getRootPane().setDefaultButton(null);
        replaceContent(root);
    }

    // Picks which method builds the main area for the chosen sidebar page.
    private JPanel page(String selected, User user) {
        return switch (selected) {
            case "Activity" -> activityPage();
            case "Stores" -> user instanceof Admin ? adminStoresPage() : customerStoresPage();
            case "Store menu" -> customerMenu();
            case "Menu" -> storeMenuPage();
            case "Sales" -> reportsPage(true);
            case "Store settings" -> storeSettingsPage();
            case "Drivers" -> driversPage();
            case "Accounts" -> accountsPage();
            case "Reports" -> reportsPage(false);
            case "My ratings" -> ratingsPage();
            default -> ordersPage(selected);
        };
    }

    // The big heading at the top of a page. Usually the page name, but a store menu shows
    // the store's name and the customer's store list says "What are you craving?".
    private String title(String section) {
        if (section.equals("Store menu")) {
            return storeName(viewStore);
        }
        return section.equals("Stores") && system.getCurrentUser() instanceof Customer ? "What are you craving?" : section;
    }

    // The gray line under the heading that explains what you can do on that page.
    private String subtitle(String section) {
        return switch (section) {
            case "Stores" -> system.getCurrentUser() instanceof Admin
                    ? "Approve new stores, or suspend and reinstate them. Each store manages its own menu."
                    : "Pick a store to see its menu. A cart holds food from one store at a time.";
            case "Store menu" -> storeLine(system.getStore(viewStore));
            case "Menu" -> "Add food, change prices and descriptions, or mark items sold out.";
            case "Orders" -> "Confirm new orders, mark them ready for pickup, or reject them.";
            case "Sales" -> "Your food sales, best sellers, and what customers say.";
            case "Store settings" -> "Open or close your store and change its details.";
            case "My orders" -> "Follow your orders, rate deliveries, and order your favorites again.";
            case "Deliveries" -> "Pick up orders once the store marks them ready, then mark them delivered.";
            case "Drivers" -> "See who's available and how customers rated their deliveries.";
            case "Accounts" -> "Add a customer, driver, store, or another admin.";
            case "Reports" -> "Food sales, fees, tips, best sellers, and deliveries from every saved order.";
            case "My ratings" -> "Your average uses your ten most recent customer ratings.";
            case "Activity" -> "Actual requests and file saves. Select a row to see its full details.";
            default -> "Stores confirm orders, then the next free driver is assigned automatically.";
        };
    }

    // One-line summary of a store, like "Burgers · Rated 4.5 / 5 (2) · Free delivery · Open".
    private String storeLine(Store store) {
        String rating = store.getRatingCount() == 0 ? "New store"
                : String.format(Locale.ROOT, "Rated %.1f / 5 (%d)", store.getAverageRating(), store.getRatingCount());
        String fee = store.getDeliveryFee() == 0 ? "Free delivery" : "$" + NumberUtil.formatMoney(store.getDeliveryFee()) + " delivery";
        String state = !store.isActive() ? "Not approved" : store.isOpen() ? "Open" : "Closed";
        return (store.getCuisine().isEmpty() ? "" : store.getCuisine() + "  ·  ") + rating + "  ·  " + fee + "  ·  " + state;
    }

    // Gets a store's name for display. If the store was suspended (so this user can't
    // look it up anymore), it falls back to the username so old orders still show something.
    private String storeName(String username) {
        try {
            return system.getStore(username).getStoreName();
        } catch (IllegalArgumentException ex) {
            return username;
        }
    }

    // ----- Customer: stores, menu, and cart --------------------------------

    // The customer's home page: a search box plus a card for each approved store
    // (name, cuisine, rating, fee, open or closed, and a "View menu" button).
    // The search matches store names, cuisines, and food names.
    private JPanel customerStoresPage() {
        JPanel page = new JPanel(new BorderLayout(0, 12));
        page.setOpaque(false);
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        bar.setOpaque(false);
        JTextField search = field();
        search.setName("storeSearch");
        search.setText(storeSearch);
        search.setPreferredSize(new Dimension(240, 38));
        search.getAccessibleContext().setAccessibleName("Search stores and food");
        JButton find = button("Search", GREEN, Color.WHITE);
        find.addActionListener(event -> {
            storeSearch = search.getText().trim();
            showDashboard("Stores");
        });
        search.addActionListener(event -> find.doClick());
        JButton clear = button("Clear", Color.WHITE, GREEN);
        clear.setEnabled(!storeSearch.isEmpty());
        clear.addActionListener(event -> {
            storeSearch = "";
            showDashboard("Stores");
        });
        bar.add(search);
        bar.add(find);
        bar.add(clear);
        bar.add(label("Search store names, cuisines, or food", 12, false, MUTED));
        page.add(bar, BorderLayout.NORTH);
        List<Store> stores = storeSearch.isEmpty() ? system.getStores() : system.searchStores(storeSearch);
        JPanel cards = new JPanel(new GridLayout(0, 2, 14, 14));
        cards.setBackground(BACKGROUND);
        for (Store store : stores) {
            JPanel card = card(20);
            card.add(label(store.getStoreName(), 21, true, TEXT));
            card.add(Box.createVerticalStrut(6));
            card.add(label(store.getCuisine().isEmpty() ? "Restaurant" : store.getCuisine(), 13, false, MUTED));
            card.add(Box.createVerticalStrut(12));
            card.add(label(store.getRatingCount() == 0 ? "New store" : String.format(Locale.ROOT,
                    "Rated %.1f / 5  (%d)", store.getAverageRating(), store.getRatingCount()), 14, true, GREEN));
            card.add(Box.createVerticalStrut(4));
            card.add(label(store.getDeliveryFee() == 0 ? "Free delivery"
                    : "$" + NumberUtil.formatMoney(store.getDeliveryFee()) + " delivery fee", 14, false, TEXT));
            card.add(Box.createVerticalStrut(4));
            card.add(label(store.isOpen() ? "Open now" : "Closed", 13, true, store.isOpen() ? GREEN : ORANGE));
            card.add(Box.createVerticalStrut(14));
            JButton view = button("View menu", GREEN, Color.WHITE);
            view.setAlignmentX(Component.LEFT_ALIGNMENT);
            view.addActionListener(event -> {
                viewStore = store.getUsername();
                menuSearch = "";
                notice = "";
                showDashboard("Store menu");
            });
            card.add(view);
            cards.add(card);
        }
        JPanel aligned = new JPanel(new BorderLayout());
        aligned.setOpaque(false);
        if (stores.isEmpty()) {
            aligned.add(label(storeSearch.isEmpty() ? "No stores are open yet." : "No stores or food match \""
                    + storeSearch + "\".", 16, false, MUTED), BorderLayout.NORTH);
        } else {
            aligned.add(cards, BorderLayout.NORTH);
        }
        page.add(scroll(aligned), BorderLayout.CENTER);
        return page;
    }

    // One store's menu as food cards, with the cart on the right.
    // The toolbar can search the menu or sort it by price. Sold-out food and closed stores
    // show disabled buttons, so they can't be added.
    private JPanel customerMenu() {
        JPanel page = new JPanel(new BorderLayout(18, 0));
        page.setOpaque(false);
        Store store = system.getStore(viewStore);
        ArrayList<MenuItem> items = menuByPrice ? system.getMenuItemsByPrice(viewStore) : system.getMenuItems(viewStore);
        if (!menuSearch.isEmpty()) {
            java.util.HashSet<String> matches = new java.util.HashSet<>();
            for (MenuItem match : system.searchMenu(viewStore, menuSearch)) {
                matches.add(match.getName());
            }
            items.removeIf(item -> !matches.contains(item.getName()));
        }
        JPanel cards = new JPanel(new GridLayout(0, 2, 14, 14));
        cards.setBackground(BACKGROUND);
        for (MenuItem item : items) {
            JPanel card = card(20);
            card.add(label(item.getName(), 19, true, TEXT));
            card.add(Box.createVerticalStrut(6));
            card.add(label(item.getDescription().isEmpty() ? " " : item.getDescription(), 12, false, MUTED));
            card.add(Box.createVerticalStrut(10));
            card.add(label("$" + NumberUtil.formatMoney(item.getPrice()), 19, false, GREEN));
            card.add(Box.createVerticalStrut(14));
            boolean orderable = item.isAvailable() && store.isAcceptingOrders();
            JButton add = button(item.isAvailable() ? "+ Add to order" : "Sold out",
                    orderable ? GREEN : BACKGROUND, orderable ? Color.WHITE : MUTED);
            add.setAlignmentX(Component.LEFT_ALIGNMENT);
            add.setEnabled(orderable);
            add.addActionListener(event -> attempt(() -> addToCart(item.getName())));
            card.add(add);
            cards.add(card);
        }
        JPanel aligned = new JPanel(new BorderLayout());
        aligned.setOpaque(false);
        if (items.isEmpty()) {
            aligned.add(label(menuSearch.isEmpty() ? "This store has no food on its menu yet."
                    : "No food matches \"" + menuSearch + "\".", 16, false, MUTED), BorderLayout.NORTH);
        } else {
            aligned.add(cards, BorderLayout.NORTH);
        }
        JPanel left = new JPanel(new BorderLayout(0, 12));
        left.setOpaque(false);
        JPanel top = vertical(BACKGROUND, 0);
        top.add(menuToolbar());
        if (!store.isAcceptingOrders()) {
            top.add(Box.createVerticalStrut(8));
            top.add(label(store.getStoreName() + " is closed right now. You can still look at the menu.", 13, true, ORANGE));
        }
        left.add(top, BorderLayout.NORTH);
        left.add(scroll(aligned), BorderLayout.CENTER);
        page.add(left, BorderLayout.CENTER);
        page.add(cartPanel(), BorderLayout.EAST);
        return page;
    }

    // Adds one of an item to the cart. A cart can only hold food from one store, like on
    // real delivery apps, so adding from a different store empties the cart first and
    // says why. The cart is capped at 100 items to match the order limit.
    private void addToCart(String name) {
        if (!cart.isEmpty() && !cartStore.equals(viewStore)) {
            cart.clear();
            notice = "Started a new cart for " + storeName(viewStore) + ". A cart holds one store's food.";
        } else {
            notice = "";
        }
        if (cartSize() == 100) {
            throw new IllegalArgumentException("An order can have up to 100 items.");
        }
        cartStore = viewStore;
        cart.merge(name, 1, Integer::sum);
        showDashboard("Store menu");
    }

    // Only for the screenshot tool (UiPreview): opens a store's menu with some food already in the cart.
    void previewStore(String store, String... items) {
        viewStore = store;
        cart.clear();
        cartStore = store;
        for (String item : items) {
            cart.merge(item, 1, Integer::sum);
        }
    }

    // The bar above a store's menu: search box, Search and Clear buttons, and the
    // "Sort by name / price" dropdown. Pressing Enter in the box searches too.
    private JPanel menuToolbar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        bar.setOpaque(false);
        bar.setAlignmentX(Component.LEFT_ALIGNMENT);
        JTextField search = field();
        search.setName("menuSearch");
        search.setText(menuSearch);
        search.setPreferredSize(new Dimension(190, 38));
        search.getAccessibleContext().setAccessibleName("Search this menu");
        JButton find = button("Search", GREEN, Color.WHITE);
        find.addActionListener(event -> {
            menuSearch = search.getText().trim();
            showDashboard("Store menu");
        });
        search.addActionListener(event -> find.doClick());
        JButton clear = button("Clear", Color.WHITE, GREEN);
        clear.setEnabled(!menuSearch.isEmpty());
        clear.addActionListener(event -> {
            menuSearch = "";
            showDashboard("Store menu");
        });
        JComboBox<String> sort = new JComboBox<>(new String[]{"Sort by name", "Sort by price"});
        sort.setName("menuSort");
        sort.setFont(font(13, false));
        sort.setSelectedIndex(menuByPrice ? 1 : 0);
        sort.addActionListener(event -> {
            menuByPrice = sort.getSelectedIndex() == 1;
            showDashboard("Store menu");
        });
        bar.add(search);
        bar.add(find);
        bar.add(clear);
        bar.add(sort);
        return bar;
    }

    // The cart on the right side of a store's menu.
    // It shows each item with its quantity and price, a "Remove one" button, the food
    // subtotal, the store's delivery fee, a tip dropdown, the total, and "Place order".
    // Prices are looked up from the current menu every time, so the cart is never out of date.
    private JPanel cartPanel() {
        JPanel card = new CardPanel();
        card.setLayout(new BorderLayout(0, 12));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createEmptyBorder(20, 18, 20, 18));
        card.setPreferredSize(new Dimension(270, 0));
        JPanel heading = vertical(Color.WHITE, 0);
        heading.add(label("Your order", 23, true, TEXT));
        heading.add(Box.createVerticalStrut(6));
        heading.add(label(cart.isEmpty() ? "0 items" : cartSize() + " items from " + storeName(cartStore), 12, false, MUTED));
        card.add(heading, BorderLayout.NORTH);
        String[][] rows = new String[cart.size()][3];
        ArrayList<MenuItem> checkoutItems = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>(cart.keySet());
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            MenuItem item = new MenuItem(name, menuPrice(name));
            ArrayList<MenuItem> lineItems = new ArrayList<>();
            for (int count = 0; count < cart.get(name); count++) {
                lineItems.add(item);
                checkoutItems.add(item);
            }
            rows[i] = new String[]{name, String.valueOf(cart.get(name)), "$" + NumberUtil.formatMoney(NumberUtil.totalCost(lineItems))};
        }
        JTable table = table(rows, new String[]{"Item", "Qty", "Price"});
        if (cart.isEmpty()) {
            JPanel empty = new JPanel(new java.awt.GridBagLayout());
            empty.setBackground(Color.WHITE);
            JPanel message = vertical(Color.WHITE, 0);
            message.add(label("Your cart is empty", 16, true, MUTED));
            message.add(Box.createVerticalStrut(8));
            message.add(label("Add food from the menu.", 12, false, MUTED));
            empty.add(message);
            card.add(empty, BorderLayout.CENTER);
        } else {
            card.add(scroll(table), BorderLayout.CENTER);
        }
        float subtotal = NumberUtil.totalCost(checkoutItems);
        float fee = cart.isEmpty() ? 0.0f : system.getStore(cartStore).getDeliveryFee();
        float tip = TIP_VALUES[tipChoice];
        JPanel actions = vertical(Color.WHITE, 0);
        JButton remove = button("Remove one", BACKGROUND, GREEN);
        remove.setAlignmentX(Component.LEFT_ALIGNMENT);
        remove.setEnabled(!cart.isEmpty());
        remove.addActionListener(event -> attempt(() -> {
            String name = names.get(selectedRow(table));
            if (cart.get(name) == 1) {
                cart.remove(name);
            } else {
                cart.put(name, cart.get(name) - 1);
            }
            showDashboard("Store menu");
        }));
        actions.add(remove);
        actions.add(Box.createVerticalStrut(12));
        actions.add(label("Food  $" + NumberUtil.formatMoney(subtotal), 13, false, TEXT));
        actions.add(label("Delivery fee  $" + NumberUtil.formatMoney(fee), 13, false, TEXT));
        JPanel tipRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4));
        tipRow.setOpaque(false);
        tipRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        tipRow.add(label("Tip for your driver  ", 13, false, TEXT));
        JComboBox<String> tipBox = new JComboBox<>(TIPS);
        tipBox.setName("tip");
        tipBox.setFont(font(13, false));
        tipBox.setSelectedIndex(tipChoice);
        JLabel total = label("Total  $" + NumberUtil.formatMoney(NumberUtil.sumMoney(subtotal, fee, tip)), 22, true, TEXT);
        // Picking a tip only changes the total, so I update that one label instead of
        // rebuilding the whole screen. Rebuilding here used to pull the dropdown out of
        // the window while it was still busy, which broke the screen.
        tipBox.addActionListener(event -> {
            tipChoice = Math.max(0, tipBox.getSelectedIndex());
            total.setText("Total  $" + NumberUtil.formatMoney(NumberUtil.sumMoney(subtotal, fee, TIP_VALUES[tipChoice])));
            total.revalidate();
            total.repaint();
        });
        tipRow.add(tipBox);
        actions.add(tipRow);
        actions.add(Box.createVerticalStrut(6));
        actions.add(total);
        actions.add(Box.createVerticalStrut(12));
        JButton place = button("Place order", ORANGE, TEXT);
        place.setAlignmentX(Component.LEFT_ALIGNMENT);
        place.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        place.setEnabled(!cart.isEmpty());
        place.addActionListener(event -> attempt(() -> {
            ArrayList<String> items = new ArrayList<>();
            for (String name : cart.keySet()) {
                for (int i = 0; i < cart.get(name); i++) {
                    items.add(name);
                }
            }
            Order order = system.placeOrder(cartStore, items, TIP_VALUES[tipChoice]);
            cart.clear();
            cartStore = "";
            tipChoice = 0;
            notice = "Order #" + order.getOrderId() + " placed. Total: $" + NumberUtil.formatMoney(order.calculateTotalCost())
                    + ". Waiting for the store to confirm it.";
            showDashboard("My orders");
        }));
        actions.add(place);
        card.add(actions, BorderLayout.SOUTH);
        return card;
    }

    // Total number of items in the cart (2 fries + 1 drink = 3), not just how many different ones.
    private int cartSize() {
        int total = 0;
        for (int count : cart.values()) {
            total += count;
        }
        return total;
    }

    // Looks up the current price of a food at the cart's store. If the store removed it
    // after it went into the cart, this throws, so checkout can't use an old price.
    private float menuPrice(String name) {
        for (MenuItem item : system.getMenuItems(cartStore)) {
            if (item.getName().equals(name)) {
                return item.getPrice();
            }
        }
        throw new IllegalArgumentException("That item is no longer available.");
    }

    // ----- Orders (all roles) ---------------------------------------------

    // The order table every role uses ("My orders", "Orders", "Deliveries", "All orders").
    // The columns and buttons change by role:
    //   customer: Rate delivery, Cancel order, Order again
    //   store:    Confirm order, Mark ready, Reject order
    //   driver:   Pick up order, Mark delivered
    //   everyone: View order details
    // Each button has a rule, and it's only enabled when the selected order passes it,
    // so you can't, for example, pick up food that isn't ready.
    private JPanel ordersPage(String section) {
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setOpaque(false);
        User user = system.getCurrentUser();
        boolean admin = user instanceof Admin;
        ArrayList<Order> orders = admin ? system.getAllOrders() : system.getMyOrders();
        String[][] rows = new String[orders.size()][8];
        for (int i = 0; i < orders.size(); i++) {
            Order order = orders.get(i);
            rows[i] = new String[]{"#" + order.getOrderId(), order.getCustomer(), storeName(order.getStore()),
                itemNames(order.getItems()), order.getStatusLabel(), "$" + NumberUtil.formatMoney(order.calculateTotalCost()),
                order.getDriver().isEmpty() ? "Not assigned" : order.getDriver(), ratingText(order)};
        }
        JTable table = table(rows, new String[]{"Order", "Customer", "Store", "Items", "Status", "Total", "Driver", "Rating"});
        table.getColumnModel().getColumn(3).setPreferredWidth(190);
        table.getColumnModel().getColumn(4).setPreferredWidth(130);
        table.getColumnModel().getColumn(4).setCellRenderer(new javax.swing.table.DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            // Colors the Status cell: green background for delivered, light red for cancelled or
            // rejected, orange text for ready or on the way. The words are still there, so it
            // doesn't depend on color alone.
            @Override
            public Component getTableCellRendererComponent(JTable source, Object value, boolean selected,
                    boolean focused, int row, int column) {
                Component cell = super.getTableCellRendererComponent(source, value, selected, focused, row, column);
                if (!selected) {
                    String status = String.valueOf(value);
                    cell.setBackground(status.equals("Delivered") ? new Color(231, 242, 230)
                            : status.startsWith("Cancelled") || status.startsWith("Rejected") ? new Color(247, 233, 227) : Color.WHITE);
                    cell.setForeground(status.equals("On the way") || status.equals("Ready for pickup")
                            ? new Color(173, 94, 36) : GREEN);
                }
                return cell;
            }
        });
        if (user instanceof Customer) {
            table.removeColumn(table.getColumnModel().getColumn(1));
        } else if (user instanceof Store) {
            table.removeColumn(table.getColumnModel().getColumn(7));
            table.removeColumn(table.getColumnModel().getColumn(2));
        } else if (user instanceof Driver) {
            table.removeColumn(table.getColumnModel().getColumn(6));
        }
        page.add(scroll(table), BorderLayout.CENTER);
        JPanel bottom = vertical(BACKGROUND, 0);
        if (orders.isEmpty()) {
            bottom.add(label(user instanceof Driver ? "No deliveries assigned yet." : "No orders yet.", 15, false, MUTED));
        }
        JPanel actions = actions();
        ArrayList<JButton> buttons = new ArrayList<>();
        ArrayList<java.util.function.Predicate<Order>> rules = new ArrayList<>();
        ArrayList<OrderAction> work = new ArrayList<>();
        if (user instanceof Customer) {
            addOrderAction(buttons, rules, work, "Rate delivery", GREEN, order -> order.getStatus() == Order.Status.DELIVERED
                    && (order.getRating() == 0 || order.getStoreRating() == 0), order -> rateDialog(order));
            addOrderAction(buttons, rules, work, "Cancel order", Color.WHITE, Order::canCancel, order -> {
                if (JOptionPane.showConfirmDialog(this, "Cancel order #" + order.getOrderId() + "?",
                        "Cancel order", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    system.cancelOrder(order.getOrderId());
                    notice = "Order cancelled.";
                }
            });
            addOrderAction(buttons, rules, work, "Order again", Color.WHITE, order -> true, order -> {
                Order repeated = system.reorder(order.getOrderId());
                notice = "Order #" + repeated.getOrderId() + " placed again. Total: $"
                        + NumberUtil.formatMoney(repeated.calculateTotalCost());
            });
        } else if (user instanceof Store) {
            addOrderAction(buttons, rules, work, "Confirm order", GREEN, order -> order.canCancel(), order -> {
                system.confirmOrder(order.getOrderId());
                notice = "Order #" + order.getOrderId() + " confirmed. Start preparing it.";
            });
            addOrderAction(buttons, rules, work, "Mark ready", Color.WHITE,
                    order -> order.getKitchen() == Order.Kitchen.PREPARING, order -> {
                system.markOrderReady(order.getOrderId());
                notice = "Order #" + order.getOrderId() + " is ready for pickup.";
            });
            addOrderAction(buttons, rules, work, "Reject order", Color.WHITE, Order::canCancel, order -> {
                if (JOptionPane.showConfirmDialog(this, "Reject order #" + order.getOrderId() + "? The customer will see it as rejected.",
                        "Reject order", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                    system.rejectOrder(order.getOrderId());
                    notice = "Order rejected.";
                }
            });
        } else if (user instanceof Driver) {
            addOrderAction(buttons, rules, work, "Pick up order", GREEN, order -> order.getStatus() == Order.Status.ACCEPTED
                    && order.getKitchen() == Order.Kitchen.READY, order -> {
                system.startDelivery(order.getOrderId());
                notice = "Order #" + order.getOrderId() + " is on its way.";
            });
            addOrderAction(buttons, rules, work, "Mark delivered", Color.WHITE,
                    order -> order.getStatus() == Order.Status.IN_PROGRESS, order -> {
                system.completeDelivery(order.getOrderId());
                notice = "Order #" + order.getOrderId() + " delivered.";
            });
        }
        JButton details = button("View order details", Color.WHITE, GREEN);
        details.addActionListener(event -> attempt(() -> showDetails(orders.get(selectedRow(table)))));
        buttons.add(details);
        rules.add(order -> true);
        for (int i = 0; i < buttons.size(); i++) {
            JButton button = buttons.get(i);
            button.setEnabled(false);
            int index = i;
            if (i < buttons.size() - 1) {
                button.addActionListener(event -> attempt(() -> {
                    work.get(index).run(orders.get(selectedRow(table)));
                    showDashboard(section);
                }));
            }
            actions.add(button);
        }
        table.getSelectionModel().addListSelectionListener(event -> {
            int row = table.getSelectedRow();
            for (int i = 0; i < buttons.size(); i++) {
                buttons.get(i).setEnabled(row >= 0 && rules.get(i).test(orders.get(table.convertRowIndexToModel(row))));
            }
        });
        bottom.add(actions);
        bottom.add(Box.createVerticalStrut(8));
        bottom.add(label(hint(user), 12, false, MUTED));
        page.add(bottom, BorderLayout.SOUTH);
        return page;
    }

    @FunctionalInterface
    private interface OrderAction {
        // The work one order button does to the selected order (for example, confirm it).
        void run(Order order) throws IOException, java.text.ParseException;
    }

    // Adds one button to the order page: its label, color, the rule for when it's enabled,
    // and what it does. The three lists stay lined up by index.
    private void addOrderAction(ArrayList<JButton> buttons, ArrayList<java.util.function.Predicate<Order>> rules,
            ArrayList<OrderAction> work, String text, Color background, java.util.function.Predicate<Order> rule,
            OrderAction action) {
        buttons.add(button(text, background, background == GREEN ? Color.WHITE : GREEN));
        rules.add(rule);
        work.add(action);
    }

    // The small hint under the order table that explains the buttons for this role.
    private String hint(User user) {
        if (user instanceof Customer) {
            return "Select an order. You can cancel until the store starts preparing it.";
        }
        if (user instanceof Store) {
            return "Confirmed orders join the driver queue. Drivers can pick up food once you mark it ready.";
        }
        if (user instanceof Driver) {
            return "Pick up is available once the store marks the food ready.";
        }
        return "Select an order to see its details.";
    }

    // The Rating column: "driver / store", like "5.0 / 4.5", with "-" for anything not rated yet.
    private static String ratingText(Order order) {
        if (order.getRating() == 0 && order.getStoreRating() == 0) {
            return "-";
        }
        return (order.getRating() == 0 ? "-" : order.getRating()) + " / " + (order.getStoreRating() == 0 ? "-" : order.getStoreRating());
    }

    // The "Rate delivery" pop-up. It only asks for what isn't rated yet (driver, store, or
    // both), using 1-5 spinners that go up by 0.5, plus an optional review for the store.
    private void rateDialog(Order order) throws IOException, java.text.ParseException {
        JPanel form = vertical(Color.WHITE, 12);
        JSpinner driverRating = new JSpinner(new SpinnerNumberModel(Float.valueOf(5.0f), Float.valueOf(1.0f), Float.valueOf(5.0f), Float.valueOf(0.5f)));
        JSpinner storeRating = new JSpinner(new SpinnerNumberModel(Float.valueOf(5.0f), Float.valueOf(1.0f), Float.valueOf(5.0f), Float.valueOf(0.5f)));
        JTextField review = field();
        if (order.getRating() == 0) {
            addField(form, "Rate your driver, " + order.getDriver() + " (1 to 5)", driverRating);
        }
        if (order.getStoreRating() == 0) {
            addField(form, "Rate " + storeName(order.getStore()) + " (1 to 5)", storeRating);
            addField(form, "Review for the store (optional)", review);
        }
        if (JOptionPane.showConfirmDialog(this, form, "Rate delivery", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        if (order.getRating() == 0) {
            driverRating.commitEdit();
            system.rateDriver(order.getOrderId(), ((Number) driverRating.getValue()).floatValue());
        }
        if (order.getStoreRating() == 0) {
            storeRating.commitEdit();
            system.rateStore(order.getOrderId(), ((Number) storeRating.getValue()).floatValue(), review.getText());
        }
        notice = "Thanks! Your rating was saved.";
    }

    // The "Order details" pop-up: store, items, the food / fee / tip / total breakdown,
    // status, driver (or the order's place in line), ratings, and the review.
    private void showDetails(Order order) {
        int position = system.getCurrentUser() instanceof Driver ? 0 : system.getQueuePosition(order.getOrderId());
        String driver = !order.getDriver().isEmpty() ? order.getDriver()
                : position > 0 ? "Waiting for a driver, #" + position + " in line"
                : order.getKitchen() == Order.Kitchen.NEW && order.canCancel() ? "Assigned after the store confirms" : "None";
        javax.swing.JTextArea text = new javax.swing.JTextArea("Order #" + order.getOrderId()
                + "\nStore: " + storeName(order.getStore()) + "\nCustomer: " + order.getCustomer()
                + "\nItems: " + itemNames(order.getItems())
                + "\nFood: $" + NumberUtil.formatMoney(order.getSubtotal())
                + "\nDelivery fee: $" + NumberUtil.formatMoney(order.getDeliveryFee())
                + "\nTip: $" + NumberUtil.formatMoney(order.getTip())
                + "\nTotal: $" + NumberUtil.formatMoney(order.calculateTotalCost())
                + "\nStatus: " + order.getStatusLabel() + "\nDriver: " + driver
                + "\nDriver rating: " + (order.getRating() == 0 ? "Not rated" : order.getRating() + "/5")
                + "\nStore rating: " + (order.getStoreRating() == 0 ? "Not rated" : order.getStoreRating() + "/5")
                + (order.getReview().isEmpty() ? "" : "\nReview: " + order.getReview()), 13, 40);
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(font(14, false));
        JOptionPane.showMessageDialog(this, scroll(text), "Order details", JOptionPane.PLAIN_MESSAGE);
    }

    // The four number cards above an order table: total, active, waiting for the store, delivered.
    private JPanel orderSummary(List<Order> orders) {
        int active = 0;
        int delivered = 0;
        int waitingForStore = 0;
        for (Order order : orders) {
            if (order.getStatus() == Order.Status.DELIVERED) {
                delivered++;
            } else if (order.getStatus() != Order.Status.CANCELLED) {
                active++;
                if (order.getKitchen() == Order.Kitchen.NEW) {
                    waitingForStore++;
                }
            }
        }
        JPanel cards = new JPanel(new GridLayout(1, 4, 14, 0));
        cards.setOpaque(false);
        String[] labels = {"Total orders", "Active", "Waiting for store", "Delivered"};
        int[] values = {orders.size(), active, waitingForStore, delivered};
        for (int i = 0; i < labels.length; i++) {
            JPanel card = card(16);
            card.add(label(labels[i], 12, false, MUTED));
            card.add(Box.createVerticalStrut(6));
            card.add(label(String.valueOf(values[i]), 25, true, GREEN));
            cards.add(card);
        }
        return cards;
    }

    // ----- Store pages ----------------------------------------------------

    // The store owner's Menu page: a table of their food, with Add item, Edit item,
    // Sold out / available, and Remove item buttons. Removing asks to confirm first.
    private JPanel storeMenuPage() {
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setOpaque(false);
        ArrayList<MenuItem> items = system.getMyMenu();
        String[][] rows = new String[items.size()][4];
        for (int i = 0; i < items.size(); i++) {
            MenuItem item = items.get(i);
            rows[i] = new String[]{item.getName(), "$" + NumberUtil.formatMoney(item.getPrice()),
                item.getDescription(), item.isAvailable() ? "Available" : "Sold out"};
        }
        JTable table = table(rows, new String[]{"Food", "Price", "Description", "Status"});
        table.getColumnModel().getColumn(2).setPreferredWidth(300);
        page.add(scroll(table), BorderLayout.CENTER);
        JPanel actions = actions();
        JButton add = button("Add item", GREEN, Color.WHITE);
        add.addActionListener(event -> attempt(() -> editMenu(null)));
        JButton edit = button("Edit item", Color.WHITE, GREEN);
        edit.setEnabled(!items.isEmpty());
        edit.addActionListener(event -> attempt(() -> editMenu(items.get(selectedRow(table)))));
        JButton soldOut = button("Sold out / available", Color.WHITE, GREEN);
        soldOut.setEnabled(!items.isEmpty());
        soldOut.addActionListener(event -> attempt(() -> {
            MenuItem item = items.get(selectedRow(table));
            system.setItemAvailable(item.getName(), !item.isAvailable());
            notice = item.getName() + (item.isAvailable() ? " is marked sold out." : " is available again.");
            showDashboard("Menu");
        }));
        JButton remove = button("Remove item", Color.WHITE, GREEN);
        remove.setEnabled(!items.isEmpty());
        remove.addActionListener(event -> attempt(() -> {
            MenuItem item = items.get(selectedRow(table));
            if (JOptionPane.showConfirmDialog(this, "Remove " + item.getName() + " from the menu?",
                    "Remove item", JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                system.removeMenuItem(item.getName());
                notice = "Menu item removed.";
                showDashboard("Menu");
            }
        }));
        actions.add(add);
        actions.add(edit);
        actions.add(soldOut);
        actions.add(remove);
        page.add(actions, BorderLayout.SOUTH);
        return page;
    }

    // The pop-up for adding a new food (existing = null) or editing one. When editing,
    // the name is locked, because the name is how orders and the menu find the item.
    private void editMenu(MenuItem existing) throws IOException {
        JPanel form = vertical(Color.WHITE, 12);
        JTextField name = field();
        JTextField price = field();
        JTextField description = field();
        if (existing != null) {
            name.setText(existing.getName());
            name.setEditable(false);
            price.setText(NumberUtil.formatMoney(existing.getPrice()));
            description.setText(existing.getDescription());
        }
        addField(form, "Food name", name);
        addField(form, "Price", price);
        addField(form, "Description (optional)", description);
        if (JOptionPane.showConfirmDialog(this, form, existing == null ? "Add item" : "Edit item",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            float amount = NumberUtil.parsePrice(price.getText());
            if (existing == null) {
                system.addMenuItem(name.getText(), amount, description.getText());
            } else {
                system.updateMenuItem(name.getText(), amount, description.getText());
            }
            notice = "Menu saved.";
            showDashboard("Menu");
        }
    }

    // The store owner's Settings page: store name and summary, whether it's open and
    // approved, an Open/Close button, and "Edit store details" (name, cuisine, fee).
    private JPanel storeSettingsPage() {
        Store store = (Store) system.getCurrentUser();
        JPanel page = card(30);
        page.add(label(store.getStoreName(), 28, true, TEXT));
        page.add(Box.createVerticalStrut(8));
        page.add(label(storeLine(store), 14, false, MUTED));
        page.add(Box.createVerticalStrut(24));
        page.add(label(store.isOpen() ? "Your store is open for orders." : "Your store is closed. Customers can't order right now.",
                16, true, store.isOpen() ? GREEN : ORANGE));
        page.add(Box.createVerticalStrut(8));
        page.add(label(store.isActive() ? "Approved by the platform."
                : "Waiting for an admin to approve (or reinstate) your store. Customers can't see it yet.", 14, false, MUTED));
        page.add(Box.createVerticalStrut(24));
        JPanel actions = actions();
        actions.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton toggle = button(store.isOpen() ? "Close store" : "Open store", GREEN, Color.WHITE);
        toggle.addActionListener(event -> attempt(() -> {
            system.setStoreOpen(!store.isOpen());
            notice = store.isOpen() ? "Store closed." : "Store open for orders.";
            showDashboard("Store settings");
        }));
        JButton edit = button("Edit store details", Color.WHITE, GREEN);
        edit.addActionListener(event -> attempt(() -> {
            JPanel form = vertical(Color.WHITE, 12);
            JTextField name = field();
            name.setText(store.getStoreName());
            JTextField cuisine = field();
            cuisine.setText(store.getCuisine());
            JTextField fee = field();
            fee.setText(NumberUtil.formatMoney(store.getDeliveryFee()));
            addField(form, "Store name", name);
            addField(form, "Cuisine", cuisine);
            addField(form, "Delivery fee", fee);
            if (JOptionPane.showConfirmDialog(this, form, "Store details", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
                system.updateStoreDetails(name.getText(), cuisine.getText(), NumberUtil.parsePrice(fee.getText()));
                notice = "Store details saved.";
                showDashboard("Store settings");
            }
        }));
        actions.add(toggle);
        actions.add(edit);
        page.add(actions);
        return page;
    }

    // ----- Admin pages ----------------------------------------------------

    // The admin's Stores page: every store with its approval, hours, and rating.
    // Buttons: Approve / reinstate, Suspend, and View menu. The menu view is read-only,
    // since admins can't edit a store's menu.
    private JPanel adminStoresPage() {
        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setOpaque(false);
        ArrayList<Store> stores = system.getStores();
        String[][] rows = new String[stores.size()][6];
        for (int i = 0; i < stores.size(); i++) {
            Store store = stores.get(i);
            rows[i] = new String[]{store.getStoreName(), store.getUsername(), store.getCuisine(),
                store.isActive() ? "Approved" : "Not approved", store.isOpen() ? "Open" : "Closed",
                store.getRatingCount() == 0 ? "New" : String.format(Locale.ROOT, "%.2f / 5", store.getAverageRating())};
        }
        JTable table = table(rows, new String[]{"Store", "Username", "Cuisine", "Approval", "Hours", "Rating"});
        page.add(scroll(table), BorderLayout.CENTER);
        JPanel actions = actions();
        JButton approve = button("Approve / reinstate", GREEN, Color.WHITE);
        JButton suspend = button("Suspend", Color.WHITE, GREEN);
        JButton menu = button("View menu", Color.WHITE, GREEN);
        for (JButton button : new JButton[]{approve, suspend, menu}) {
            button.setEnabled(false);
            actions.add(button);
        }
        table.getSelectionModel().addListSelectionListener(event -> {
            int row = table.getSelectedRow();
            Store store = row < 0 ? null : stores.get(table.convertRowIndexToModel(row));
            approve.setEnabled(store != null && !store.isActive());
            suspend.setEnabled(store != null && store.isActive());
            menu.setEnabled(store != null);
        });
        approve.addActionListener(event -> attempt(() -> {
            Store store = stores.get(selectedRow(table));
            system.setStoreActive(store.getUsername(), true);
            notice = store.getStoreName() + " is approved. Customers can see it now.";
            showDashboard("Stores");
        }));
        suspend.addActionListener(event -> attempt(() -> {
            Store store = stores.get(selectedRow(table));
            system.setStoreActive(store.getUsername(), false);
            notice = store.getStoreName() + " is suspended.";
            showDashboard("Stores");
        }));
        menu.addActionListener(event -> attempt(() -> {
            Store store = stores.get(selectedRow(table));
            StringBuilder text = new StringBuilder(store.getStoreName() + " (read-only; stores manage their own menus)\n\n");
            for (MenuItem item : system.getMenuItems(store.getUsername())) {
                text.append(item.getName()).append("  $").append(NumberUtil.formatMoney(item.getPrice()))
                        .append(item.isAvailable() ? "" : "  (sold out)").append('\n');
            }
            javax.swing.JTextArea area = new javax.swing.JTextArea(text.toString(), 12, 40);
            area.setEditable(false);
            area.setFont(font(14, false));
            JOptionPane.showMessageDialog(this, scroll(area), "Store menu", JOptionPane.PLAIN_MESSAGE);
        }));
        JPanel bottom = vertical(BACKGROUND, 0);
        bottom.add(actions);
        bottom.add(Box.createVerticalStrut(8));
        bottom.add(label("Admins can approve and suspend stores but cannot change a store's menu.", 12, false, MUTED));
        page.add(bottom, BorderLayout.SOUTH);
        return page;
    }

    // The admin's Drivers page: every driver in the same order dispatch would pick them,
    // whether they're free, their average, and how many recent ratings it's based on.
    private JPanel driversPage() {
        JPanel page = new JPanel(new BorderLayout());
        page.setOpaque(false);
        ArrayList<Driver> drivers = system.getDrivers();
        String[][] rows = new String[drivers.size()][4];
        for (int i = 0; i < drivers.size(); i++) {
            Driver driver = drivers.get(i);
            rows[i] = new String[]{driver.getUsername(), driver.getAvailability() ? "Available" : "On a delivery",
                driver.getRatings().isEmpty() ? "No ratings yet" : String.format(Locale.ROOT, "%.2f / 5", driver.getAverageRating()),
                String.valueOf(driver.getRatings().size())};
        }
        page.add(scroll(table(rows, new String[]{"Driver (next in line first)", "Status", "Average", "Recent ratings"})),
                BorderLayout.CENTER);
        return page;
    }

    // The sales page. With storeView = true it's a store's Sales page (its sales, best
    // seller, rating, and reviews). Otherwise it's the admin's Reports page (whole platform:
    // sales, fees and tips, orders by status, sales by store, deliveries by driver).
    private JPanel reportsPage(boolean storeView) {
        JPanel page = new JPanel(new BorderLayout(0, 16));
        page.setOpaque(false);
        SalesReport report;
        try {
            report = storeView ? system.getStoreReport() : system.getSalesReport();
        } catch (IOException ex) {
            page.add(label("Could not build the report: " + ex.getMessage(), 14, false, MUTED), BorderLayout.NORTH);
            return page;
        }
        JPanel cards = new JPanel(new GridLayout(1, 4, 14, 0));
        cards.setOpaque(false);
        String[] labels = storeView
                ? new String[]{"Food sales", "Orders delivered", "Best seller", "Store rating"}
                : new String[]{"Food sales", "Fees and tips", "Best seller", "Driver rating"};
        String[] values = {"$" + NumberUtil.formatMoney(report.getRevenue()),
            storeView ? String.valueOf(report.getCount(Order.Status.DELIVERED))
                    : "$" + NumberUtil.formatMoney(NumberUtil.sumMoney(report.getDeliveryFees(), report.getTips())),
            report.getBestSeller().isEmpty() ? "-" : report.getBestSeller(),
            storeView ? averageText(report.getAverageStoreRating(), report.getStoreRatedOrders())
                    : averageText(report.getAverageRating(), report.getRatedOrders())};
        for (int i = 0; i < labels.length; i++) {
            JPanel card = card(16);
            card.add(label(labels[i], 12, false, MUTED));
            card.add(Box.createVerticalStrut(8));
            card.add(label(values[i], 21, true, GREEN));
            cards.add(card);
        }
        page.add(cards, BorderLayout.NORTH);
        JPanel tables = new JPanel(new GridLayout(1, storeView ? 2 : 4, 12, 0));
        tables.setOpaque(false);
        tables.add(scroll(table(rows(report.getItemsSold()), new String[]{"Item sold", "Qty"})));
        if (storeView) {
            String[][] reviews = new String[report.getReviews().size()][3];
            for (int i = 0; i < reviews.length; i++) {
                Order order = report.getReviews().get(i);
                reviews[i] = new String[]{"#" + order.getOrderId(), order.getStoreRating() + "/5",
                    order.getReview().isEmpty() ? "(no comment)" : order.getReview()};
            }
            JTable reviewTable = table(reviews, new String[]{"Order", "Rating", "Review"});
            reviewTable.getColumnModel().getColumn(2).setPreferredWidth(320);
            tables.add(scroll(reviewTable));
        } else {
            LinkedHashMap<String, Integer> statuses = new LinkedHashMap<>();
            for (Order.Status status : report.getStatusCounts().keySet()) {
                statuses.put(status.toString().toLowerCase(Locale.ROOT).replace('_', ' '), report.getCount(status));
            }
            statuses.put("waiting for a driver", system.getWaitingCount());
            tables.add(scroll(table(rows(statuses), new String[]{"Status", "Orders"})));
            String[][] sales = new String[report.getSalesByStore().size()][2];
            int i = 0;
            for (Map.Entry<String, Float> entry : report.getSalesByStore().entrySet()) {
                sales[i++] = new String[]{storeName(entry.getKey()), "$" + NumberUtil.formatMoney(entry.getValue())};
            }
            tables.add(scroll(table(sales, new String[]{"Store", "Food sales"})));
            tables.add(scroll(table(rows(report.getDeliveriesByDriver()), new String[]{"Driver", "Deliveries"})));
        }
        page.add(tables, BorderLayout.CENTER);
        return page;
    }

    // Formats an average like "4.50 / 5", or "-" if there are no ratings yet.
    private static String averageText(float value, int count) {
        return count == 0 ? "-" : String.format(Locale.ROOT, "%.2f / 5", value);
    }

    // Turns a map like {"Fries": 3, "Drink": 1} into table rows, in the map's order.
    private String[][] rows(Map<String, Integer> counts) {
        String[][] rows = new String[counts.size()][2];
        int i = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            rows[i++] = new String[]{entry.getKey(), String.valueOf(entry.getValue())};
        }
        return rows;
    }

    // ----- Driver and shared pages ----------------------------------------

    // The driver's "My ratings" page: average, the last ten ratings, deliveries finished,
    // tips earned, and whether they're free right now.
    private JPanel ratingsPage() {
        Driver driver = (Driver) system.getCurrentUser();
        JPanel page = card(30);
        page.add(label("Customer rating", 18, false, MUTED));
        page.add(Box.createVerticalStrut(16));
        page.add(label(driver.getRatings().isEmpty() ? "No ratings yet"
                : String.format(Locale.ROOT, "%.2f / 5", driver.getAverageRating()), 44, true, GREEN));
        page.add(Box.createVerticalStrut(24));
        page.add(label("Recent ratings, oldest first", 15, true, TEXT));
        page.add(Box.createVerticalStrut(10));
        page.add(label(driver.getRatings().toString(), 18, false, TEXT));
        page.add(Box.createVerticalStrut(22));
        page.add(label("Deliveries completed: " + system.getCompletedDeliveries(), 15, true, TEXT));
        page.add(Box.createVerticalStrut(8));
        page.add(label("Tips earned: $" + NumberUtil.formatMoney(system.getTipsEarned()), 15, true, TEXT));
        page.add(Box.createVerticalStrut(12));
        page.add(label(driver.getAvailability() ? "You're available for a new order." : "You're currently on a delivery.",
                14, false, MUTED));
        return page;
    }

    // The admin's Accounts page: "Create an account" (customer, driver, or admin) and "Add a store".
    private JPanel accountsPage() {
        JPanel page = card(30);
        page.add(label("Add someone to the platform", 24, true, TEXT));
        page.add(Box.createVerticalStrut(12));
        page.add(label("Create a customer, driver, or admin login, or add an approved store.", 15, false, MUTED));
        page.add(Box.createVerticalStrut(24));
        JPanel actions = actions();
        actions.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton add = button("Create an account", GREEN, Color.WHITE);
        add.addActionListener(event -> attempt(() -> createAccount(true)));
        JButton store = button("Add a store", Color.WHITE, GREEN);
        store.addActionListener(event -> attempt(() -> createStore(true)));
        actions.add(add);
        actions.add(store);
        page.add(actions);
        return page;
    }

    // The Activity page: a table of the real requests and file saves from activity.txt,
    // newest first. Clicking a row shows its full details underneath. Admins see everyone,
    // and everyone else only sees their own.
    private JPanel activityPage() {
        JPanel page = new JPanel(new BorderLayout(0, 16));
        page.setOpaque(false);
        try {
            ArrayList<ActivityEntry> activity = system.getActivity();
            String[][] rows = new String[activity.size()][5];
            for (int i = 0; i < activity.size(); i++) {
                ActivityEntry entry = activity.get(activity.size() - i - 1);
                String time = java.time.Instant.parse(entry.getTime()).atZone(java.time.ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm:ss"));
                rows[i] = new String[]{time, entry.getRole(), entry.getUsername(), entry.getEvent(), entry.getDetails()};
            }
            JTable table = table(rows, new String[]{"Time", "Role", "User", "Event", "Details"});
            table.getColumnModel().getColumn(0).setPreferredWidth(145);
            table.getColumnModel().getColumn(1).setPreferredWidth(85);
            table.getColumnModel().getColumn(2).setPreferredWidth(90);
            table.getColumnModel().getColumn(3).setPreferredWidth(90);
            table.getColumnModel().getColumn(4).setPreferredWidth(380);
            javax.swing.JTextArea details = new javax.swing.JTextArea(3, 20);
            details.setEditable(false);
            details.setLineWrap(true);
            details.setWrapStyleWord(true);
            details.setFont(font(13, false));
            details.setForeground(TEXT);
            details.setBackground(Color.WHITE);
            details.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
            details.setText("Latest " + FileManager.ACTIVITY_LIMIT + " visible events. Saved in activity.txt. Passwords are never logged.");
            table.getSelectionModel().addListSelectionListener(event -> {
                if (table.getSelectedRow() >= 0) {
                    String[] row = rows[table.convertRowIndexToModel(table.getSelectedRow())];
                    details.setText(row[0] + " | " + row[2] + " | " + row[3] + "\n" + row[4]);
                }
            });
            page.add(scroll(table), BorderLayout.CENTER);
            page.add(scroll(details), BorderLayout.SOUTH);
        } catch (IOException | java.time.format.DateTimeParseException ex) {
            page.add(label("Could not read activity: " + ex.getMessage(), 14, false, MUTED), BorderLayout.NORTH);
        }
        return page;
    }

    // ----- Account dialogs ------------------------------------------------

    // The "Create account" pop-up. From the sign-in screen (admin = false) it always makes
    // a Customer and there's no role choice, so the public can't make themselves an admin.
    // From the admin's Accounts page it has a role dropdown.
    private void createAccount(boolean admin) throws IOException {
        JPanel form = vertical(Color.WHITE, 12);
        JTextField username = field();
        JTextField email = field();
        JPasswordField password = new JPasswordField();
        styleField(password);
        JComboBox<String> role = new JComboBox<>(new String[]{"Customer", "Driver", "Admin"});
        if (admin) {
            addField(form, "Role", role);
        }
        addField(form, "Username", username);
        addField(form, "Email", email);
        addField(form, "Password (6 to 128 characters)", password);
        if (JOptionPane.showConfirmDialog(this, form, "Create account", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            system.register(admin ? (String) role.getSelectedItem() : "Customer", username.getText(),
                    new String(password.getPassword()), email.getText());
            if (admin) {
                notice = "Account created.";
                showDashboard("Accounts");
            } else {
                JOptionPane.showMessageDialog(this, "Your account is ready. You can sign in now.");
            }
        }
    }

    // The store sign-up pop-up (store name, cuisine, fee, and login). A store that signs
    // itself up waits for admin approval. One added by an admin is approved right away.
    private void createStore(boolean admin) throws IOException {
        JPanel form = vertical(Color.WHITE, 12);
        JTextField storeName = field();
        JTextField cuisine = field();
        JTextField fee = field();
        fee.setText("0.00");
        JTextField username = field();
        JTextField email = field();
        JPasswordField password = new JPasswordField();
        styleField(password);
        addField(form, "Store name", storeName);
        addField(form, "Cuisine (for example Pizza)", cuisine);
        addField(form, "Delivery fee", fee);
        addField(form, "Username", username);
        addField(form, "Email", email);
        addField(form, "Password (6 to 128 characters)", password);
        if (JOptionPane.showConfirmDialog(this, form, admin ? "Add a store" : "Partner with us",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            system.registerStore(username.getText(), new String(password.getPassword()), email.getText(),
                    storeName.getText(), cuisine.getText(), NumberUtil.parsePrice(fee.getText()));
            if (admin) {
                notice = "Store added and approved.";
                showDashboard("Accounts");
            } else {
                JOptionPane.showMessageDialog(this, "Thanks! You can sign in and build your menu now. "
                        + "Customers will see your store after an admin approves it.");
            }
        }
    }

    // The "My profile" pop-up: change your email, and your password if you type a new one.
    private void changeProfile(String section) throws IOException {
        JPanel form = vertical(Color.WHITE, 12);
        JTextField email = field();
        email.setText(system.getCurrentUser().getEmail());
        JPasswordField password = new JPasswordField();
        styleField(password);
        addField(form, "Email", email);
        addField(form, "New password (leave blank to keep)", password);
        if (JOptionPane.showConfirmDialog(this, form, "My profile", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            system.changeInfo(email.getText(), new String(password.getPassword()));
            notice = "Profile saved.";
            showDashboard(section);
        }
    }

    // Every button runs its action through here so errors turn into friendly pop-ups:
    //   bad input (IllegalArgumentException): "Check your input" with the reason
    //   bad rating number (ParseException):    "Check your rating"
    //   a file couldn't be saved (IOException): explain it, then close the app, because
    //     continuing could make what's on screen different from what's saved
    private void attempt(Action action) {
        try {
            action.run();
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Check your input", JOptionPane.WARNING_MESSAGE);
        } catch (java.text.ParseException ex) {
            JOptionPane.showMessageDialog(this, "Enter a rating from 1 to 5, such as 4.5.", "Check your rating", JOptionPane.WARNING_MESSAGE);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Could not save: " + ex.getMessage()
                    + "\nThe app will close. Fix the file problem before reopening it.", "File error", JOptionPane.ERROR_MESSAGE);
            try {
                system.close();
            } catch (IOException closeError) {
                ex.addSuppressed(closeError);
            }
            dispose();
        }
    }

    // Which data row is selected. Tables can be sorted by clicking a header, so the row on
    // screen isn't always the same as the row in our list. convertRowIndexToModel fixes that.
    // Throws "Select a row first." if nothing is selected.
    private int selectedRow(JTable table) {
        if (table.getSelectedRow() < 0) {
            throw new IllegalArgumentException("Select a row first.");
        }
        return table.convertRowIndexToModel(table.getSelectedRow());
    }

    // Turns an order's items into short text like "2x Fries, 1x Drink".
    private String itemNames(List<MenuItem> items) {
        LinkedHashMap<String, Integer> quantities = new LinkedHashMap<>();
        for (MenuItem item : items) {
            quantities.merge(item.getName(), 1, Integer::sum);
        }
        ArrayList<String> names = new ArrayList<>();
        for (String name : quantities.keySet()) {
            names.add(quantities.get(name) + "x " + name);
        }
        return String.join(", ", names);
    }

    // Makes a styled, read-only table. You can sort it by clicking a header and select one row at a time.
    private JTable table(String[][] rows, String[] columns) {
        DefaultTableModel model = new DefaultTableModel(rows, columns) {
            private static final long serialVersionUID = 1L;

            // No typing in cells. Changes have to go through the buttons, which go through the rules.
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(model);
        table.setFont(font(13, false));
        table.setForeground(TEXT);
        table.setRowHeight(42);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setSelectionBackground(new Color(218, 234, 219));
        table.setSelectionForeground(TEXT);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(12, 0));
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(true);
        table.getTableHeader().setFont(font(12, true));
        table.getTableHeader().setBackground(new Color(232, 237, 228));
        table.getTableHeader().setForeground(GREEN);
        table.getTableHeader().setPreferredSize(new Dimension(0, 40));
        return table;
    }

    // Wraps something in a scroll pane with a thin border, keeping a table's header in place.
    private JScrollPane scroll(Component component) {
        JScrollPane scroll = new JScrollPane(component);
        if (component instanceof JTable table) {
            scroll.setColumnHeaderView(table.getTableHeader());
        }
        scroll.setBorder(BorderFactory.createLineBorder(LINE));
        scroll.getViewport().setBackground(Color.WHITE);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        return scroll;
    }

    // A row for buttons, lined up on the left.
    private JPanel actions() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        panel.setOpaque(false);
        return panel;
    }

    // A panel that stacks things top to bottom, with padding around it.
    private JPanel vertical(Color background, int padding) {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(background);
        panel.setBorder(BorderFactory.createEmptyBorder(padding, padding, padding, padding));
        return panel;
    }

    // A white card with rounded corners, used for store cards, forms, and summaries.
    private JPanel card(int padding) {
        JPanel panel = new CardPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(padding, padding, padding, padding));
        return panel;
    }

    // Adds a bold label with its input box underneath. setLabelFor links them, so screen
    // readers know which label goes with which box.
    private void addField(JPanel panel, String text, JComponent field) {
        JLabel label = label(text, 13, true, TEXT);
        label.setLabelFor(field);
        panel.add(label);
        panel.add(Box.createVerticalStrut(7));
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        field.setPreferredSize(new Dimension(300, 40));
        panel.add(field);
        panel.add(Box.createVerticalStrut(17));
    }

    // A text box in our standard style.
    private JTextField field() {
        JTextField field = new JTextField();
        styleField(field);
        return field;
    }

    // Gives text boxes and password boxes the same font, colors, and padding.
    private void styleField(JTextField field) {
        field.setFont(font(15, false));
        field.setForeground(TEXT);
        field.setBackground(Color.WHITE);
        field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(LINE),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
    }

    // A rounded button in our style (background color, text color, hand cursor).
    private JButton button(String text, Color background, Color foreground) {
        JButton button = new RoundedButton(text);
        button.setUI(new javax.swing.plaf.basic.BasicButtonUI());
        button.setFont(font(14, true));
        button.setForeground(foreground);
        button.setBackground(background);
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        button.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        return button;
    }

    // A text label with a size, bold or not, and a color.
    private JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(font(size, bold));
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        // A few pixels of space on the right, because without it the last bold letter got cut off.
        label.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 4));
        return label;
    }

    // Java's built-in sans-serif font, so it looks the same on Windows and Mac.
    private Font font(int size, boolean bold) {
        return new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size);
    }

    // Swaps in a new screen.
    //
    // This used to crash when a dropdown (the tip or the menu sort) changed the screen:
    // the dropdown's list pops up as a layer inside this window, and taking the old
    // screen out made that list close itself halfway through the swap, which shifted
    // the window's layers and threw IndexOutOfBoundsException. Now I close any open
    // pop-up list first, so the swap only has one thing to remove. The flag also skips
    // a second swap if Swing calls back into us while the first one is still going.
    private void replaceContent(JPanel root) {
        if (replacing) {
            return;
        }
        replacing = true;
        try {
            java.awt.Component focused = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
            if (focused instanceof JComboBox<?> box) {
                box.setPopupVisible(false);
            }
            javax.swing.MenuSelectionManager.defaultManager().clearSelectedPath();
            setContentPane(root);
            revalidate();
            repaint();
        } finally {
            replacing = false;
        }
    }

    // Only for the screenshot tool (UiPreview): draws a page to a PNG without opening a
    // window. We used it to check layouts and make the screenshots in docs/.
    void writePreview(java.nio.file.Path file, String section) throws IOException {
        if (system.getCurrentUser() == null) {
            showLogin();
        } else {
            showDashboard(section);
        }
        java.awt.Container content = getContentPane();
        content.setSize(1080, 692);
        layoutPreview(content);
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(2160, 1384,
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D graphics = image.createGraphics();
        graphics.scale(2, 2);
        content.printAll(graphics);
        graphics.dispose();
        javax.imageio.ImageIO.write(image, "png", file.toFile());
    }

    // Lays out every panel inside the page so the screenshot isn't blank. A window that's
    // never shown doesn't do this on its own.
    private void layoutPreview(java.awt.Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof java.awt.Container nested) {
                layoutPreview(nested);
            }
        }
    }

    private static final class CardPanel extends JPanel {
        private static final long serialVersionUID = 1L;

        // Not opaque, so the page color shows behind the rounded corners.
        private CardPanel() {
            setOpaque(false);
        }

        // Paints the white rounded rectangle and its light border, then the card's contents on top.
        @Override
        protected void paintComponent(java.awt.Graphics graphics) {
            java.awt.Graphics2D copy = (java.awt.Graphics2D) graphics.create();
            copy.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setColor(getBackground());
            copy.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
            copy.setColor(LINE);
            copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
            copy.dispose();
            super.paintComponent(graphics);
        }
    }

    private static final class RoundedButton extends JButton {
        private static final long serialVersionUID = 1L;

        // Our own button class, so buttons look the same on Windows and Mac instead of each system's style.
        private RoundedButton(String text) {
            super(text);
            setRolloverEnabled(true);
        }

        // Draws the button ourselves: a lighter color on hover, gray when disabled, an orange
        // outline when it has keyboard focus, and the text centered.
        @Override
        protected void paintComponent(java.awt.Graphics graphics) {
            java.awt.Graphics2D copy = (java.awt.Graphics2D) graphics.create();
            copy.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            Color background = !isEnabled() ? new Color(231, 233, 228) : getBackground();
            if (isEnabled() && (getModel().isRollover() || getModel().isPressed())) {
                background = background.equals(Color.WHITE) ? BACKGROUND : background.brighter();
            }
            copy.setColor(background);
            copy.fillRoundRect(0, 0, getWidth(), getHeight(), 12, 12);
            if (hasFocus()) {
                copy.setColor(ORANGE);
                copy.setStroke(new java.awt.BasicStroke(2));
                copy.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 12, 12);
            }
            copy.setFont(getFont());
            copy.setColor(isEnabled() ? getForeground() : MUTED);
            java.awt.FontMetrics metrics = copy.getFontMetrics();
            int x = (getWidth() - metrics.stringWidth(getText())) / 2;
            int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
            copy.drawString(getText(), x, y);
            copy.dispose();
        }
    }
}
