/**
 * The admin account, the person who runs the platform.
 *
 * <p>Admins approve new stores (and can suspend or reinstate them), create accounts
 * for any role, and can see every order, driver, sales report, and activity entry.
 * We decided admins can look at a store's menu but can't edit it, because the menu
 * belongs to the store. That's how real delivery apps split it up too.
 */
public class Admin extends User {
    // Creates an admin. Used when loading admins.txt and when someone adds a new admin.
    public Admin(String username, String passwordHash, String email) {
        super(username, passwordHash, email);
    }

    // Tells the app to open the admin dashboard.
    @Override
    public String getRole() {
        return "Admin";
    }

    // Prints the admin's numbered menu for the terminal version.
    @Override
    public void viewOptions() {
        System.out.println("\n1. Stores\n2. Approve or reinstate a store\n3. Suspend a store\n4. View a store's menu"
                + "\n5. All orders\n6. Add user\n7. View drivers\n8. Change profile\n9. Activity"
                + "\n10. Sales report\n0. Log out");
    }
}
