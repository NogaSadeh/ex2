# FoodHub Market – Orders, Payments and the Yearly Revenue Report

Assignment 3, *Design and Implementation of Information Systems*, Semester A 2027, University of Haifa.

This folder contains the design and the Java implementation of the FoodHub Market **order and payment
management**. The scope comes from the original and the additional descriptions
([`docs/descriptions ( (original, additional).txt`](docs/)). The design follows the Entity-Control-Boundary
(ECB) pattern. The data is in a Microsoft Access database. The Yearly Revenue Report is made with **JasperReports**.

The project extends the ex2 project (dishes, ingredients and allergens). The ex2 functions are still available.

With the application, you can:

- sign in as a customer with a phone number, or register a new customer;
- create an individual order, or a group order with a purpose, a unique group code and a QR code;
- join a group order with its code or with its QR code image (maximum 5 participants);
- add dishes from different stalls, see their details and allergen warnings, and change or remove your own dishes;
- see your part of the bill, pay it through PayMe, and get an email receipt;
- submit the order (only the owner, and only after all participants paid);
- follow the progress of each ordered dish;
- in a stall kitchen: start and finish each dish, and pause and resume the kitchen;
- record that the waiter served a ready order;
- make the Yearly Revenue Report as a PDF file (with trend charts), and as a JSON file for the accounting firm.

---

## 1. Contents

| Item | Location |
|---|---|
| Microsoft Access database (schema and data) | [`FoodHub.accdb`](FoodHub.accdb) |
| Full, documented Java code | [`FoodHub/`](FoodHub/) (Eclipse project; all classes and members have Javadoc) |
| JasperReports template | [`FoodHub/src/control/YearlyRevenueReport.jrxml`](FoodHub/src/control/YearlyRevenueReport.jrxml) |
| Executable file | [`FoodHub.exe`](FoodHub.exe) |

```
ex3/
├── FoodHub.accdb                  Access database (used by FoodHub.exe)
├── FoodHub.exe                    Windows executable (double-click to start)
├── FoodHub_AllergenCatalog.xml    Example allergen catalog to import (from ex2)
├── README.md
├── docs/                          Assignment instructions and descriptions
└── FoodHub/                       Eclipse project (name: FoodHub-ex3)
    ├── src/
    │   ├── Entity/                Entity layer
    │   ├── control/               Control layer (logic, database access, report template)
    │   ├── boundary/              Boundary layer (Swing user interface)
    │   └── FoodHub.accdb          Database copy used when you run from Eclipse
    ├── lib/                       UCanAccess, JasperReports, ZXing and their dependencies
    ├── test/                      Logic tests and UI tests
    └── build/                     Script and Launch4j configuration that build FoodHub.exe
```

---

## 2. Quick start (Windows)

1. Install **Java 21 or later**. An OpenJDK distribution is sufficient. Make sure that `java` is in `PATH`,
   or that `JAVA_HOME` points to the Java folder.
2. Keep `FoodHub.exe` and `FoodHub.accdb` **in the same folder**.
3. Double-click `FoodHub.exe`.

### Try it

**A. An individual order (one person)**

1. On the **Customer orders** tab, type the phone number `050-000-0001` (Dana Rosen) and click **Sign in**.
   To register a new customer, type a new phone number. The application asks for the details.
2. Click **New order**, then **Add dishes...**. Select a stall and a dish. The dialog shows the dish details and the
   allergen warnings. Set the quantity and click **Add to order**. You can add dishes from other stalls. Then click **Close**.
3. Click **Pay my part**. The mock PayMe system confirms the payment. The receipt is written to `outbox/` (see section 6).
4. Click **Submit order**. The order goes to the stall kitchens.
5. On the **Kitchen** tab, type the employee ID `10001` (market manager, all stalls) and click **Load my stalls**.
   Select the stall of your dish. Select the dish, then click **Start cooking** and **Mark ready**.
   The system calls a waiter (see `outbox/waiter-calls.txt`).
6. On the **Serving** tab, type `10001` and click **Load orders** (or press Enter). Select the order with the status *Ready to be served*, and click
   **Waiter arrived: serve order**. The order is closed.

**B. A group order**

The database has open group orders. For example, order `100826` (code `FHM0100826`) has two participants:
Sivan Halevi (owner, `050-000-0242`) and Hadar Azulay (`050-000-0228`). Nobody paid yet.

1. Sign in as `050-000-0242`. Select *Group order 100826*. The **Next step** line tells you what to do.
2. Click **Pay my part**. The **Submit order** button stays disabled: Hadar did not pay yet.
3. Sign in as `050-000-0228`, select the order and click **Pay my part**.
4. Sign in as `050-000-0242` again and click **Submit order**.

To make a new group order, click **New group order**. The application shows the group code and the path of the
QR code image. Another customer can click **Join with code** or **Join with QR image**.

**C. The Yearly Revenue Report**

On the **Reports** tab, type `10001` and click **Show Yearly Revenue Report**. Click **Save as PDF...** (the PDF
opens after it is saved) or **Save JSON for the accounting firm...**. A stall representative (for example `10006`)
cannot make the report.

---

## 3. User interface

| Tab | Who uses it | What it does |
|---|---|---|
| **Customer orders** | Customer | Sign in with a phone number (or register). The left side shows *My orders*, and the buttons **New order**, **New group order**, **Join with code** and **Join with QR image**. The right side shows the selected order: status, group code and QR code, participants with their part of the bill and payment status, and all ordered dishes with their progress. The **Next step** line tells the customer what to do. Buttons that the rules do not allow are disabled. |
| **Kitchen** | Stall representative or market manager | Enter the employee ID and click **Load my stalls** (or press Enter). The first stall that has dishes is selected. You can select another stall. The table shows the dishes to prepare and the time that is left before the 30-minute limit. **Start cooking**, **Mark ready**, **Pause kitchen** / **Resume kitchen**. If the stall has no dishes, a message tells you that dishes show after a customer submits an order. |
| **Serving** | Staff | Enter the employee ID and click **Load orders** (or press Enter). The table shows all submitted orders that are not closed, with the number of ready and canceled dishes. **Waiter arrived: serve order** closes an order that is ready to be served. |
| **Reports** | Market manager | The Yearly Revenue Report as a table (you can sort it by any column), **Save as PDF...** and **Save JSON for the accounting firm...**. |
| **Dishes**, **Ingredients**, **Allergen catalog** | Staff | The ex2 functions (see the ex2 README in the repository root). |

All database work runs on one background thread, in the order of the requests, so the window does not freeze.
Every 30 seconds, the application applies the time limits (section 4) and refreshes the open tab.
The status line at the bottom shows the current task and the results of the time-limit checks.

---

## 4. Rules (from the descriptions)

### Customers and orders

- The phone number identifies a customer. A new customer registers with the first name, last name, phone number and email.
- A customer can order dishes from different stalls in the same order. The quantity of one dish is 1–20.
  If the customer adds the same dish again, the quantity of that dish increases.
- A group order has an owner, an optional purpose, a unique group code (for example `FH-7KQ2M9XA`) and a QR code
  image of the code. It has **at most 5 participants**, including the owner.
- While the order is **open**, each participant can add, change and remove **only their own dishes**.

### Payment

- Each participant sees and pays **their own part of the bill**: the price of the dishes that they ordered.
- The system sends the customer details and the amount to **PayMe**. When PayMe confirms, the system records the
  **allocation for each stall**, and emails a **receipt**: the customer details, each item with its price, and the total.
  If PayMe refuses, the payment is recorded as `FAILED`, and the customer can try again.
- After a participant pays, they **cannot change their dishes** (design decision: this keeps the paid amount equal
  to the price of the dishes).
- **Only the owner** can submit the order, and **only after all participants paid**. A participant without dishes has
  nothing to pay. After the submission, nobody can change the dishes.

### Preparation

- After the submission, the dishes go to the kitchens of their stalls. The owner is told that the order is in preparation.
- The stall staff report when each dish starts (`BEING_COOKED`) and when it is ready (`READY`).
- A dish that is not ready **30 minutes after the submission** is canceled and **fully refunded** to the participant
  who ordered it.
- A stall can **pause** its kitchen. Its unready dishes keep their status and continue from it when the stall resumes.
  The 30-minute limit keeps running during the pause. If the pause lasts **more than 10 minutes**, all unready dishes
  of the stall are canceled and fully refunded.
- When all dishes that are not canceled are ready, the order becomes `READY_TO_BE_SERVED`, and the system **calls a waiter**.
  When the waiter serves the dishes, the order is closed (`SERVED`). If all dishes are canceled, the order is `CANCELED`.

| Order status | Meaning |
|---|---|
| `OPENED` | Participants can add, change and remove their dishes. |
| `ORDERED` | The owner submitted the order. |
| `BEING_COOKED` | A stall started (or finished) a dish of the order. |
| `READY_TO_BE_SERVED` | All dishes that are not canceled are ready. A waiter was called. |
| `SERVED` | The waiter served the dishes. The order is closed. |
| `CANCELED` | All dishes were canceled and refunded. |

| Dish status | Meaning |
|---|---|
| `WAITING` | The stall did not start the dish yet. |
| `BEING_COOKED` | The stall is preparing the dish. |
| `READY` | The dish is ready. |
| `SERVED` | The waiter served the dish. |
| `CANCELED` | The dish was canceled and fully refunded. |

The limits are constants in `control.Consts`: `PREPARATION_LIMIT_MINUTES = 30`, `PAUSE_LIMIT_MINUTES = 10`, `MAX_QUANTITY = 20`.

### Yearly Revenue Report

- For each year (ascending), the report shows the revenue of each stall and its **percentage of the market revenue**
  in the same year. In each year, the stalls are sorted by revenue (descending).
- Revenue of a stall in a year = the **confirmed payment allocations** to the stall in that year (by payment date),
  minus the **refunds** of its canceled dishes in that year (by refund date).
- The PDF has a bar chart of the market revenue for each year, and a line chart of the **trends of the 10 stalls with
  the highest total revenue**. (A chart with all 105 stalls cannot be read.) Then it has one table for each year,
  with all stalls and a total line.
- The JSON file has the same data, for the "Mayerowicz & Mendelbaum" accounting firm. (The assignment does not require
  a design of the JSON version.)
- Only a market manager can make the report.

---

## 5. Architecture (Entity-Control-Boundary)

The UML diagrams in [`uml/`](uml/) show the full design:

| Diagram | File |
|---|---|
| Class diagram 1: Entity layer | [`uml/class-diagram-entity.png`](uml/class-diagram-entity.png) |
| Class diagram 2: Control layer | [`uml/class-diagram-control.png`](uml/class-diagram-control.png) |
| Class diagram 3: Boundary layer | [`uml/class-diagram-boundary.png`](uml/class-diagram-boundary.png) |
| Class diagram 4: ECB overview | [`uml/class-diagram-overview.png`](uml/class-diagram-overview.png) |
| Sequence diagram: generate the Yearly Revenue Report | [`uml/sequence-yearly-revenue-report.png`](uml/sequence-yearly-revenue-report.png) |

To render the `.puml` files again, use PlantUML 1.2026.10 or later: `java -jar plantuml.jar -tpng uml/*.puml`.
The class diagrams use the built-in Smetana layout, so you do not need Graphviz.

### Entity (`FoodHub/src/Entity`)

| Class | Responsibility |
|---|---|
| `Customer` | Customer ID, first name, last name, phone number (unique), email. |
| `Order` | Order ID, owner, order date, status, submission date, participants, ordered dishes, payments. Calculates the part of the bill of each participant, the total, and whether all participants paid. |
| `GroupOrder` (extends `Order`) | Purpose, unique group code, QR image path. Maximum 5 participants. |
| `OrderItem` | One ordered dish: dish, stall, quantity, unit price, status, start and ready times. |
| `Payment` | The payment of one participant: amount, date, status, allocations. |
| `PaymentAllocation` | The part of a payment that goes to one stall. |
| `Refund` | The full refund of one canceled dish. |
| `YearlyStallRevenue` | One row of the Yearly Revenue Report: year, stall, revenue, market revenue, percentage. |
| `OrderStatus`, `ItemStatus`, `PaymentStatus` | The status values (section 4). |
| `Stall` | Extended with `pausedSince` (the kitchen pause). `Dish`, `Ingredient`, `Allergen`, `AllergenCatalog` are from ex2. |

### Control (`FoodHub/src/control`)

| Class | Responsibility |
|---|---|
| `CustomerControl` (singleton) | Finds a customer by phone number. Registers new customers. |
| `OrderControl` (singleton) | Creates individual and group orders, makes the group code and QR code, joins group orders (code or QR image), adds, changes and removes dishes, submits orders, records the serving, and updates the order status from the dish status. |
| `PaymentControl` (singleton) | Pays the part of a participant through PayMe, records the allocations for each stall, emails the receipt, records refunds. |
| `KitchenControl` (singleton) | The kitchen queue of a stall, start and finish of dishes, pause and resume, and the time limits (`enforceTimeLimits`). |
| `ReportControl` (singleton) | Calculates the Yearly Revenue Report, and exports it to PDF (JasperReports) and JSON (Jackson). |
| `IPayMeService`, `IEmailService`, `IWaiterService` | Interfaces to the external systems: PayMe, email and the waiter call. |
| `MockPayMeService`, `MockEmailService`, `MockWaiterService` | Stand-in versions (section 6). |
| `Database`, `Consts`, `Validation` | From ex2. Extended with `nextId`, the limits, and phone number validation. |

### Boundary (`FoodHub/src/boundary`)

| Class | Responsibility |
|---|---|
| `FoodHubApp` | Main window and entry point (`main`). Runs the database work on one background thread. Applies the time limits every 30 seconds. |
| `OrderPanel` | The Customer orders tab. |
| `AddDishDialog` | The dialog that adds dishes to an order, with dish details and allergen warnings. |
| `KitchenPanel` | The Kitchen tab. |
| `ServingPanel` | The Serving tab. |
| `ReportPanel` | The Reports tab. |
| `DishPanel`, `DishEditor`, `IngredientPanel`, `AllergenPanel` | The ex2 tabs. |

The Boundary layer calls only the Control layer. The Control layer is the only layer that accesses the database.

### Javadoc

Every class, field, constructor and method has Javadoc. To make the HTML documentation, from the `ex3` folder:

```bash
javadoc -private -d javadoc -cp "FoodHub/lib/*" -sourcepath FoodHub/src Entity control boundary
```

(On Windows, use `;` instead of `:` in class paths, as in all commands below.)

---

## 6. External systems (mock versions)

The assignment says that PayMe and the email are external systems. The application uses them only through
interfaces. The mock versions are:

| Interface | Mock | What the mock does |
|---|---|---|
| `IPayMeService` | `MockPayMeService` | Confirms every payment and accepts every refund. |
| `IEmailService` | `MockEmailService` | Writes each email (the receipt) to a text file in `outbox/` next to the database. |
| `IWaiterService` | `MockWaiterService` | Adds one line for each waiter call to `outbox/waiter-calls.txt`. |

To connect a real system, implement the interface and set it with `PaymentControl.setPayMeService`,
`PaymentControl.setEmailService` or `OrderControl.setWaiterService`.

The QR code images of group orders are PNG files in `qr/` next to the database. For the group orders of the sample
data, the application writes the image at the stored path (`assets/qr/...`) the first time it shows the order.

---

## 7. Database

The database is the Microsoft Access file `FoodHub.accdb`. The application connects to it with
[UCanAccess](https://ucanaccess.sourceforge.net/) 5.0.1. You do not need Microsoft Access to run the application.

The database search order is the same as in ex2: the system property `foodhub.db.path`, then `FoodHub.accdb` next to
the EXE or JAR, then `src/FoodHub.accdb` when you run from Eclipse.

### Tables of the order and payment management

| Table | Primary key | Columns | Foreign keys | Rows |
|---|---|---|---|---|
| `Customer` | `CustomerID` | `FirstName`, `LastName`, `PhoneNumber` (unique), `Email` | – | 280 |
| `CustomerOrder` | `OrderID` | `OwnerCustomerID`, `OrderDate`, `OrderStatus`, **`SubmittedDate`** | `OwnerCustomerID` → `Customer` | 830 |
| `GroupOrder` | `OrderID` | `Purpose`, `GroupCode` (unique), `QRImagePath` | `OrderID` → `CustomerOrder` | 110 |
| `GroupParticipation` | `ParticipationID` | `OrderID`, `CustomerID` (the owner is also a participant) | `OrderID` → `GroupOrder`, `CustomerID` → `Customer` | 370 |
| `OrderItem` | `OrderItemID` | `OrderID`, `AddedByCustomerID`, `DishID`, `Quantity`, `UnitPrice` (currency), **`ItemStatus`**, **`StartedDate`**, **`ReadyDate`** | `OrderID` → `CustomerOrder`, `AddedByCustomerID` → `Customer`, `DishID` → `Dish` | 2,906 |
| `Payment` | `PaymentID` | `OrderID`, `CustomerID`, `Amount` (currency), `PaymentDate`, `PaymentStatus` | `OrderID` → `CustomerOrder`, `CustomerID` → `Customer` | 1,071 |
| `PaymentAllocation` | `AllocationID` | `PaymentID`, `StallNumber`, `Amount` (currency) | `PaymentID` → `Payment`, `StallNumber` → `Stall` | 2,734 |
| **`Refund`** (new) | `RefundID` | `OrderItemID` (unique), `PaymentID`, `StallNumber`, `Amount` (currency), `RefundDate` | `OrderItemID` → `OrderItem`, `PaymentID` → `Payment`, `StallNumber` → `Stall` | 0 |
| `Stall` | `StallNumber` | ex2 columns and **`PausedSince`** | – | 105 |
| `Staff` | `EmployeeID` | `StaffRole` (`MARKET_MANAGER`: 10001–10005; `STALL_REPRESENTATIVE`: 10006–10125) | – | 125 |

New columns and tables are in **bold**. The other tables are as in ex2. For the existing data, the dishes of served
orders have the status `SERVED`, the dishes of the ready order have `READY`, and the other dishes have `WAITING`.
`SubmittedDate` of the submitted orders is their `OrderDate`.

> **First start:** three sample orders (`100583`, `100622`, `100642`) were submitted in October 2026 and are not ready.
> When the application starts, the 30-minute rule cancels their 9 dishes, refunds them, and cancels the orders.
> This is the correct behavior of the rules. These refunds decrease the 2026 revenue in the report.

---

## 8. Running from source

### Eclipse

1. **File → Import → General → Existing Projects into Workspace**, and select the `ex3/FoodHub` folder.
   The project name is `FoodHub-ex3`, so you can import it into the same workspace as the ex2 project.
2. Make sure that the project uses a **Java 21** JDK.
3. Run `boundary.FoodHubApp` as a **Java Application**. Eclipse uses `FoodHub/src/FoodHub.accdb`.

### Command line

From the `ex3` folder, with a JDK 21+:

```bash
javac --release 21 -encoding UTF-8 -d out -cp "FoodHub/lib/*" $(find FoodHub/src -name '*.java')
cp FoodHub/src/control/YearlyRevenueReport.jrxml out/control/
java -Dfoodhub.db.path=FoodHub.accdb -cp "out:FoodHub/lib/*" boundary.FoodHubApp
```

---

## 9. Tests

The tests are plain Java programs. They do not need JUnit. Each test copies the database to a temporary folder first,
so the tests do not change `FoodHub.accdb`.

| Test | What it checks |
|---|---|
| `OrderTest` (70 checks) | Customers (find, register, duplicate phone, invalid email). Individual orders (add, merge, quantity limits, payment before submission, allocation for each stall, receipt content, lock after payment). Group orders (code and QR code, join by code, maximum 5 participants, only own dishes, only the owner submits, all must pay, refused payment, lock after submission). Kitchen (permissions, stalls with dishes, start and finish, pause and resume, waiter call, serving list, serving). Time limits (30 minutes, pause of more than 10 minutes, refunds, canceled orders). Report (order by year, sums, percentages, refunds, PDF, PDF with no data, JSON, manager only). |
| `OrderUiTest` (20 checks) | The order tabs: kitchen and serving employee ID (Enter, unknown ID, first stall with dishes, empty-queue message), sign in, new order, add-dish dialog with allergen warnings, pay, submit, kitchen start and ready, serving, report table. It also saves screenshots of the tabs to the given folder. |
| `FoodHubTest` (51 checks), `FoodHubUiTest` (15 checks) | The ex2 tests. |

From the `ex3` folder (after you compile to `out`, as in section 8):

```bash
javac -d out-test -cp "out:FoodHub/lib/*" FoodHub/test/*.java
java -cp "out-test:out:FoodHub/lib/*" OrderTest FoodHub.accdb
java -cp "out-test:out:FoodHub/lib/*" OrderUiTest FoodHub.accdb screenshots
java -cp "out-test:out:FoodHub/lib/*" FoodHubTest FoodHub.accdb FoodHub/test/data/allergens.xml
java -cp "out-test:out:FoodHub/lib/*" FoodHubUiTest FoodHub.accdb ui-screenshot.png
```

Expected output: `Passed 70 order checks.`, `Passed 20 order UI checks.`, `Passed 51 checks.` and `Passed 15 UI checks.`

---

## 10. Building `FoodHub.exe`

The EXE is made with [Launch4j](https://launch4j.sourceforge.net/) 3.50, as in ex2.
`FoodHub/build/build-exe.sh` compiles the code, copies the report template, makes one JAR with the application and all
libraries (`FoodHub/build/out/FoodHub.jar`), and wraps it in `FoodHub.exe`. The EXE needs Java 21+ on the computer.

1. Download Launch4j 3.50 for your operating system and extract it.
2. Select the JDK for the build explicitly. The script uses `$JAVA_HOME/bin` if `JAVA_HOME` is set, else the JDK in `PATH`.
   For example, on macOS:
   ```bash
   /usr/libexec/java_home -V                 # list the installed JDKs and their paths
   export JAVA_HOME=<path-to-intended-jdk>/Contents/Home
   "$JAVA_HOME/bin/java" -version            # check the vendor and that the version is 21 or later
   ```
3. Run the script (on Windows, use Git Bash):
   ```bash
   LAUNCH4J_HOME=/path/to/launch4j FoodHub/build/build-exe.sh
   ```

On Apple silicon Macs, the Launch4j tools are x86-64 programs, so Rosetta 2 must be installed.

---

## 11. Libraries

All libraries are in `FoodHub/lib` and come from Maven Central.

| Library | Version | Use |
|---|---|---|
| UCanAccess (+ Jackcess, HSQLDB, commons-lang3, commons-logging) | 5.0.1 | Microsoft Access database (ex2) |
| JasperReports (+ OpenPDF, JFreeChart, JCommon, ECJ, commons-beanutils, commons-collections, commons-digester) | 6.21.3 | Yearly Revenue Report (PDF and charts) |
| Jackson (core, databind, annotations, dataformat-xml, Woodstox, StAX2) | 2.15.3 | Dependency of JasperReports. Also used for the JSON report. |
| ZXing core | 3.5.3 | QR codes of group orders (write and read) |

---

## 12. Known limitations

- PayMe, the email service and the waiter call are mock versions (section 6).
- A customer signs in with only the phone number, and staff members with only the employee ID (as in ex2).
  There are no passwords, because the descriptions do not include authentication.
- The time limits are checked every 30 seconds, and before each kitchen action. A late dish can therefore show as
  not canceled for up to 30 seconds.
- The EXE runs only on Windows and needs Java 21+. It is not signed, so some antivirus programs can show a warning.
- The EXE was built and its JAR was tested on macOS. Please test the EXE on Windows.
- The New vs. Returning Customers report is not in the scope of this assignment.
