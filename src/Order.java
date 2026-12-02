import java.util.ArrayList;
import java.util.List;

/**
 * One customer order from one store. The items are copied into an
 * {@link ArrayList} at checkout so later menu changes never change an old
 * order's total. An order tracks two things that happen at the same time, just
 * like on a real delivery platform:
 * <ul>
 *   <li>the <b>delivery</b> {@link Status}: PLACED (waiting for a driver),
 *       ACCEPTED (a driver is assigned), IN_PROGRESS (picked up), DELIVERED,
 *       or CANCELLED;</li>
 *   <li>the <b>kitchen</b> {@link Kitchen} status set by the store: NEW,
 *       PREPARING, READY for pickup, or REJECTED.</li>
 * </ul>
 * A driver can only pick up food the store has marked READY, and a customer can
 * only cancel before the store starts preparing. Each change method checks the
 * current state first, so no step can be skipped or repeated.
 */
public class Order {
    /** Where the order is in the delivery process. ACCEPTED means a driver has been assigned. */
    public enum Status { PLACED, ACCEPTED, IN_PROGRESS, DELIVERED, CANCELLED }

    /** Where the order is in the store's kitchen. */
    public enum Kitchen { NEW, PREPARING, READY, REJECTED }

    /** The largest tip a customer can add. */
    public static final float MAX_TIP = 100.0f;

    private final int orderNum;
    private final String customer;
    private final String store;
    private final ArrayList<MenuItem> items;
    private final float deliveryFee;
    private final float tip;
    private Status status;
    private Kitchen kitchen;
    private String driver;
    private float rating;
    private float storeRating;
    private String review;

    // Creates a new order with the prices, fee, and tip shown at checkout.
    public Order(int orderNum, String customer, String store, List<MenuItem> items, float deliveryFee, float tip) {
        this(orderNum, customer, store, items, deliveryFee, tip, Status.PLACED, Kitchen.NEW, "", 0, 0, "");
    }

    // Restores a saved order or makes a copy for the UI.
    Order(int orderNum, String customer, String store, List<MenuItem> items, float deliveryFee, float tip,
            Status status, Kitchen kitchen, String driver, float rating, float storeRating, String review) {
        if (orderNum < 1 || items == null || items.isEmpty() || items.size() > 100) {
            throw new IllegalArgumentException("An order needs 1 to 100 items and a valid order number.");
        }
        if (status == null || kitchen == null || driver == null || review == null
                || !validRating(rating) || !validRating(storeRating)) {
            throw new IllegalArgumentException("The order's saved status or rating is not valid.");
        }
        boolean needsDriver = status == Status.ACCEPTED || status == Status.IN_PROGRESS || status == Status.DELIVERED;
        if ((needsDriver && driver.isEmpty()) || (status == Status.PLACED && !driver.isEmpty())) {
            throw new IllegalArgumentException("The order's driver does not match its status.");
        }
        boolean pickedUp = status == Status.IN_PROGRESS || status == Status.DELIVERED;
        if ((pickedUp && kitchen != Kitchen.READY) || (kitchen == Kitchen.REJECTED && status != Status.CANCELLED)) {
            throw new IllegalArgumentException("The order's kitchen status does not match its delivery status.");
        }
        if (((rating > 0 || storeRating > 0) && status != Status.DELIVERED) || (!review.isEmpty() && storeRating == 0)) {
            throw new IllegalArgumentException("Only delivered orders can be rated or reviewed.");
        }
        this.orderNum = orderNum;
        this.customer = User.normalizeUsername(customer);
        this.store = User.normalizeUsername(store);
        this.items = new ArrayList<>(items);
        if (this.items.contains(null)) {
            throw new IllegalArgumentException("An order cannot contain an empty item.");
        }
        this.deliveryFee = NumberUtil.requirePrice(deliveryFee);
        this.tip = NumberUtil.requirePrice(tip);
        if (tip > MAX_TIP) {
            throw new IllegalArgumentException("Tips can be at most $" + NumberUtil.formatMoney(MAX_TIP) + ".");
        }
        this.status = status;
        this.kitchen = kitchen;
        this.driver = driver.isEmpty() ? "" : User.normalizeUsername(driver);
        this.rating = rating;
        this.storeRating = storeRating;
        this.review = TextUtil.clean(review, 200, "review", true);
    }

    // Accepts zero (not rated yet) or a finite rating from 1 to 5.
    private static boolean validRating(float value) {
        return Float.isFinite(value) && (value == 0 || (value >= 1 && value <= 5));
    }

    // Returns the numeric order number.
    public int getOrderId() {
        return orderNum;
    }

    // Returns the customer who owns this order.
    public String getCustomer() {
        return customer;
    }

    // Returns the username of the store that makes the food.
    public String getStore() {
        return store;
    }

    // Returns a copy of the items in this order.
    public ArrayList<MenuItem> getItems() {
        return new ArrayList<>(items);
    }

    // Returns the current delivery status.
    public Status getStatus() {
        return status;
    }

    // Returns the store's kitchen status.
    public Kitchen getKitchen() {
        return kitchen;
    }

    // Returns the assigned driver's username, or an empty string while waiting.
    public String getDriver() {
        return driver;
    }

    // Returns the driver rating, or zero until the customer rates the delivery.
    public float getRating() {
        return rating;
    }

    // Returns the store rating, or zero until the customer rates the food.
    public float getStoreRating() {
        return storeRating;
    }

    // Returns the customer's written review of the store, or an empty string.
    public String getReview() {
        return review;
    }

    // Returns the store's delivery fee at checkout.
    public float getDeliveryFee() {
        return deliveryFee;
    }

    // Returns the tip the customer added for the driver.
    public float getTip() {
        return tip;
    }

    // Totals the food prices with the same calculation used by the cart.
    public float getSubtotal() {
        return NumberUtil.totalCost(items);
    }

    // Returns what the customer pays: food, delivery fee, and tip.
    public float calculateTotalCost() {
        return NumberUtil.sumMoney(getSubtotal(), deliveryFee, tip);
    }

    // Describes the order the way a delivery app would show it to a person.
    public String getStatusLabel() {
        return switch (status) {
            case CANCELLED -> kitchen == Kitchen.REJECTED ? "Rejected by store" : "Cancelled";
            case DELIVERED -> "Delivered";
            case IN_PROGRESS -> "On the way";
            default -> switch (kitchen) {
                case NEW -> "Waiting for store";
                case PREPARING -> "Preparing";
                default -> "Ready for pickup";
            };
        };
    }

    // Copies the order before making a change that needs to be saved.
    public Order copy() {
        return new Order(orderNum, customer, store, items, deliveryFee, tip, status, kitchen, driver,
                rating, storeRating, review);
    }

    // Assigns a waiting order to a driver.
    void assignDriver(String username) {
        requireStatus(Status.PLACED);
        driver = User.normalizeUsername(username);
        status = Status.ACCEPTED;
    }

    // Returns true while the order is still active and has not been picked up.
    private boolean beforePickup() {
        return status == Status.PLACED || status == Status.ACCEPTED;
    }

    // The store confirms the order and starts cooking.
    void confirmByStore() {
        if (!beforePickup() || kitchen != Kitchen.NEW) {
            throw new IllegalArgumentException("Only new orders can be confirmed.");
        }
        kitchen = Kitchen.PREPARING;
    }

    // The store marks the food ready for the driver to pick up.
    void markReady() {
        if (!beforePickup() || kitchen != Kitchen.PREPARING) {
            throw new IllegalArgumentException("Confirm the order and prepare it before marking it ready.");
        }
        kitchen = Kitchen.READY;
    }

    // The store turns down a new order, which cancels it.
    void reject() {
        if (!beforePickup() || kitchen != Kitchen.NEW) {
            throw new IllegalArgumentException("Only new orders can be rejected.");
        }
        kitchen = Kitchen.REJECTED;
        status = Status.CANCELLED;
    }

    // The driver picks up ready food and heads to the customer.
    void startDelivery() {
        requireStatus(Status.ACCEPTED);
        if (kitchen != Kitchen.READY) {
            throw new IllegalArgumentException("The store has not marked this order ready for pickup yet.");
        }
        status = Status.IN_PROGRESS;
    }

    // Finishes an order that is already out for delivery.
    void completeDelivery() {
        requireStatus(Status.IN_PROGRESS);
        status = Status.DELIVERED;
    }

    // Checks whether the customer can still cancel: only before the store starts cooking.
    public boolean canCancel() {
        return beforePickup() && kitchen == Kitchen.NEW;
    }

    // Cancels an order the store has not started, and keeps its driver in the history.
    void cancel() {
        if (!canCancel()) {
            throw new IllegalArgumentException("Orders can only be cancelled before the store starts preparing them.");
        }
        status = Status.CANCELLED;
    }

    // Records the driver's rating after delivery.
    void rate(float value) {
        requireStatus(Status.DELIVERED);
        if (rating != 0) {
            throw new IllegalArgumentException("This driver has already been rated for this order.");
        }
        NumberUtil.requireRating(value);
        rating = value;
    }

    // Records the store's rating and an optional written review after delivery.
    void rateStore(float value, String text) {
        requireStatus(Status.DELIVERED);
        if (storeRating != 0) {
            throw new IllegalArgumentException("This store has already been rated for this order.");
        }
        NumberUtil.requireRating(value);
        review = TextUtil.clean(text, 200, "review", true);
        storeRating = value;
    }

    // Stops status updates that skip or repeat a step.
    private void requireStatus(Status expected) {
        if (status != expected) {
            throw new IllegalArgumentException("This order is " + getStatusLabel().toLowerCase(java.util.Locale.ROOT)
                    + "; that action is not available now.");
        }
    }
}
