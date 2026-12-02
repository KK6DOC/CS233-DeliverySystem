import java.io.*;
import java.util.*;

public class FileManager {
    // Here we set the file destinations
    private final String menuFile = "Menu.txt";
    private final String userFile = "UserCredentials.txt";
    private final String orderFile = "Orders.txt"; 
    private Menu menu;
    private DeliverySystem deliverySystem;
    
    public FileManager(Menu menu, DeliverySystem deliverySystem){
        this.menu = menu;
        this.deliverySystem = deliverySystem;
    }

    public void initializeMenu(){
        File file = new File(menuFile);
        if (file.exists()){
            try (BufferedReader reader = new BufferedReader(new FileReader(file))){
                String line;
                // For every line in menu.txt we add it to the menu when initalizing so it stays loaded
                while ((line = reader.readLine()) != null){
                    String[] item = line.split("\\|");
                    menu.addMenuItem(item[0],Double.parseDouble(item[1]),item[2]);
                }
                Debug.info("Menu loaded ");

            } catch (IOException e) {
                Debug.error("Menu.txt BORK " + e.getMessage());
            }
        } else {
            Debug.error("No menu file ");
        }
        return;
    }

    public User loginChecker(String username, String password) {
        File file = new File(userFile);
        if (file.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            // For every line in the usercredentials, see if it matches with role, and return a object created of that type
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("\\|");
                    String un = parts[0];
                    String pw = parts[1];
                    String em = parts[2];
                    String rl = parts[3];

                    if (un.equals(username) && pw.equals(password)) {
                        if (rl.equals("Admin")) {
                            return new Admin(un, pw, em);
                        }
                        if (rl.equals("Driver")) {
                            return deliverySystem.getDriver(un);
                        }
                        if (rl.equals("Customer")) {
                            return new Customer(un, pw, em);
                        }
                    }
                }
            } catch (IOException e) {
            Debug.error("UserInfo.txt BORK");
            } 
        } else {
            Debug.error("No user file ");
        }
        Debug.error("Couldn't Login ");
        return null;
    }

    public void initalizeDeliverySystem(){
        // DRIVERS INITALIZED FIRST
        // Below is to create drivers and add them to the delivery system.
        File file = new File(userFile);
        if (file.exists()){
            try (BufferedReader reader = new BufferedReader(new FileReader(file))){
                String line;
                // For every line in the users section
                while ((line = reader.readLine()) != null) {
                    String[] parts = line.split("\\|");
                    String un = parts[0];
                    String pw = parts[1];
                    String em = parts[2];
                    String rl = parts[3];
                    // If they are a driver, load it
                    if (rl.equals("Driver")) {
                        deliverySystem.addDriver(new Driver(un, pw, em));
                    }
                }
            } catch (IOException e) {
                Debug.error("UserCredentials.txt BORK " + e.getMessage());
            }
        } else {
            Debug.error("No credentials file ");
        }
        // ORDERS INITALIZED SECOND
        // Below is to create orders and add them to the delivery system alongside ratings
        file = new File(orderFile);
        if (file.exists()){
            try (BufferedReader reader = new BufferedReader(new FileReader(file))){
                String line;
                // For every line in the orders section
                while ((line = reader.readLine()) != null){
                    String[] item = line.split("\\|");

                    // Get all item names in odd spots
                    ArrayList<String> itemName = new ArrayList<>();
                    for(int i = 5; i < item.length; i = i + 2){
                        itemName.add(item[i]);

                    }
                    // Get all item prices in even spots
                    ArrayList<Double> itemCost = new ArrayList<>();
                    for(int i = 6; i < item.length; i = i + 2){
                        itemCost.add(Double.parseDouble(item[i]));
                    }
                    // Add order based on it
                    deliverySystem.addOrder(Integer.parseInt(item[0]), item[1], item[2], item[3], Double.parseDouble(item[4]), itemName, itemCost);
                    
                    // First we need to get their availability and set it based on order status.
                    Driver assignedDriver = deliverySystem.getDriver(item[2]);
                    if (assignedDriver != null && !item[2].equals("None")) {
                        if (item[3].equals("Enroute")) {
                            assignedDriver.setAvailability(false);
                        } else if (item[3].equals("Delivered")) {
                            assignedDriver.setAvailability(true);
                        }
                    }
                    // Next we add ratings for completed orders
                    if (assignedDriver != null && !item[2].equals("None") && item[3].equals("Delivered") && Double.parseDouble(item[4]) > 0.0) {
                        assignedDriver.addRating(Double.parseDouble(item[4]));
                    }
                }
                // Finally sort and load all ready drivers.
                Debug.info("Orders and Drivers loaded ");
                
            } catch (IOException e) {
                Debug.error("Orders.txt BORK " + e.getMessage());
            }
        } else {
            Debug.error("No orders file ");
        }
        deliverySystem.initalize();
    }

    public void saveMenu(){
        // Create a hashmap of all current menu items from the getter
        HashMap<String, MenuItem> currentMenu = menu.getAllMenuItems();
        File file = new File(menuFile);
        if (file.exists()){
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))){
                for (Map.Entry<String, MenuItem> entry : currentMenu.entrySet()) {
                    // For every entry create a line based on data from hashmap
                    String name = entry.getValue().getName();
                    Double price = entry.getValue().getPrice();
                    String desc = entry.getValue().getDescription();
                    String line = name + "|" + price + "|" + desc;
                    writer.write(line);
                    writer.newLine();
                }
                Debug.info("Menu Saved ");

            } catch (IOException e) {
                Debug.error("Menu.txt BORK " + e.getMessage());
            }
        } else {
            Debug.error("No menu file ");
        }
        return;
    }

    public boolean saveCredentials(User user, String originalUsername){
        File file = new File(userFile);
        if (file.exists()){
            List<String> updatedLines = new ArrayList<>();
            boolean userFound = false;
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                while ((line = reader.readLine()) != null) {

                    // For each line, split it into parts. If the section for username matches
                    // Update it and add it to the arraylist, if not, just add the original line to the array list
                    String[] parts = line.split("\\|");
                    // If there is already a username same as the changed one, stop and return
                    if (!parts[0].equals(originalUsername) && parts[0].equals(user.getUsername())){
                        return false;
                    }

                    if (parts.length >= 4 && parts[0].equals(originalUsername)) {
                        String updatedLine = user.getUsername() + "|"
                                + user.getPassword() + "|"
                                + user.getEmail() + "|"
                                + user.role;
                        updatedLines.add(updatedLine);
                        userFound = true;
                        Debug.info("Found User");
                    } else {
                        updatedLines.add(line);
                    }
                }
            } catch (IOException e) {
                Debug.error("UserCredentials.txt BORK " + e.getMessage());
                return false;
            }
            // Once all the lines are copied, with changes, then write them all back, line by line now with the new name
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
                for (String updatedLine : updatedLines) {
                    writer.write(updatedLine);
                    writer.newLine();
                }
                Debug.info("New Credentials Saved ");
            } catch (IOException e) {
                Debug.error("UserCredentials.txt BOR somehow " + e.getMessage());
                return false;
            }
            
        } else {
            Debug.error("No users file ");
            return false;
        }
        return true;
    }

    public void saveOrders() {
        File file = new File(orderFile);
        if (file.exists()) {
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
                for (Order order : deliverySystem.getAllOrders()) {
                    // Create a string builder (Very cool and useful
                    StringBuilder sb = new StringBuilder();
                    // Append ieach part
                    sb
                    .append(order.getOrderId()).append("|")
                    .append(order.getCustomer()).append("|")
                    .append(order.getDriver()).append("|")
                    .append(order.getStatus()).append("|")
                    .append(order.getRating());

                    ArrayList<String> items = order.getItems();
                    ArrayList<Double> costs = order.getCost();
                    // now append each item with its corrosponding cost
                    for (int i = 0; i < items.size(); i++) {
                        double cost = (i < costs.size()) ? costs.get(i) : 0.0;
                        sb.append("|").append(items.get(i)).append("|").append(cost);
                    }
                    // write the line
                    writer.write(sb.toString());
                    // Move to new line like a typewriter
                    writer.newLine();
                }
                Debug.info("Orders Saved ");
            } catch (IOException e) {
                Debug.error("Orders.txt BORK " + e.getMessage());
            }
        } else {
            Debug.error("No orders file ");
        }
    }



}
        
