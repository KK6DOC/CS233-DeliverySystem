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
 * The main brain of the app. Both the desktop window and the terminal version call
 * this class, so the rules only exist in one place.
 *
 * <p>It holds every user, every store's menu, and every order. Before each action it
 * checks who is logged in and whether their role is allowed to do it. I don't trust
 * the screens to hide buttons, because the terminal could still send a request.
 *
 * <p>The pattern I used for every change: make a copy, change the copy, have
 * {@link FileManager} save it, and only then put it in memory. If the save fails,
 * memory still matches what's on disk.
 *
 * <p>How an order moves (like DoorDash or Uber Eats): the customer orders from one
 * store, the store confirms and cooks, the next free driver gets assigned, the store
 * marks the food ready, the driver picks it up and delivers it, and the customer
 * rates the driver and the store.
 *
 * <p>Data structures:
 * <ul>
 *   <li>{@link LinkedHashMap} for users, menus, and orders. You can look things up by
 *       username or order number right away, and it remembers the order things were added.</li>
 *   <li>A FIFO {@link Queue} ({@link ArrayDeque}) of confirmed orders waiting for a
 *       driver. First in, first out, so the order that's waited longest goes first.</li>
 *   <li>A {@link PriorityQueue} of free drivers. The best driver (highest rating,
 *       then longest wait) is always on top, and taking them is O(log n).</li>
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

    // Starts the system from the files in "directory" (the root Menu.txt is used to set
    // up the first store on a brand new folder). After loading, it rebuilds the state that
    // isn't saved directly:
    //   - confirmed orders with no driver go back in the dispatch queue
    //   - drivers who are in the middle of an order are marked busy
    //   - every other driver goes back into the free-driver pool
    // Then it runs dispatch once in case orders and drivers are both waiting. If anything
    // is wrong with the files, it releases the folder lock and passes the error on.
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

    // Turns a role name into the right kind of object (Admin, Customer, or Driver).
    // Stores aren't made here because they need extra details like a name and fee.
    static User createUser(String role, String username, String hash, String email) {
        return switch (role) {
            case "Admin" -> new Admin(username, hash, email);
            case "Customer" -> new Customer(username, hash, email);
            case "Driver" -> new Driver(username, hash, email);
            default -> throw new IllegalArgumentException("Choose Admin, Customer, Driver, or Store.");
        };
    }

    // ----- Accounts -------------------------------------------------------

    // Signs someone in and returns their account, so the screen knows which dashboard to show.
    // Wrong usernames and wrong passwords get the same message on purpose, so nobody can
    // use it to find out which usernames exist.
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

    // Signs out whoever is logged in (it's fine to call even if nobody is).
    public void logout() throws IOException {
        if (currentUser != null) {
            files.log("LOGOUT", "Signed out.");
        }
        currentUser = null;
        files.setActor(null);
    }

    // Whoever is logged in right now, or null on the sign-in screen.
    public User getCurrentUser() {
        return currentUser;
    }

    // Creates a Customer, Driver, or Admin account and saves it.
    // Anyone can sign up as a Customer. Only a logged-in admin can make drivers or admins.
    // A new driver joins the free pool right away and might get a waiting order.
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

    // Creates a store account with an empty menu.
    // If the store signs itself up, it starts unapproved and customers can't see it yet.
    // If an admin adds it, it's approved right away.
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

    // Cleans up a new username and makes sure nobody else already has it.
    private String newUsername(String username) {
        String key = User.normalizeUsername(username);
        if (users.containsKey(key)) {
            throw new IllegalArgumentException("That username is already taken.");
        }
        return key;
    }

    // Saves the new account to its role's file first, and only adds it to memory if that worked.
    private void saveNewUser(User user) throws IOException {
        LinkedHashMap<String, User> proposed = new LinkedHashMap<>(users);
        proposed.put(user.getUsername(), user);
        files.saveUsers(proposed.values(), user.getRole());
        users.put(user.getUsername(), user);
    }

    // Lets the logged-in user change their email, and their password too unless newPassword is "".
    // Instead of editing the account in place, it builds a replacement and copies over
    // the parts that should stay (a store's details, a driver's ratings and free time).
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

    // Saves the replacement account and swaps it in. For a driver it also swaps them in the
    // free-driver pool, so the pool never keeps an old copy around.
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

    // Lists the stores this user is allowed to see, A to Z by name.
    // Customers only see approved stores, admins see all of them, and a store also sees itself.
    // They're copies, so a screen can't change the real ones.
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

    // Gets one store's details (name, cuisine, fee, rating, open). Throws if this user can't see it.
    public Store getStore(String username) {
        return copy(visibleStore(username));
    }

    // Store search on the customer page. A store matches if the keyword is in its name, its
    // cuisine, or the name of any food on its menu. So "roll" finds the sushi place.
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

    // For store owners: opens or closes their store. A closed store can't get new orders,
    // but orders already in progress keep going.
    public void setStoreOpen(boolean open) throws IOException {
        Store store = requireRole(Store.class);
        files.log("REQUEST", "setStoreOpen: " + (open ? "open" : "closed") + ".");
        Store replacement = store.withDetails(store.getPasswordHash(), store.getEmail(), store.getStoreName(),
                store.getCuisine(), store.getDeliveryFee());
        replacement.setOpen(open);
        replaceCurrentUser(replacement);
    }

    // For store owners: changes the store name, cuisine, and delivery fee.
    // Old orders keep the fee they were placed with.
    public void updateStoreDetails(String storeName, String cuisine, float deliveryFee) throws IOException {
        Store store = requireRole(Store.class);
        Store replacement = store.withDetails(store.getPasswordHash(), store.getEmail(), storeName, cuisine, deliveryFee);
        files.log("REQUEST", "updateStoreDetails: " + replacement.getStoreName() + ", delivery fee $"
                + NumberUtil.formatMoney(replacement.getDeliveryFee()) + ".");
        replaceCurrentUser(replacement);
    }

    // For admins: approves or reinstates a store (active = true) or suspends it (false).
    // This is the only store setting an admin can change. The menu belongs to the store.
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

    // Makes an exact copy of a store to hand to a screen.
    private Store copy(Store store) {
        return store.withDetails(store.getPasswordHash(), store.getEmail(), store.getStoreName(),
                store.getCuisine(), store.getDeliveryFee());
    }

    // Looks up a store by username and makes sure this user is allowed to see it
    // (it's approved, or they're an admin, or it's their own store). Otherwise it throws.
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

    // A store's menu, A to Z.
    public ArrayList<MenuItem> getMenuItems(String store) {
        return menus.get(visibleStore(store).getUsername()).getItems();
    }

    // For store owners: their own menu, A to Z.
    public ArrayList<MenuItem> getMyMenu() {
        return menus.get(requireRole(Store.class).getUsername()).getItems();
    }

    // Searches one store's menu for food names containing the keyword.
    public ArrayList<MenuItem> searchMenu(String store, String keyword) {
        return menus.get(visibleStore(store).getUsername()).search(keyword);
    }

    // A store's menu, cheapest first (for the "Sort by price" option).
    public ArrayList<MenuItem> getMenuItemsByPrice(String store) {
        return menus.get(visibleStore(store).getUsername()).getItemsByPrice();
    }

    // For store owners: adds a new food to their menu. Throws if the name is already used
    // or the price isn't valid.
    public void addMenuItem(String name, float price, String description) throws IOException {
        Menu proposed = copyMyMenu();
        proposed.addMenuItem(new MenuItem(name, price, description, true));
        files.log("REQUEST", "addMenuItem: " + name + ", $" + NumberUtil.formatMoney(price) + ".");
        saveMyMenu(proposed);
    }

    // For store owners: changes a food's price and description. Orders that already have
    // the item keep the old price, because they hold their own copies.
    public void updateMenuItem(String name, float price, String description) throws IOException {
        Menu proposed = copyMyMenu();
        MenuItem existing = proposed.getItem(name);
        proposed.updateMenu(new MenuItem(existing.getName(), price, description, existing.isAvailable()));
        files.log("REQUEST", "updateMenuItem: " + existing.getName() + ", $" + NumberUtil.formatMoney(price) + ".");
        saveMyMenu(proposed);
    }

    // For store owners: changes just the price and keeps the description. The terminal uses this.
    public void updateMenu(String name, float price) throws IOException {
        requireRole(Store.class);
        MenuItem existing = menus.get(currentUser.getUsername()).getItem(name);
        updateMenuItem(name, price, existing.getDescription());
    }

    // For store owners: marks a food sold out (available = false) or back in stock.
    // Customers still see sold-out food but can't order it.
    public void setItemAvailable(String name, boolean available) throws IOException {
        Menu proposed = copyMyMenu();
        proposed.updateMenu(proposed.getItem(name).withAvailability(available));
        files.log("REQUEST", "setItemAvailable: " + name.trim() + (available ? " is available." : " is sold out."));
        saveMyMenu(proposed);
    }

    // For store owners: removes a food from the menu. Old orders that had it aren't affected.
    public void removeMenuItem(String name) throws IOException {
        Menu proposed = copyMyMenu();
        proposed.removeMenuItem(name);
        files.log("REQUEST", "removeMenuItem: " + name + ".");
        saveMyMenu(proposed);
    }

    // Copies the logged-in store's menu so a change can be tried on the copy first.
    // It also checks that the user really is a store.
    private Menu copyMyMenu() {
        Store store = requireRole(Store.class);
        Menu copy = new Menu();
        for (MenuItem item : menus.get(store.getUsername()).getItems()) {
            copy.addMenuItem(item);
        }
        return copy;
    }

    // Saves all the menus with this store's changed menu, then swaps the new one in.
    private void saveMyMenu(Menu menu) throws IOException {
        LinkedHashMap<String, Menu> proposed = new LinkedHashMap<>(menus);
        proposed.put(currentUser.getUsername(), menu);
        files.saveMenus(proposed);
        menus = proposed;
    }

    // ----- Ordering -------------------------------------------------------

    // Same as the next method, with no tip.
    public Order placeOrder(String store, List<String> foodNames) throws IOException {
        return placeOrder(store, foodNames, 0.0f);
    }

    // For customers: places an order from one store and returns it.
    //   storeName  the store's username
    //   foodNames  food names, repeated for more than one (["Fries", "Fries"] = 2 fries)
    //   tip        $0 to $100 for the driver
    // It throws if the store is closed, an item is sold out or not on the menu, or there
    // are more than 100 items. It copies each item's current price into the order, so
    // later price changes don't affect it. A driver isn't assigned yet. That happens once
    // the store confirms the order.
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

    // For customers: "Order again." Places a new order with the same store, food, and tip
    // as an old order, but at today's prices and today's delivery fee. Throws if any of
    // that food has since been removed from the menu.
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

    // For customers: cancels their order. Only works before the store confirms it.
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

    // For store owners: accepts a new order and starts cooking.
    // This is the moment the order joins the line for a driver. I wait until here so a
    // driver never gets held up by an order the store might still reject.
    public void confirmOrder(int id) throws IOException {
        requireRole(Store.class);
        Order order = ownedOrder(id).copy();
        order.confirmByStore();
        files.log("REQUEST", "confirmOrder: #" + id + " is being prepared.");
        saveOrder(order);
        dispatchQueue.offer(id);
        dispatch();
    }

    // For store owners: the food is done. Now the assigned driver can pick it up.
    public void markOrderReady(int id) throws IOException {
        requireRole(Store.class);
        Order order = ownedOrder(id).copy();
        order.markReady();
        files.log("REQUEST", "markOrderReady: #" + id + " is ready for pickup.");
        saveOrder(order);
    }

    // For store owners: turns down a new order. It ends up cancelled ("Rejected by store").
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

    // Auto-assigns drivers. This is the part that matches orders with free drivers.
    // While there's at least one confirmed order waiting and at least one free driver:
    //   1. peek at the oldest waiting order (front of the FIFO queue)
    //   2. peek at the best free driver (top of the priority queue: highest rating,
    //      then whoever's been free longest)
    //   3. assign them and save the change
    //   4. only after the save works, take both out of their queues
    // It runs whenever something could make a match possible: a store confirms an order,
    // a driver finishes a delivery, a new driver is added, or the app starts up.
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

    // Puts a driver back in the free pool. driverClock goes up by one each time, so it
    // works like a ticket number. A lower number means they've been waiting longer.
    private void markFree(Driver driver) {
        driver.setAvailability(true);
        driver.setFreeSince(++driverClock);
        readyDrivers.offer(driver);
    }

    // If a cancelled or rejected order already had a driver, that driver goes back into
    // the pool, and dispatch runs in case another order is waiting.
    private void freeDriverOf(Order order) throws IOException {
        if (!order.getDriver().isEmpty() && users.get(order.getDriver()) instanceof Driver driver
                && !driver.getAvailability()) {
            markFree(driver);
            files.saveUsers(users.values(), "Driver");
            dispatch();
        }
    }

    // True once the store has confirmed the order (the kitchen is preparing it or it's ready).
    private static boolean isConfirmed(Order order) {
        return order.getKitchen() == Order.Kitchen.PREPARING || order.getKitchen() == Order.Kitchen.READY;
    }

    // Where an order is in line for a driver: 1 means next up, 0 means it isn't waiting
    // (no driver needed yet, or it already has one). Shown as "#1 in line" on the screen.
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

    // For admins: how many confirmed orders are waiting for a driver.
    public int getWaitingCount() {
        requireRole(Admin.class);
        return dispatchQueue.size();
    }

    // ----- Driver ---------------------------------------------------------

    // For drivers: picks up an assigned order. Throws if the store hasn't marked it ready yet.
    public void startDelivery(int id) throws IOException {
        requireRole(Driver.class);
        Order order = ownedOrder(id).copy();
        order.startDelivery();
        files.log("REQUEST", "startDelivery: picked up #" + id + ".");
        saveOrder(order);
    }

    // For drivers: marks the order delivered. The driver goes back into the free pool
    // and dispatch runs, so a waiting order can go straight to them.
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

    // For drivers: how many deliveries they've finished.
    public int getCompletedDeliveries() {
        return myDeliveredOrders().size();
    }

    // For drivers: the total of the tips from their finished deliveries.
    public float getTipsEarned() {
        float[] tips = new float[myDeliveredOrders().size()];
        int i = 0;
        for (Order order : myDeliveredOrders()) {
            tips[i++] = order.getTip();
        }
        return NumberUtil.sumMoney(tips);
    }

    // The logged-in driver's delivered orders. Used by the two methods above.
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

    // For customers: rates the driver of one of their delivered orders (1 to 5, once).
    // The order and the driver's new rating list are saved in the same order-log line.
    // If the driver is waiting in the pool, I take them out and put them back, because a
    // PriorityQueue doesn't re-sort someone whose rating changed while they're inside it.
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

    // For customers: rates the store of one of their delivered orders (1 to 5, once),
    // with an optional written review.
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

    // "My orders": a customer's own orders, a driver's assigned orders, or a store's incoming orders.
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

    // For admins: every order on the platform.
    public ArrayList<Order> getAllOrders() {
        requireRole(Admin.class);
        ArrayList<Order> result = new ArrayList<>();
        for (Order order : allOrders.values()) {
            result.add(order.copy());
        }
        return result;
    }

    // For admins: every driver, sorted in the same order dispatch would pick them.
    // They're copies, so the admin screen can't mess up the real pool.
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

    // For admins: the sales report for the whole platform.
    public SalesReport getSalesReport() throws IOException {
        requireRole(Admin.class);
        files.log("REQUEST", "getSalesReport: summarize " + allOrders.size() + " orders.");
        return new SalesReport(new ArrayList<>(allOrders.values()));
    }

    // For store owners: the sales report for just their store, including reviews.
    public SalesReport getStoreReport() throws IOException {
        requireRole(Store.class);
        files.log("REQUEST", "getStoreReport: summarize this store's orders.");
        return new SalesReport(getMyOrders());
    }

    // The Activity page. Admins see everyone's events, and everyone else only sees their own.
    public ArrayList<ActivityEntry> getActivity() throws IOException {
        requireLogin();
        return files.loadActivity(currentUser);
    }

    // ----- Shared checks --------------------------------------------------

    // Adds the changed order to the order log, then swaps it into memory.
    private void saveOrder(Order order) throws IOException {
        files.appendOrder(order, new ArrayDeque<>());
        allOrders.put(order.getOrderId(), order);
    }

    // True if the logged-in user is this order's customer, driver, or store.
    private boolean belongsToCurrentUser(Order order) {
        String me = currentUser.getUsername();
        return (currentUser instanceof Customer && order.getCustomer().equals(me))
                || (currentUser instanceof Driver && order.getDriver().equals(me))
                || (currentUser instanceof Store && order.getStore().equals(me));
    }

    // Finds an order by number and makes sure it belongs to the logged-in user.
    // Without this, a customer could type someone else's order number and cancel it.
    private Order ownedOrder(int id) {
        Order order = allOrders.get(id);
        if (order == null || !belongsToCurrentUser(order)) {
            throw new IllegalArgumentException("That order does not belong to your account.");
        }
        return order;
    }

    // Throws "Log in first." if nobody is logged in.
    private void requireLogin() {
        if (currentUser == null) {
            throw new IllegalArgumentException("Log in first.");
        }
    }

    // Throws unless the logged-in user has this role, and returns them as that type.
    // For example, requireRole(Store.class) gives back a Store, so no cast is needed after.
    // The screens already hide buttons a role can't use, but checking here too means the
    // rules hold even if a screen gets something wrong.
    private <T extends User> T requireRole(Class<T> role) {
        requireLogin();
        if (!role.isInstance(currentUser)) {
            throw new IllegalArgumentException("Your account cannot use that option.");
        }
        return role.cast(currentUser);
    }

    // Lets go of the data folder lock so the app can be opened again.
    @Override
    public void close() throws IOException {
        files.close();
    }
}
