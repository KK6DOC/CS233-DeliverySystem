public class Admin extends User {

    public Admin(String username, String password, String email) {
        super(username, password, email);
        role = "Admin";
    }
    
}