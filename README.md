# CS233 Delivery System

Our CS 233 group project at Cuesta College (group: **Nobody Loves Java**).

It's a small food delivery marketplace written in Java, kind of like DoorDash or
Uber Eats. Customers order from local restaurants, each restaurant runs its own
menu and kitchen, drivers pick up and deliver the food, and an admin runs the
whole platform. There's a Swing desktop app and a terminal version, and both use
the same backend and the same saved files.

![Customer ordering from a store](docs/screenshots/customer-menu.png)

## Quick start

1. Install a free **JDK 17 or newer** if you don't have one, for example
   [Eclipse Temurin](https://adoptium.net/temurin/releases/). Keep the option
   that adds Java to PATH.
2. **Windows:** double-click **`Start Delivery System.bat`**.
   **Mac:** double-click **`Start Delivery System.command`**. If macOS blocks
   it, right-click it and choose **Open** the first time.
3. Pick a demo account from the dropdown on the sign-in screen and click **Sign in**.

The launcher compiles the code and opens the window. If Java is missing, it
tells you what to install instead of just closing. If you only have a Java
runtime (no compiler), it runs the prebuilt `CS233DeliverySystem.jar` when that
file is next to it. The JAR isn't in the repo, but it's included in our
submission ZIP, and `build.bat` / `build.sh` makes one.

Want the terminal version? Run `.\run.bat --cli` on Windows or `./run.sh --cli`
on a Mac. For a computer with no Java at all, `package.bat` / `package.sh`
builds a stand-alone copy with its own Java runtime (about 150 MB).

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

New customers can sign up with **New customer** on the sign-in screen.
Restaurants can sign up with **Partner with us**, but their store stays hidden
until an admin approves it.

## What each role can do

- **Customers** browse stores (search by store name, cuisine, or food), open a
  menu, and fill a cart from one store at a time. Checkout shows the food total,
  the store's delivery fee, and an optional tip. They can track each order,
  cancel it until the store starts cooking, order it again, and rate the driver
  and the store separately, with an optional review.
- **Stores** confirm or reject new orders, mark food ready for pickup, manage
  their own menu (prices, descriptions, sold out), open or close, change their
  delivery fee, and see their sales and reviews.
- **Drivers** pick up orders once the food is ready, mark them delivered, and
  see their rating, deliveries, and tips.
- **Admins** approve, suspend, and reinstate stores, look at any store's menu,
  see every order and driver, create accounts, and read the platform sales
  report. Admins can't edit a store's menu, since the menu belongs to the store.

Every role also has an **Activity** page that shows the real requests and file
saves behind each button (saved in `activity.txt`). Passwords and hashes are
never logged.

## How an order moves

```
Customer places order  ->  Waiting for store
Store confirms         ->  Preparing      (order joins the line for a driver)
Next free driver       ->  driver assigned automatically
Store marks ready      ->  Ready for pickup
Driver picks it up     ->  On the way
Driver delivers        ->  Delivered      (customer rates the driver and the store)
```

A store can reject a new order, and a customer can cancel until the store
confirms it.

**How drivers get assigned.** Confirmed orders wait in a FIFO queue, so the
order that has waited longest goes first. Free drivers wait in a priority queue
sorted by their average rating (their last ten ratings), highest first. If two
drivers have the same average, whoever has been free the longest goes first, so
drivers take turns. When a waiting driver gets a new rating, we take them out
and put them back so their place is right. Assignment runs whenever a store
confirms an order, a driver finishes a delivery, a new driver is added, or the
app starts.

Orders keep their prices, fee, and tip from checkout, so changing the menu later
never changes an old order. Money is stored as `float` (the course asked for
it) and added up in whole cents so totals don't drift.

## Saved files

Running from the project folder creates a `data` folder with `menus.txt`,
`stores.txt`, `customers.txt`, `drivers.txt`, `admins.txt`, `orders.txt`, and
`activity.txt`. The `Menu.txt` in the project folder sets up Main Street Grill's
menu on the first run. User files store salted PBKDF2 password hashes, never
passwords.

`orders.txt` is a log: every change adds a new full line for that order. On
startup the app replays the log and checks every step with the same `Order`
methods the app uses, so a file that skips a step gets rejected instead of
trusted. Broken or missing files are reported with the file name and line number
instead of being quietly replaced with demo data. Only one copy of the app can
use a data folder at a time.

For a separate set of demo data, add `--data-dir "some folder"`. A data folder
from our older single-restaurant version won't open, so start a new folder.

## Testing

Run `.\test.bat --desktop` on Windows or `./test.sh --desktop` on a Mac. The
tests use temporary folders and never touch your `data` folder:

| Test | Checks | What it covers |
| --- | --- | --- |
| `ProjectTest` | 246 | Orders, stores, dispatch, ratings, fees and tips, reports, permissions, restarts, broken files, file locking |
| `TerminalFlowTest` | 26 | Whole terminal sessions and the packaged JAR, in separate Java processes |
| `DesktopFlowTest` | 68 | The real desktop button handlers for every role, without showing a window |
| `RealClickTest` | 79 | The real window with the real mouse and keyboard: typing, dropdowns, table rows, and every pop-up |

`RealClickTest` only runs with `--real` instead of `--desktop`, because it takes
over the mouse. Keep your hands off the computer for about a minute while it
runs. We added it after picking a tip crashed the window: the other desktop
tests called the dropdown's code directly, so they never saw the real dropdown
list, and that's where the bug was.

All 419 checks pass on Windows 11 with JDK 21. `--desktop` also saves
screenshots of every screen to `build/previews`.

`.\build.bat` or `./build.sh` builds `build/app/CS233DeliverySystem.jar` with
the starting menu next to it.

### VS Code

Open this folder, go to **Run and Debug**, pick **Delivery System - Desktop**
or **Delivery System - CLI**, and press F5. You'll need the **Language Support
for Java by Red Hat** and **Debugger for Java by Microsoft** extensions (they're
in the workspace recommendations). `Main.main()` is where the program starts.

## What's in the project

| Folder | What's there |
| --- | --- |
| `src/` | The app: 19 classes. `DeliverySystem` has all the rules, `FileManager` handles the files, and `DeliveryApp` / `TerminalApp` are the two interfaces. Every method has a comment that says what it's for. |
| `tests/` | The four test programs above, plus `UiPreview` for screenshots |
| `tools/` | `DiagramExport` (draws our class diagrams) and the scripts that build our report PDFs |
| `docs/` | Design notes, a function-by-function guide, the demo script, diagrams, and screenshots |

## Known limits

- Money uses `float` because the assignment asked for it. We add it up in whole
  cents, but storing whole cents in an `int` would be more exact.
- Everything is saved in local text files, so it runs on one computer at a time,
  and screens update when you click **Refresh**.
- Dispatch only looks at ratings and wait time. There are no addresses, so it
  can't pick the closest driver, and a driver carries one order at a time.
- We tested on Windows 11. The Mac launcher wasn't re-tested on a Mac after the
  last update.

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

Taken from the real Swing screens with temporary demo data:
[login](docs/screenshots/login.png),
[stores](docs/screenshots/customer.png),
[store menu and cart](docs/screenshots/customer-menu.png),
[customer orders](docs/screenshots/customer-orders.png),
[store orders](docs/screenshots/store-orders.png),
[store menu editor](docs/screenshots/store-menu.png),
[store sales](docs/screenshots/store-sales.png),
[store settings](docs/screenshots/store-settings.png),
[driver](docs/screenshots/driver.png),
[driver ratings](docs/screenshots/driver-ratings.png),
[admin stores](docs/screenshots/admin-stores.png),
[admin reports](docs/screenshots/admin-reports.png),
[activity](docs/screenshots/admin-activity.png).

## Team

Joshua Kelly, Lincoln Wornardt, Niko Cimbur, and William Ho.
CS 233 (Section 75701), Cuesta College, Fall 2026.

- November 16, 2026: show the core classes, login, file I/O, and placing an order.
- November 30, 2026: submit the code and demonstrate the complete system.
