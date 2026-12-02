import java.util.ArrayList;
import java.util.List;

/**
 * One order: one customer buying food from one store.
 *
 * <p>The items are copied into the order's own {@link ArrayList} at checkout, along
 * with the delivery fee and tip. If the store changes a price tomorrow, this order's
 * total doesn't change.
 *
 * <p>I gave an order two statuses because two things happen at once on a real
 * delivery app, the kitchen cooking and the driver driving:
 * <ul>
 *   <li><b>Delivery</b> ({@link Status}): PLACED (no driver yet), ACCEPTED (driver
 *       assigned), IN_PROGRESS (picked up), DELIVERED, or CANCELLED.</li>
 *   <li><b>Kitchen</b> ({@link Kitchen}), set by the store: NEW, PREPARING, READY
 *       for pickup, or REJECTED.</li>
 * </ul>
 * The rules that connect them: a driver can only pick up food marked READY, and a
 * customer can only cancel while the kitchen is still NEW. Every method that changes
 * the order checks the current state first, so nobody can skip a step or do one twice.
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

    // Makes a brand new order at checkout. It starts as PLACED / NEW, with no driver and no ratings.
    public Order(int orderNum, String customer, String store, List<MenuItem> items, float deliveryFee, float tip) {
        this(orderNum, customer, store, items, deliveryFee, tip, Status.PLACED, Kitchen.NEW, "", 0, 0, "");
    }

    // The full constructor, used when loading an order from orders.txt and when making a copy.
    // Because it can be fed anything from a file, it checks that all the pieces agree
    // (for example, a DELIVERED order must have a driver, and only delivered orders can have
    // ratings). A bad order line gets rejected instead of loaded.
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

    // 0 means "not rated yet", so a valid saved rating is either 0 or something from 1 to 5.
    private static boolean validRating(float value) {
        return Float.isFinite(value) && (value == 0 || (value >= 1 && value <= 5));
    }

    // The order number customers see (#1, #2, ...).
    public int getOrderId() {
        return orderNum;
    }

    // Username of the customer who placed the order.
    public String getCustomer() {
        return customer;
    }

    // Username of the store cooking the food.
    public String getStore() {
        return store;
    }

    // The items in the order. A repeated item means more than one (two Fries = 2x Fries).
    // It's a copy, so changing the list doesn't change the order.
    public ArrayList<MenuItem> getItems() {
        return new ArrayList<>(items);
    }

    // Where the order is in the delivery process.
    public Status getStatus() {
        return status;
    }

    // Where the order is in the store's kitchen.
    public Kitchen getKitchen() {
        return kitchen;
    }

    // The assigned driver's username, or "" while it's still waiting for one.
    public String getDriver() {
        return driver;
    }

    // The customer's rating of the driver, or 0 if they haven't rated yet.
    public float getRating() {
        return rating;
    }

    // The customer's rating of the store, or 0 if they haven't rated yet.
    public float getStoreRating() {
        return storeRating;
    }

    // The customer's written review of the store, or "" if they didn't write one.
    public String getReview() {
        return review;
    }

    // The delivery fee as it was at checkout.
    public float getDeliveryFee() {
        return deliveryFee;
    }

    // The tip the customer chose for the driver.
    public float getTip() {
        return tip;
    }

    // Food total only (no fee or tip). It uses the same math as the cart, so the two always agree.
    public float getSubtotal() {
        return NumberUtil.totalCost(items);
    }

    // What the customer pays in the end: food + delivery fee + tip, added up in whole cents.
    public float calculateTotalCost() {
        return NumberUtil.sumMoney(getSubtotal(), deliveryFee, tip);
    }

    // Turns the two statuses into the one phrase a customer would see, like
    // "Preparing" or "On the way". Before pickup the kitchen status is the useful part,
    // and after pickup the delivery status is.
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

    // Makes an exact copy. DeliverySystem changes the copy, saves it, and only then
    // swaps it in, so a failed save never leaves a half-changed order in memory.
    // Screens also get copies, so they can't change real orders.
    public Order copy() {
        return new Order(orderNum, customer, store, items, deliveryFee, tip, status, kitchen, driver,
                rating, storeRating, review);
    }

    // Dispatch gives this order to a driver: PLACED becomes ACCEPTED.
    void assignDriver(String username) {
        requireStatus(Status.PLACED);
        driver = User.normalizeUsername(username);
        status = Status.ACCEPTED;
    }

    // True while the order is still active and no driver has picked it up yet.
    private boolean beforePickup() {
        return status == Status.PLACED || status == Status.ACCEPTED;
    }

    // The store says yes and starts cooking (kitchen goes NEW to PREPARING).
    // After this the order joins the line for a driver.
    void confirmByStore() {
        if (!beforePickup() || kitchen != Kitchen.NEW) {
            throw new IllegalArgumentException("Only new orders can be confirmed.");
        }
        kitchen = Kitchen.PREPARING;
    }

    // The store says the food is done (PREPARING to READY). Now the driver can pick it up.
    void markReady() {
        if (!beforePickup() || kitchen != Kitchen.PREPARING) {
            throw new IllegalArgumentException("Confirm the order and prepare it before marking it ready.");
        }
        kitchen = Kitchen.READY;
    }

    // The store says no to a new order. That cancels it, and the customer sees "Rejected by store".
    void reject() {
        if (!beforePickup() || kitchen != Kitchen.NEW) {
            throw new IllegalArgumentException("Only new orders can be rejected.");
        }
        kitchen = Kitchen.REJECTED;
        status = Status.CANCELLED;
    }

    // The driver picks up the food (ACCEPTED to IN_PROGRESS). Not allowed until the store marked it READY.
    void startDelivery() {
        requireStatus(Status.ACCEPTED);
        if (kitchen != Kitchen.READY) {
            throw new IllegalArgumentException("The store has not marked this order ready for pickup yet.");
        }
        status = Status.IN_PROGRESS;
    }

    // The driver drops off the food (IN_PROGRESS to DELIVERED).
    void completeDelivery() {
        requireStatus(Status.IN_PROGRESS);
        status = Status.DELIVERED;
    }

    // The customer can cancel only until the store confirms. After that the food is
    // being made, just like on real delivery apps.
    public boolean canCancel() {
        return beforePickup() && kitchen == Kitchen.NEW;
    }

    // Cancels the order. Throws if the store already started cooking.
    void cancel() {
        if (!canCancel()) {
            throw new IllegalArgumentException("Orders can only be cancelled before the store starts preparing them.");
        }
        status = Status.CANCELLED;
    }

    // Saves the customer's 1 to 5 rating of the driver. Only for delivered orders, and only once.
    void rate(float value) {
        requireStatus(Status.DELIVERED);
        if (rating != 0) {
            throw new IllegalArgumentException("This driver has already been rated for this order.");
        }
        NumberUtil.requireRating(value);
        rating = value;
    }

    // Saves the customer's 1 to 5 rating of the store, plus an optional review (up to 200
    // characters). Only for delivered orders, and only once.
    void rateStore(float value, String text) {
        requireStatus(Status.DELIVERED);
        if (storeRating != 0) {
            throw new IllegalArgumentException("This store has already been rated for this order.");
        }
        NumberUtil.requireRating(value);
        review = TextUtil.clean(text, 200, "review", true);
        storeRating = value;
    }

    // Throws unless the order is in the expected status. This is what stops someone from,
    // say, delivering an order that was never picked up.
    private void requireStatus(Status expected) {
        if (status != expected) {
            throw new IllegalArgumentException("This order is " + getStatusLabel().toLowerCase(java.util.Locale.ROOT)
                    + "; that action is not available now.");
        }
    }
}
