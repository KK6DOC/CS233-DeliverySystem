import java.io.*;
import java.util.*;

public class FileManager {

    private String menuFile = "Menu.txt";
    private String userFile = "UserCredentials.txt";
    private String orderFile = "Orders.txt"; 
    private String ratingsFile = "Ratings.txt"; 
    
    public FileManager(){
    }

    public void initializeMenu(Menu menu){
        File file = new File(menuFile);
        if (file.exists()){
            try (BufferedReader reader = new BufferedReader(new FileReader(file))){
                String line;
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
                            return new Driver(un, pw, em);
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

    public void initalizeDeliverySystem(DeliverySystem deliverySystem){
        // Below is to create orders and add them to the delivery system
        File file = new File(orderFile);
        if (file.exists()){
            try (BufferedReader reader = new BufferedReader(new FileReader(file))){
                String line;
                while ((line = reader.readLine()) != null){
                    String[] item = line.split("\\|");

                    ArrayList<String> itemName = new ArrayList<>();
                    for(int i = 5; i < item.length; i = i + 2){
                        itemName.add(item[i]);

                    }

                    ArrayList<Double> itemCost = new ArrayList<>();
                    for(int i = 6; i < item.length; i = i + 2){
                        itemCost.add(Double.parseDouble(item[i]));
                    }

                    deliverySystem.addOrder(Integer.parseInt(item[0]), item[1], item[2], item[3], Double.parseDouble(item[4]), itemName, itemCost);
                }
                Debug.info("Orders loaded ");

            } catch (IOException e) {
                Debug.error("Orders.txt BORK " + e.getMessage());
            }
        } else {
            Debug.error("No orders file ");
        }
        return;
    }

    public void saveMenu(Menu menu){
        HashMap<String, MenuItem> currentMenu = menu.getAllMenuItems();
        File file = new File(menuFile);
        if (file.exists()){
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))){
                for (Map.Entry<String, MenuItem> entry : currentMenu.entrySet()) {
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

    public void saveCredentials(User user, String originalUsername){
        File file = new File(userFile);
        if (file.exists()){
            List<String> updatedLines = new ArrayList<>();
            boolean userFound = false;
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String[] parts = line.split("\\|");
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
                return;
            }

            try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
                for (String updatedLine : updatedLines) {
                    writer.write(updatedLine);
                    writer.newLine();
                }
                Debug.info("New Credentials Saved ");
            } catch (IOException e) {
                Debug.error("UserCredentials.txt BOR somehow " + e.getMessage());
            }
            
        } else {
            Debug.error("No users file ");
        }
    }

    public void saveOrders(DeliverySystem deliverySystem) {
        File file = new File(orderFile);
        if (file.exists()) {
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
                for (Order order : deliverySystem.getAllOrders()) {
                    StringBuilder sb = new StringBuilder();
                    sb
                    .append(order.getOrderId()).append("|")
                    .append(order.getCustomer()).append("|")
                    .append(order.getDriver()).append("|")
                    .append(order.getStatus()).append("|")
                    .append(order.getRating());

                    ArrayList<String> items = order.getItems();
                    ArrayList<Double> costs = order.getCost();
                    
                    for (int i = 0; i < items.size(); i++) {
                        double cost = (i < costs.size()) ? costs.get(i) : 0.0;
                        sb.append("|").append(items.get(i)).append("|").append(cost);
                    }

                    writer.write(sb.toString());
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
        
