import java.io.*;
import java.util.*;

public class DeliverySystem {
    private Queue<Order> ordersQueue;
    private ArrayList<Order> allOrders;
    private Stack<String> readyDriverNames;
    private HashMap<String, Driver> allDrivers;

    public DeliverySystem() {
        this.ordersQueue = new LinkedList<>();
        this.allOrders = new ArrayList<>();
        this.readyDriverNames = new Stack<>();
        this.allDrivers = new HashMap<>();
    }

    public void initalize(){
        readyDriverNames.clear();

        List<Driver> availableDrivers = new ArrayList<>();
        
        // 1. Loop through each entry in allDrivers
        for (Map.Entry<String, Driver> entry : allDrivers.entrySet()) {
            Driver driver = entry.getValue();
            if (driver == null) {
                continue;
            }
            // 2. Recalculate and get their average rating
            driver.getAverageRating();
            // 3. Grab only available drivers
            if (driver.getAvailability()) {
                availableDrivers.add(driver);
            }
        }
        // Had to use AI for this, didn't want to have a pain in my ass to sort everything
        availableDrivers.sort(Comparator.comparingDouble(Driver::getAverageRating));
        // Add all the drivers to stack.
        for (Driver driver : availableDrivers) {
            readyDriverNames.push(driver.getUsername());
        }
    }

    // All methods pertaining to modifying the orders Queue and All orders
    public void addOrder(int orderNum, String customer, ArrayList<String> foodNames, ArrayList<Double> foodCost){
        // Add order for new orders, presets driver to none, and status to pending
        // Adds both to all order, and queue
        Order order = new Order(orderNum, customer, foodNames, foodCost);
        allOrders.add(order);
        ordersQueue.add(order);
        // Finally if there is any drivers avaiable it will assign it to them.
        assignOrdersToDrivers();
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
    
    public ArrayList<Order> getAllOrders() {
        // Returns all Orders as an array
        return allOrders;
    }
    
    // All methods pertaining to modifying Drivers
    public void addDriver(Driver driver){
        allDrivers.put(driver.getUsername(), driver);
    }

    public Driver getDriver(String name){
        return allDrivers.get(name);
    }

    public ArrayList<Order> getCustomerHistory(String customerUsername) {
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

    public void assignOrdersToDrivers() {
        // Just goes though assigning every driver order pair
        while (!ordersQueue.isEmpty() && !readyDriverNames.isEmpty()) {
            Order nextOrder = ordersQueue.poll();
            String driverUsername = readyDriverNames.pop();

            Driver driver = allDrivers.get(driverUsername);
            driver.setAvailability(false);

            // Update order assignment & status (adjust setter names if your Order class uses different ones)
            nextOrder.setDriver(driverUsername);
            nextOrder.setStatus("Enroute");
        }
    }

    public void insertDriverIntoReadyStack(Driver driver) {
        if (!driver.getAvailability()) {
            return;
        }
        readyDriverNames.remove(driver.getUsername());
        // New temp stack for higher rated drivers
        Stack<String> tempStack = new Stack<>();
        // Move drivers in the with a higher rating into new stack so they stay above
        while (!readyDriverNames.isEmpty()) {
            if (allDrivers.get(readyDriverNames.peek()).getAverageRating() > driver.getAverageRating()) {
                tempStack.push(readyDriverNames.pop());
            } else {
                break;
            }
        }
        // Insert the driver at their right position
        readyDriverNames.push(driver.getUsername());
        // Add higher-rated drivers back onto the top of the stack
        while (!tempStack.isEmpty()) {
            readyDriverNames.push(tempStack.pop());
        }
    }

    public void completeOrder(Order order, Driver driver) {
        order.setStatus("Delivered");
        driver.setAvailability(true);
        insertDriverIntoReadyStack(driver);
        // Assign any queued orders if orders are waiting
        assignOrdersToDrivers();
    }

}