/**
 * A customer, the person ordering food.
 *
 * <p>Customers browse stores, order from one store at a time (with an optional tip),
 * can cancel until the store starts cooking, can order a past meal again, and rate
 * the driver and the store separately once the food arrives. Customers are the only
 * role anyone can sign up as without an admin. Stores can sign up too, but they stay
 * hidden until an admin approves them.
 */
public class Customer extends User {
    // Creates a customer. Used when loading customers.txt and when someone signs up.
    public Customer(String username, String passwordHash, String email) {
        super(username, passwordHash, email);
    }

    // Tells the app to open the customer dashboard.
    @Override
    public String getRole() {
        return "Customer";
    }

    // Prints the customer's numbered menu for the terminal version.
    @Override
    public void viewOptions() {
        System.out.println("\n1. Browse stores\n2. Place order\n3. Order history"
                + "\n4. Rate delivery (driver and store)\n5. Cancel order (before the store starts it)\n6. Change profile"
                + "\n7. Search stores and food\n8. Order again\n9. Activity\n0. Log out");
    }
}
