/**
 * A customer who browses the menu, places and cancels orders, reorders past
 * meals, and rates drivers after delivery. Customers are the only role that can
 * sign up without an admin.
 */
public class Customer extends User {
    // Creates a customer from a saved user record.
    public Customer(String username, String passwordHash, String email) {
        super(username, passwordHash, email);
    }

    // Identifies the customer dashboard.
    @Override
    public String getRole() {
        return "Customer";
    }

    // Shows the options a customer can use.
    @Override
    public void viewOptions() {
        System.out.println("\n1. View menu\n2. Place order\n3. Order history"
                + "\n4. Rate delivery\n5. Cancel order (before delivery starts)\n6. Change profile"
                + "\n7. Search menu\n8. Order again\n9. Activity\n0. Log out");
    }
}
