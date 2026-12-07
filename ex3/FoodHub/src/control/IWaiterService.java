package control;

import Entity.Order;

/**
 * Interface to the service that calls a waiter to serve a ready order.
 */
public interface IWaiterService {
    /**
     * Calls a waiter to serve an order. All dishes of the order that are not canceled are ready.
     *
     * @param order the ready order
     */
    void callWaiter(Order order);
}
