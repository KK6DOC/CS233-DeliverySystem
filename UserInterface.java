import java.io.*;
import java.util.*;

public class UserInterface {

    private Scanner scnr;
    private FileManager fileManager;
    private Menu menu;
    private DeliverySystem deliverySystem;
    
    public UserInterface(FileManager fileManager, Menu menu, DeliverySystem deliverySystem){
        this.fileManager = fileManager;
        this.menu = menu;
        this.deliverySystem = deliverySystem;

        this.scnr = new Scanner(System.in);
        System.out.println("=== Welcome to the Delivery Managment System. ");   
        LoginInterface();
        System.out.println("=X= Progam Exited ");
    }

    private void LoginInterface(){
        System.out.println("=v= Please enter your credentials below. ");

        while (true) {
            System.out.print("> Username: ");
            String username = scnr.nextLine();
            if (username.equals("DONE")){
                break;
            }
            System.out.print("> Password: ");
            String password = scnr.nextLine();

            User user = fileManager.loginChecker(username, password);
            if (user != null) {
                switch (user.role){
                    case "Admin" : AdminInterface(user);
                    break;
                    case "Driver" : DriverInterface(user);
                    break;
                    case "Customer" : CustomerInterface(user);
                    break;
                    default : break;
                }
            }
            System.out.println("=!= Login In or Type 'DONE' to leave");
        }
    }
    
    // LIST OF ALL ADMIN MENU METHODS
    private void AdminInterface(User admin){
        System.out.println("=v= Welcome " + admin.getUsername() + ", what would you like to do: ");
        boolean r = true;
        
        while (r == true) {
            System.out.println("1. Update/Change Menu. ");
            System.out.println("2. View Orders. ");
            System.out.println("3. Change Info. ");
            System.out.println("4. Logout ");
            System.out.print("> ");

            int choice = Integer.parseInt(scnr.nextLine());
            switch(choice){
                case 1: AdminUpdateMenu();
                break;
                case 2: AdminViewOrders();
                break;
                case 3: UpdateInfo(admin); 
                break;
                case 4: return;
                default: System.out.println("=!= Please try again with a vaild number.");
            }
        }
    }
    
    private void AdminUpdateMenu(){
        System.out.println("=== What would you like to modify about the menu:");
        while (true) {
            
            System.out.println("1. View Menu. ");
            System.out.println("2. Add Menu Item. ");
            System.out.println("3. Update Menu Item. ");
            System.out.println("4. Remove Menu Item. ");
            System.out.println("5. Return. ");
            System.out.print("> ");

            int choice = Integer.parseInt(scnr.nextLine());
            switch(choice){
                case 1:
                    menu.viewMenuItems();
                    break;
                case 2: 
                    UIAddMenuItem();
                    break;
                case 3: 
                    UIUpdateMenuItem();
                    break;
                case 4: 
                    UIRemoveMenuItem();
                    break;
                case 5: 
                    return;
                default: 
                    System.out.println("=!= Please try again with a valid number.");
            }
        }
    }

    private void UIAddMenuItem(){
        System.out.println("=+= Creating new Menu item.");

        // First add the Item Name. check if its "Valid"
        System.out.print("> Enter the item name: ");
        String itemName = scnr.nextLine();
        if (itemName.contains("|")){
            System.out.println("=!= Please Try Again.");
            Debug.error("Contained '|'");
            return;
        }
        // Then add the price, check if its "Valid"
        System.out.print("> Enter the item price: ");
        Double itemPrice;
        try {
            itemPrice = Double.parseDouble(scnr.nextLine());
        } catch (Exception e){
            System.out.println("=!= Please Try Again.");
            Debug.error("Double was invalid");
            return;
        }
        // Then add description, check if its "Valid"
        System.out.print("> Enter the item description: ");
        String itemDesciption = scnr.nextLine();
        if (itemDesciption.contains("|")){
            System.out.println("=!= Please Try Again.");
            Debug.error("Contained '|'");
            return;
        }
        // If there is any other issue, check
        try {
            menu.addMenuItem(itemName, itemPrice, itemDesciption);
        } catch (Exception e){
            System.out.println("=!= Please Try Again.");
            Debug.error("Issues Adding Item");
        }
        // Save if no Errors
        System.out.println("=== " + itemName + " added to menu.");
        fileManager.saveMenu();
    }

    private void UIUpdateMenuItem(){
        System.out.println("=== Updating Menu item.");
        // Get Item Name
        System.out.print("> Enter the item name: ");
        String itemName = scnr.nextLine();
        // Check new Item Price
        System.out.print("> Enter the new item price: ");
        Double itemPrice;
        try {
            itemPrice = Double.parseDouble(scnr.nextLine());
        } catch (Exception e){
            System.out.println("=!= Please Try Again.");
            Debug.error("Double was invalid");
            return;
        }
        // Check new Item Description
        System.out.print("> Enter the new item description: ");
        String itemDesciption = scnr.nextLine();
        if (itemDesciption.contains("|")){
            System.out.println("=!= Please Try Again.");
            Debug.error("Contained '|'");
            return;
        }
        // If there is any other issue, check
        try {
            menu.updateMenuItem(itemName, itemPrice, itemDesciption);
        } catch (Exception e){
            System.out.println("=!= Menu Item to update not found");
            Debug.error("Issues Updating Item");
        }
        // Save if no Errors
        System.out.println("=== " + itemName + " updated on menu.");
        fileManager.saveMenu();
    }

    private void UIRemoveMenuItem(){
        System.out.println("=-= Removing Menu item.");
        // Get item name
        System.out.print("> Enter the item name: ");
        String itemName = scnr.nextLine();

        // Try to remove
        try {
            menu.removeMenuItem(itemName);
        } catch (Exception e){
            System.out.println("=!= Menu item to remove not found.");
            Debug.error("Issues Removing Item");
        }
        // Save Menu Changes
        System.out.println("=== " + itemName + " removed from menu.");
        fileManager.saveMenu();
    }

    private void AdminViewOrders(){
        boolean end = false;
        System.out.println("=== Start of Orders List === ");
        for (int i = 0; end == false; i++){
            if (deliverySystem.getOrder(i) != null){
                deliverySystem.getOrder(i).printOrder();
            } else {
                end = true;
            }
        }
        System.out.println("=== End of Orders List === ");
    }

    // LIST OF ALL DRIVER MENU METHODS
    private void DriverInterface(User user){
        Driver driver = (Driver) user;
        System.out.println("=v= Welcome " + driver.getUsername() + ", what would you like to do: ");

        while (true) {
            System.out.println("1. View Menu ");
            System.out.println("2. View Current Order ");
            System.out.println("3. Deliver Current Order ");
            System.out.println("4. View Order Delivery History ");
            System.out.println("5. View Average Rating ");
            System.out.println("6. Change Info ");
            System.out.println("7. Logout ");
            System.out.print("> ");
            
            int choice = Integer.parseInt(scnr.nextLine());
            switch (choice) {
                case 1:
                    menu.viewMenuItems();
                    break;
                case 2:
                    UIViewCurrentOrder(driver);
                    break;
                case 3:
                    UIDeliverCurrentOrder(driver);
                    break;
                case 4:
                    UIViewDriverHistory(driver);
                    break;
                case 5:
                    UIViewDriverRating(driver);
                    break;
                case 6:
                    UpdateInfo(driver);
                    break;
                case 7:
                    return;
                default:
                    System.out.println("=!= Please try again with a valid number.");
            }
        }
    }

    private void UIViewCurrentOrder(Driver driver) {
        System.out.println("=== Current Active Order ===");
        // Chech if the current delivery driver name has a enroute order associated
        Order current = deliverySystem.getCurrentDriverOrder(driver.getUsername());
        // If not, say no order, else, print order details
        if (current == null) {
            System.out.println("=!= No order to deliver.");
        } else {
            printOrderDetails(current);
        }
    }

    private void UIDeliverCurrentOrder(Driver driver) {
        Order current = deliverySystem.getCurrentDriverOrder(driver.getUsername());
        try {
            if (current == null) {
                System.out.println("=+= No active order. Assigning next pending order...");
                deliverySystem.assignOrdersToDrivers();
            } else {
                deliverySystem.completeOrder(current, driver);
            }
            fileManager.saveOrders();
        } catch (Exception e) {
            Debug.error("Issues Updating Delivery Status");
        }
        System.out.println("=== Order #" + current.getOrderId() + " has been delivered");
    }

    private void UIViewDriverHistory(Driver driver) {
        System.out.println("=== Delivery History ===");
        ArrayList<Order> history = deliverySystem.getDriverHistory(driver.getUsername());
        if (history.isEmpty()) {
            System.out.println("=!= No completed deliveries found.");
            return;
        }
        for (Order o : history) {
            printOrderDetails(o);
        }
    }

    private void UIViewDriverRating(Driver driver) {
        System.out.println("=== Average Rating ===");
        System.out.println("Current Average Rating is " + driver.getAverageRating() + " stars.");
    }

    // LIST OF ALL CUSTOMER MENU METHODS
    private void CustomerInterface(User user) {
        Customer customer = (Customer) user;
        System.out.println("=v= Welcome " + customer.getUsername() + ", what would you like to do: ");
        

        while (true) {
            System.out.println("1. View Menu ");
            System.out.println("2. Place Order ");
            System.out.println("3. View Order History ");
            System.out.println("4. Rate Driver ");
            System.out.println("5. Change Info ");
            System.out.println("6. Logout ");
            System.out.print("> ");

            int choice = Integer.parseInt(scnr.nextLine());
            switch (choice) {
                case 1:
                    menu.viewMenuItems();
                    break;
                case 2:
                    UIPlaceOrder(customer);
                    break;
                case 3:
                    UIViewCustomerOrders(customer);
                    break;
                case 4:
                    UIRateDriver(customer);
                    break;
                case 5:
                    UpdateInfo(customer);
                    break;
                case 6:
                    return;
                default:
                    System.out.println("=!= Please try again with a valid number.");
            }
        }
    }
    
    private void UIPlaceOrder(Customer customer) {
        ArrayList<String> itemNames = new ArrayList<>();
        ArrayList<Double> itemCosts = new ArrayList<>();

        menu.viewMenuItems();
        System.out.println("=== Enter item names one at a time (type 'DONE' to finish)");
        
        while (true) {
            System.out.print("> Type item name: ");
            String itemName = scnr.nextLine().trim();

            if (itemName.equals("DONE")) {
                break;
            }

            MenuItem menuItem = menu.getMenuItem(itemName);
            if (menuItem == null) {
                System.out.println("=!= Item not found on menu.");
                continue;
            }

            itemNames.add(menuItem.getName());
            itemCosts.add(menuItem.getPrice());
            System.out.println("=+= Added " + menuItem.getName() + " ($" + menuItem.getPrice() + ")");
        }

        if (itemNames.isEmpty()) {
            System.out.println("=!= Order cancelled because no items were added.");
            return;
        }

        int newOrderId = deliverySystem.getAllOrders().size();
        deliverySystem.addOrder(newOrderId, customer.getUsername(), itemNames, itemCosts);
        fileManager.saveOrders();
        System.out.println("=+= Order #" + newOrderId + " placed successfully!");
    }

    private void UIViewCustomerOrders(Customer customer) {
        ArrayList<Order> orders = deliverySystem.getCustomerHistory(customer.getUsername());
        if (orders.isEmpty()) {
            System.out.println("=== You have no orders yet.");
            return;
        }
        System.out.println("=v= Your Orders ===");
        for (Order o : orders) {
            o.printOrder();
        }
    }

    private void UIRateDriver(Customer customer) {
        // First Create a list of orders and one of ones we can rate.
        ArrayList<Order> orders = deliverySystem.getCustomerHistory(customer.getUsername());
        List<Order> rateableOrders = new ArrayList<>();
        // Go though all our orders and grab the ones where the rating is Delivered, with a driver and not already rated 
        for (Order o : orders) {
            if (o.getStatus().equals("Delivered") && !o.getDriver().equals("None") && o.getRating() <= 0.0) {
                rateableOrders.add(o);
            }
        }
        // Print if there is no orders
        if (rateableOrders.isEmpty()) {
            System.out.println("=!= You have no unrated delivered orders.");
            return;
        }
        // Print all ratable orders
        System.out.println("=== Delivered Orders Ready to Rate ===");
        for (Order o : rateableOrders) {
            o.printOrder();
        }
        // Enter Order ID
        System.out.print("> Enter Order ID to rate: ");
        int orderId = Integer.parseInt(scnr.nextLine());
        // Now we grab the order with the right id
        Order targetOrder = null;
        for (Order o : rateableOrders) {
            if (o.getOrderId() == orderId) {
                targetOrder = o;
                break;
            } 
        }
        if (targetOrder == null){
            System.out.println("=!= No Matching Order");
            return;
        }
        // Now we ask for the rating from 1-5 stars
        System.out.print("> Enter rating (1 to 5 stars): ");
        double rating = Double.parseDouble(scnr.nextLine());
        if (rating < 1.0 || rating > 5.0) {
            System.out.println("=!= Rating must be between 1.0 and 5.0.");
            return;
        }
        // Now set the rating for the driver and the order
        targetOrder.setRating(rating);
        deliverySystem.getDriver(targetOrder.getDriver()).addRating(rating);
        deliverySystem.insertDriverIntoReadyStack(deliverySystem.getDriver(targetOrder.getDriver()));

        fileManager.saveOrders();
        System.out.println("=== Rated driver " + targetOrder.getDriver() + " " + rating + " stars.");
    }

    // LIST OF ALL GENERIC MENU METHODS
    private void UpdateInfo(User user){
        String originalname = user.getUsername();
        String originalpassword = user.getPassword();
        String orignalemail = user.getEmail();
        boolean r = true;
        System.out.println("=!= Updating user info, What would you like to change");
        while (r == true) {
            System.out.println("1. Username ");
            System.out.println("2. Email ");
            System.out.println("3. Password ");
            System.out.println("4. Return and save changes ");
            System.out.println("5. Exit without changes ");
            System.out.print("> ");
            
            int choice = Integer.parseInt(scnr.nextLine());
            switch(choice){
                case 1: 
                    if (r){
                        System.out.println("=!= Functionality not Implemented.");
                    } else {
                        // CURRENTLY NOT IMPLEMENTED !!!!!!!!!!!!!!!
                        System.out.println("=!= Updating Username");
                        System.out.print("> Enter new username: ");
                        String username = scnr.nextLine();
                        if (username.contains("|")){
                            System.out.println("=!= Invalid Please Try Again.");
                            Debug.error("Contained '|'");
                            break;
                        }
                        System.out.println("=== Entered");
                        user.setUsername(username);
                    }
                    break;
                case 2:                     
                    System.out.println("=!= Updating Email");
                    System.out.print("> Enter new Email: ");
                    String email = scnr.nextLine();
                    if (email.contains("|")){
                        System.out.println("=!= Invalid Please Try Again.");
                        Debug.error("Contained '|'");
                        break;
                    }
                    System.out.println("=== Entered");
                    user.setEmail(email);
                    break;
                case 3:                     
                    System.out.println("=!= Updating Password");
                    System.out.print("> Enter new Password: ");
                    String password = scnr.nextLine();
                    if (password.contains("|")){
                        System.out.println("=!= Invalid Please Try Again.");
                        Debug.error("Contained '|'");
                        break;
                    }
                    System.out.println("=== Entered");
                    user.setPassword(password);
                    break;
                case 4: 
                    if (fileManager.saveCredentials(user, originalname)){
                        return;
                    } else {
                        System.out.println("=!= Username taken, Please Try Again.");
                        user.setUsername(originalname);
                        break;
                    }
                case 5:
                    user.setUsername(originalname);
                    user.setPassword(originalpassword);
                    user.setEmail(orignalemail);
                    return;
                default: 
                    System.out.println("=!= Please try again with a valid number.");
                    break;
            }
        }
    }

    private void printOrderDetails(Order order) {
        order.printOrder();
    }
}
