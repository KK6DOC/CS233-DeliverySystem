import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;

/**
 * The restaurant's menu. Items are stored in a {@link HashMap} keyed by their
 * lower-case name, which gives constant-time average lookups when a customer
 * orders by name and makes duplicate names easy to reject. Sorted views are
 * built on demand for display, search, and saving.
 */
public class Menu {
    private final HashMap<String, MenuItem> menu = new HashMap<>();

    // Adds an item and stops duplicate names, even with different capitalization.
    public void addMenuItem(MenuItem item) {
        String key = item.getName().toLowerCase(Locale.ROOT);
        if (menu.containsKey(key)) {
            throw new IllegalArgumentException("That item is already on the menu.");
        }
        menu.put(key, item);
    }

    // Replaces an existing item's price.
    public void updateMenu(MenuItem item) {
        getItem(item.getName());
        menu.put(item.getName().toLowerCase(Locale.ROOT), item);
    }

    // Removes an item from future orders.
    public void removeMenuItem(String name) {
        getItem(name);
        menu.remove(name.trim().toLowerCase(Locale.ROOT));
    }

    // Finds an item by its name.
    public MenuItem getItem(String name) {
        MenuItem item = menu.get(name.trim().toLowerCase(Locale.ROOT));
        if (item == null) {
            throw new IllegalArgumentException("That item is not on the menu.");
        }
        return item;
    }

    // Checks whether an item is currently on the menu.
    public boolean contains(String name) {
        return name != null && menu.containsKey(name.trim().toLowerCase(Locale.ROOT));
    }

    // Returns the menu in alphabetical order for the screen and saved file.
    public ArrayList<MenuItem> getItems() {
        ArrayList<MenuItem> items = new ArrayList<>(menu.values());
        items.sort((first, second) -> first.getName().compareToIgnoreCase(second.getName()));
        return items;
    }

    // Returns every item whose name contains the keyword, ignoring capitalization.
    public ArrayList<MenuItem> search(String keyword) {
        String needle = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        ArrayList<MenuItem> matches = new ArrayList<>();
        for (MenuItem item : getItems()) {
            if (item.getName().toLowerCase(Locale.ROOT).contains(needle)) {
                matches.add(item);
            }
        }
        return matches;
    }

    // Returns the menu from the cheapest item to the most expensive, then by name.
    public ArrayList<MenuItem> getItemsByPrice() {
        ArrayList<MenuItem> items = getItems();
        items.sort(Comparator.comparing(MenuItem::getPrice));
        return items;
    }

    // Returns how many items are on the menu.
    public int size() {
        return menu.size();
    }
}
