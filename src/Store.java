/**
 * A restaurant account, the store side of the app (like a merchant on DoorDash or Uber Eats).
 *
 * <p>The store owner runs their own menu, confirms or rejects incoming orders, marks
 * food ready for pickup, opens or closes the store, and sets the delivery fee.
 * Customers rate the store separately from the driver, and the store averages its
 * last 20 ratings with a {@link RatingHistory}.
 *
 * <p>There are two separate switches. "Open" is the owner's choice, like store hours.
 * "Active" means an admin approved it. Customers can only order when both are true.
 * Admins can suspend or reinstate a store but they can't touch its menu.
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

    // Creates a store with its public details. The name is required (up to 40 characters),
    // the cuisine is optional (up to 30), and the delivery fee has to be between $0 and $50.
    // Throws IllegalArgumentException if any of these are wrong.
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

    // Tells the app to open the store dashboard.
    @Override
    public String getRole() {
        return "Store";
    }

    // Prints the store owner's numbered menu for the terminal version.
    // Number 9 is Activity for every role, which is why "Remove menu item" is 10.
    @Override
    public void viewOptions() {
        System.out.println("\n1. Incoming orders\n2. Accept order (start preparing)\n3. Mark order ready for pickup"
                + "\n4. Reject order\n5. View my menu\n6. Add menu item\n7. Edit menu item"
                + "\n8. Mark item sold out / available\n9. Activity\n10. Remove menu item"
                + "\n11. Open or close the store\n12. Store details and delivery fee\n13. Sales and reviews"
                + "\n14. Change profile\n0. Log out");
    }

    // The restaurant name customers see, like "Main Street Grill".
    public String getStoreName() {
        return storeName;
    }

    // The type of food, like "Burgers" or "Japanese". It can be empty.
    public String getCuisine() {
        return cuisine;
    }

    // The fee added to every order from this store (0 means free delivery).
    public float getDeliveryFee() {
        return deliveryFee;
    }

    // True if the owner has the store open right now.
    public boolean isOpen() {
        return open;
    }

    // Opens or closes the store. Only DeliverySystem calls this, after checking it's the owner.
    void setOpen(boolean open) {
        this.open = open;
    }

    // True if an admin approved the store and hasn't suspended it.
    public boolean isActive() {
        return active;
    }

    // Approves or suspends the store. Only DeliverySystem calls this, and only for an admin.
    void setActive(boolean active) {
        this.active = active;
    }

    // Customers can only order when the store is both open and approved.
    public boolean isAcceptingOrders() {
        return open && active;
    }

    // The store's average over its last 20 ratings (0 if it has none yet).
    public float getAverageRating() {
        return ratings.getAverage();
    }

    // How many ratings the average is based on, so the screen can say "(3 ratings)".
    public int getRatingCount() {
        return ratings.size();
    }

    // Adds one customer rating. DeliverySystem calls this only after the rating is saved to the file.
    void addRating(float rating) {
        ratings.add(rating);
    }

    // Name, cuisine, and fee are final, so to "edit" them I make a new Store with the new
    // details. This copies over everything else (open, approved, and the ratings).
    Store withDetails(String passwordHash, String email, String name, String newCuisine, float fee) {
        Store copy = new Store(getUsername(), passwordHash, email, name, newCuisine, fee, open, active);
        copy.ratings.restore(ratings.getRatings());
        return copy;
    }
}
