package Entity;

/**
 * Entity: a customer of the FoodHub market. The phone number identifies the customer.
 */
public class Customer {
    /** Unique customer ID. Primary key. The value 0 means that the customer is not saved yet. */
    private int customerId;
    /** First name. */
    private String firstName;
    /** Last name. */
    private String lastName;
    /** Phone number. Unique. */
    private String phoneNumber;
    /** Email address. The system sends the receipts to this address. */
    private String email;

    /**
     * Creates a customer.
     *
     * @param customerId  unique customer ID, or 0 for a new customer
     * @param firstName   first name
     * @param lastName    last name
     * @param phoneNumber phone number
     * @param email       email address
     */
    public Customer(int customerId, String firstName, String lastName, String phoneNumber, String email) {
        this.customerId = customerId;
        this.firstName = firstName;
        this.lastName = lastName;
        this.phoneNumber = phoneNumber;
        this.email = email;
    }

    /** {@return the customer ID, or 0 if the customer is not saved yet} */
    public int getCustomerId() { return customerId; }
    /**
     * Sets the customer ID.
     *
     * @param customerId the new customer ID
     */
    public void setCustomerId(int customerId) { this.customerId = customerId; }
    /** {@return the first name} */
    public String getFirstName() { return firstName; }
    /** {@return the last name} */
    public String getLastName() { return lastName; }
    /** {@return the phone number} */
    public String getPhoneNumber() { return phoneNumber; }
    /** {@return the email address} */
    public String getEmail() { return email; }
    /** {@return the text "first name last name"} */
    public String getFullName() { return firstName + " " + lastName; }

    /** {@return the full name and the phone number} */
    @Override
    public String toString() { return getFullName() + " (" + phoneNumber + ")"; }

    /**
     * Two customers are equal when they have the same customer ID.
     *
     * @param obj the object to compare
     * @return {@code true} if {@code obj} is a customer with the same ID
     */
    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof Customer && customerId == ((Customer) obj).customerId;
    }

    /** {@return a hash code based on the customer ID} */
    @Override
    public int hashCode() { return Integer.hashCode(customerId); }
}
