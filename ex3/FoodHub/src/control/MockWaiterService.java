package control;

import Entity.Order;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;

/**
 * Stand-in for the waiter call service: it adds one line for each call to
 * {@code outbox/waiter-calls.txt} next to the database.
 */
public class MockWaiterService implements IWaiterService {
    /** Creates the mock service. */
    public MockWaiterService() {}

    /**
     * {@inheritDoc} This mock writes the call to a text file.
     *
     * @throws UncheckedIOException if the file cannot be written
     */
    @Override
    public void callWaiter(Order order) {
        try {
            Path folder = Files.createDirectories(Consts.dataFolder(Consts.OUTBOX_FOLDER));
            Files.writeString(folder.resolve("waiter-calls.txt"), LocalDateTime.now() + " Serve order " + order.getOrderId() + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) { throw new UncheckedIOException("Cannot write the waiter call.", e); }
    }
}
