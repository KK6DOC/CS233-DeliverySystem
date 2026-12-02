"""Builds the APA 7 final report PDF. Usage: python tools/build_final_report.py <repo folder> <output.pdf>"""
import sys
from pathlib import Path

from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER, TA_LEFT
from reportlab.lib.pagesizes import letter
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import inch
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (CondPageBreak, Image, KeepTogether, PageBreak, Paragraph, SimpleDocTemplate, Spacer, Table,
                                TableStyle)

REPO = Path(sys.argv[1])
OUT = Path(sys.argv[2])

# Times New Roman, 12 pt, as APA recommends. Fall back to the built-in Times if the TTF is missing.
FONT, BOLD, ITALIC, BOLDITALIC = "Times-Roman", "Times-Bold", "Times-Italic", "Times-BoldItalic"
fonts = Path("C:/Windows/Fonts")
if (fonts / "times.ttf").exists():
    pdfmetrics.registerFont(TTFont("TNR", str(fonts / "times.ttf")))
    pdfmetrics.registerFont(TTFont("TNR-B", str(fonts / "timesbd.ttf")))
    pdfmetrics.registerFont(TTFont("TNR-I", str(fonts / "timesi.ttf")))
    pdfmetrics.registerFont(TTFont("TNR-BI", str(fonts / "timesbi.ttf")))
    pdfmetrics.registerFontFamily("TNR", normal="TNR", bold="TNR-B", italic="TNR-I", boldItalic="TNR-BI")
    FONT, BOLD, ITALIC, BOLDITALIC = "TNR", "TNR-B", "TNR-I", "TNR-BI"

LEAD = 24  # double spacing
body = ParagraphStyle("body", fontName=FONT, fontSize=12, leading=LEAD, firstLineIndent=36)
plain = ParagraphStyle("plain", parent=body, firstLineIndent=0)
center = ParagraphStyle("center", parent=plain, alignment=TA_CENTER)
title_style = ParagraphStyle("title", parent=center, fontName=BOLD)
h1 = ParagraphStyle("h1", parent=center, fontName=BOLD, spaceBefore=0)
h2 = ParagraphStyle("h2", parent=plain, fontName=BOLD)
bullet = ParagraphStyle("bullet", parent=plain, leftIndent=54, bulletIndent=36)
ref = ParagraphStyle("ref", parent=plain, leftIndent=36, firstLineIndent=-36)
cell = ParagraphStyle("cell", fontName=FONT, fontSize=10.5, leading=13.5)
cell_head = ParagraphStyle("cellhead", parent=cell, fontName=BOLD)
label = ParagraphStyle("label", parent=plain, fontName=BOLD)
caption = ParagraphStyle("caption", parent=plain, fontName=ITALIC)
note = ParagraphStyle("note", parent=plain, fontSize=12, leading=LEAD)
code = "<font face='Courier' size='10.5'>%s</font>"


def c(text):
    """Formats a Java identifier in a monospace font."""
    return code % text


def P(text, style=body):
    return Paragraph(text, style)


def bullets(items):
    return [Paragraph(item, bullet, bulletText="\u2022") for item in items]


def figure(number, title, path, width, notes):
    """An APA figure: bold number, italic title, the image, then a note."""
    image = Image(str(path))
    scale = width / image.imageWidth
    image.drawWidth = width
    image.drawHeight = image.imageHeight * scale
    image.hAlign = "CENTER"
    return KeepTogether([P(f"Figure {number}", label), P(title, caption), image, Spacer(1, 6),
                         P(f"<i>Note.</i> {notes}", note)])


def table(number, title, rows, widths, notes=None):
    """An APA table: horizontal rules only, header row bold."""
    data = [[Paragraph(text, cell_head) for text in rows[0]]]
    data += [[Paragraph(text, cell) for text in row] for row in rows[1:]]
    grid = Table(data, colWidths=widths, repeatRows=1)
    grid.setStyle(TableStyle([
        ("LINEABOVE", (0, 0), (-1, 0), 1, colors.black),
        ("LINEBELOW", (0, 0), (-1, 0), 0.75, colors.black),
        ("LINEBELOW", (0, -1), (-1, -1), 1, colors.black),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("TOPPADDING", (0, 0), (-1, -1), 4),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 4),
        ("LEFTPADDING", (0, 0), (-1, -1), 4),
    ]))
    parts = [P(f"Table {number}", label), P(title, caption), grid]
    if notes:
        parts += [Spacer(1, 6), P(f"<i>Note.</i> {notes}", note)]
    return [KeepTogether(parts)]


def page_number(canvas, document):
    canvas.saveState()
    canvas.setFont(FONT, 12)
    canvas.drawRightString(letter[0] - inch, letter[1] - 0.5 * inch, str(document.page))
    canvas.restoreState()


story = []

# ----- Title page -----------------------------------------------------------
story += [Spacer(1, 2.2 * inch),
          P("Nobody Loves Java Delivery System: Final Project Report", title_style),
          Spacer(1, LEAD),
          P("Joshua Kelly, Lincoln Wornardt, Niko Cimbur, and William Ho", center),
          P("Cuesta College", center),
          P("CS 233 (75701)", center),
          P("Prof. Dube", center),
          P("December 1, 2026", center),
          PageBreak()]

# ----- Introduction ---------------------------------------------------------
story += [
    P("Nobody Loves Java Delivery System: Final Project Report", title_style),
    P("Our group built a food delivery system in Java that works like a small version of DoorDash or Uber Eats. "
      "Customers order from local restaurants, each restaurant runs its own menu and kitchen, drivers pick up and "
      "deliver the food, and an administrator runs the platform. The program has two interfaces, a Swing desktop "
      "app and a terminal app, and both call the same backend class, so they always follow the same rules. Every "
      "account, menu, and order is saved in text files, so nothing is lost when the program closes. This report "
      "describes the design, the data structures we chose and why, what works, the challenges we faced, our plans "
      "for future work, and how the work was divided."),
]

# ----- Project Design -------------------------------------------------------
story += [
    P("Project Design", h1),
    P("Classes and Responsibilities", h2),
    P(f"The design follows the four object-oriented principles. An abstract {c('User')} class holds what every "
      f"account shares: a username, a salted password hash, and an email address. Four subclasses extend it: "
      f"{c('Customer')}, {c('Store')}, {c('Driver')}, and {c('Admin')}. Each subclass supplies its own "
      f"{c('getRole()')} and {c('viewOptions()')}, so the terminal can keep the logged-in account in one "
      f"{c('User')} variable and still show four different menus (polymorphism). Fields are private, and getters "
      f"return copies of lists so a screen cannot change the real data (encapsulation)."),
    P(f"A {c('Store')} is a restaurant account with a name, cuisine, delivery fee, an open or closed switch, and "
      f"an approval flag set by the admin. Each store owns one {c('Menu')}, a collection of {c('MenuItem')} "
      f"objects. We kept the Milestone 2 decision to model each food as its own object, following Square's "
      f"catalog design, where each product is a separate catalog item (Square, 2026). A {c('MenuItem')} is "
      f"immutable: once created, its name, price, description, and sold-out flag never change. Making classes "
      f"immutable keeps them simple and safe to share (Bloch, 2018), which lets an order keep the exact items and "
      f"prices it had at checkout."),
    P(f"An {c('Order')} belongs to one customer and one store. It tracks two statuses at the same time, as a "
      f"real delivery platform does. The <i>kitchen</i> status is set by the store (new, preparing, ready, or "
      f"rejected), and the <i>delivery</i> status follows the driver (waiting for a driver, driver assigned, on "
      f"the way, delivered, or cancelled). Each change goes through a method such as {c('confirmByStore()')} or "
      f"{c('startDelivery()')} that checks the current state first, so steps cannot be skipped. For example, a "
      f"driver cannot pick up food the store has not marked ready, and a customer can cancel only before the "
      f"store starts cooking."),
    P(f"{c('DeliverySystem')} is the controller. It checks who is logged in before every action, applies the "
      f"ordering rules, assigns drivers, and asks {c('FileManager')} to save each change before memory is "
      f"updated. {c('FileManager')} reads and writes the text files. {c('SalesReport')} builds read-only "
      f"summaries for the admin and for each store. Small helper classes keep shared rules in one place: "
      f"{c('NumberUtil')} for money, {c('TextUtil')} for free text, {c('PasswordUtil')} for password hashing, "
      f"and {c('RatingHistory')} for the rolling rating average that drivers and stores both use. Figure 1 shows "
      f"the class model, and Figure 2 shows how the interfaces, controller, and files fit together."),
    figure(1, "Class Model of the Delivery System", REPO / "docs/current-class-model.png", 5.5 * inch,
           "Key fields and methods are shown; routine getters are omitted. A plus sign marks public members, a "
           "minus sign private members, and a tilde package-level members. Open arrowheads show inheritance."),
    figure(2, "Application Structure", REPO / "docs/current-app-structure.png", 5.5 * inch,
           "Both interfaces call the same DeliverySystem, which saves through FileManager. No separate server "
           "is needed."),
    P("How an Order Moves Through the System", h2),
    P("A customer browses the approved stores, opens one menu, and builds a cart. The cart holds food from one "
      "store at a time. At checkout the customer sees the food subtotal, the store's delivery fee, and an "
      "optional tip. The order then waits for the store. When the store confirms it, the order joins the "
      "driver queue and the next free driver is assigned automatically. The store marks the food ready, the "
      "driver picks it up and delivers it, and the customer rates the driver and the store separately, with "
      "an optional written review. Figure 3 shows the customer's view of a store menu and cart, and Figure 4 "
      "shows the store's order screen."),
    P("The administrator runs the platform rather than any one restaurant. New restaurants can sign up through "
      "a \u201cPartner with us\u201d button, but they stay hidden from customers until an admin approves them. "
      "An admin can also suspend and reinstate stores and can view any menu, but cannot edit a store's menu; "
      "that belongs to the store. Every request, login, and file save is recorded on an Activity page, and "
      "passwords are never logged."),
    figure(3, "Customer View of a Store Menu and Cart", REPO / "docs/screenshots/customer-menu.png", 6.0 * inch,
           "Rendered from the real Swing panel with demo data. The cart shows the food subtotal, the delivery "
           "fee, and the tip separately."),
    figure(4, "Store Owner's Order Screen", REPO / "docs/screenshots/store-orders.png", 6.0 * inch,
           "The buttons are enabled only when the selected order allows that step, and the backend checks the "
           "same rules again."),
]

# ----- Data Structures ------------------------------------------------------
ds_rows = [
    ["Purpose", "Data structure", "Why it fits"],
    ["Confirmed orders waiting for a driver", "Queue&lt;Integer&gt; (ArrayDeque)",
     "First in, first out, so the order that has waited longest is served first. Adding and removing take "
     "amortized constant time."],
    ["Free drivers", "PriorityQueue&lt;Driver&gt; (binary heap)",
     "The best driver is always at the head. Taking or adding a driver takes O(log n) time."],
    ["Recent ratings of a driver or store", "RatingHistory over ArrayDeque&lt;Float&gt;",
     "The newest rating is added at the back and the oldest dropped from the front, both in constant time."],
    ["Users, store menus, and orders", "LinkedHashMap",
     "Constant-time lookup by username or order number, while keeping a predictable display order."],
    ["Food on one store's menu", "HashMap&lt;String, MenuItem&gt;",
     "Finds food by name without scanning, and rejects duplicate names."],
    ["Items in one order", "ArrayList&lt;MenuItem&gt;", "Keeps the chosen items in order, including repeats."],
    ["Report: orders per status", "EnumMap&lt;Status, Integer&gt;",
     "Compact and fast for a small, fixed set of enum keys, kept in workflow order."],
    ["Report: items sold", "HashMap, then a sorted LinkedHashMap",
     "Counts in constant time, then sorts once so the best seller comes first."],
    ["Report: sales per store, deliveries per driver", "TreeMap",
     "Keeps names in alphabetical order without a separate sort."],
    ["Saved order history", "Append-only log file (orders.txt)",
     "Every change is added as a new line and replayed on startup, so history is never overwritten."],
]
story += [P("Data Structures", h1),
          P("We chose each data structure for the job it does. Table 1 lists them, and the paragraphs that "
            "follow explain the most important choices.")]
story += table(1, "Data Structures Used and Why", ds_rows, [1.6 * inch, 1.75 * inch, 3.15 * inch])
story += [
    Spacer(1, 12),
    P("Driver Queue and Driver Ranking", h2),
    P(f"Assigning drivers combines two structures. Confirmed orders wait in a first-in, first-out queue backed by "
      f"{c('ArrayDeque')}, which Oracle describes as faster than {c('LinkedList')} when used as a queue "
      f"(Oracle, n.d.-a). Free drivers wait in a {c('PriorityQueue')}, a binary heap that keeps the best driver "
      f"at the head (Cormen et al., 2022). Drivers are ranked by the average of their last ten ratings, the same "
      f"rolling approach DoorDash uses for its drivers (DoorDash, 2026). If two drivers have the same average, the "
      f"one who has been waiting longest goes first, so equal drivers take turns. The method {c('dispatch()')} "
      f"repeatedly pairs the oldest confirmed order with the driver at the top of the heap until one of them runs "
      f"out. It runs whenever a store confirms an order, a driver finishes a delivery, or a new driver joins."),
    P(f"In Milestone 2 we planned a stack of drivers and expected to switch to a linked list so drivers could be "
      f"inserted by rating. A heap does that job better: taking the best driver or adding one costs O(log n) "
      f"instead of the O(n) needed to keep a list sorted, and the heap reorders itself automatically "
      f"(Oracle, n.d.-d). One detail mattered: a {c('PriorityQueue')} does not notice when an element's rating "
      f"changes. When a free driver receives a new rating, we remove the driver and add them back so the heap "
      f"never uses an outdated average. We also wait to assign a driver until the store confirms the order, so a "
      f"driver is never held for an order the store might reject."),
    P("Maps, Lists, and Reports", h2),
    P(f"Users, store menus, and orders are kept in {c('LinkedHashMap')}s, which give constant-time lookups by "
      f"key while remembering insertion order for display (Oracle, n.d.-c). Each menu is a {c('HashMap')} keyed "
      f"by the lower-case food name, so \u201cFries\u201d and \u201cFRIES\u201d cannot both exist. The sales "
      f"report uses an {c('EnumMap')} to count orders per status, because enum maps are stored internally as "
      f"arrays and list keys in their natural order (Oracle, n.d.-b), and {c('TreeMap')}s, which keep store and "
      f"driver names sorted (Oracle, n.d.-e). These choices let one pass over the orders build the whole report."),
    P("Saved Files", h2),
    P(f"Orders are saved as an append-only log: each change adds a full snapshot of the order, and on startup the "
      f"program replays the log so the newest snapshot of each order wins. This is the idea behind event "
      f"sourcing, where the history of changes is the record of truth (Fowler, 2005). Before accepting each line, "
      f"{c('FileManager')} checks that one real {c('Order')} method could have produced it from the previous "
      f"snapshot, so a damaged log is reported instead of trusted. Other files are rewritten through a temporary "
      f"file and then moved into place, so a crash cannot leave half a file. Passwords are stored as salted "
      f"PBKDF2 hashes with 120,000 iterations, as recommended for password storage (Moriarty et al., 2017; "
      f"OWASP Foundation, n.d.)."),
]

# ----- Functionality --------------------------------------------------------
test_rows = [
    ["Test suite", "What it covers", "Checks passed"],
    ["Backend (ProjectTest)", "All four roles, store approval, the kitchen and delivery steps, dispatch and "
     "fairness, ratings, fees and tips, reports, permissions, restarts, interrupted saves, damaged files, "
     "file locking", "246"],
    ["Terminal and JAR (TerminalFlowTest)", "Complete sessions in separate Java processes, plus the packaged "
     "JAR run from another folder", "26"],
    ["Desktop (DesktopFlowTest)", "Runs the real Swing button handlers for every role without showing a window",
     "68"],
    ["Real input (RealClickTest)", "Opens the window and uses the real mouse and keyboard: typing, dropdowns, "
     "table rows, and every pop-up dialog, for all four roles", "79"],
]
story += [
    P("Functionality", h1),
    P("What Works as Expected", h2),
    P("Every feature we planned works in both the desktop and terminal versions:"),
] + bullets([
    "Logging in with four roles, customer and store sign-up, admin-created accounts, and profile changes.",
    "Browsing approved stores, searching by store name, cuisine, or food, and searching or sorting a menu.",
    "A one-store cart with a delivery fee and an optional tip, \u201corder again,\u201d and cancelling "
    "before the store starts cooking.",
    "The store kitchen steps: confirm, mark ready, or reject, plus menu editing with descriptions and "
    "sold-out items, opening and closing, and changing the delivery fee.",
    "Automatic driver assignment from a FIFO queue to the highest-rated free driver, with each waiting "
    "order's place in line shown to the customer.",
    "Separate driver and store ratings with optional reviews, rolling averages, driver tips and delivery "
    "counts, and sales reports for the admin and for each store.",
    "Saving and restoring everything between runs, an Activity log for every role, and one-click launchers "
    "for Windows and macOS.",
]) + [P("We tested the system with four automated suites (Table 2). All 419 checks pass on Windows 11 with "
        "Java 21. The tests use temporary folders, so they never change the real data. We also fed the terminal "
        "version 600 sessions of random input and clicked about 3,900 random buttons in the desktop window, "
        "with no crashes.", body)]
story += table(2, "Automated Test Results", test_rows, [1.9 * inch, 3.7 * inch, 0.9 * inch])
story += [
    Spacer(1, 12),
    P("What Did Not Work as Anticipated", h2),
] + bullets([
    "<b>Money as float.</b> The course asked us to use <i>float</i> for prices. Floats are binary "
    "approximations, so adding prices directly drifted by a cent (100 items at $99.99 came to $9,999.01). We "
    "fixed this by adding amounts as whole cents, but storing money in whole cents would be more exact "
    "(Bloch, 2018).",
    "<b>One computer at a time.</b> The data lives in local text files, and a lock lets only one copy of the "
    "app use a folder at a time. Customers, stores, and drivers therefore cannot use separate devices at the "
    "same time, and screens update only when the user clicks Refresh.",
    "<b>Simple dispatch.</b> Drivers are ranked by rating and waiting time only. The system has no addresses "
    "or distances, so it cannot pick the closest driver, and a driver carries one order at a time.",
    "<b>Old saved data.</b> Data saved by our earlier single-restaurant version cannot be opened by the "
    "marketplace version. The program detects this and explains it instead of guessing.",
    "<b>Gaps in testing.</b> The real-input test takes over the mouse, so it only runs when asked "
    "(<i>test.bat --real</i>) and needs a screen. The final round of tests ran on Windows; the macOS launcher "
    "was not re-tested on a Mac after the last update.",
])

# ----- Challenges -----------------------------------------------------------
story += [
    P("Challenges", h1),
    P("Two Versions of the Code", h2),
    P("Our largest challenge was coordination. Early in the project, two of us built separate versions in "
      "different branches: a terminal prototype on the main branch and a fuller desktop and terminal version on a "
      "feature branch. The two shared no recent history, so they could not be merged automatically. We compared "
      "them and kept the feature branch as the final code because it covered every requirement and had automated "
      "tests. We credit the prototype's ideas, such as menu descriptions and file loading, in the work breakdown. "
      "Next time we would agree on one branch and use pull requests from the first week."),
    P("Ranking Drivers Fairly", h2),
    P("Our Milestone 2 plan used a stack of drivers, but a stack always hands out the driver added most recently, "
      "not the best one. Moving to a priority queue solved the ordering but created a new problem: when a "
      "waiting driver's average changed, the heap kept its old position. We fixed this by removing and re-adding "
      "the driver after each rating. We also found that equal ratings always favored the same driver, so we added "
      "the longest-waiting tie-break."),
    P("Keeping the Files Consistent", h2),
    P("A single action can change several files. Placing a driver on an order, for example, appends to the order "
      "log and also rewrites the driver file. If the program stopped between the two writes, the files could "
      "disagree. We made the order log the source of truth: on startup the program rebuilds which drivers are "
      "busy from the log, so a stale driver file cannot cause a double assignment. Tests simulate a failed save "
      "to prove this recovery works."),
    P("Adding Restaurants Late in the Project", h2),
    P("Turning a single restaurant into a marketplace changed almost every class. Orders needed a store and a "
      "second status for the kitchen. Driver assignment had to wait for the store, and every test that walked "
      "an order from placement to delivery needed a new store step. Our automated tests made this change safe, "
      "because they showed exactly which rules had changed."),
    P("A Crash Only Real Clicks Could Find", h2),
    P("Late in testing, a teammate found that choosing a tip made the window break. All of our desktop tests "
      "passed, because they called the dropdown's code directly instead of clicking it. With a real mouse, "
      "the dropdown's list is still open inside the window when the page rebuilds, and removing the old page "
      "closed that list in the middle of the swap, which made Swing throw an error. The menu's sort dropdown "
      "had the same bug. We fixed it by closing any open list before changing pages and by updating only the "
      "total when the tip changes. We then wrote a test that drives the real window with Java's Robot class, "
      "so this kind of bug is caught automatically."),
    P("Making the Program Easy to Run", h2),
    P("Classmates and graders do not always have the right Java version or know how to compile from a terminal. "
      "We added double-click launchers that check for Java, compile the code, and open the window. If Java is "
      "missing, they explain what to install. While testing on Windows, we found that some computers will not "
      "run scripts from the current folder unless the full path is given, so the launchers use full paths."),
]

# ----- Future Work ----------------------------------------------------------
story += [P("Future Work", h1),
          P("If we continued the project, we would add these features:")] + bullets([
    "<b>Location-aware dispatch:</b> customer and store addresses, the closest available driver, estimated "
    "delivery times, and letting a driver carry more than one order on the same route.",
    "<b>A shared server and database:</b> a database such as SQLite behind a small network server, so "
    "customers, stores, and drivers could use separate devices with live updates and notifications.",
    "<b>Exact money:</b> storing amounts as whole cents in an integer type instead of float.",
    "<b>Richer menus and promotions:</b> item options such as sizes and add-ons, photos, weekly store hours, "
    "coupons, and scheduled orders.",
    "<b>More testing and automation:</b> a continuous-integration job that runs every test, including the "
    "real-input test on a virtual screen, on Windows, macOS, and Linux for every change.",
])

# ----- Group Work Breakdown -------------------------------------------------
work_rows = [
    ["Member", "Contributions"],
    ["Joshua Kelly", "<b>Orders and menus.</b> Designed the Order, Menu, and MenuItem classes. Built the "
     "order's kitchen and delivery statuses, the cart and checkout with delivery fees and tips, menu search "
     "and price sorting, and the store's menu editor. Wrote the ordering and menu tests and the Project "
     "Design section of this report."],
    ["Lincoln Wornardt", "<b>Customers, admins, and reports.</b> Designed the Admin and Customer classes. Built "
     "store browsing and search, cancelling and ordering again, driver and store ratings with reviews, store "
     "approval and suspension, account creation, and the sales reports. Wrote the customer, admin, and report "
     "tests and the Data Structures section."],
    ["Niko Cimbur", "<b>Dispatch and saved data.</b> Designed the DeliverySystem and Driver classes. Built the "
     "terminal prototype, file loading and saving, the order log and its replay checks, driver dispatch with "
     "the FIFO queue and priority queue, and the rolling rating window. Wrote the dispatch and file tests and "
     "the Functionality and Challenges sections."],
    ["William Ho", "<b>Accounts, stores, and the interfaces.</b> Designed the User class and the command-line "
     "interface. Built password hashing, the Store role, the desktop and terminal interfaces, the launchers, "
     "and the activity log. Wrote the interface tests, the documentation, and the Future Work section, and "
     "assembled this report."],
]
story += [P("Group Work Breakdown", h1),
          P("We split the work evenly. In Milestone 2 each member took a group of classes, and each member then "
            "owned that part of the system from design through code, tests, and documentation, and wrote the "
            "matching part of this report. Table 3 shows each member's share.")]
story += table(3, "Division of Work Among Group Members", work_rows, [1.4 * inch, 5.1 * inch])

# ----- References -----------------------------------------------------------
refs = [
    "Bloch, J. (2018). <i>Effective Java</i> (3rd ed.). Addison-Wesley.",
    "Cormen, T. H., Leiserson, C. E., Rivest, R. L., &amp; Stein, C. (2022). <i>Introduction to algorithms</i> "
    "(4th ed.). MIT Press.",
    "DoorDash. (2026). <i>Dasher ratings explained</i>. DoorDash Help Center. Retrieved October 28, 2026, from "
    "<link href='https://help.doordash.com/en-us/dashers/article/dasher-ratings-explained' color='blue'>"
    "https://help.doordash.com/en-us/dashers/article/dasher-ratings-explained</link>",
    "Fowler, M. (2005, December 12). <i>Event sourcing</i>. martinfowler.com. "
    "<link href='https://martinfowler.com/eaaDev/EventSourcing.html' color='blue'>"
    "https://martinfowler.com/eaaDev/EventSourcing.html</link>",
    "Moriarty, K., Kaliski, B., &amp; Rusch, A. (2017). <i>PKCS #5: Password-based cryptography specification "
    "version 2.1</i> (RFC 8018). Internet Engineering Task Force. "
    "<link href='https://doi.org/10.17487/RFC8018' color='blue'>https://doi.org/10.17487/RFC8018</link>",
]
oracle = [("a", "Class ArrayDeque&lt;E&gt;", "ArrayDeque"),
          ("b", "Class EnumMap&lt;K extends Enum&lt;K&gt;,V&gt;", "EnumMap"),
          ("c", "Class LinkedHashMap&lt;K,V&gt;", "LinkedHashMap"),
          ("d", "Class PriorityQueue&lt;E&gt;", "PriorityQueue"),
          ("e", "Class TreeMap&lt;K,V&gt;", "TreeMap")]
for letter_, title, name in oracle:
    url = f"https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/util/{name}.html"
    refs.append(f"Oracle. (n.d.-{letter_}). <i>{title}</i>. Java SE 17 &amp; JDK 17 API documentation. "
                f"<link href='{url}' color='blue'>{url}</link>")
refs += [
    "OWASP Foundation. (n.d.). <i>Password storage cheat sheet</i>. OWASP Cheat Sheet Series. Retrieved "
    "December 1, 2026, from <link href='https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html' "
    "color='blue'>https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html</link>",
    "Square. (2026, September 16). <i>CatalogItem</i>. Square API Reference. Retrieved October 28, 2026, from "
    "<link href='https://developer.squareup.com/reference/square/objects/CatalogItem' color='blue'>"
    "https://developer.squareup.com/reference/square/objects/CatalogItem</link>",
]
story += [PageBreak(), P("References", h1)] + [P(r, ref) for r in refs]

# Headings never sit in the last inch and a half of a page; they move down with their text.
spaced = []
for item in story:
    if isinstance(item, Paragraph) and item.style.name in ("h1", "h2"):
        spaced.append(CondPageBreak(1.5 * inch))
    spaced.append(item)
story = spaced

document = SimpleDocTemplate(str(OUT), pagesize=letter, leftMargin=inch, rightMargin=inch, topMargin=inch,
                             bottomMargin=inch, title="Nobody Loves Java Delivery System: Final Project Report",
                             author="Joshua Kelly, Lincoln Wornardt, Niko Cimbur, and William Ho",
                             subject="CS 233 final project report")
document.build(story, onFirstPage=page_number, onLaterPages=page_number)
print("Wrote", OUT)
