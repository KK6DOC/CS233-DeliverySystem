import java.util.HashMap;
import java.util.Map;

public class Menu {
    
    private HashMap<String, MenuItem> menu;
    
    public Menu() {
        this.menu = new HashMap<>();
    }
    public void addMenuItem(String foodName, double price, String description) {
        // Adds a menu item
        menu.put(foodName, new MenuItem(foodName, price, description));
        Debug.info("Added " + foodName);
    }
    public void removeMenuItem(String foodName){
        // Removes menu item based on name
        if (menu.remove(foodName) != null) { 
            Debug.info("Removed " + foodName);    
        } else {
            Debug.info("Not Found ");    
        }
    }
    public void updateMenuItem(String foodName, double price, String description){
        // updates menu item based on name
        MenuItem item = menu.get(foodName);
        if (item != null){
            item.setPrice(price);
            item.setDescription(description);
            Debug.info("Updated " + foodName);
        } else {
            Debug.info("Not Found ");
        }
    }
    public double getItemPrice(String foodName) {
        // Gets price based on name
        MenuItem item = menu.get(foodName);
        if (item != null){
            return item.getPrice();
        } else {
            return 0.0;
        }
    }
    public MenuItem getMenuItem(String foodName) {
        // Gets the MenuItem objects
        return menu.get(foodName);
    }
    public HashMap<String, MenuItem> getAllMenuItems(){
        // Gets the Menu
        return menu;
    }
    public void viewMenuItems() {
        // Prints out list of item in the menu
        if (menu.isEmpty()) {
            System.out.println("=!= Menu Empty.");
            return;
        }
        System.out.println("=v= Full Resturant Menu ===");
        for (Map.Entry<String, MenuItem> entry : menu.entrySet()) {
            MenuItem item = entry.getValue();
            System.out.println(" - " + item.getName() + "|" + item.getPrice() + "|" + item.getDescription());
        }
        System.out.println("===");
    }



}
