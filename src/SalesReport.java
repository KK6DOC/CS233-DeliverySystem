import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * A read-only summary of every order, built for the admin dashboard.
 *
 * <p>The report is calculated once from a list of orders and then never
 * changes. It uses three maps, each chosen for the question it answers:
 * <ul>
 *   <li>an {@link EnumMap} counts orders per {@link Order.Status}, because the
 *       keys are a small fixed enum and the map keeps them in workflow order;</li>
 *   <li>a {@link HashMap} counts how many of each menu item were sold, then the
 *       entries are sorted once into a {@link LinkedHashMap} so the best sellers
 *       come first;</li>
 *   <li>{@link TreeMap}s count completed deliveries per driver and food sales
 *       per store, so names are listed alphabetically.</li>
 * </ul>
 * Money only counts delivered orders, since cancelled or unfinished orders have
 * not been paid for yet. "Food sales" is what the stores earn; delivery fees and
 * tips are listed separately. The same class builds the admin's platform report
 * and each store's own report.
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

    // Calculates every total from the given orders in a single pass.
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

    // Adds money amounts to the cent.
    private static float sum(List<Float> amounts) {
        float[] values = new float[amounts.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = amounts.get(i);
        }
        return NumberUtil.sumMoney(values);
    }

    // Orders item counts from most sold to least sold, using the name to break ties.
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

    // Returns how many orders have ever been placed.
    public int getTotalOrders() {
        return totalOrders;
    }

    // Returns food sales from delivered orders (what the stores earn).
    public float getRevenue() {
        return revenue;
    }

    // Returns the delivery fees collected on delivered orders.
    public float getDeliveryFees() {
        return deliveryFees;
    }

    // Returns the tips customers gave drivers on delivered orders.
    public float getTips() {
        return tips;
    }

    // Returns everything customers paid for delivered orders: food, fees, and tips.
    public float getGrossSales() {
        return NumberUtil.sumMoney(revenue, deliveryFees, tips);
    }

    // Returns the average store rating, or zero before any store rating.
    public float getAverageStoreRating() {
        return averageStoreRating;
    }

    // Returns how many delivered orders have a store rating.
    public int getStoreRatedOrders() {
        return storeRatedOrders;
    }

    // Returns rated orders with their reviews, newest first.
    public List<Order> getReviews() {
        return reviews;
    }

    // Returns food sales for each store, alphabetically by store username.
    public Map<String, Float> getSalesByStore() {
        return salesByStore;
    }

    // Returns the average food total of delivered orders, or zero when nothing has been delivered.
    public float getAverageOrderValue() {
        return averageOrderValue;
    }

    // Returns the average driver rating across rated deliveries, or zero.
    public float getAverageRating() {
        return averageRating;
    }

    // Returns how many delivered orders have been rated.
    public int getRatedOrders() {
        return ratedOrders;
    }

    // Returns how many orders are in one status.
    public int getCount(Order.Status status) {
        return statusCounts.get(status);
    }

    // Returns every status with its order count, in workflow order.
    public Map<Order.Status, Integer> getStatusCounts() {
        return statusCounts;
    }

    // Returns delivered item quantities with the best seller first.
    public Map<String, Integer> getItemsSold() {
        return itemsSold;
    }

    // Returns the best-selling item's name, or an empty string before any delivery.
    public String getBestSeller() {
        return itemsSold.isEmpty() ? "" : itemsSold.keySet().iterator().next();
    }

    // Returns completed deliveries for each driver, alphabetically.
    public Map<String, Integer> getDeliveriesByDriver() {
        return deliveriesByDriver;
    }
}
