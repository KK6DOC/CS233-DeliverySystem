# How our delivery system works

The first drawing gave us the main classes to start with: users, a menu, orders,
and a delivery system that hands orders to drivers. The implementation keeps
that setup and grows it into a small delivery marketplace, like DoorDash or
Uber Eats. Several restaurants (stores) each run their own menu and kitchen,
drivers pick up and deliver, and an admin runs the platform. The desktop UI
and the terminal version both call the same `DeliverySystem`, so they follow
the same rules.

## Diagrams

- [Users, stores, food, and orders](current-class-model.png) ([editable](current-class-model.excalidraw))
- [The app, shared system, and files](current-app-structure.png) ([editable](current-app-structure.excalidraw))
- [Original drawing](class-diagram.png), kept to show what changed

The diagrams show the main fields and methods. Routine getters and the UI's
small layout helpers are left out to keep them readable. `Driver` also
implements `Comparable<Driver>`, and `DeliverySystem` and `FileManager`
implement `AutoCloseable`.

## What each part does

| Class | Job |
| --- | --- |
| `User` (abstract) | Username, password hash, and email shared by every account |
| `Customer`, `Admin` | Roles with their own terminal options and dashboards |
| `Driver` | Availability, recent ratings, and when they became free (for fair dispatch) |
| `Store` | A restaurant account: name, cuisine, delivery fee, open/closed, approved, ratings |
| `RatingHistory` | A rolling window of recent 1-5 ratings, shared by drivers and stores |
| `Menu`, `MenuItem` | One store's food; items have a price, description, and sold-out flag |
| `Order` | One order from one store, with a delivery status and a kitchen status |
| `SalesReport` | Read-only sales summary for the admin or one store |
| `DeliverySystem` | Logins, permissions, ordering, the store kitchen flow, dispatch, ratings |
| `FileManager` | Reads and writes the text files and replays the order log |
| `NumberUtil`, `TextUtil`, `PasswordUtil` | Shared checks for money, free text, and passwords |
| `DeliveryApp`, `TerminalApp`, `Main` | The Swing UI, the terminal UI, and the entry point |

Orders refer to the customer, store, and driver by username, and
`DeliverySystem` looks them up in its user map. Each store's menu is kept in a
map from the store's username to its `Menu`.

## The four OOP principles

### Encapsulation

Account fields, order state, and ratings are private. Getters for item and
rating lists return copies, so clearing a list on a screen doesn't clear the
system's data. `MenuItem`, `ActivityEntry`, and `SalesReport` are immutable:
final fields, no setters. That lets an order safely keep the items and prices it
had at checkout. Marking an item sold out replaces it with a new `MenuItem`.

An order only changes through methods such as `confirmByStore()`,
`markReady()`, `startDelivery()`, and `cancel()`. Each one checks the current
state first. `DeliverySystem` also checks the logged-in role and who owns the
order before calling them. A store can only touch its own orders, a driver
only their assigned ones, and a customer only their own.

### Abstraction

`User` is abstract because a plain account has no dashboard. Each role must
implement `getRole()` and `viewOptions()`. The screens work through
`DeliverySystem` and never need to know how the order log is formatted or how
the driver heap is kept in order. `RatingHistory` hides the rolling-window
details from both `Driver` and `Store`.

### Inheritance

`Admin`, `Customer`, `Driver`, and `Store` inherit the username, email, and
password check from `User`, so the login code exists once. `Driver` adds
availability and ratings; `Store` adds its public details, hours, approval,
and ratings.

### Polymorphism

The terminal keeps the logged-in account in a `User` variable and calls
`user.viewOptions()`. Java runs the admin, customer, driver, or store version
based on the real object. The desktop app uses `getRole()` the same way to pick
the sidebar pages. The driver pool uses `Driver.compareTo()` to order drivers.

## Data structures and why we picked them

| Job | Structure | Why it fits |
| --- | --- | --- |
| Confirmed orders waiting for a driver | `Queue<Integer>` backed by `ArrayDeque` | FIFO: the order that has waited longest is served first. It stores order numbers, so the queue never holds an outdated copy of an order. |
| Free drivers | `PriorityQueue<Driver>` | A binary heap keeps the best driver at the head: highest average, then the one free the longest |
| Recent ratings (drivers and stores) | `RatingHistory` over `ArrayDeque<Float>` | Add the newest at the back, drop the oldest from the front, both O(1) |
| Users, store menus, and orders | `LinkedHashMap` | O(1) average lookup by username or order number, while keeping insertion order for display |
| One store's menu | `HashMap<String, MenuItem>` | Finds food by its lower-case name without scanning the menu, and blocks duplicates |
| Items in an order | `ArrayList<MenuItem>` | Keeps the chosen items in order, including repeats for quantities |
| Cart (desktop) | `LinkedHashMap<String, Integer>` | Item name to quantity, in the order the customer added them |
| Report: orders per status | `EnumMap<Order.Status, Integer>` | A small fixed set of enum keys, kept in workflow order |
| Report: items sold | `HashMap`, then a sorted `LinkedHashMap` | Count in O(1), sort once so the best seller is first |
| Report: sales per store, deliveries per driver | `TreeMap` | Names come out alphabetically without a separate sort |
| Activity page | `ArrayDeque<ActivityEntry>` | Keeps only the latest 200 matching events; the full log stays on disk |

Queue insertion and removal are amortized O(1). For `d` free drivers, looking
at the next driver is O(1), and adding or taking the head is O(log d). When a
free driver gets a new rating, we remove them from the heap (O(d)) and add them
back (O(log d)), so the heap never orders drivers by an outdated average.
Oracle's PriorityQueue documentation lists these costs (Oracle, n.d.).

A rating window holds at most 10 (drivers) or 20 (stores) values, so averaging
is a small, fixed amount of work. Menu search scans one store's `m` items once,
O(m), after the O(m log m) alphabetical sort. Price sorting is a stable
O(m log m) sort, so equal prices stay in name order. Finding an order's place in
the driver line walks the queue, O(q). The sales report visits each order and
item once, then sorts the distinct item names once.

## Order and dispatch rules

An order tracks two things at once, like a real delivery platform:

- **Delivery status** (`Order.Status`): `PLACED` (no driver yet) → `ACCEPTED`
  (driver assigned) → `IN_PROGRESS` (picked up) → `DELIVERED`, or `CANCELLED`.
- **Kitchen status** (`Order.Kitchen`), set by the store: `NEW` → `PREPARING` →
  `READY`, or `REJECTED`.

The rules that tie them together:

1. A customer places an order with one store. It starts `PLACED` / `NEW` and
   waits for the store. No driver is tied up yet.
2. The store confirms it (`PREPARING`). Only then does the order join the
   driver queue, so a driver is never held for an order the store might reject.
3. `dispatch()` runs whenever an order is confirmed, a driver finishes, or a
   driver account is added. While there is a confirmed order and a free driver,
   it gives the oldest confirmed order to the best free driver.
4. The store marks the food `READY`. A driver can only pick up food that is
   ready.
5. The driver delivers it and goes back into the pool with a new "free since"
   number, so equal-rated drivers take turns.
6. The customer can rate the driver and the store once each, with an optional
   review. Ratings update the rolling averages, and a free driver is re-placed
   in the heap.

A customer can cancel only while the kitchen status is `NEW`. A store can
reject only a `NEW` order. Both end as `CANCELLED`, and a rejection is labeled
"Rejected by store".

Stores have to be approved by an admin before customers see them. Public
sign-ups start unapproved; stores added by an admin start approved. An admin
can suspend and reinstate a store but cannot change its menu. A closed or
suspended store can't take new orders, and sold-out items can't be ordered.

Checkout total = food subtotal + the store's delivery fee + tip, added in
whole cents. The order keeps all three, so later price or fee changes don't
change old orders. "Order again" places a fresh order at today's prices with
the same tip.

## Text files and file I/O

| File | One line per | Fields |
| --- | --- | --- |
| `menus.txt` | menu item | `store|name|price|available|description` |
| `stores.txt` | store | `username|hash|email|store name|cuisine|fee|open|approved` |
| `customers.txt`, `admins.txt` | account | `username|hash|email` |
| `drivers.txt` | driver | `username|hash|email|available|ratings` |
| `orders.txt` | order change | `id|customer|store|status|kitchen|driver|driver rating|driver ratings|store rating|fee|tip|review|count|name|price...` |
| `activity.txt` | event | `time|role|username|event|details` |

The root `Menu.txt` seeds Main Street Grill on the first run. Free text
(names, descriptions, reviews) can't contain `|` or line breaks; `TextUtil` and
`MenuItem` reject them.

Menu and user files are rewritten through a temporary file and an atomic move,
so a crash can't leave half a file. `orders.txt` is append-only: every change
adds a full snapshot. On startup `FileManager.loadOrders()` replays it. For each
new line it tries every real order action on the previous snapshot and accepts
the line only if one of them produces it exactly, so a log that skips a step is
rejected. Store ratings are rebuilt from the log in order. Driver rating lists
are saved as snapshots with each new rating.

If any file is broken or missing, startup stops with the file name and line
number instead of quietly replacing data. A lock file stops two copies of the
app from editing the same folder. Data from the older single-restaurant version
is detected and gets a clear message.

## The interfaces and activity logging

Each role has its own sidebar in the desktop app:

- Customer: Stores (with search), store menu and cart, My orders, Activity
- Store: Orders, Menu, Sales, Store settings, Activity
- Driver: Deliveries, My ratings, Activity
- Admin: All orders, Stores, Drivers, Reports, Accounts, Activity

The terminal version offers the same actions as numbered options. Every
request, login, file read, and save is written to `activity.txt` with the
user's role and name. Customers, stores, and drivers see their own events;
admins see everything. Passwords and hashes are never logged.

## Checks

`test.bat --desktop` (or `test.sh --desktop`) runs:

- 246 backend checks: the full order flow for all four roles, FIFO dispatch,
  rating-based and longest-waiting driver choice, the ten-rating window, store
  approval and suspension, sold-out items, closed stores, fees and tips,
  store reviews, reorders, queue positions, both reports, permissions,
  restarts, interrupted saves, broken and old-format files, and file locking
- 26 terminal and packaged-JAR checks in separate Java processes
- 68 desktop checks that run the real button handlers without showing a window

`test.bat --real` (or `test.sh --real`) also runs 79 checks that drive the
visible window with the real mouse and keyboard, including every dropdown and
pop-up dialog. The tip dropdown used to break the window. The desktop checks
missed it because they never opened the real dropdown list, so this test was
added to catch that kind of bug.

All of them pass on Windows 11 with JDK 21. A Windows/macOS/Linux GitHub
Actions template is in `java-checks.yml`.

## References

Oracle. (n.d.). *Class PriorityQueue<E>*. Java SE 17 & JDK 17 API documentation.
https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/PriorityQueue.html
