package control;

import Entity.Customer;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Control class (singleton) for customers: find a customer by phone number, and register a new customer.
 */
public class CustomerControl {
    /** The single instance of this class. */
    private static final CustomerControl instance = new CustomerControl();
    /** Selects a customer by phone number. */
    static final String SQL_SEL_BY_PHONE =
            "SELECT CustomerID, FirstName, LastName, PhoneNumber, Email FROM Customer WHERE PhoneNumber = ?";
    /** Selects a customer by ID. */
    static final String SQL_SEL_BY_ID =
            "SELECT CustomerID, FirstName, LastName, PhoneNumber, Email FROM Customer WHERE CustomerID = ?";
    /** Inserts a customer. */
    static final String SQL_INS_CUSTOMER =
            "INSERT INTO Customer (CustomerID, FirstName, LastName, PhoneNumber, Email) VALUES (?, ?, ?, ?, ?)";

    /** Singleton: use {@link #getInstance()}. */
    private CustomerControl() {}
    /** {@return the single instance of this class} */
    public static CustomerControl getInstance() { return instance; }

    /**
     * Finds a customer by phone number.
     *
     * @param phoneNumber the phone number
     * @return the customer, or {@code null} if no customer has this phone number
     * @throws IllegalArgumentException if the phone number is not valid
     * @throws IllegalStateException    if the database cannot be read
     */
    public Customer findByPhone(String phoneNumber) {
        String phone = Validation.phone(phoneNumber);
        try (Connection conn = Database.open()) {
            return read(conn, SQL_SEL_BY_PHONE, phone);
        } catch (SQLException e) { throw new IllegalStateException("Cannot load the customer. " + e.getMessage(), e); }
    }

    /**
     * Registers a new customer. The new customer ID is the highest existing ID plus 1.
     * On success, the method sets this ID in {@code customer}.
     *
     * @param customer the new customer: first name, last name, phone number and email
     * @return the saved customer
     * @throws IllegalArgumentException if a value is not valid or the phone number is already registered
     * @throws IllegalStateException    if a database error occurs
     */
    public Customer register(Customer customer) {
        if (customer == null) throw new IllegalArgumentException("Enter the customer details.");
        String first = Validation.text(customer.getFirstName(), "First name", 55);
        String last = Validation.text(customer.getLastName(), "Last name", 55);
        String phone = Validation.phone(customer.getPhoneNumber());
        String email = Validation.text(customer.getEmail(), "Email", 130);
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) throw new IllegalArgumentException("Enter a valid email address.");
        int id = Database.transaction(conn -> {
            if (read(conn, SQL_SEL_BY_PHONE, phone) != null) throw new IllegalArgumentException("This phone number is already registered.");
            int next = Database.nextId(conn, "Customer", "CustomerID");
            try (PreparedStatement stmt = conn.prepareStatement(SQL_INS_CUSTOMER)) {
                stmt.setInt(1, next); stmt.setString(2, first); stmt.setString(3, last);
                stmt.setString(4, phone); stmt.setString(5, email);
                stmt.executeUpdate();
            }
            return next;
        });
        return new Customer(id, first, last, phone, email);
    }

    /**
     * Reads a customer by ID on an open connection.
     *
     * @param conn       open connection
     * @param customerId ID of the customer
     * @return the customer, or {@code null} if it is not found
     * @throws SQLException if the query fails
     */
    static Customer readById(Connection conn, int customerId) throws SQLException {
        return read(conn, SQL_SEL_BY_ID, customerId);
    }

    /**
     * Runs a customer query with one parameter.
     *
     * @param conn  open connection
     * @param sql   the query
     * @param value the parameter value (a String or an Integer)
     * @return the customer, or {@code null} if no row is found
     * @throws SQLException if the query fails
     */
    private static Customer read(Connection conn, String sql, Object value) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setObject(1, value);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? new Customer(rs.getInt("CustomerID"), rs.getString("FirstName"), rs.getString("LastName"),
                        rs.getString("PhoneNumber"), rs.getString("Email")) : null;
            }
        }
    }
}
