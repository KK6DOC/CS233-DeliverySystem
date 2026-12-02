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

        System.out.println("> Username: ");
        String username = scnr.nextLine();
        System.out.println("> Password: ");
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
                case null : ;
                break;
                default : ;
            }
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

            int choice = Integer.parseInt(scnr.nextLine());
            switch(choice){
                case 1: AdminUpdateMenu(); // WORKS WITH ERROR CHECK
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
        boolean r = true;
        System.out.println("=== What would you like to modify about the menu:");
        while (r == true) {
            System.out.println("1. Add Menu Item. ");
            System.out.println("2. Update Menu Item. ");
            System.out.println("3. Remove Menu Item. ");
            System.out.println("4. Return. ");

            int choice = Integer.parseInt(scnr.nextLine());
            switch(choice){
                case 1: 
                    UIAddMenuItem();
                    break;
                case 2: 
                    UIUpdateMenuItem();
                    break;
                case 3: 
                    UIRemoveMenuItem();
                    break;
                case 4: 
                    return;
                default: 
                    System.out.println("=!= Please try again with a valid number.");
            }
        }
    }

    private void UIAddMenuItem(){
        System.out.println("=+= Creating new Menu item.");

        System.out.println("> Enter the item name:");
        String itemName = scnr.nextLine();

        System.out.println("> Enter the item price:");
        Double itemPrice = Double.parseDouble(scnr.nextLine());

        System.out.println("> Enter the item description:");
        String itemDesciption = scnr.nextLine();

        try {
            menu.addMenuItem(itemName, itemPrice, itemDesciption);
        } catch (Exception e){
            Debug.error("Issues Adding Item");
        }

        fileManager.saveMenu(menu);
    }

    private void UIUpdateMenuItem(){
        System.out.println("=== Updating Menu item.");
    
        System.out.println("> Enter the item name:");
        String itemName = scnr.nextLine();

        System.out.println("? Enter the new item price:");

        Double itemPrice = Double.parseDouble(scnr.nextLine());

        System.out.println("> Enter the new item description:");
        String itemDesciption = scnr.nextLine();

        try {
            menu.updateMenuItem(itemName, itemPrice, itemDesciption);
        } catch (Exception e){
            Debug.error("Issues Updating Item");
        }
        fileManager.saveMenu(menu);
    }

    private void UIRemoveMenuItem(){
        System.out.println("=-= Removing Menu item.");

        System.out.println("> Enter the item name:");
        String itemName = scnr.nextLine();

        try {
            menu.removeMenuItem(itemName);
        } catch (Exception e){
            Debug.error("Issues Removing Item");
        }
        fileManager.saveMenu(menu);
    }

    private void AdminViewOrders(){
        boolean end = false;
        System.out.println("=== Start of Orders List === ");
        for (int i = 0; end == false; i++){
            if (deliverySystem.getOrder(i) != null){
                System.out.println(
                    deliverySystem.getOrder(i).getOrderId() + ", " +
                    deliverySystem.getOrder(i).getCustomer() + ", " +
                    deliverySystem.getOrder(i).getDriver() + ", " +
                    deliverySystem.getOrder(i).getStatus()+ ", " +
                    deliverySystem.getOrder(i).getItems() + ", " +
                    deliverySystem.getOrder(i).getCost() + ", " +
                    ""
                );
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
        boolean r = true;

        while (r == true) {
            System.out.println("1. View Current Order ");
            System.out.println("2. Pick Up / Deliver Current Order ");
            System.out.println("3. View Delivery History ");
            System.out.println("4. View Average Rating ");
            System.out.println("5. Change Info. ");
            System.out.println("6. Logout ");
            
            int choice = Integer.parseInt(scnr.nextLine());
            switch (choice) {
                case 1:
                    UIViewCurrentOrder(driver);
                    break;
                case 2:
                    UIDeliverCurrentOrder(driver);
                    break;
                case 3:
                    UIViewDriverHistory(driver);
                    break;
                case 4:
                    UIViewDriverRating(driver);
                    break;
                case 5:
                    UpdateInfo(driver);
                    break;
                case 6:
                    r = false;
                    break;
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
                current = deliverySystem.assignNextOrderToDriver(driver.getUsername());
                if (current == null) {
                    System.out.println("=!= No pending orders available right now.");
                    return;
                }
                System.out.println("=+= Order #" + current.getOrderId() + " is now Enroute!");
                printOrderDetails(current);
            } else {
                System.out.println("> Mark Order #" + current.getOrderId() + " as Delivered? (y/n):");
                String confirm = scnr.nextLine().trim().toLowerCase();
                if (confirm.equals("y") || confirm.equals("yes")) {
                    current.setStatus("Delivered");
                    driver.setAvailabiliy(true);
                    System.out.println("=+= Order #" + current.getOrderId() + " marked as Delivered!");
                } else {
                    System.out.println("=-= Delivery not completed.");
                }
            }
            fileManager.saveOrders(deliverySystem);
        } catch (Exception e) {
            Debug.error("Issues Updating Delivery Status");
        }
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
        System.out.printf("Current Average Rating: %.2f / 5.00%n", driver.getAverageRating());
    }

    // LIST OF ALL CUSTOMER MENU METHODS
    private void CustomerInterface(User user) {
        Customer customer = (Customer) user;
        System.out.println("=v= Welcome " + customer.getUsername() + ", what would you like to do: ");
        boolean r = true;

        while (r == true) {
            System.out.println("1. Place Order ");
            System.out.println("2. View Order History ");
            System.out.println("3. Rate Driver ");
            System.out.println("4. Cancel Order ");
            System.out.println("5. Change Info ");
            System.out.println("6. Logout ");

            int choice = Integer.parseInt(scnr.nextLine());
            switch (choice) {
                case 1:
                    UIPlaceOrder(customer);
                    break;
                case 2:
                    UIViewCustomerOrders(customer);
                    break;
                case 3:
                    UIRateDriver(customer);
                    break;
                case 4:
                    UICancelOrder(customer);
                    break;
                case 5:
                    UpdateInfo(customer);
                    break;
                case 6:
                    r = false;
                    break;
                default:
                    System.out.println("=!= Please try again with a valid number.");
            }
        }
    }
    
    private void UIPlaceOrder(Customer customer) {
        System.out.println("=+= Placing New Order.");
        menu.viewMenuItems();

        ArrayList<String> selectedNames = new ArrayList<>();
        ArrayList<Double> selectedCosts = new ArrayList<>();

        boolean adding = true;
        while (adding == true) {
            System.out.println("> Enter item name to add (or type 'DONE' to finish):");
            String input = scnr.nextLine().trim();
            if (input.equalsIgnoreCase("DONE")) {
                adding = false;
            } else {
                MenuItem item = menu.getMenuItem(input);
                if (item != null) {
                    selectedNames.add(item.getName());
                    selectedCosts.add(item.getPrice());
                    System.out.println("=+= Added " + item.getName() + " ($" + item.getPrice() + ")");
                } else {
                    System.out.println("=!= Item not found on menu. Check spelling and try again.");
                }
            }
        }

        if (selectedNames.isEmpty()) {
            System.out.println("=-= Order cancelled (no items selected).");
            return;
        }

        try {
            int newOrderId = deliverySystem.getAllOrders().size();
            deliverySystem.addOrder(newOrderId, customer.getUsername(), selectedNames, selectedCosts);
            fileManager.saveOrders(deliverySystem);
            Order created = deliverySystem.getOrder(newOrderId);
            System.out.println("=+= Order #" + newOrderId + " placed! Total: $" + created.calculateTotalCost());
        } catch (Exception e) {
            Debug.error("Issues Placing Order");
        }
    }

    private void UIViewCustomerOrders(Customer customer) {
        System.out.println("=== Your Order History ===");
        ArrayList<Order> orders = deliverySystem.getOrdersByCustomer(customer.getUsername());
        if (orders.isEmpty()) {
            System.out.println("=!= You have no orders yet.");
            return;
        }
        for (Order o : orders) {
            printOrderDetails(o);
        }
    }

    private void UIRateDriver(Customer customer) {
        System.out.println("=== Rate a Driver ===");
        ArrayList<Order> orders = deliverySystem.getOrdersByCustomer(customer.getUsername());
        ArrayList<Order> rateable = new ArrayList<>();

        for (Order o : orders) {
            if (o.getStatus().equals("Delivered") && !o.getDriver().equals("None")) {
                rateable.add(o);
                printOrderDetails(o);
            }
        }

        if (rateable.isEmpty()) {
            System.out.println("=!= You have no delivered orders eligible for rating.");
            return;
        }

        try {
            System.out.println("> Enter the Order ID to rate:");
            int orderId = Integer.parseInt(scnr.nextLine());

            Order target = null;
            for (Order o : rateable) {
                if (o.getOrderId() == orderId) {
                    target = o;
                    break;
                }
            }

            if (target == null) {
                System.out.println("=!= Order ID not found in your delivered orders.");
                return;
            }

            System.out.println("> Enter rating (1.0 to 5.0) for driver " + target.getDriver() + ":");
            double rating = Double.parseDouble(scnr.nextLine());
            if (rating < 1.0 || rating > 5.0) {
                System.out.println("=!= Rating must be between 1.0 and 5.0.");
                return;
            }

            target.setRating(rating);
            fileManager.saveOrders(deliverySystem);
            System.out.println("=+= Rated driver " + target.getDriver() + " " + rating + " stars for Order #" + target.getOrderId() + ".");
        } catch (Exception e) {
            Debug.error("Issues Rating Driver");
        }
    }

    private void UICancelOrder(Customer customer) {
        System.out.println("=-= Cancel a Pending Order.");
        ArrayList<Order> orders = deliverySystem.getOrdersByCustomer(customer.getUsername());
        ArrayList<Order> pending = new ArrayList<>();

        for (Order o : orders) {
            if (o.getStatus().equals("Pending")) {
                pending.add(o);
                printOrderDetails(o);
            }
        }

        if (pending.isEmpty()) {
            System.out.println("=!= You have no Pending orders that can be cancelled.");
            return;
        }

        try {
            System.out.println("> Enter the Order ID to cancel:");
            int orderId = Integer.parseInt(scnr.nextLine());

            Order toCancel = null;
            for (Order o : pending) {
                if (o.getOrderId() == orderId) {
                    toCancel = o;
                    break;
                }
            }

            if (toCancel == null) {
                System.out.println("=!= Order ID not found in your pending orders.");
                return;
            }

            toCancel.setStatus("Cancelled");
            fileManager.saveOrders(deliverySystem);
            System.out.println("=-= Order #" + toCancel.getOrderId() + " has been cancelled.");
        } catch (Exception e) {
            Debug.error("Issues Cancelling Order");
        }
    }
    
    // LIST OF ALL GENERIC MENU METHODS
    private void UpdateInfo(User user){
        String originalname = user.getUsername();
        boolean r = true;
        System.out.println("=!= Updating user info, What would you like to change");
        while (r == true) {
            System.out.println("1. Username ");
            System.out.println("2. Email ");
            System.out.println("3. Password ");
            System.out.println("4. Return and save changes ");

            int choice = Integer.parseInt(scnr.nextLine());
            switch(choice){
                case 1: 
                    System.out.println("=!= Updating Username");
                    System.out.println("> Enter new username:");
                    user.setUsername(scnr.nextLine());
                    break;
                case 2:                     
                    System.out.println("=!= Updating Email");
                    System.out.println("> Enter new Email");
                    user.setEmail(scnr.nextLine());
                    break;
                case 3:                     
                    System.out.println("=!= Updating Password");
                    System.out.println("> Enter new Password");
                    user.setPassword(scnr.nextLine());
                    break;
                case 4: 
                    fileManager.saveCredentials(user, originalname);
                    r = false;
                    break;
                default: System.out.println("=!= Please try again with a valid number.");
            }
        }
    }

    private void printOrderDetails(Order o) {
        System.out.println(
            "Order #" + o.getOrderId() +
            " | Customer: " + o.getCustomer() +
            " | Driver: " + o.getDriver() +
            " | Status: " + o.getStatus() +
            " | Items: " + o.getItems() +
            " | Total: $" + o.calculateTotalCost() +
            " | Rating: " + o.getRating()
        );
    }
}
