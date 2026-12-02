import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;

/**
 * One store's menu.
 *
 * <p>I store the items in a {@link HashMap} where the key is the food name in lower
 * case. When a customer orders "fries" we can find it right away without looping
 * through the whole menu, and it's easy to block a duplicate like "Fries" vs. "fries".
 * A HashMap has no order, so the methods that show the menu sort a copy first.
 */
public class Menu {
    private final HashMap<String, MenuItem> menu = new HashMap<>();

    // Adds a new item to the menu. Throws if an item with the same name is already there,
    // even with different capitalization.
    public void addMenuItem(MenuItem item) {
        String key = item.getName().toLowerCase(Locale.ROOT);
        if (menu.containsKey(key)) {
            throw new IllegalArgumentException("That item is already on the menu.");
        }
        menu.put(key, item);
    }

    // Replaces an existing item with a new version (new price, description, or sold-out flag).
    // getItem() throws first if the item isn't on the menu, so this can't add new items by mistake.
    public void updateMenu(MenuItem item) {
        getItem(item.getName());
        menu.put(item.getName().toLowerCase(Locale.ROOT), item);
    }

    // Takes an item off the menu. Orders that already have it keep their own copy.
    // Throws if the item isn't on the menu.
    public void removeMenuItem(String name) {
        getItem(name);
        menu.remove(name.trim().toLowerCase(Locale.ROOT));
    }

    // Looks up an item by name, ignoring capitals and extra spaces.
    // Throws IllegalArgumentException if it's not on the menu.
    public MenuItem getItem(String name) {
        MenuItem item = menu.get(name.trim().toLowerCase(Locale.ROOT));
        if (item == null) {
            throw new IllegalArgumentException("That item is not on the menu.");
        }
        return item;
    }

    // True if the menu has an item with this name. Unlike getItem(), this never throws.
    public boolean contains(String name) {
        return name != null && menu.containsKey(name.trim().toLowerCase(Locale.ROOT));
    }

    // Returns the whole menu sorted A to Z. It's a new list, so sorting or editing it
    // doesn't touch the real menu.
    public ArrayList<MenuItem> getItems() {
        ArrayList<MenuItem> items = new ArrayList<>(menu.values());
        items.sort((first, second) -> first.getName().compareToIgnoreCase(second.getName()));
        return items;
    }

    // Menu search: returns every item whose name contains the keyword, ignoring capitals.
    // An empty keyword matches everything.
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

    // Returns the menu sorted from cheapest to most expensive. Java's list sort keeps equal
    // items in the same order, and the list starts out A to Z, so same-price items stay alphabetical.
    public ArrayList<MenuItem> getItemsByPrice() {
        ArrayList<MenuItem> items = getItems();
        items.sort(Comparator.comparing(MenuItem::getPrice));
        return items;
    }

    // How many items are on the menu.
    public int size() {
        return menu.size();
    }
}
