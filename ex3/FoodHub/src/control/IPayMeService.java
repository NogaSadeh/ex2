package control;

import Entity.Customer;

/**
 * Interface to the external PayMe payment system. PayMe handles all money transfers.
 */
public interface IPayMeService {
    /**
     * Asks PayMe to charge a customer.
     *
     * @param customer  the customer who pays
     * @param amount    the amount to pay
     * @param reference the payment ID in the FoodHub system
     * @return {@code true} if PayMe confirms the payment; {@code false} if PayMe refuses it
     */
    boolean requestPayment(Customer customer, double amount, int reference);

    /**
     * Asks PayMe to return money to a customer.
     *
     * @param customer  the customer who gets the money
     * @param amount    the amount to return
     * @param reference the refund ID in the FoodHub system
     */
    void refund(Customer customer, double amount, int reference);
}
