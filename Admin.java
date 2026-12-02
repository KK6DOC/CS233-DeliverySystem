public class Admin extends User {

    public Admin(String username, String password, String email) {
        super(username, password, email);
        this.role = "Admin";
    }
    // No other related information (all functionality in code)
    
}