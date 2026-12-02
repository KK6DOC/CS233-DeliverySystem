/**
 * An immutable food item: a name, a price, an optional short description, and
 * whether it is available or sold out. Because a MenuItem can never change
 * after it is created, orders can safely keep the items that were on the menu
 * at checkout; editing the menu replaces the item with a new object instead.
 */
public final class MenuItem {
    private final String name;
    private final float price;
    private final String description;
    private final boolean available;

    // Stores a food name and its price for an order snapshot.
    public MenuItem(String name, float price) {
        this(name, price, "", true);
    }

    // Stores a menu entry with its description and availability.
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

    // Returns the name shown on the menu.
    public String getName() {
        return name;
    }

    // Returns the price without changing the saved item.
    public float getPrice() {
        return price;
    }

    // Returns the short description, or an empty string.
    public String getDescription() {
        return description;
    }

    // Returns false when the store has marked the item sold out.
    public boolean isAvailable() {
        return available;
    }

    // Returns a copy with a different availability.
    public MenuItem withAvailability(boolean isAvailable) {
        return new MenuItem(name, price, description, isAvailable);
    }
}
