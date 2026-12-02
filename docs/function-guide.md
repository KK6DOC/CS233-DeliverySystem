# Function guide

This explains the methods in our Java source, including the private helpers.
The short comments above each method help while reading the code; this guide
gives the longer explanation of what happens and why.

## Start with the flow

`Main.main()` loads the saved system and picks an interface. `DeliveryApp`
handles buttons and screens; `TerminalApp` handles typed menu choices. Both call
`DeliverySystem`, which checks permissions and applies the delivery rules.
`FileManager` reads and saves the text files. An enabled button never gets to
skip a backend rule.

```mermaid
flowchart TD
    Main --> DeliveryApp
    Main --> TerminalApp
    DeliveryApp --> DeliverySystem
    TerminalApp --> DeliverySystem
    DeliverySystem --> User
    DeliverySystem --> Store
    DeliverySystem --> Menu
    DeliverySystem --> Order
    DeliverySystem --> Driver
    DeliverySystem --> SalesReport
    DeliverySystem --> FileManager
    Driver --> RatingHistory
    Store --> RatingHistory
    User --> PasswordUtil
    FileManager --> Files[Saved text files]
```

Example: clicking **Place order** builds a list of food names and calls
`DeliverySystem.placeOrder(store, items, tip)`. That checks the customer, the
store (approved and open), and each item (on the menu and not sold out), then
appends a new order to `orders.txt`. Nothing else happens until the store clicks
**Confirm order**. `confirmOrder()` saves the kitchen change, puts the order
number in the FIFO dispatch queue, and calls `dispatch()`, which hands the
oldest confirmed order to the best free driver.

Many methods return copies, so the UI can't clear real ratings, change the
queue, or rewrite an old order's checkout prices by editing a returned object.

## The numeric types

Prices, fees, tips, totals, ratings, and averages are `float`. Write a Java
literal as `4.5f` when a method needs a float; `4.5` alone is a double. Java
collections hold objects, so `Deque<Float>` uses the wrapper `Float`. Order
numbers, quantities, and list positions stay `int`. The driver "free since"
counter is a `long`.

A float is a binary approximation: `0.1f + 0.2f` can leave a tiny extra
fraction. Money is therefore added as whole cents (`NumberUtil.totalCost()` and
`sumMoney()`), converted back to dollars, and shown with two decimal places.
This gives the intended totals for normal amounts; it does not make floats exact
for huge amounts. NaN and infinity are rejected.

## Main

| Method | What it does | Why we use it |
| --- | --- | --- |
| `main(String[] args)` | Reads `--cli`, `--data-dir`, and `--help`; finds the starting menu; opens the shared system; starts the chosen interface. | One entry point. The CLI uses try-with-resources so its data lock closes on exit; Swing starts on its event thread. |

## NumberUtil and TextUtil

| Method | What it does | Why we use it |
| --- | --- | --- |
| `NumberUtil.parsePrice(String)` | Trims, parses a float, and checks it with `requirePrice()`. | Both interfaces and the file reader read prices the same way. |
| `NumberUtil.requirePrice(float)` | Rejects negative, non-finite, or fraction-of-a-cent values. | Constructors follow the price rules even without a text field. |
| `NumberUtil.roundMoney(float)` | Formats to cents and parses back to a float. | Removes small float leftovers from a computed amount. |
| `NumberUtil.totalCost(List<MenuItem>)` | Adds each price as whole cents, then converts to dollars. | The cart and saved order use one calculation; 100 items at $99.99 total $9,999.00, not $9,999.01. |
| `NumberUtil.sumMoney(float...)` | Adds any amounts as whole cents. | Subtotal + delivery fee + tip adds up to the cent. |
| `NumberUtil.formatMoney(float)` | Returns two decimal places with a fixed locale. | Screens and files always show `3.10`, never `3.1` or a long tail. |
| `NumberUtil.parseRating(String)` / `requireRating(float)` | Read and check a 1-5 rating, decimals allowed. | One rule for orders, drivers, stores, and input. |
| `TextUtil.clean(text, max, label, allowBlank)` | Trims and checks length; rejects `|` and line breaks. | Store names, cuisines, descriptions, and reviews can't break the saved file format. |

## User and the four roles

| Method | What it does | Why we use it |
| --- | --- | --- |
| `User(username, passwordHash, email)` | Normalizes the username, checks the hash, validates the email. | Every role starts as a valid account; the constructor takes a hash, never a password. |
| `login(String password)` | Asks `PasswordUtil.matches()` whether the password fits the hash. | The hash stays private. |
| `getUsername()` / `getEmail()` | Return the account's details. | Orders and files use the username as the account's key. |
| `getPasswordHash()` / `setPasswordHash()` | Package-level access to the hash. | Only the file manager and profile flow need it. |
| `setEmail(String)` | Checks a basic email pattern. | Keeps bad profile text out of the files. |
| `normalizeUsername(String)` | Checks 3-30 safe characters and lower-cases. | `CUSTOMER` and `customer` are the same account. |
| `getRole()` / `viewOptions()` | Abstract; each role implements them. | Polymorphism: one `User` variable gives four different menus. |
| `Admin`, `Customer` | Pass account data to `User` and print their own options. | The admin menu covers stores, orders, users, drivers, and reports; the customer menu covers browsing, ordering, rating, cancelling, searching, and reordering. |

### Driver

| Method | What it does | Why we use it |
| --- | --- | --- |
| `Driver(username, hash, email)` | Starts available with no ratings. | New drivers can join the pool right away. |
| `getAvailability()` / `setAvailability(boolean)` | Read or change whether the driver can take an order. | Dispatch marks drivers busy and free. |
| `getFreeSince()` / `setFreeSince(long)` | When the driver last became free (a counter). | Equal-rated drivers take turns: whoever waited longest goes first. |
| `getAverageRating()` / `getRatings()` / `hasRatings()` | Read the rolling window (copies only). | Screens can't change real ratings. |
| `previewRating(float)` | Shows what the window would be after one more rating. | The order line saves the new snapshot before the driver changes. |
| `addRating(float)` / `restoreRatings(Deque)` | Add one rating or load a saved list. | Keeps the 10-rating rule in one place (`RatingHistory`). |
| `compareTo(Driver)` | Higher average first, then lower `freeSince`, then username. | Java's `PriorityQueue` returns the smallest element, so reversing the rating comparison puts the best driver at the head. |

### Store

| Method | What it does | Why we use it |
| --- | --- | --- |
| `Store(...)` | Checks the store name, cuisine, and delivery fee ($0-$50). | A store can't be saved with bad public details. |
| `getStoreName()` / `getCuisine()` / `getDeliveryFee()` | Public details. | Shown on store cards and added at checkout. |
| `isOpen()` / `setOpen(boolean)` | The owner's open/closed switch. | Closed stores can be browsed but not ordered from. |
| `isActive()` / `setActive(boolean)` | Admin approval or suspension. | Unapproved stores are hidden from customers. |
| `isAcceptingOrders()` | Open and approved. | One check for "can a customer order here". |
| `getAverageRating()` / `getRatingCount()` / `addRating(float)` | The store's 20-rating window. | Customers see "Rated 4.5 / 5 (12)". |
| `withDetails(hash, email, name, cuisine, fee)` | Copies the store with new details, keeping hours, approval, and ratings. | Profile and settings changes build a replacement and save it before using it. |

### RatingHistory

| Method | What it does | Why we use it |
| --- | --- | --- |
| `RatingHistory(capacity)` | An empty window of a fixed size. | Drivers keep 10, stores keep 20. |
| `add(float)` | Drops the oldest at capacity, adds the newest, recalculates. | O(1) deque operations at both ends. |
| `restore(Deque)` | Replaces the window with checked saved values. | Restart rebuilds the same state. |
| `preview(float)` | Returns the next window without changing this one. | Save first, then change memory. |
| `getRatings()` / `getAverage()` / `size()` / `isEmpty()` | Read the window. | Copies keep the real data safe. |

## MenuItem and Menu

| Method | What it does | Why we use it |
| --- | --- | --- |
| `MenuItem(name, price)` / `MenuItem(name, price, description, available)` | Checks the name, price, and description, then stores final fields. | Bad text or prices never reach a file. |
| `getName()` / `getPrice()` / `getDescription()` / `isAvailable()` | Read the item. | Immutable, so orders can keep checkout items safely. |
| `withAvailability(boolean)` | Returns a copy marked sold out or available. | Changing availability replaces the item instead of mutating it. |
| `Menu.addMenuItem(MenuItem)` | Adds under the lower-case name; rejects duplicates. | A hash map gives direct lookup and blocks "Fries" vs "FRIES". |
| `Menu.updateMenu(MenuItem)` | Replaces an existing item. | An update can't turn into an add. |
| `Menu.removeMenuItem(String)` / `getItem(String)` / `contains(String)` | Remove, find, or test by name. | One consistent, case-insensitive lookup. |
| `Menu.getItems()` | A sorted copy by name. | A hash map has no display order. |
| `Menu.search(String)` | Items whose names contain the keyword. | Customers find food quickly. |
| `Menu.getItemsByPrice()` | A stable sort by price. | Equal prices stay in name order. |
| `Menu.size()` | Item count. | Avoids copying the menu just to count it. |

## Order

An order has a delivery `Status` (`PLACED`, `ACCEPTED` = driver assigned,
`IN_PROGRESS` = picked up, `DELIVERED`, `CANCELLED`) and a `Kitchen` status
(`NEW`, `PREPARING`, `READY`, `REJECTED`).

| Method | What it does | Why we use it |
| --- | --- | --- |
| `Order(num, customer, store, items, fee, tip)` | A new `PLACED` / `NEW` order. | New orders always start the same way. |
| `Order(...all fields...)` | Restores or copies an order after checking that every field fits together (e.g. picked up means READY, ratings only when delivered, tip at most $100). | Corrupt file data can't enter the system. |
| getters | Number, customer, store, items (copy), statuses, driver, ratings, review, fee, tip. | Screens read without changing anything. |
| `getSubtotal()` / `calculateTotalCost()` | Food only; food + fee + tip. | The cart, the order, and reports agree to the cent. |
| `getStatusLabel()` | "Waiting for store", "Preparing", "Ready for pickup", "On the way", "Delivered", "Cancelled", or "Rejected by store". | People see delivery-app wording, not enum names. |
| `copy()` | A separate identical order. | Change a copy, save it, then replace the original. |
| `confirmByStore()` / `markReady()` / `reject()` | The store's kitchen steps, each checking the current state. | Food can't be readied before it's confirmed. |
| `assignDriver(String)` | `PLACED` to `ACCEPTED`. | An order can't get two drivers. |
| `startDelivery()` | Needs `ACCEPTED` and `READY`. | Drivers can't pick up food that isn't ready. |
| `completeDelivery()` | `IN_PROGRESS` to `DELIVERED`. | Delivery can't skip pickup. |
| `canCancel()` / `cancel()` | Allowed only while the kitchen is `NEW`. | Customers can't cancel food that is already cooking. |
| `rate(float)` / `rateStore(float, review)` | One driver rating and one store rating (with review) per delivered order. | No double rating; reviews are checked by `TextUtil`. |

## DeliverySystem

| Method | What it does | Why we use it |
| --- | --- | --- |
| constructor | Loads users, menus, and orders; rebuilds busy drivers and the confirmed-order queue; dispatches. | A restart continues exactly where the app stopped. |
| `createUser(role, ...)` | Builds an `Admin`, `Customer`, or `Driver`. | One factory for loading and sign-up. |
| `login()` / `logout()` / `getCurrentUser()` | Session handling, with activity logging. | Every action knows who is asking. |
| `register(role, ...)` | Customers sign up publicly; admins create admins and drivers. A new driver joins the pool and dispatch runs. | Public sign-up can't create admins. |
| `registerStore(...)` | Public sign-ups start unapproved; admin-created stores start approved. Creates an empty menu. | Matches a real merchant sign-up with platform approval. |
| `changeInfo(email, password)` | Saves a replacement account, keeping driver or store state. | An empty password keeps the old one. |
| `getStores()` / `getStore()` / `searchStores()` | Approved stores for customers, all stores for admins, and a store always sees itself. Search matches name, cuisine, or food. | Hidden stores stay hidden. |
| `setStoreOpen()` / `updateStoreDetails()` | Store-only hours, name, cuisine, and fee. | The owner runs the store. |
| `setStoreActive(username, active)` | Admin-only approve, suspend, or reinstate. | Admins police the platform but can't touch menus. |
| `getMenuItems(store)` / `getMyMenu()` / `searchMenu()` / `getMenuItemsByPrice()` | Read a visible store's menu. | Both interfaces show menus the same way. |
| `addMenuItem()` / `updateMenuItem()` / `updateMenu()` / `setItemAvailable()` / `removeMenuItem()` | Store-only changes to its own menu, saved before use. | Admins and other stores are refused. |
| `placeOrder(store, items[, tip])` | Checks store and items, saves the order, waits for the store. | No driver is held before the store accepts. |
| `reorder(id)` | Same store, items, and tip at today's prices. | Follows every normal ordering rule. |
| `cancelOrder(id)` | Customer-only, before the store starts. | Matches the kitchen rule. |
| `confirmOrder(id)` / `markOrderReady(id)` / `rejectOrder(id)` | Store-only kitchen steps; confirming adds the order to the dispatch queue. | Only the store that owns the order can change it. |
| `dispatch()` | While there is a confirmed order and a free driver: oldest order to the best driver, save, mark busy. | The heart of automatic assignment. |
| `markFree(driver)` / `freeDriverOf(order)` | Put a driver back with a new "free since" number. | Fair turns for equal ratings. |
| `getQueuePosition(id)` / `getWaitingCount()` | Place in the driver line (1 = next) and the line's length. | Customers and stores see how long they'll wait. |
| `startDelivery(id)` / `completeDelivery(id)` | Driver-only pickup and delivery; completing frees the driver and dispatches. | Drivers can only update their own orders. |
| `getCompletedDeliveries()` / `getTipsEarned()` | Driver totals. | Shown on the ratings page. |
| `rateDriver(id, rating)` | Saves the order with the new rating snapshot, then updates the driver and re-places them in the heap. | The heap never uses an old average. |
| `rateStore(id, rating, review)` | Saves the rating and review, then updates the store's average. | Stores get feedback separate from drivers. |
| `getMyOrders()` / `getAllOrders()` / `getDrivers()` | Role-filtered copies. | Customers, stores, and drivers only see their own orders. |
| `getSalesReport()` / `getStoreReport()` | Admin platform report or one store's report. | Report math lives in `SalesReport`. |
| `getActivity()` | The user's own activity (admins see everything). | Shows the real work behind each screen. |
| `saveOrder()` / `ownedOrder()` / `belongsToCurrentUser()` / `requireLogin()` / `requireRole()` | Shared save and permission checks. | Every action goes through the same guards. |
| `close()` | Releases the data-folder lock. | Lets the next launch open the folder. |

## SalesReport

| Method | What it does | Why we use it |
| --- | --- | --- |
| `SalesReport(List<Order>)` | One pass: status counts (`EnumMap`), items sold (`HashMap`, then sorted), deliveries per driver and food sales per store (`TreeMap`), fees, tips, average ratings, and reviews. Only delivered orders count as money. | One class serves the admin and every store. |
| `getRevenue()` / `getDeliveryFees()` / `getTips()` / `getGrossSales()` | Food sales, fees, tips, and everything paid. | Stores earn food sales; fees and tips are listed apart. |
| `getAverageOrderValue()` | Average food total per delivered order. | A simple health number. |
| `getAverageRating()` / `getAverageStoreRating()` / counts | Driver and store averages. | The UI shows "-" before any rating. |
| `getStatusCounts()` / `getCount(status)` | Orders per status. | Fills the status table. |
| `getItemsSold()` / `getBestSeller()` | Best seller first. | Fills the items table and card. |
| `getSalesByStore()` / `getDeliveriesByDriver()` / `getReviews()` | Per-store, per-driver, and review lists. | Admin tables and the store's review table. |

All returned maps and lists are unmodifiable.

## FileManager

| Method | What it does | Why we use it |
| --- | --- | --- |
| constructor | Creates the folder, takes a lock, and seeds demo data on the first run. | Two copies of the app can't overwrite each other. |
| `initializeFiles()` | Seeds the accounts, three stores (one waiting for approval), and their menus; refuses half-missing or old-format folders. | Missing data is never silently replaced. |
| `readStartingMenu(Path)` | Reads the root `Menu.txt` (`name, price`, quotes allowed). | Seeds Main Street Grill. |
| `loadMenus(users)` / `saveMenus(menus)` | Read and write `menus.txt` for every store. | One file for all store menus. |
| `loadUsers()` / `parseUser()` / `saveUsers(users, role)` | Read and write the four account files, including driver and store fields. | Each role keeps its own file. |
| `loadOrders(users)` | Replays the log, checks each change, restores driver rating snapshots, and rebuilds store ratings. | The log is the single source of truth for orders. |
| `parseOrder()` / `validateTransition()` / `sameOrder()` | Build a snapshot, then accept it only if one real `Order` action turns the previous snapshot into it. | A skipped or impossible step is rejected. |
| `appendOrder(order, ratings)` | Appends a full snapshot line. | Appending is safe and keeps history. |
| `parseRatings()` / `formatRatings()` | Driver rating lists, oldest first. | Restores the same window order. |
| `writeFile(name, text)` | Writes a temporary file, then moves it into place. | A crash can't leave half a file. |
| `badRecord()` | Builds an error with the file name and line number. | Problems are easy to find. |
| `setActor()` / `log()` / `loadActivity()` | Write and read `activity.txt`, filtered by user. | Never logs passwords or hashes. |
| `close()` | Releases the lock. | Clean shutdown. |

## PasswordUtil and ActivityEntry

| Method | What it does | Why we use it |
| --- | --- | --- |
| `hash(String)` | PBKDF2-HMAC-SHA256, 120,000 iterations, random 16-byte salt. | Files never contain passwords. |
| `matches(password, hash)` | Re-derives and compares in constant time. | Doesn't leak timing hints. |
| `isValidHash(String)` | Checks the saved format. | Broken user records are reported. |
| `ActivityEntry` getters | Time, role, user, event, details. | One immutable activity row. |

## TerminalApp

| Method | What it does |
| --- | --- |
| `run()` | Login menu (log in, customer sign-up, store sign-up), then each role's numbered options until exit or end of input. |
| `adminOption()` | Stores, approve, suspend, view a store's menu, all orders, add user or store, drivers, profile, report. |
| `customerOption()` / `rateOrder()` | Browse, place an order (store, items, tip), history, rate driver and store, cancel, search, order again. |
| `storeOption()` | Incoming orders, confirm, ready, reject, menu tools, open or close, store details, sales and reviews. |
| `driverOption()` | Assigned orders, pick up, deliver, ratings, deliveries, and tips. |
| `showStores()` / `showMenu()` / `showOrders()` / `showReport()` | Print lists, including each order's place in the driver line. |
| `addUser()` / `addStore()` / `changeProfile()` / `read()` / `number()` | Shared prompts and input parsing. |

## DeliveryApp

| Method group | What it does |
| --- | --- |
| `showLogin()` | Sign-in form, demo picker, "New customer" and "Partner with us" buttons. |
| `showDashboard()` / `page()` / `title()` / `subtitle()` | The sidebar for the role and the selected page. |
| `customerStoresPage()` | Store search and store cards. |
| `customerMenu()` / `menuToolbar()` / `addToCart()` / `cartPanel()` | Food cards with descriptions and sold-out state, search and sort, a one-store cart, fee, tip, and total. Changing the tip only updates the total label instead of rebuilding the page. |
| `ordersPage()` / `addOrderAction()` / `hint()` | One order table for all roles, with role-specific buttons enabled by rules on the selected order. |
| `rateDialog()` / `showDetails()` / `orderSummary()` | Ratings and reviews, the full price breakdown, and summary cards. |
| `storeMenuPage()` / `editMenu()` / `storeSettingsPage()` | The store's menu editor, sold-out switch, hours, and details. |
| `adminStoresPage()` / `driversPage()` / `reportsPage()` / `accountsPage()` | Store approval, the driver pool in pick order, reports, and account creation. |
| `ratingsPage()` / `activityPage()` | Driver rating, deliveries, tips, and the activity log. |
| `createAccount()` / `createStore()` / `changeProfile()` | Account dialogs. |
| `attempt()` | Shows input errors; on a file error, explains it and closes safely. |
| `table()` / `scroll()` / `card()` / `button()` / `label()` and other helpers | Shared look and layout. |
| `writePreview()` / `previewStore()` | Render the real screens to PNG for the docs and tests. |
| `replaceContent()` | Swaps in a new page. It closes any open dropdown list first, because removing the page while a list was open used to break the window. |

## Tests, diagrams, and scripts

| File | Purpose |
| --- | --- |
| `ProjectTest` | 246 file-backed checks: the full four-role flow, dispatch and fairness, ratings, stores, fees and tips, reports, cancellations and rejections, restarts, broken and old files, locking, and input rules. Helpers like `place()`, `prepare()`, `deliver()`, and `driverOf()` keep each scenario readable. |
| `TerminalFlowTest` | 26 checks that run the real CLI and a packaged JAR in separate Java processes. |
| `DesktopFlowTest` | 68 checks that run the real Swing button handlers for every role without showing a window. |
| `RealClickTest` | 79 checks that drive the visible window with the real mouse and keyboard (typing, dropdowns, table rows, every dialog) for all four roles. Run it with `test.bat --real`. |
| `UiPreview` | Renders every role's main screens into `build/previews`. |
| `DiagramExport` | Draws the class diagrams as PNG, SVG, and editable Excalidraw. |
| `run.*` / `build.*` / `test.*` | Compile and run, build the JAR, or run the tests. |
| `Start Delivery System.bat` / `.command` | Double-click launchers that compile and run, fall back to the JAR, and explain missing Java. |
| `package.*` | Optional stand-alone build with its own Java runtime (`jpackage`). |
