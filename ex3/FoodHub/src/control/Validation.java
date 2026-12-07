package control;

/**
 * Input validation rules that the control classes share.
 * Each method throws {@link IllegalArgumentException} with a message for the user when the value is not valid.
 */
final class Validation {
    /** Utility class: no instances. */
    private Validation() {}

    /**
     * Checks that a text value is not blank and not too long.
     *
     * @param value     the text to check
     * @param field     field name for the error message
     * @param maxLength maximum length after trimming
     * @return the trimmed text
     * @throws IllegalArgumentException if the text is null, blank or longer than {@code maxLength}
     */
    static String text(String value, String field, int maxLength) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new IllegalArgumentException(field + " must contain 1 to " + maxLength + " characters.");
        }
        return value.trim();
    }

    /**
     * Checks that a number is positive.
     *
     * @param value the number to check
     * @param field field name for the error message
     * @return the same number
     * @throws IllegalArgumentException if the number is 0 or less
     */
    static int positive(int value, String field) {
        if (value <= 0) throw new IllegalArgumentException(field + " must be positive.");
        return value;
    }

    /**
     * Checks a phone number: 7 to 24 characters, digits with optional spaces, dashes and a leading plus sign.
     *
     * @param value the phone number
     * @return the trimmed phone number
     * @throws IllegalArgumentException if the phone number is not valid
     */
    static String phone(String value) {
        String phone = value == null ? "" : value.trim();
        if (!phone.matches("\\+?[0-9][0-9 -]{5,22}[0-9]")) {
            throw new IllegalArgumentException("Enter a phone number with 7 to 24 characters, for example 050-000-0001.");
        }
        return phone;
    }
}
