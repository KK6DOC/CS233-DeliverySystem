import java.io.*;
import java.util.*;

public class DeliverySystem {
    private Queue<Order> ordersQueue;
    private ArrayList<Order> allOrders;
    private Stack<String> readyDriverNames;
    private ArrayList<Driver> allDrivers;

    public DeliverySystem() {
        this.ordersQueue = new LinkedList<>();
        this.readyDriverNames = new Stack<>();
        this.allOrders = new ArrayList<>();
    }
    public void addOrder(int orderNum, String customer, ArrayList<String> foodNames, ArrayList<Double> foodCost){
        // Add order for new orders, presets driver to none, and status to pending
        allOrders.add(new Order(orderNum, customer, foodNames, foodCost));
        ordersQueue.add(new Order(orderNum, customer, foodNames, foodCost));
    }
    public void addOrder(int orderNum, String customer, String driverName, String status, double rating, ArrayList<String> foodNames, ArrayList<Double> foodCost) {
        // Add order with driver and status already defined
        // Create new Order Object based on arguments
        Order order = new Order(orderNum, customer, driverName, status, rating, foodNames, foodCost);
        // Add the order to our list, if the order is Pending, add it to the queue.
        allOrders.add(order);
        if(order.getStatus().equals("Pending")){
            ordersQueue.add(order);
        }
    }
    public Order getOrder(int orderNumber){
        // Returns order based on ordernumber.
        if (orderNumber > allOrders.size()-1){
            return null;    
        } else {
            return allOrders.get(orderNumber);
        }
    }

    // Create method to initialize ready drivers into Stack
    public void addDriver(Driver driver){

    }
    public ArrayList<Order> getAllOrders() {
        // Returns all Orders
        return allOrders;
    }
    public ArrayList<Order> getOrdersByCustomer(String customerUsername) {
        // Goes through allOrders and returns those that match customer username as an array
        ArrayList<Order> customerOrders = new ArrayList<>();
        for (Order o : allOrders) {
            if (o.getCustomer().equals(customerUsername)) {
                customerOrders.add(o);
            }
        }
        return customerOrders;
    }
    // Gets the current order based on driver name
    public Order getCurrentDriverOrder(String driverUsername) {
        for (Order o : allOrders) {
            if (o.getDriver().equals(driverUsername) && o.getStatus().equals("Enroute")) {
                return o;
            }
        }
        return null;
    }
    // Goes through allOrders and returns those that match driver and are delivered as an array
    public ArrayList<Order> getDriverHistory(String driverUsername) {
        ArrayList<Order> history = new ArrayList<>();
        for (Order o : allOrders) {
            if (o.getDriver().equals(driverUsername) && o.getStatus().equals("Delivered")) {
                history.add(o);
            }
        }
        return history;
    }
    // Assigns the next order in the queue to driver username
    public Order assignNextOrderToDriver(String driverUsername) {
        Order next = ordersQueue.poll();
        if (next != null) {
            // Find matching order in allOrders so both stay in sync
            for (Order o : allOrders) {
                if (o.getOrderId() == next.getOrderId()) {
                    o.setDriver(driverUsername);
                    o.setStatus("Enroute");
                    return o;
                }
            }
        }
        return null;
    }
}