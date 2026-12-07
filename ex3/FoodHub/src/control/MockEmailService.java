package control;

import Entity.Customer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Stand-in for the email service: it writes each email to a text file in the
 * {@value Consts#OUTBOX_FOLDER} folder next to the database.
 */
public class MockEmailService implements IEmailService {
    /** Creates the mock service. */
    public MockEmailService() {}

    /**
     * {@inheritDoc} This mock writes the email to {@code outbox/email-<time>.txt}.
     *
     * @throws UncheckedIOException if the file cannot be written
     */
    @Override
    public void send(Customer to, String subject, String body) {
        try {
            Path folder = Files.createDirectories(Consts.dataFolder(Consts.OUTBOX_FOLDER));
            Path file = folder.resolve("email-" + System.currentTimeMillis() + "-" + to.getCustomerId() + ".txt");
            Files.writeString(file, "To: " + to.getEmail() + "\nSubject: " + subject + "\n\n" + body);
        } catch (IOException e) { throw new UncheckedIOException("Cannot write the email file.", e); }
    }
}
