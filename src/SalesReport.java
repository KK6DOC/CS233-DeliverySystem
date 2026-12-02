import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The sales report: totals, best sellers, ratings, and reviews worked out from a list of orders.
 *
 * <p>The admin gets one for the whole platform, and each store gets one for just its
 * own orders. Everything is calculated once in the constructor and never changes
 * afterward (all fields are final and the maps are read-only).
 *
 * <p>I picked a different map for each question the report answers:
 * <ul>
 *   <li>{@link EnumMap} for orders per {@link Order.Status}. The keys are a small
 *       fixed enum, and it keeps them in workflow order (PLACED, ACCEPTED, ...).</li>
 *   <li>{@link HashMap} to count each food sold (fast to update), then sorted once into
 *       a {@link LinkedHashMap} so the best seller comes first.</li>
 *   <li>{@link TreeMap} for deliveries per driver and sales per store, so the names
 *       come out alphabetical without a separate sort.</li>
 * </ul>
 * Money only counts delivered orders, since an order isn't really paid for until it
 * arrives. "Food sales" is what the stores earn, and fees and tips are shown separately.
 */
public final class SalesReport {
    private final int totalOrders;
    private final float revenue;
    private final float averageOrderValue;
    private final float averageRating;
    private final int ratedOrders;
    private final Map<Order.Status, Integer> statusCounts;
    private final Map<String, Integer> itemsSold;
    private final Map<String, Integer> deliveriesByDriver;
    private final Map<String, Float> salesByStore;
    private final float deliveryFees;
    private final float tips;
    private final float averageStoreRating;
    private final int storeRatedOrders;
    private final List<Order> reviews;

    // Builds the whole report by going through the orders once.
    // Every order counts toward its status. Only delivered orders count toward money,
    // items sold, deliveries, and ratings. Reviews are added to the front of the list,
    // so the newest review comes first.
    public SalesReport(List<Order> orders) {
        EnumMap<Order.Status, Integer> statuses = new EnumMap<>(Order.Status.class);
        for (Order.Status status : Order.Status.values()) {
            statuses.put(status, 0);
        }
        HashMap<String, Integer> sold = new HashMap<>();
        TreeMap<String, Integer> deliveries = new TreeMap<>();
        TreeMap<String, ArrayList<MenuItem>> storeItems = new TreeMap<>();
        ArrayList<MenuItem> deliveredItems = new ArrayList<>();
        ArrayList<Float> fees = new ArrayList<>();
        ArrayList<Float> tipList = new ArrayList<>();
        ArrayList<Order> reviewed = new ArrayList<>();
        int delivered = 0;
        int rated = 0;
        float ratingTotal = 0;
        int storeRated = 0;
        float storeRatingTotal = 0;
        for (Order order : orders) {
            statuses.merge(order.getStatus(), 1, Integer::sum);
            if (order.getStatus() != Order.Status.DELIVERED) {
                continue;
            }
            delivered++;
            deliveredItems.addAll(order.getItems());
            deliveries.merge(order.getDriver(), 1, Integer::sum);
            storeItems.computeIfAbsent(order.getStore(), store -> new ArrayList<>()).addAll(order.getItems());
            fees.add(order.getDeliveryFee());
            tipList.add(order.getTip());
            for (MenuItem item : order.getItems()) {
                sold.merge(item.getName(), 1, Integer::sum);
            }
            if (order.getRating() > 0) {
                rated++;
                ratingTotal += order.getRating();
            }
            if (order.getStoreRating() > 0) {
                storeRated++;
                storeRatingTotal += order.getStoreRating();
                reviewed.add(0, order.copy());
            }
        }
        totalOrders = orders.size();
        revenue = NumberUtil.totalCost(deliveredItems);
        averageOrderValue = delivered == 0 ? 0.0f : NumberUtil.roundMoney(revenue / delivered);
        ratedOrders = rated;
        averageRating = rated == 0 ? 0.0f : ratingTotal / rated;
        statusCounts = Collections.unmodifiableMap(statuses);
        itemsSold = Collections.unmodifiableMap(sortByCount(sold));
        deliveriesByDriver = Collections.unmodifiableMap(deliveries);
        TreeMap<String, Float> sales = new TreeMap<>();
        for (Map.Entry<String, ArrayList<MenuItem>> entry : storeItems.entrySet()) {
            sales.put(entry.getKey(), NumberUtil.totalCost(entry.getValue()));
        }
        salesByStore = Collections.unmodifiableMap(sales);
        deliveryFees = sum(fees);
        tips = sum(tipList);
        storeRatedOrders = storeRated;
        averageStoreRating = storeRated == 0 ? 0.0f : storeRatingTotal / storeRated;
        reviews = Collections.unmodifiableList(reviewed);
    }

    // Adds up a list of money amounts in whole cents (see NumberUtil.sumMoney).
    private static float sum(List<Float> amounts) {
        float[] values = new float[amounts.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = amounts.get(i);
        }
        return NumberUtil.sumMoney(values);
    }

    // Sorts the food counts from most sold to least. Ties go alphabetically so the order
    // is always the same. A LinkedHashMap keeps that sorted order when the screen reads it.
    private static LinkedHashMap<String, Integer> sortByCount(Map<String, Integer> counts) {
        ArrayList<Map.Entry<String, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort(Map.Entry.<String, Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER)));
        LinkedHashMap<String, Integer> sorted = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : entries) {
            sorted.put(entry.getKey(), entry.getValue());
        }
        return sorted;
    }

    // How many orders there are in total, any status.
    public int getTotalOrders() {
        return totalOrders;
    }

    // Food sales from delivered orders, which is what the stores earn.
    public float getRevenue() {
        return revenue;
    }

    // All delivery fees from delivered orders.
    public float getDeliveryFees() {
        return deliveryFees;
    }

    // All tips customers gave drivers on delivered orders.
    public float getTips() {
        return tips;
    }

    // Everything customers paid on delivered orders: food + fees + tips.
    public float getGrossSales() {
        return NumberUtil.sumMoney(revenue, deliveryFees, tips);
    }

    // Average store rating across rated orders (0 if there are none).
    public float getAverageStoreRating() {
        return averageStoreRating;
    }

    // How many delivered orders have a store rating.
    public int getStoreRatedOrders() {
        return storeRatedOrders;
    }

    // Orders that got a store rating (with their review, if any), newest first.
    public List<Order> getReviews() {
        return reviews;
    }

    // Food sales for each store, A to Z by store username.
    public Map<String, Float> getSalesByStore() {
        return salesByStore;
    }

    // Average food total per delivered order (0 if nothing has been delivered).
    public float getAverageOrderValue() {
        return averageOrderValue;
    }

    // Average driver rating across rated deliveries (0 if there are none).
    public float getAverageRating() {
        return averageRating;
    }

    // How many delivered orders have a driver rating.
    public int getRatedOrders() {
        return ratedOrders;
    }

    // How many orders are in one status, like how many are DELIVERED.
    public int getCount(Order.Status status) {
        return statusCounts.get(status);
    }

    // Every status with its count, in workflow order.
    public Map<Order.Status, Integer> getStatusCounts() {
        return statusCounts;
    }

    // How many of each food were delivered, best seller first.
    public Map<String, Integer> getItemsSold() {
        return itemsSold;
    }

    // The name of the best-selling food, or "" if nothing has been delivered yet.
    public String getBestSeller() {
        return itemsSold.isEmpty() ? "" : itemsSold.keySet().iterator().next();
    }

    // How many deliveries each driver finished, A to Z.
    public Map<String, Integer> getDeliveriesByDriver() {
        return deliveriesByDriver;
    }
}
