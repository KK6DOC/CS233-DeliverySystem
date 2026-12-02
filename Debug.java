public class Debug {
    
    // Change to see debug messages.
    public static boolean messages = false;

    public static void info(String message) {
        // Prints a info message.
        if (messages) {
            System.out.println("INFO: " + message);
        }
    }
    public static void error(String message) {
        // Prints a error message.
        if (messages) {
            System.out.println("ERROR: " + message);
        }
    }

    
}
