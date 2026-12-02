import java.util.*;

public class Driver extends User {

    // Data of the loaded driver
    private boolean availability;
    private LinkedList<Double> ratings;
    private double averageRating;

    // Creates driver object and initialized data
    public Driver(String username, String password, String email) {
        super(username, password, email);
        this.role = "Driver";
        this.availability = true;
        this.ratings = new LinkedList<>();
        this.averageRating = 0.0;
    }
    // Availiability methods
    public boolean getAvailabiliy(){ return availability; }
    public void setAvailabiliy(boolean availability){ this.availability = availability; }

    // Rating methods
    public double getAverageRating(){
        calculateAvgRating();
        return averageRating;
    }

    public LinkedList<Double> getRatings(){ 
        return ratings; 
    }

    public void addRating(double newRating) {
        ratings.addFirst(newRating);
        calculateAvgRating();
    }

    private void calculateAvgRating() {
        if (ratings == null || ratings.isEmpty()) {
            // First chech if the list is empty and return 0.0 if it is
            averageRating = 0.0;
        } else if (ratings.size() < 10) {
            // If the list is less, then add em all up and divide by size
            double sum = 0.0;
            for (Double r : ratings) {
                if (r != null) {
                    sum = sum + r;
                }
            }
            averageRating = sum / ratings.size();
        } else {
            // If the list is equal or more, then add just the first newest 10
            double sum = 0.0;
            for (int i = 0; i < 10; i++) {
                sum = sum + ratings.get(i);
            }
            averageRating = sum / 10.0;
        }
    }
}
