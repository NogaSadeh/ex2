# FoodHub Market – Dishes, Ingredients and Allergens

Assignment 2, *Design and Implementation of Information Systems*, Semester A 2027, University of Haifa.

This repository contains the Java implementation of the FoodHub Market sub-system that manages
**dishes, ingredients and allergens**. The design follows the Entity-Control-Boundary (ECB) pattern
of the class diagram. The data is in a Microsoft Access database.

With the application, you can:

- load the stalls of a stall representative, and add, edit and delete the dishes of these stalls;
- generate the ingredient list of a dish from its image (through a vision-service interface), then confirm or edit it;
- manage the ingredient catalog;
- import the official allergen catalog of the Ministry of Health from an XML file;
- show the allergen warnings and declarations for the ingredients of a dish.

---

## 1. Repository contents

| Required artifact | Location |
|---|---|
| Microsoft Access database (schema and data) | [`FoodHub.accdb`](FoodHub.accdb) |
| Full, documented Java code | [`FoodHub/`](FoodHub/) (Eclipse project; all classes and methods have Javadoc) |
| Executable file | [`FoodHub.exe`](FoodHub.exe) |
| XML file with example data to import | [`FoodHub_AllergenCatalog.xml`](FoodHub_AllergenCatalog.xml) |

```
.
├── FoodHub.accdb                  Access database (used by FoodHub.exe)
├── FoodHub.exe                    Windows executable (double-click to start)
├── FoodHub_AllergenCatalog.xml    Example allergen catalog to import
├── README.md
├── docs/                          Assignment instructions and background
└── FoodHub/                       Eclipse project
    ├── src/
    │   ├── Entity/                Entity layer
    │   ├── control/               Control layer (logic and database access)
    │   ├── boundary/              Boundary layer (Swing user interface)
    │   ├── module-info.java
    │   └── FoodHub.accdb          Database copy used when you run from Eclipse
    ├── lib/                       UCanAccess and its dependencies
    ├── test/                      Logic tests, UI tests, test XML
    └── build/                     Script and Launch4j configuration that build FoodHub.exe
```

---

## 2. Quick start (Windows)

1. Install **Java 21 or later** (an OpenJDK distribution is sufficient). Make sure that `java` is in
   `PATH`, or that `JAVA_HOME` points to the Java folder.
2. Keep `FoodHub.exe` and `FoodHub.accdb` **in the same folder**.
3. Double-click `FoodHub.exe`.

If Java 21+ is not found, the EXE shows a message and opens a page where you can download Java.

### Try it

1. On the **Dishes** tab, type the representative employee ID `10006` and click **Load assigned stalls**.
   Employee 10006 represents stalls 1 and 61 (*Pizza Station 001* and *Pizza Station 061*).
   Other examples: `10007` (stalls 2, 62, 90) and `10008` (stall 3).
2. Select a dish. Change the ingredients, then click **Check allergens** to see the declarations.
3. Select the check box **I confirm this ingredient list** and click **Save dish**.
4. On the **Allergen catalog** tab, click **Import XML catalog** and select
   `FoodHub_AllergenCatalog.xml`. Section 6 shows what changes after the import.

---

## 3. User interface

| Tab | Who uses it | What it does |
|---|---|---|
| **Dishes** | Stall representative | Enter the employee ID, load the assigned stalls, and select a stall. Create, edit, save and delete dishes (name, food type, price, image, ingredients). The image preview shows the dish image. **Detect ingredients** asks the vision service for the ingredient list. **Check allergens** shows the allergen declarations for the selected ingredients. The tab asks before it discards unsaved changes. |
| **Ingredients** | Staff | Show, add, rename and delete ingredients. The database does not let you delete an ingredient that a dish or an allergen uses. |
| **Allergen catalog** | Staff | Show all allergens and their triggering ingredients. Import a Ministry of Health catalog from XML. The file is validated first, and you must confirm the import. |

Each dish has an **ingredient review status**:

| Status | Meaning |
|---|---|
| `GENERATED` | The vision service generated the list, or the image changed. The representative did not review the list yet. |
| `EDITED` | The representative changed the list. |
| `CONFIRMED` | The representative confirmed the list. |

All database work runs in the background, so the window does not freeze. The status line at the
bottom shows the current task.

---

## 4. Architecture (Entity-Control-Boundary)

### Entity (`FoodHub/src/Entity`)

| Class | Responsibility |
|---|---|
| `Stall` | Stall number, name, floor, and (x, y) position. |
| `Dish` | Dish ID, stall, name, food type, image path, price, ingredient review status, ingredients. |
| `Ingredient` | Ingredient ID and name. |
| `Allergen` | Allergen code, name, description, catalog ID, triggering ingredients. |
| `AllergenCatalog` | Catalog ID, date of the last update, allergens (immutable). |

### Control (`FoodHub/src/control`)

| Class | Responsibility |
|---|---|
| `DishControl` (singleton) | Reads stalls, dishes and ingredients. Adds, updates and deletes dishes (only a representative of the stall can do this). Adds, renames and deletes ingredients. Generates allergen warnings for an ingredient list. |
| `AllergenControl` (singleton) | Reads the allergen catalog. Parses, validates and imports an XML catalog. |
| `IVisionService` | Interface to the external vision algorithm (YOLO/VLM) that detects ingredients in a dish image. As the assignment requires, the interface is modeled but not implemented. |
| `MockVisionService` | Stand-in implementation of `IVisionService`. It returns the first three ingredients of the catalog. |
| `Database` | Opens connections and runs each change in one transaction (commit or rollback). |
| `Consts` | Database file path and JDBC connection string. |
| `Validation` | Shared input checks (text length, positive numbers). |

### Boundary (`FoodHub/src/boundary`)

| Class | Responsibility |
|---|---|
| `FoodHubApp` | Main window and entry point (`main`). Runs background tasks and shows errors. |
| `DishPanel` | The Dishes tab. |
| `DishEditor` | Editor for one dish, inside the Dishes tab. |
| `IngredientPanel` | The Ingredients tab. |
| `AllergenPanel` | The Allergen catalog tab. |

The Boundary layer calls only the Control layer. The Control layer is the only layer that accesses the database.

### Javadoc

Every class, field, constructor and method has Javadoc. To generate the HTML documentation from the repository root:

```bash
javadoc -private -d javadoc -cp "FoodHub/lib/*" -sourcepath FoodHub/src Entity control boundary
```

(On Windows, use `;` instead of `:` in class paths, as in all commands below.)

---

## 5. Database

The database is the Microsoft Access file `FoodHub.accdb`. The application connects to it with
[UCanAccess](https://ucanaccess.sourceforge.net/) 5.0.1. The libraries are in `FoodHub/lib`.
You do not need Microsoft Access to run the application. You can use Access to open and examine the file.

### Where the application looks for the database

1. The Java system property `foodhub.db.path`, if it is set.
2. When the application runs from `FoodHub.exe` (or a JAR): `FoodHub.accdb` in the same folder as that file.
3. When the application runs from compiled classes (for example in Eclipse): `src/FoodHub.accdb`
   next to the classes folder, then `src/FoodHub.accdb` and `FoodHub/src/FoodHub.accdb` in the working folder.

> The repository has three identical copies: `FoodHub.accdb` (root, used by the EXE),
> `FoodHub/src/FoodHub.accdb` (used from Eclipse) and `FoodHub/bin/FoodHub.accdb` (Eclipse output).
> Changes go only to the copy that the application uses.

### Tables of the sub-system

| Table | Primary key | Columns | Foreign keys | Rows |
|---|---|---|---|---|
| `Stall` | `StallNumber` | `MarketID`, `ManagerEmployeeID`, `StallName`, `FloorNumber`, `XCoord`, `YCoord` | `MarketID` → `Market`, `ManagerEmployeeID` → `Staff` | 105 |
| `StallFoodType` | `StallNumber`, `FoodType` | – | `StallNumber` → `Stall` | 131 |
| `StallRepresentative` | `StallNumber`, `EmployeeID` | – | `StallNumber` → `Stall`, `EmployeeID` → `Staff` | 232 |
| `Staff` | `EmployeeID` | `StaffRole` (`MARKET_MANAGER` or `STALL_REPRESENTATIVE`) | – | 125 |
| `Dish` | `DishID` | `StallNumber`, `DishName`, `FoodType`, `ImagePath`, `Price` (currency), `IngredientStatus` | `StallNumber` → `Stall` | 341 |
| `Ingredient` | `IngredientID` | `IngredientName` | – | 188 |
| `DishIngredient` | `DishID`, `IngredientID` | – | `DishID` → `Dish`, `IngredientID` → `Ingredient` | 2,022 |
| `AllergenCatalog` | `CatalogID` | `LastUpdated` | – | 1 |
| `Allergen` | `AllergenCode` | `CatalogID`, `AllergenName`, `Description` | `CatalogID` → `AllergenCatalog` | 14 |
| `IngredientAllergen` | `IngredientID`, `AllergenCode` | – | `IngredientID` → `Ingredient`, `AllergenCode` → `Allergen` | 112 |

The database also contains the tables of the complete FoodHub model, with example data:
`Market`, `Customer`, `CustomerOrder`, `GroupOrder`, `GroupParticipation`, `OrderItem`, `Payment`
and `PaymentAllocation`. This sub-system does not use them, because the assignment does not
include the handling of orders.

---

## 6. Importing the allergen catalog (XML)

### Format

```xml
<allergenCatalog id="1" lastUpdated="2026-12-01">
    <allergen code="GLUTEN" name="Cereals containing gluten" description="Wheat, rye, barley and related gluten-containing grains.">
        <ingredient id="1" name="Wheat Flour"/>
        <ingredient id="2" name="Whole Wheat Bread"/>
    </allergen>
    <!-- more allergens -->
</allergenCatalog>
```

| Element / attribute | Rule |
|---|---|
| `allergenCatalog@id` | Positive integer. Catalog ID. |
| `allergenCatalog@lastUpdated` | Date `YYYY-MM-DD`. |
| `allergen@code` | 1–20 characters, unique in the file. Changed to upper case. |
| `allergen@name` | 1–75 characters. |
| `allergen@description` | 1–250 characters. |
| `ingredient@id` | Positive integer, unique in one allergen. |
| `ingredient@name` | 1–80 characters. One ID must always have the same name. |

The application refuses files that have a DTD, external entities, unknown elements, text content,
or a size of more than 5 MB.

### What the import does

The import runs in one transaction. If one step fails, nothing changes.

1. It adds the catalog record, or updates its date. **A catalog cannot replace a newer version of the same catalog.**
2. It adds or updates each allergen, and replaces its ingredient links.
3. It adds new ingredients, and updates the names of existing ingredients.
4. It removes the allergens of this catalog that are not in the file.

### The example file `FoodHub_AllergenCatalog.xml`

The file contains catalog 1, dated 2026-12-01 (the database contains the version of 2026-10-15).
It contains all 14 allergens with their current ingredients, and these changes:

| Change | Allergen | Ingredients |
|---|---|---|
| New links | Sesame | Hummus (107) |
| New links | Milk | Pesto (64), Chocolate (86), Brioche Bun (102) |
| New ingredient | Milk | Halloumi (189) |
| New ingredient | Cereals containing gluten | Sourdough Bread (190) |

After the import, the **Allergen catalog** tab shows the new links, and the **Ingredients** tab
shows the two new ingredients. If you import the same file again, nothing changes.

`FoodHub/test/data/allergens.xml` is a small second catalog (ID 90) that the tests use.

---

## 7. Running from source

### Eclipse

1. **File → Import → General → Existing Projects into Workspace**, and select the `FoodHub` folder.
2. Make sure that the project uses a **Java 21** JDK
   (**Project → Properties → Java Build Path → Libraries**).
3. Run `boundary.FoodHubApp` as a **Java Application**. Eclipse uses `FoodHub/src/FoodHub.accdb`.

### Command line

From the repository root, with a JDK 21+:

```bash
javac --release 21 -encoding UTF-8 -d out -cp "FoodHub/lib/*" $(find FoodHub/src -name '*.java' ! -name module-info.java)
java -Dfoodhub.db.path=FoodHub.accdb -cp "out:FoodHub/lib/*" boundary.FoodHubApp
```

---

## 8. Tests

The tests are plain Java programs. They do not need JUnit. Each test copies the database to a
temporary folder first, so the tests do not change `FoodHub.accdb`.

| Test | What it checks |
|---|---|
| `FoodHubTest` (51 checks) | Database path, reading stalls and dishes, add/update/delete dish, only the stall's own representative can change its dishes, input validation, rollback of failed changes, ingredients, allergen warnings, XML import and repeated import, stale and invalid catalogs, unsafe XML (external entities, oversized files). |
| `FoodHubUiTest` (15 checks) | The Swing window: vision service disabled by default, loading dishes, review status changes, image change resets the review, unsaved-change prompts, save button visible at the minimum window size, ingredient and allergen tables. It also saves a screenshot to the given file. |

From the repository root (after you compile to `out`, as in section 7):

```bash
javac -d out-test -cp "out:FoodHub/lib/*" FoodHub/test/*.java
java -cp "out-test:out:FoodHub/lib/*" FoodHubTest FoodHub.accdb FoodHub/test/data/allergens.xml
java -cp "out-test:out:FoodHub/lib/*" FoodHubUiTest FoodHub.accdb ui-screenshot.png
```

Expected output: `Passed 51 checks.` and `Passed 15 UI checks.`

---

## 9. Building `FoodHub.exe`

The EXE is made with [Launch4j](https://launch4j.sourceforge.net/) 3.50, as in
[this guide](https://www.geeksforgeeks.org/java/how-to-create-a-exe-file-from-a-java-program/).
The build script makes one JAR that contains the application and its libraries. Launch4j then wraps
this JAR in a Windows EXE. The EXE needs Java 21+ on the computer that runs it.

| File | Purpose |
|---|---|
| `FoodHub/build/build-exe.sh` | Compiles the code, makes `FoodHub/build/out/FoodHub.jar`, and runs Launch4j. |
| `FoodHub/build/launch4j.xml` | Launch4j configuration: GUI program, JAR wrapped in the EXE, Java 21 minimum, Java searched in `%JAVA_HOME%` and `%PATH%`, working folder = EXE folder, output `FoodHub.exe` in the repository root. |

### Steps

1. Download Launch4j 3.50 for your operating system and extract it.
2. Select the JDK for the build explicitly. The script uses `$JAVA_HOME/bin` if `JAVA_HOME` is set,
   else the JDK in `PATH`. For example, on macOS:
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
You can also open `launch4j.xml` in the Launch4j window and click **Build wrapper**, after you build the JAR.

---

## 10. Known limitations

- The vision algorithm is not implemented (assignment requirement). `FoodHubApp.main` starts the
  application without a vision service. Thus the **Detect ingredients** button is disabled, and you
  select the ingredients by hand. To use the stand-in service, change `new FoodHubApp(null)` in
  `FoodHubApp.main` to `new FoodHubApp(new control.MockVisionService())`.
- The EXE runs only on Windows and needs Java 21+. On other systems, run the JAR or the source (section 7).
- The EXE is not signed. Some antivirus programs can show a warning for unsigned Launch4j programs.
- Orders, payments and reports are outside the scope of this sub-system.
