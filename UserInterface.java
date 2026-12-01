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
        
        
        while (r = true) {
            System.out.println("1. Update/Change Menu. ");
            System.out.println("2. View Orders. ");
            System.out.println("3. Change Info. ");
            System.out.println("4. Logout ");

            int choice = Integer.parseInt(scnr.nextLine());
            switch(choice){
                case 1: AdminUpdateMenu(admin); // WORKS WITH ERROR CHECK
                break;
                case 2: AdminViewOrders(admin);
                break;
                case 3: UpdateInfo(admin); 
                break;
                case 4: return;
                default: System.out.println("=!= Please try again with a vaild number.");
            }
        }
    }
    
    private void AdminUpdateMenu(User admin){
        boolean r = true;
        System.out.println("=== What would you like to modify about the menu:");
        while (r = true) {
            System.out.println("1. Add Menu Item. ");
            System.out.println("2. Update Menu Item. ");
            System.out.println("3. Remove Menu Item. ");
            System.out.println("4. Return. ");

            int choice = Integer.parseInt(scnr.nextLine());
            switch(choice){
                case 1: UIAddMenuItem();
                break;
                case 2: UIUpdateMenuItem();
                break;
                case 3: UIRemoveMenuItem();
                break;
                case 4: return;
                default: System.out.println("=!= Please try again with a valid number.");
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

    private void AdminViewOrders(User admin){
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
    private void DriverInterface(User driver){
        System.out.println("Welcome " + driver.getUsername() + ", what would you like to do: ");
        boolean r = true;


        while (r = true) {
            System.out.println("1. Update/Change Menu. ");
            System.out.println("1. View Orders. ");
            System.out.println("3. Change Info. ");
            System.out.println("4. Logout ");
            
            int choice = Integer.parseInt(scnr.nextLine());
            switch(choice){
                case 1:
                break; 
                case 2: 
                break; 
                case 3: 
                break; 
                case 4: return;
                default: System.out.println("Please try again with a number.");
            }
        }
    }
    
    // LIST OF ALL CUSTOMER MENU METHODS
    private void CustomerInterface(User customer){
        System.out.println("Welcome " + customer.getUsername() + ", what would you like to do: ");
        boolean r = true;

        System.out.println("1. Update/Change Menu. ");
        System.out.println("1. View Orders. ");
        System.out.println("3. Change Info. ");
        System.out.println("4. Logout ");
        
        int choice = Integer.parseInt(scnr.nextLine());
        while (r = true) {
            switch(choice){
                case 1: 
                break;
                case 2: 
                break;
                case 3: 
                break;
                case 4: return;
                default: System.out.println("Please try again with a number.");
            }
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
}
