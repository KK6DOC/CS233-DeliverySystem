public class Debug {
    
    public static boolean messages = false;

    public static void info(String message) {
        if (messages) {
            System.out.println("INFO: " + message);
        }
    }

    public static void error(String message) {
        if (messages) {
            System.out.println("ERROR: " + message);
        }
    }

    
}
