/**
 * One food item: name, price, an optional short description, and whether it's sold out.
 *
 * <p>I made this class immutable (every field is final and there are no setters).
 * That matters because orders keep the actual MenuItem objects from checkout. If a
 * store raises a price later, old orders still show what the customer actually paid.
 * To change an item, the menu swaps in a brand new MenuItem instead of editing the old one.
 */
public final class MenuItem {
    private final String name;
    private final float price;
    private final String description;
    private final boolean available;

    // Shortcut for an item with just a name and price (no description, not sold out).
    public MenuItem(String name, float price) {
        this(name, price, "", true);
    }

    // Creates an item after checking everything. The name must be 1 to 60 characters with no
    // commas or "|". Commas separate items when typing an order, and "|" separates fields
    // in our files. The price has to be a real amount of money, and the description can be
    // up to 120 characters. Throws IllegalArgumentException if anything is off.
    public MenuItem(String name, float price, String description, boolean available) {
        if (name == null || name.isBlank() || name.trim().length() > 60
                || name.chars().anyMatch(ch -> ch == '|' || ch == ',' || Character.isISOControl(ch))) {
            throw new IllegalArgumentException("Use 1 to 60 characters for food names, without commas, bars, or control characters.");
        }
        this.price = NumberUtil.requirePrice(price);
        this.name = name.trim();
        this.description = TextUtil.clean(description, 120, "description", true);
        this.available = available;
    }

    // The food name shown on the menu.
    public String getName() {
        return name;
    }

    // The price in dollars.
    public float getPrice() {
        return price;
    }

    // The short description, or "" if the store didn't write one.
    public String getDescription() {
        return description;
    }

    // False when the store marked it sold out (customers can see it but can't order it).
    public boolean isAvailable() {
        return available;
    }

    // Since items can't change, marking one sold out (or back in stock) makes a new copy instead.
    public MenuItem withAvailability(boolean isAvailable) {
        return new MenuItem(name, price, description, isAvailable);
    }
}
