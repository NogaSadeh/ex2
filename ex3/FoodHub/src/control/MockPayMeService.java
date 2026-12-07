package control;

import Entity.Customer;

/**
 * Stand-in for the PayMe system: it confirms every payment and accepts every refund.
 * Replace it with a real PayMe client when one is available.
 */
public class MockPayMeService implements IPayMeService {
    /** Creates the mock service. */
    public MockPayMeService() {}

    /** {@inheritDoc} This mock always confirms. */
    @Override
    public boolean requestPayment(Customer customer, double amount, int reference) { return true; }

    /** {@inheritDoc} This mock does nothing. */
    @Override
    public void refund(Customer customer, double amount, int reference) {}
}
