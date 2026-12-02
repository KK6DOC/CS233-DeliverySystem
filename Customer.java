public class Customer extends User {

    public Customer(String username, String password, String email) {
        super(username, password, email);
        this.role = "Customer";
    }
    // No other related information needed (all in database)
}
