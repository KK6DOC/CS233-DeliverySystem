import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;
import java.util.Queue;

/**
 * The controller that both the desktop and terminal interfaces call. It owns
 * every user, store menu, and order, checks the logged-in user's role before
 * each action, and asks {@link FileManager} to save each change before the
 * in-memory state is updated.
 *
 * <p>The order flow works like a food delivery platform: a customer orders from
 * one store, the store confirms and prepares the food, a driver is dispatched,
 * the driver picks up the food once the store marks it ready, and the customer
 * rates the driver and the store after delivery.
 *
 * <p>Data structures:
 * <ul>
 *   <li>{@link LinkedHashMap} for users, store menus, and orders, giving
 *       constant-time lookups by username or order number while keeping
 *       insertion order for display;</li>
 *   <li>a FIFO {@link Queue} ({@link ArrayDeque}) of confirmed orders waiting
 *       for a driver, so the order that has waited longest is served first;</li>
 *   <li>a {@link PriorityQueue} of available drivers, so the highest-rated
 *       driver (then the one free the longest) is always at the head and can be
 *       taken in O(log n) time.</li>
 * </ul>
 */
public class DeliverySystem implements AutoCloseable {
    private final FileManager files;
    private final LinkedHashMap<String, User> users;
    private LinkedHashMap<String, Menu> menus;
    private final LinkedHashMap<Integer, Order> allOrders;
    private final Queue<Integer> dispatchQueue = new ArrayDeque<>();
    private final PriorityQueue<Driver> readyDrivers = new PriorityQueue<>();
    private User currentUser;
    private int nextOrderNum = 1;
    private long driverClock;

    // Loads the saved system and restores waiting orders and busy drivers.
    public DeliverySystem(Path directory, Path startingMenu) throws IOException {
        files = new FileManager(directory, startingMenu);
        try {
            users = files.loadUsers();
            menus = files.loadMenus(users);
            allOrders = files.loadOrders(users);
            for (User user : users.values()) {
                if (user instanceof Driver driver) {
                    driver.setAvailability(true);
                }
            }
            for (Order order : allOrders.values()) {
                if (order.getOrderId() == Integer.MAX_VALUE) {
                    throw new IOException("No more order numbers are available.");
                }
                nextOrderNum = Math.max(nextOrderNum, order.getOrderId() + 1);
                if (order.getStatus() == Order.Status.PLACED && isConfirmed(order)) {
                    dispatchQueue.offer(order.getOrderId());
                } else if (order.getStatus() == Order.Status.ACCEPTED || order.getStatus() == Order.Status.IN_PROGRESS) {
                    Driver driver = (Driver) users.get(order.getDriver());
                    if (!driver.getAvailability()) {
                        throw new IOException("A driver has more than one active order in the saved data.");
                    }
                    driver.setAvailability(false);
                }
            }
            for (User user : users.values()) {
                if (user instanceof Driver driver && driver.getAvailability()) {
                    markFree(driver);
                }
            }
            dispatch();
        } catch (IOException | RuntimeException ex) {
            files.close();
            throw ex;
        }
    }

    // Creates the correct subclass for the three roles that need no store details.
    static User createUser(String role, String username, String hash, String email) {
        return switch (role) {
            case "Admin" -> new Admin(username, hash, email);
            case "Customer" -> new Customer(username, hash, email);
            case "Driver" -> new Driver(username, hash, email);
            default -> throw new IllegalArgumentException("Choose Admin, Customer, Driver, or Store.");
        };
    }

    // ----- Accounts -------------------------------------------------------

    // Logs in one user and chooses their role from the saved account.
    public User login(String username, String password) throws IOException {
        if (currentUser != null) {
            throw new IllegalArgumentException("Log out before changing accounts.");
        }
        User user = users.get(User.normalizeUsername(username));
        if (user == null || !user.login(password)) {
            throw new IllegalArgumentException("Username or password is incorrect.");
        }
        currentUser = user;
        files.setActor(user);
        files.log("LOGIN", "Signed in to the " + user.getRole() + " dashboard.");
        return currentUser;
    }

    // Ends the current login session.
    public void logout() throws IOException {
        if (currentUser != null) {
            files.log("LOGOUT", "Signed out.");
        }
        currentUser = null;
        files.setActor(null);
    }

    // Returns the logged-in user for the dashboard.
    public User getCurrentUser() {
        return currentUser;
    }

    // Allows customer sign-up, while only admins can create admin and driver accounts.
    public void register(String role, String username, String password, String email) throws IOException {
        if (role.equals("Store")) {
            throw new IllegalArgumentException("Stores sign up with a store name. Use the store sign-up option.");
        }
        if (currentUser != null || !role.equals("Customer")) {
            requireRole(Admin.class);
        }
        String key = newUsername(username);
        User user = createUser(role, key, PasswordUtil.hash(password), email);
        files.log("REQUEST", "register: create " + role + " account " + key + ".");
        saveNewUser(user);
        if (user instanceof Driver driver) {
            markFree(driver);
            dispatch();
        }
    }

    // Signs up a restaurant. Public sign-ups wait for an admin's approval; admin-created stores start approved.
    public void registerStore(String username, String password, String email, String storeName, String cuisine,
            float deliveryFee) throws IOException {
        boolean admin = currentUser instanceof Admin;
        if (currentUser != null && !admin) {
            throw new IllegalArgumentException("Your account cannot use that option.");
        }
        String key = newUsername(username);
        Store store = new Store(key, PasswordUtil.hash(password), email, storeName, cuisine, deliveryFee, true, admin);
        files.log("REQUEST", "registerStore: create store " + key + " (" + store.getStoreName() + ")"
                + (admin ? "." : ", waiting for admin approval."));
        LinkedHashMap<String, Menu> proposedMenus = new LinkedHashMap<>(menus);
        proposedMenus.put(key, new Menu());
        saveNewUser(store);
        files.saveMenus(proposedMenus);
        menus = proposedMenus;
    }

    // Checks that a username is valid and not taken.
    private String newUsername(String username) {
        String key = User.normalizeUsername(username);
        if (users.containsKey(key)) {
            throw new IllegalArgumentException("That username is already taken.");
        }
        return key;
    }

    // Saves a new account to its role's file, then adds it to memory.
    private void saveNewUser(User user) throws IOException {
        LinkedHashMap<String, User> proposed = new LinkedHashMap<>(users);
        proposed.put(user.getUsername(), user);
        files.saveUsers(proposed.values(), user.getRole());
        users.put(user.getUsername(), user);
    }

    // Updates the current user's email and optionally their password.
    public void changeInfo(String email, String newPassword) throws IOException {
        requireLogin();
        String hash = newPassword.isEmpty() ? currentUser.getPasswordHash() : PasswordUtil.hash(newPassword);
        User replacement;
        if (currentUser instanceof Store store) {
            replacement = store.withDetails(hash, email, store.getStoreName(), store.getCuisine(), store.getDeliveryFee());
        } else {
            replacement = createUser(currentUser.getRole(), currentUser.getUsername(), hash, email);
        }
        if (replacement instanceof Driver next && currentUser instanceof Driver old) {
            next.restoreRatings(old.getRatings());
            next.setAvailability(old.getAvailability());
            next.setFreeSince(old.getFreeSince());
        }
        files.log("REQUEST", "changeInfo: update profile" + (newPassword.isEmpty() ? "." : " and password."));
        replaceCurrentUser(replacement);
    }

    // Saves a replacement for the logged-in account and keeps the driver pool in step.
    private void replaceCurrentUser(User replacement) throws IOException {
        LinkedHashMap<String, User> proposed = new LinkedHashMap<>(users);
        proposed.put(replacement.getUsername(), replacement);
        files.saveUsers(proposed.values(), replacement.getRole());
        if (currentUser instanceof Driver driver) {
            readyDrivers.remove(driver);
        }
        currentUser = replacement;
        users.put(replacement.getUsername(), replacement);
        if (replacement instanceof Driver driver && driver.getAvailability()) {
            readyDrivers.offer(driver);
        }
    }

    // ----- Stores ---------------------------------------------------------

    // Lists stores: customers see approved stores, admins see every store, and a store sees itself.
    public ArrayList<Store> getStores() {
        requireLogin();
        ArrayList<Store> result = new ArrayList<>();
        for (User user : users.values()) {
            if (user instanceof Store store && (currentUser instanceof Admin || store.isActive()
                    || store.getUsername().equals(currentUser.getUsername()))) {
                result.add(copy(store));
            }
        }
        result.sort((first, second) -> first.getStoreName().compareToIgnoreCase(second.getStoreName()));
        return result;
    }

    // Returns one store's public details.
    public Store getStore(String username) {
        return copy(visibleStore(username));
    }

    // Finds approved stores whose name or cuisine matches, or that sell a matching food.
    public ArrayList<Store> searchStores(String keyword) {
        requireLogin();
        String needle = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        ArrayList<Store> matches = new ArrayList<>();
        for (Store store : getStores()) {
            boolean details = store.getStoreName().toLowerCase(Locale.ROOT).contains(needle)
                    || store.getCuisine().toLowerCase(Locale.ROOT).contains(needle);
            if (details || !menus.get(store.getUsername()).search(needle).isEmpty()) {
                matches.add(store);
            }
        }
        return matches;
    }

    // The store owner opens or closes the store for new orders.
    public void setStoreOpen(boolean open) throws IOException {
        Store store = requireRole(Store.class);
        files.log("REQUEST", "setStoreOpen: " + (open ? "open" : "closed") + ".");
        Store replacement = store.withDetails(store.getPasswordHash(), store.getEmail(), store.getStoreName(),
                store.getCuisine(), store.getDeliveryFee());
        replacement.setOpen(open);
        replaceCurrentUser(replacement);
    }

    // The store owner changes the store's name, cuisine, and delivery fee.
    public void updateStoreDetails(String storeName, String cuisine, float deliveryFee) throws IOException {
        Store store = requireRole(Store.class);
        Store replacement = store.withDetails(store.getPasswordHash(), store.getEmail(), storeName, cuisine, deliveryFee);
        files.log("REQUEST", "updateStoreDetails: " + replacement.getStoreName() + ", delivery fee $"
                + NumberUtil.formatMoney(replacement.getDeliveryFee()) + ".");
        replaceCurrentUser(replacement);
    }

    // An admin approves, reinstates, or suspends a store. Admins cannot change a store's menu.
    public void setStoreActive(String username, boolean active) throws IOException {
        requireRole(Admin.class);
        if (!(users.get(User.normalizeUsername(username)) instanceof Store store)) {
            throw new IllegalArgumentException("That store does not exist.");
        }
        files.log("REQUEST", "setStoreActive: " + (active ? "approve " : "suspend ") + store.getUsername() + ".");
        Store replacement = copy(store);
        replacement.setActive(active);
        LinkedHashMap<String, User> proposed = new LinkedHashMap<>(users);
        proposed.put(store.getUsername(), replacement);
        files.saveUsers(proposed.values(), "Store");
        users.put(store.getUsername(), replacement);
    }

    // Copies a store so a screen cannot change the real one.
    private Store copy(Store store) {
        return store.withDetails(store.getPasswordHash(), store.getEmail(), store.getStoreName(),
                store.getCuisine(), store.getDeliveryFee());
    }

    // Finds a store the current user is allowed to see.
    private Store visibleStore(String username) {
        requireLogin();
        User user = username == null ? null : users.get(username.trim().toLowerCase(Locale.ROOT));
        if (!(user instanceof Store store) || !(store.isActive() || currentUser instanceof Admin
                || store.getUsername().equals(currentUser.getUsername()))) {
            throw new IllegalArgumentException("That store is not available.");
        }
        return store;
    }

    // ----- Menus ----------------------------------------------------------

    // Returns a store's menu in alphabetical order.
    public ArrayList<MenuItem> getMenuItems(String store) {
        return menus.get(visibleStore(store).getUsername()).getItems();
    }

    // Returns the logged-in store's own menu.
    public ArrayList<MenuItem> getMyMenu() {
        return menus.get(requireRole(Store.class).getUsername()).getItems();
    }

    // Finds a store's menu items whose names contain the keyword.
    public ArrayList<MenuItem> searchMenu(String store, String keyword) {
        return menus.get(visibleStore(store).getUsername()).search(keyword);
    }

    // Returns a store's menu sorted from the cheapest item to the most expensive.
    public ArrayList<MenuItem> getMenuItemsByPrice(String store) {
        return menus.get(visibleStore(store).getUsername()).getItemsByPrice();
    }

    // The store adds a new item to its own menu.
    public void addMenuItem(String name, float price, String description) throws IOException {
        Menu proposed = copyMyMenu();
        proposed.addMenuItem(new MenuItem(name, price, description, true));
        files.log("REQUEST", "addMenuItem: " + name + ", $" + NumberUtil.formatMoney(price) + ".");
        saveMyMenu(proposed);
    }

    // The store changes an item's price and description; old orders keep their prices.
    public void updateMenuItem(String name, float price, String description) throws IOException {
        Menu proposed = copyMyMenu();
        MenuItem existing = proposed.getItem(name);
        proposed.updateMenu(new MenuItem(existing.getName(), price, description, existing.isAvailable()));
        files.log("REQUEST", "updateMenuItem: " + existing.getName() + ", $" + NumberUtil.formatMoney(price) + ".");
        saveMyMenu(proposed);
    }

    // The store changes only an item's price.
    public void updateMenu(String name, float price) throws IOException {
        requireRole(Store.class);
        MenuItem existing = menus.get(currentUser.getUsername()).getItem(name);
        updateMenuItem(name, price, existing.getDescription());
    }

    // The store marks an item sold out or available again.
    public void setItemAvailable(String name, boolean available) throws IOException {
        Menu proposed = copyMyMenu();
        proposed.updateMenu(proposed.getItem(name).withAvailability(available));
        files.log("REQUEST", "setItemAvailable: " + name.trim() + (available ? " is available." : " is sold out."));
        saveMyMenu(proposed);
    }

    // The store removes an item from future orders.
    public void removeMenuItem(String name) throws IOException {
        Menu proposed = copyMyMenu();
        proposed.removeMenuItem(name);
        files.log("REQUEST", "removeMenuItem: " + name + ".");
        saveMyMenu(proposed);
    }

    // Makes a working copy of the logged-in store's menu before a change.
    private Menu copyMyMenu() {
        Store store = requireRole(Store.class);
        Menu copy = new Menu();
        for (MenuItem item : menus.get(store.getUsername()).getItems()) {
            copy.addMenuItem(item);
        }
        return copy;
    }

    // Saves every menu with the store's change, then uses the new menu.
    private void saveMyMenu(Menu menu) throws IOException {
        LinkedHashMap<String, Menu> proposed = new LinkedHashMap<>(menus);
        proposed.put(currentUser.getUsername(), menu);
        files.saveMenus(proposed);
        menus = proposed;
    }

    // ----- Ordering -------------------------------------------------------

    // Places an order from one store with no tip.
    public Order placeOrder(String store, List<String> foodNames) throws IOException {
        return placeOrder(store, foodNames, 0.0f);
    }

    // Saves a new order. It waits for the store to confirm it before a driver is dispatched.
    public Order placeOrder(String storeName, List<String> foodNames, float tip) throws IOException {
        requireRole(Customer.class);
        Store store = visibleStore(storeName);
        if (!store.isAcceptingOrders()) {
            throw new IllegalArgumentException(store.getStoreName() + " is closed right now.");
        }
        if (foodNames == null || foodNames.isEmpty() || foodNames.size() > 100) {
            throw new IllegalArgumentException("Choose 1 to 100 items for the order.");
        }
        if (nextOrderNum == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("No more order numbers are available.");
        }
        Menu menu = menus.get(store.getUsername());
        ArrayList<MenuItem> items = new ArrayList<>();
        for (String name : foodNames) {
            MenuItem item = menu.getItem(name);
            if (!item.isAvailable()) {
                throw new IllegalArgumentException(item.getName() + " is sold out.");
            }
            items.add(new MenuItem(item.getName(), item.getPrice()));
        }
        Order order = new Order(nextOrderNum, currentUser.getUsername(), store.getUsername(), items,
                store.getDeliveryFee(), tip);
        files.log("REQUEST", "placeOrder: " + store.getUsername() + ", items=" + foodNames + ", total $"
                + NumberUtil.formatMoney(order.calculateTotalCost()) + ".");
        files.appendOrder(order, new ArrayDeque<>());
        nextOrderNum++;
        allOrders.put(order.getOrderId(), order);
        return order.copy();
    }

    // Places a new order with the same store, items, and tip as one of the customer's earlier orders.
    // Current menu prices and the store's current delivery fee are used.
    public Order reorder(int id) throws IOException {
        requireRole(Customer.class);
        Order previous = ownedOrder(id);
        Menu menu = menus.get(previous.getStore());
        ArrayList<String> names = new ArrayList<>();
        for (MenuItem item : previous.getItems()) {
            if (menu == null || !menu.contains(item.getName())) {
                throw new IllegalArgumentException(item.getName() + " is no longer on the menu.");
            }
            names.add(item.getName());
        }
        files.log("REQUEST", "reorder: copy items from order #" + id + ".");
        return placeOrder(previous.getStore(), names, previous.getTip());
    }

    // Cancels a customer's order before the store starts preparing it.
    public void cancelOrder(int id) throws IOException {
        requireRole(Customer.class);
        Order order = ownedOrder(id).copy();
        order.cancel();
        files.log("REQUEST", "cancelOrder: #" + id + ".");
        saveOrder(order);
        dispatchQueue.remove(id);
        freeDriverOf(order);
    }

    // ----- Store kitchen --------------------------------------------------

    // The store confirms an order and starts cooking; the order joins the driver queue.
    public void confirmOrder(int id) throws IOException {
        requireRole(Store.class);
        Order order = ownedOrder(id).copy();
        order.confirmByStore();
        files.log("REQUEST", "confirmOrder: #" + id + " is being prepared.");
        saveOrder(order);
        dispatchQueue.offer(id);
        dispatch();
    }

    // The store marks the food ready for the driver to pick up.
    public void markOrderReady(int id) throws IOException {
        requireRole(Store.class);
        Order order = ownedOrder(id).copy();
        order.markReady();
        files.log("REQUEST", "markOrderReady: #" + id + " is ready for pickup.");
        saveOrder(order);
    }

    // The store turns down a new order, which cancels it.
    public void rejectOrder(int id) throws IOException {
        requireRole(Store.class);
        Order order = ownedOrder(id).copy();
        order.reject();
        files.log("REQUEST", "rejectOrder: #" + id + ".");
        saveOrder(order);
        dispatchQueue.remove(id);
        freeDriverOf(order);
    }

    // ----- Dispatch -------------------------------------------------------

    // Assigns confirmed orders to free drivers until one of the two runs out.
    // The oldest confirmed order goes to the highest-rated free driver; equal
    // ratings go to the driver who has been waiting the longest.
    private void dispatch() throws IOException {
        while (!dispatchQueue.isEmpty() && !readyDrivers.isEmpty()) {
            Order order = allOrders.get(dispatchQueue.peek()).copy();
            Driver driver = readyDrivers.peek();
            order.assignDriver(driver.getUsername());
            files.log("ASSIGN", "Assigning oldest confirmed order #" + order.getOrderId() + " to "
                    + driver.getUsername() + " (average " + String.format(Locale.ROOT, "%.2f", driver.getAverageRating()) + ").");
            files.appendOrder(order, new ArrayDeque<>());
            allOrders.put(order.getOrderId(), order);
            dispatchQueue.remove();
            readyDrivers.remove();
            driver.setAvailability(false);
            files.saveUsers(users.values(), "Driver");
        }
    }

    // Puts a driver back in the pool, remembering when they became free.
    private void markFree(Driver driver) {
        driver.setAvailability(true);
        driver.setFreeSince(++driverClock);
        readyDrivers.offer(driver);
    }

    // Frees the driver of a cancelled or rejected order, if one was assigned.
    private void freeDriverOf(Order order) throws IOException {
        if (!order.getDriver().isEmpty() && users.get(order.getDriver()) instanceof Driver driver
                && !driver.getAvailability()) {
            markFree(driver);
            files.saveUsers(users.values(), "Driver");
            dispatch();
        }
    }

    // Returns true once the store has confirmed the order.
    private static boolean isConfirmed(Order order) {
        return order.getKitchen() == Order.Kitchen.PREPARING || order.getKitchen() == Order.Kitchen.READY;
    }

    // Returns a confirmed order's place in the driver line (1 = next), or 0 if it is not waiting.
    public int getQueuePosition(int id) {
        requireLogin();
        Order order = allOrders.get(id);
        boolean allowed = order != null && (currentUser instanceof Admin
                || order.getCustomer().equals(currentUser.getUsername())
                || order.getStore().equals(currentUser.getUsername()));
        if (!allowed) {
            throw new IllegalArgumentException("That order does not belong to your account.");
        }
        int position = 1;
        for (int waiting : dispatchQueue) {
            if (waiting == id) {
                return position;
            }
            position++;
        }
        return 0;
    }

    // Returns how many confirmed orders are waiting for a driver.
    public int getWaitingCount() {
        requireRole(Admin.class);
        return dispatchQueue.size();
    }

    // ----- Driver ---------------------------------------------------------

    // Lets the assigned driver pick up food the store has marked ready.
    public void startDelivery(int id) throws IOException {
        requireRole(Driver.class);
        Order order = ownedOrder(id).copy();
        order.startDelivery();
        files.log("REQUEST", "startDelivery: picked up #" + id + ".");
        saveOrder(order);
    }

    // Finishes a delivery and returns the driver to the pool for the next order.
    public void completeDelivery(int id) throws IOException {
        requireRole(Driver.class);
        Order order = ownedOrder(id).copy();
        order.completeDelivery();
        files.log("REQUEST", "completeDelivery: #" + id + ".");
        saveOrder(order);
        markFree((Driver) currentUser);
        files.saveUsers(users.values(), "Driver");
        dispatch();
    }

    // Counts the deliveries the logged-in driver has completed.
    public int getCompletedDeliveries() {
        return myDeliveredOrders().size();
    }

    // Adds up the tips from the logged-in driver's completed deliveries.
    public float getTipsEarned() {
        float[] tips = new float[myDeliveredOrders().size()];
        int i = 0;
        for (Order order : myDeliveredOrders()) {
            tips[i++] = order.getTip();
        }
        return NumberUtil.sumMoney(tips);
    }

    // Returns the logged-in driver's delivered orders.
    private ArrayList<Order> myDeliveredOrders() {
        requireRole(Driver.class);
        ArrayList<Order> result = new ArrayList<>();
        for (Order order : allOrders.values()) {
            if (order.getStatus() == Order.Status.DELIVERED && order.getDriver().equals(currentUser.getUsername())) {
                result.add(order);
            }
        }
        return result;
    }

    // ----- Ratings --------------------------------------------------------

    // Saves one driver rating from the customer who placed a delivered order.
    public void rateDriver(int id, float rating) throws IOException {
        requireRole(Customer.class);
        Order order = ownedOrder(id).copy();
        order.rate(rating);
        Driver driver = (Driver) users.get(order.getDriver());
        Deque<Float> ratings = driver.previewRating(rating);
        files.log("REQUEST", "rateDriver: order #" + id + ", " + rating + "/5.");
        files.appendOrder(order, ratings);
        allOrders.put(id, order);
        readyDrivers.remove(driver);
        driver.restoreRatings(ratings);
        if (driver.getAvailability()) {
            readyDrivers.offer(driver);
        }
        files.saveUsers(users.values(), "Driver");
    }

    // Saves one store rating and an optional review from the customer who placed a delivered order.
    public void rateStore(int id, float rating, String review) throws IOException {
        requireRole(Customer.class);
        Order order = ownedOrder(id).copy();
        order.rateStore(rating, review);
        files.log("REQUEST", "rateStore: order #" + id + ", " + rating + "/5"
                + (order.getReview().isEmpty() ? "." : " with a review."));
        saveOrder(order);
        ((Store) users.get(order.getStore())).addRating(rating);
    }

    // ----- Order lists and reports ----------------------------------------

    // Returns the orders that the current customer, driver, or store is allowed to see.
    public ArrayList<Order> getMyOrders() {
        requireLogin();
        ArrayList<Order> result = new ArrayList<>();
        for (Order order : allOrders.values()) {
            if (belongsToCurrentUser(order)) {
                result.add(order.copy());
            }
        }
        return result;
    }

    // Returns all orders for the admin dashboard.
    public ArrayList<Order> getAllOrders() {
        requireRole(Admin.class);
        ArrayList<Order> result = new ArrayList<>();
        for (Order order : allOrders.values()) {
            result.add(order.copy());
        }
        return result;
    }

    // Returns driver copies so a screen cannot change the assignment pool.
    public ArrayList<Driver> getDrivers() {
        requireRole(Admin.class);
        ArrayList<Driver> result = new ArrayList<>();
        for (User user : users.values()) {
            if (user instanceof Driver driver) {
                Driver copy = new Driver(driver.getUsername(), driver.getPasswordHash(), driver.getEmail());
                copy.restoreRatings(driver.getRatings());
                copy.setAvailability(driver.getAvailability());
                copy.setFreeSince(driver.getFreeSince());
                result.add(copy);
            }
        }
        result.sort(null);
        return result;
    }

    // Builds the admin's platform-wide sales and delivery summary.
    public SalesReport getSalesReport() throws IOException {
        requireRole(Admin.class);
        files.log("REQUEST", "getSalesReport: summarize " + allOrders.size() + " orders.");
        return new SalesReport(new ArrayList<>(allOrders.values()));
    }

    // Builds the logged-in store's own sales and review summary.
    public SalesReport getStoreReport() throws IOException {
        requireRole(Store.class);
        files.log("REQUEST", "getStoreReport: summarize this store's orders.");
        return new SalesReport(getMyOrders());
    }

    // Gives each dashboard its own real backend and file activity.
    public ArrayList<ActivityEntry> getActivity() throws IOException {
        requireLogin();
        return files.loadActivity(currentUser);
    }

    // ----- Shared checks --------------------------------------------------

    // Saves an order change to the log, then uses it in memory.
    private void saveOrder(Order order) throws IOException {
        files.appendOrder(order, new ArrayDeque<>());
        allOrders.put(order.getOrderId(), order);
    }

    // Returns true when the order is the current customer's, driver's, or store's.
    private boolean belongsToCurrentUser(Order order) {
        String me = currentUser.getUsername();
        return (currentUser instanceof Customer && order.getCustomer().equals(me))
                || (currentUser instanceof Driver && order.getDriver().equals(me))
                || (currentUser instanceof Store && order.getStore().equals(me));
    }

    // Finds an order and checks that it belongs to the current user.
    private Order ownedOrder(int id) {
        Order order = allOrders.get(id);
        if (order == null || !belongsToCurrentUser(order)) {
            throw new IllegalArgumentException("That order does not belong to your account.");
        }
        return order;
    }

    // Stops dashboard actions when nobody is logged in.
    private void requireLogin() {
        if (currentUser == null) {
            throw new IllegalArgumentException("Log in first.");
        }
    }

    // Checks the role in the system as well as in the interface, and returns the user as that role.
    private <T extends User> T requireRole(Class<T> role) {
        requireLogin();
        if (!role.isInstance(currentUser)) {
            throw new IllegalArgumentException("Your account cannot use that option.");
        }
        return role.cast(currentUser);
    }

    // Releases the data folder when the program exits.
    @Override
    public void close() throws IOException {
        files.close();
    }
}
