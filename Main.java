public class Main {
    public static void main(String[] args) {
        // Order of things to be done when the program starts.
        // 1. Start the File manager so items can be loaded and saved.
        // 2. initalize the menu with all items from Menu.txt
            // Here we can test if a generic item is found.
        // 3. Initalize the Delivery System, with all items from Orders.txt, and all Registerd Drivers
        // 4. Launch the  CLI, so a user can now interact.

        Debug.messages = false;

        // 1:
        Menu menu = new Menu();
        DeliverySystem deliverySystem = new DeliverySystem();
        FileManager fileManager= new FileManager(menu, deliverySystem);

        // 2:
        fileManager.initializeMenu();
        if (menu.getMenuItem("Burgor") != null) {
            Debug.info("Generic Menu Item Present");
        } else {
            Debug.info("Generic Menu Item Missing");
        }

        // 3: 
        fileManager.initalizeDeliverySystem();
        if (deliverySystem.getOrder(0).getCustomer().equals("James")){
            Debug.info("Generic Order Item Present");
        } else {
            Debug.info("Generic ORder Item Missing");
        }

        // 4:
        UserInterface cli = new UserInterface(fileManager, menu, deliverySystem);

        
    }
}
