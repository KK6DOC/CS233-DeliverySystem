/**
 * The platform administrator. Admins approve, suspend, and reinstate stores,
 * create accounts for any role, and see every order, driver, sales report, and
 * activity entry. Admins can view any store's menu but cannot change it; each
 * store manages its own menu.
 */
public class Admin extends User {
    // Creates an admin from a saved user record.
    public Admin(String username, String passwordHash, String email) {
        super(username, passwordHash, email);
    }

    // Identifies the admin dashboard.
    @Override
    public String getRole() {
        return "Admin";
    }

    // Shows the options an admin can use.
    @Override
    public void viewOptions() {
        System.out.println("\n1. Stores\n2. Approve or reinstate a store\n3. Suspend a store\n4. View a store's menu"
                + "\n5. All orders\n6. Add user\n7. View drivers\n8. Change profile\n9. Activity"
                + "\n10. Sales report\n0. Log out");
    }
}
