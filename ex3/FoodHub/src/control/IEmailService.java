package control;

import Entity.Customer;

/**
 * Interface to the email service that sends receipts to customers.
 */
public interface IEmailService {
    /**
     * Sends an email to a customer.
     *
     * @param to      the customer
     * @param subject the subject
     * @param body    the text of the email
     */
    void send(Customer to, String subject, String body);
}
