public class Main {
    public static void main(String[] args) {
        // Order of things to be done when the program starts.
        // 1. Start the File manager so items can be loaded and saved.
        // 2. initalize the menu with all items from Menu.txt
            // Here we can test if a generic item is found.
        // 3. Initalize the Delivery System, with all items from Orders.txt, and all Registerd Drivers
        // 4. Launch the  CLI, so a user can now interact.



        // 1:
        FileManager fileManager= new FileManager();

        // 2:
        Menu menu = new Menu();
        fileManager.initializeMenu(menu);
        if (menu.getMenuItem("Burgor") != null) {
            System.out.println("INFO: Generic Menu Item Present");
        } else {
            System.out.println("INFO: Generic Menu Item Missing");
        }

        // 3: 
        DeliverySystem deliverySystem = new DeliverySystem();
        fileManager.initalizeDeliverySystem(deliverySystem);
        if (deliverySystem.getOrder(0).getCustomer().equals("James")){
            System.out.println("INFO: Generic Order Item Present");
        } else {
            System.out.println("INFO: Generic ORder Item Missing");
        }

        // 4:
        UserInterface cli = new UserInterface(fileManager, menu, deliverySystem);

        
    }
}
