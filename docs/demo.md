# Demo walkthrough

Use a fresh data folder so the order numbers below start at 1. On Windows run
`.\run.bat --data-dir demo-1`; on a Mac run `./run.sh --data-dir demo-1`. Pick
another folder name if that one already has orders. Double-clicking
**Start Delivery System** also works, but it uses the normal `data` folder.

The sign-in screen has a demo account picker that fills in the username and
password. Every store's password is `store123`.

## 1. Order from a store (customer)

1. Sign in as `customer` / `customer123`. The **Stores** page shows Main Street
   Grill and Sakura Sushi. Taco Fiesta is missing because it isn't approved yet.
2. Type `roll` in the search box and click **Search**. Only Sakura Sushi is
   left, because it sells a California Roll. Click **Clear**.
3. Click **View menu** on Main Street Grill. Add one hamburger, one fries, and
   one drink. The cart shows Food $15.47, delivery $0.00, and Total $15.47.
4. Click **Place order**. Order #1 shows **Waiting for store**, with no driver
   yet.

## 2. Confirm and cook it (store)

1. Log out and sign in as `store` / `store123` (Main Street Grill).
2. On **Orders**, select #1 and click **Confirm order**. It becomes
   **Preparing** and `driver1` is assigned right away.
3. Select it again and click **Mark ready**. It becomes **Ready for pickup**.
4. Open **Activity** to show the `confirmOrder` request, the driver
   assignment, and the appends to `orders.txt`.

## 3. Deliver it (driver)

1. Sign in as `driver1` / `driver123`.
2. Select order 1 and click **Pick up order**. It becomes **On the way**. (Try
   this before the store marks it ready: the button stays disabled.)
3. Click **Mark delivered**.

## 4. Rate it (customer)

1. Sign in as `customer`, open **My orders**, select order 1, and click
   **Rate delivery**.
2. Rate the driver 5, the store 4.5, and write a short review.
3. The Rating column shows `5.0 / 4.5`. The order can't be rated again.

## 5. Tips, fees, and one-store carts

1. Open Sakura Sushi, switch the sort to **Sort by price**, and add Green Tea.
2. Choose a **$2.00** tip. The total is $1.99 + $1.99 delivery + $2.00 tip = $5.98.
3. Go to **All stores**, open Main Street Grill, and add something. The cart
   starts over for that store and explains why: a cart holds one store's food.

## 6. Run the store (store owner)

1. Sign in as `store`. On **Menu**, click **Add item** to add food with a
   description, select an item and click **Sold out / available**, or **Edit item**
   to change its price.
2. On **Store settings**, click **Close store**, then sign in as the customer
   and see that the store can't take orders. Open it again.
3. **Sales** shows food sales, orders delivered, the best seller, the store
   rating, and every review.

## 7. Run the platform (admin)

1. Sign in as `admin` / `admin123`.
2. **Stores**: select Taco Fiesta and click **Approve / reinstate**. Customers
   can see it now. **Suspend** hides a store again. **View menu** is read-only:
   admins can't change a store's menu.
3. **Drivers** lists free drivers in the order they'd be picked: highest
   average first, then whoever has been free the longest.
4. **Reports** shows food sales, fees and tips, best sellers, orders by
   status, sales by store, and deliveries by driver.
5. **Accounts** creates customers, drivers, admins, or approved stores.

## 8. Show the driver queue and fairness

1. As the customer, place three quick orders at Main Street Grill.
2. As the store, confirm all three. The first two get `driver1` and `driver2`;
   the third waits. In **My orders**, **View order details** shows it is
   "#1 in line".
3. When either driver delivers, the waiting order is assigned to them
   automatically.

## 9. Show persistence

Close the app and start it again with the same `--data-dir`. Orders, kitchen
and delivery statuses, ratings, reviews, store details, sold-out items, and
approvals are all restored. `orders.txt` shows one line per change.

## Where the data structures are in the code

- `DeliverySystem.dispatchQueue` is the FIFO queue of confirmed orders.
- `DeliverySystem.readyDrivers` plus `Driver.compareTo()` pick the next driver.
- `RatingHistory` is the rolling window used by `Driver` and `Store`.
- `Menu.menu` is the hash map from food name to `MenuItem`.
- `SalesReport` uses an `EnumMap`, a sorted `LinkedHashMap`, and `TreeMap`s.
- `TerminalApp.run()` calls `User.viewOptions()` through the shared `User` type.

The terminal version does the same steps through numbered options: customer
2 (place order, with store and tip), store 2 and 3 (confirm, mark ready),
driver 2 and 3 (pick up, deliver), customer 4 (rate driver and store), and
admin 2 (approve a store) and 10 (sales report).
