/**
 * A customer who browses stores, orders from one store at a time with an
 * optional tip, cancels before the store starts cooking, reorders past meals,
 * and rates both the driver and the store after delivery. Customers are the
 * only role that can sign up without an admin (stores can sign up too, but
 * must be approved before customers see them).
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
        System.out.println("\n1. Browse stores\n2. Place order\n3. Order history"
                + "\n4. Rate delivery (driver and store)\n5. Cancel order (before the store starts it)\n6. Change profile"
                + "\n7. Search stores and food\n8. Order again\n9. Activity\n0. Log out");
    }
}
