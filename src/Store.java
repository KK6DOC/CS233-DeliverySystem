/**
 * A restaurant (store-front) account, like a merchant on a food delivery
 * platform. The store owner manages their own menu, accepts or rejects incoming
 * orders, marks food ready for pickup, opens or closes the store, and sets the
 * delivery fee. Customers rate the store separately from the driver, and the
 * store keeps a rolling {@link RatingHistory} of its 20 most recent ratings.
 *
 * <p>A store must be approved by an admin before customers can see it. Admins
 * can suspend or reinstate a store, but cannot change its menu.
 */
public class Store extends User {
    /** How many recent ratings count toward a store's average. */
    public static final int MAX_RATINGS = 20;

    private final String storeName;
    private final String cuisine;
    private final float deliveryFee;
    private boolean open;
    private boolean active;
    private final RatingHistory ratings = new RatingHistory(MAX_RATINGS);

    // Creates a store account with its public details.
    public Store(String username, String passwordHash, String email, String storeName, String cuisine,
            float deliveryFee, boolean open, boolean active) {
        super(username, passwordHash, email);
        this.storeName = TextUtil.clean(storeName, 40, "store name", false);
        this.cuisine = TextUtil.clean(cuisine, 30, "cuisine", true);
        this.deliveryFee = NumberUtil.requirePrice(deliveryFee);
        if (deliveryFee > 50) {
            throw new IllegalArgumentException("Delivery fees can be at most $50.00.");
        }
        this.open = open;
        this.active = active;
    }

    // Identifies the store dashboard.
    @Override
    public String getRole() {
        return "Store";
    }

    // Shows the options a store owner can use.
    @Override
    public void viewOptions() {
        System.out.println("\n1. Incoming orders\n2. Accept order (start preparing)\n3. Mark order ready for pickup"
                + "\n4. Reject order\n5. View my menu\n6. Add menu item\n7. Edit menu item"
                + "\n8. Mark item sold out / available\n9. Activity\n10. Remove menu item"
                + "\n11. Open or close the store\n12. Store details and delivery fee\n13. Sales and reviews"
                + "\n14. Change profile\n0. Log out");
    }

    // Returns the name customers see.
    public String getStoreName() {
        return storeName;
    }

    // Returns the kind of food, such as "Burgers" or "Sushi".
    public String getCuisine() {
        return cuisine;
    }

    // Returns the fee added to each order from this store.
    public float getDeliveryFee() {
        return deliveryFee;
    }

    // Returns whether the owner is taking orders right now.
    public boolean isOpen() {
        return open;
    }

    // Opens or closes the store for new orders.
    void setOpen(boolean open) {
        this.open = open;
    }

    // Returns whether an admin has approved the store and not suspended it.
    public boolean isActive() {
        return active;
    }

    // Approves, suspends, or reinstates the store.
    void setActive(boolean active) {
        this.active = active;
    }

    // Returns true when customers can place orders here.
    public boolean isAcceptingOrders() {
        return open && active;
    }

    // Returns the average of the store's recent ratings, or zero.
    public float getAverageRating() {
        return ratings.getAverage();
    }

    // Returns how many recent ratings the average uses.
    public int getRatingCount() {
        return ratings.size();
    }

    // Records one customer rating; called after the rating has been saved.
    void addRating(float rating) {
        ratings.add(rating);
    }

    // Copies the store with new public details, keeping its state and ratings.
    Store withDetails(String passwordHash, String email, String name, String newCuisine, float fee) {
        Store copy = new Store(getUsername(), passwordHash, email, name, newCuisine, fee, open, active);
        copy.ratings.restore(ratings.getRatings());
        return copy;
    }
}
