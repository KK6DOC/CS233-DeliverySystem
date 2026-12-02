# CS233 Delivery System

Our CS 233 group project (group: **Nobody Loves Java**). It's a small food
delivery marketplace in Java, in the spirit of DoorDash or Uber Eats. Customers
order from local stores, each store runs its own menu and kitchen, drivers pick
up and deliver, and an admin runs the platform. It has a Swing desktop app and a
terminal version that share the same backend and saved files.

## Quick start

1. Install a free **JDK 17 or newer** if you don't have one, for example
   [Eclipse Temurin](https://adoptium.net/temurin/releases/). Keep the option
   that adds Java to PATH.
2. **Windows:** double-click **`Start Delivery System.bat`**.
   **Mac:** double-click **`Start Delivery System.command`**. If macOS blocks
   it, right-click it and choose **Open** the first time.
3. Pick a demo account on the sign-in screen and click **Sign in**.

The launcher compiles the code and opens the window. If Java is missing, it
says what to install instead of failing silently. If you only have a Java
runtime (no compiler), it runs the prebuilt `CS233DeliverySystem.jar` when that
file sits next to it (it's included in the submission ZIP).

Prefer the terminal? Run `.\run.bat --cli` on Windows or `./run.sh --cli` on a
Mac. On computers without any Java at all, `package.bat` / `package.sh` builds
a stand-alone copy with its own Java runtime (about 150 MB).

## Demo accounts

| Role | Username | Password | Notes |
| --- | --- | --- | --- |
| Customer | customer | customer123 | |
| Store | store | store123 | Main Street Grill, free delivery |
| Store | sushi | store123 | Sakura Sushi, $1.99 delivery |
| Store | tacos | store123 | Taco Fiesta, waiting for admin approval |
| Driver | driver1 | driver123 | |
| Driver | driver2 | driver123 | |
| Admin | admin | admin123 | |

Customers can sign up from the login screen. Restaurants can sign up with
**Partner with us**; their store stays hidden until an admin approves it.

## The four dashboards

- **Customers** browse stores (search by store, cuisine, or food), open a menu,
  and build a cart from one store at a time. Checkout shows the food subtotal,
  the store's delivery fee, and an optional tip. They can follow each order,
  cancel it until the store starts cooking, order it again, and rate the
  driver and the store separately, with an optional review.
- **Stores** confirm or reject new orders, mark food ready for pickup, manage
  their menu (prices, descriptions, sold out), open or close, change their
  delivery fee, and see their sales and reviews.
- **Drivers** pick up orders once the food is ready, mark them delivered, and
  see their rating, deliveries, and tips.
- **Admins** approve, suspend, and reinstate stores, view any store's menu
  (read-only), see all orders and drivers, create accounts, and read the
  platform sales report. Admins can't edit a store's menu; that belongs to the store.

Every dashboard has an **Activity** page showing the real requests and file
saves behind it, kept in `activity.txt`. Passwords and hashes are never logged.

## How an order moves

```
Customer places order  ->  Waiting for store
Store confirms         ->  Preparing      (order joins the driver queue)
Next free driver       ->  driver assigned
Store marks ready      ->  Ready for pickup
Driver picks it up     ->  On the way
Driver delivers        ->  Delivered      (customer rates driver and store)
```

A store can reject a new order, and a customer can cancel until the store
confirms it.

**Assigning drivers.** Confirmed orders wait in a FIFO queue, so the oldest
one goes first. Free drivers wait in a priority queue ordered by their average
rating (their last ten ratings), highest first. If two drivers have the same
average, the one who has been free the longest goes first. When a waiting
driver gets a new rating, they're removed and re-added so the order stays
right. Assignment runs whenever a store confirms an order, a driver finishes a
delivery, or a new driver is added.

Orders keep their checkout prices, fee, and tip, so later menu changes never
change an old order. Money is stored as `float` and added up in whole cents.

## Saved files

Running from the project folder creates a `data` folder with `menus.txt`,
`customers.txt`, `drivers.txt`, `stores.txt`, `admins.txt`, `orders.txt`, and
`activity.txt`. The root `Menu.txt` seeds Main Street Grill on the first run.
User files store salted PBKDF2 password hashes, never passwords.

`orders.txt` is an append-only log. Every change adds a full snapshot, and on
startup the app replays the log through the same `Order` methods the app uses,
so a log that skips a step is rejected rather than trusted. Broken or missing
files are reported instead of being replaced with demo data. Only one copy of
the app can use a data folder at a time.

For a separate set of demo data, add `--data-dir "some folder"`. A data folder
from the older single-restaurant version won't open; start a new folder.

## Building and testing

Run `.\test.bat --desktop` on Windows or `./test.sh --desktop` on a Mac. The
tests use temporary folders and never touch your `data` folder:

- 246 backend checks (orders, stores, dispatch, ratings, fees and tips, reports,
  permissions, restarts, broken files, file locking)
- 26 terminal and packaged-JAR checks (real separate Java processes)
- 68 desktop checks (real button handlers, no window shown)

Use `--real` instead of `--desktop` to also run **79 real mouse and keyboard
checks**. That test opens the window and clicks, types, picks from dropdowns, and
fills in every pop-up for all four roles, so keep your hands off the mouse for
about a minute while it runs. It's the test that caught the tip-dropdown crash.

They all pass on Windows 11 with JDK 21. `--desktop` also renders the screen
previews into `build/previews`.

`.\build.bat` or `./build.sh` creates `build/app/CS233DeliverySystem.jar` with
the starting menu beside it.

### VS Code

Open this folder, go to **Run and Debug**, pick **Delivery System - Desktop**
or **Delivery System - CLI**, and press F5. It needs the **Language Support for
Java by Red Hat** and **Debugger for Java by Microsoft** extensions (listed in
the workspace recommendations). `Main.main()` is the entry point.

## Documentation

![Current class model](docs/current-class-model.png)

- [Class model](docs/current-class-model.png) / [editable](docs/current-class-model.excalidraw)
- [App structure](docs/current-app-structure.png) / [editable](docs/current-app-structure.excalidraw)
- [Design notes and OOP explanations](docs/design.md)
- [Function-by-function guide](docs/function-guide.md)
- [Demo walkthrough](docs/demo.md)
- [Run/debug troubleshooting](docs/debugging.md)
- Original design: [PNG](docs/class-diagram.png) / [editable](docs/class-diagram.excalidraw)

## Screens

Rendered from the real Swing panels with temporary demo data:
[login](docs/screenshots/login.png),
[stores](docs/screenshots/customer.png),
[store menu and cart](docs/screenshots/customer-menu.png),
[customer orders](docs/screenshots/customer-orders.png),
[store orders](docs/screenshots/store-orders.png),
[store menu editor](docs/screenshots/store-menu.png),
[store sales](docs/screenshots/store-sales.png),
[driver](docs/screenshots/driver.png),
[admin stores](docs/screenshots/admin-stores.png),
[admin reports](docs/screenshots/admin-reports.png),
[activity](docs/screenshots/admin-activity.png).

## Due dates

- November 16, 2026: show the core classes, login, file I/O, and placing an order.
- November 30, 2026: submit the code and demonstrate the complete system.
