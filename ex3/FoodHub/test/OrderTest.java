import Entity.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import control.*;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Logic tests for orders, payments, kitchens and the Yearly Revenue Report.
 * Usage: java OrderTest path/to/FoodHub.accdb. The test works on a copy of the database.
 */
public class OrderTest {
    private static int checks;
    private static boolean refusePayment;
    private static String lastEmail = "";
    private static final List<Double> refunds = new ArrayList<>();
    private static final List<Integer> waiterCalls = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        Path database = Files.createTempDirectory("foodhub-order-test-").resolve("FoodHub.accdb");
        Files.copy(Path.of(args[0]), database);
        System.setProperty("foodhub.db.path", database.toString());
        PaymentControl payments = PaymentControl.getInstance();
        payments.setPayMeService(new IPayMeService() {
            public boolean requestPayment(Customer c, double amount, int ref) { return !refusePayment; }
            public void refund(Customer c, double amount, int ref) { refunds.add(amount); }
        });
        payments.setEmailService((to, subject, body) -> lastEmail = to.getEmail() + "\n" + body);
        OrderControl orders = OrderControl.getInstance();
        orders.setWaiterService(order -> waiterCalls.add(order.getOrderId()));
        CustomerControl customers = CustomerControl.getInstance();
        KitchenControl kitchen = KitchenControl.getInstance();
        LocalDateTime start = LocalDateTime.now();

        // Sample data: three old submitted orders have unready dishes. The first check cancels and refunds them.
        int legacy = count("SELECT COUNT(*) FROM OrderItem i INNER JOIN CustomerOrder o ON i.OrderID=o.OrderID WHERE o.OrderStatus='ORDERED'");
        check(kitchen.enforceTimeLimits(start) == legacy && legacy == 9, "Cancel the late dishes of the sample data");
        check(status(100583) == OrderStatus.CANCELED && count("SELECT COUNT(*) FROM Refund") == legacy, "Cancel late orders and refund each dish");
        check(kitchen.enforceTimeLimits(start) == 0, "Cancel each late dish only once");

        // Customers.
        check(customers.findByPhone("050-000-0001").getFirstName().equals("Dana"), "Find a customer by phone number");
        check(customers.findByPhone("052-999-9999") == null, "Unknown phone number has no customer");
        Customer owner = customers.register(new Customer(0, "Test", "Owner", "052-999-9999", "owner@example.com"));
        check(owner.getCustomerId() == 281, "Register a new customer with the next ID");
        expectFailure(() -> customers.register(new Customer(0, "Again", "Owner", "052-999-9999", "x@example.com")), "Reject a registered phone number");
        expectFailure(() -> customers.register(new Customer(0, "Bad", "Email", "052-999-9998", "no-at-sign")), "Reject an invalid email");
        expectFailure(() -> customers.findByPhone("abc"), "Reject an invalid phone number");

        // Individual order.
        int dish1 = DishControl.getInstance().getDishesByStall(1).get(0).getDishId();
        int dish61 = DishControl.getInstance().getDishesByStall(61).get(0).getDishId();
        Order single = orders.createOrder(owner.getCustomerId());
        check(single.getStatus() == OrderStatus.OPENED && !single.isGroupOrder(), "Create an open individual order");
        orders.addItem(single.getOrderId(), owner.getCustomerId(), dish1, 2);
        orders.addItem(single.getOrderId(), owner.getCustomerId(), dish1, 1);
        orders.addItem(single.getOrderId(), owner.getCustomerId(), dish61, 1);
        single = orders.getOrder(single.getOrderId());
        check(single.getItems().size() == 2 && single.getItems().get(0).getQuantity() == 3, "Add dishes from two stalls; merge the same dish");
        expectFailure(() -> orders.addItem(orders.getOrdersOfCustomer(owner.getCustomerId()).get(0).getOrderId(), owner.getCustomerId(), dish1, 0), "Reject quantity 0");
        expectFailure(() -> orders.addItem(orders.getOrdersOfCustomer(owner.getCustomerId()).get(0).getOrderId(), owner.getCustomerId(), dish1, Consts.MAX_QUANTITY + 1), "Reject a quantity above the maximum");
        int singleId = single.getOrderId();
        expectFailure(() -> orders.submitOrder(singleId, owner.getCustomerId()), "Reject submission before payment");
        Payment paid = payments.payShare(singleId, owner.getCustomerId());
        single = orders.getOrder(singleId);
        check(paid.getStatus() == PaymentStatus.CONFIRMED && Math.abs(paid.getAmount() - single.getTotal()) < 0.001, "Confirm the payment of the full share");
        check(paid.getAllocations().size() == 2 && Math.abs(paid.getAllocations().stream().mapToDouble(PaymentAllocation::getAmount).sum() - paid.getAmount()) < 0.001,
                "Allocate the payment to each stall");
        check(lastEmail.contains("owner@example.com") && lastEmail.contains(single.getItems().get(0).getDishName())
                && lastEmail.contains(String.format("Total: %.2f", paid.getAmount())), "Email a receipt with customer, items, prices and total");
        expectFailure(() -> orders.addItem(singleId, owner.getCustomerId(), dish1, 1), "Lock the dishes of a participant who paid");
        expectFailure(() -> payments.payShare(singleId, owner.getCustomerId()), "Reject a second payment");
        check(orders.submitOrder(singleId, owner.getCustomerId()).getStatus() == OrderStatus.ORDERED, "Submit a paid order");
        check(orders.getOrder(singleId).getSubmittedDate() != null, "Record the submission time");

        // Group order.
        GroupOrder group = orders.createGroupOrder(owner.getCustomerId(), "Team lunch");
        check(group.getGroupCode().startsWith("FH-") && group.getParticipants().size() == 1 && group.getPurpose().equals("Team lunch"), "Create a group order with a code and purpose");
        Path qr = orders.getQrImage(group);
        check(Files.size(qr) > 0 && orders.readGroupCode(qr).equals(group.getGroupCode()), "Write a QR code that contains the group code");
        int groupId = group.getOrderId();
        String code = group.getGroupCode();
        for (int id = 1; id <= 4; id++) orders.joinGroupOrder(group.getGroupCode().toLowerCase(), id);
        check(orders.getOrder(groupId).getParticipants().size() == GroupOrder.MAX_PARTICIPANTS, "Join with the group code, case ignored");
        expectFailure(() -> orders.joinGroupOrder(code, 5), "Reject a sixth participant");
        check(orders.joinGroupOrder(code, 1).getParticipants().size() == 5, "Joining again does not add a participant");
        expectFailure(() -> orders.joinGroupOrder("FH-NOCODE", 5), "Reject an unknown group code");
        expectFailure(() -> orders.addItem(groupId, 5, dish1, 1), "Reject dishes from a customer who is not a participant");
        orders.addItem(groupId, owner.getCustomerId(), dish1, 1);
        orders.addItem(groupId, 1, dish61, 2);
        Order filled = orders.getOrder(groupId);
        int ownerItem = filled.getItemsOf(owner.getCustomerId()).get(0).getOrderItemId();
        int danaItem = filled.getItemsOf(1).get(0).getOrderItemId();
        expectFailure(() -> orders.removeItem(ownerItem, 1), "A participant cannot remove the dishes of another participant");
        expectFailure(() -> orders.updateItemQuantity(ownerItem, 1, 2), "A participant cannot change the dishes of another participant");
        orders.updateItemQuantity(danaItem, 1, 1);
        check(orders.getOrder(groupId).getShareOf(1) == orders.getOrder(groupId).getItemsOf(1).get(0).getUnitPrice(), "Each participant sees their own part of the bill");
        payments.payShare(groupId, owner.getCustomerId());
        expectFailure(() -> orders.submitOrder(groupId, 1), "Only the owner can submit");
        expectFailure(() -> orders.submitOrder(groupId, owner.getCustomerId()), "Reject submission while a participant did not pay");
        refusePayment = true;
        check(payments.payShare(groupId, 1).getStatus() == PaymentStatus.FAILED, "Record a payment that PayMe refuses");
        refusePayment = false;
        orders.addItem(groupId, 1, dish1, 1);
        check(payments.payShare(groupId, 1).getStatus() == PaymentStatus.CONFIRMED, "Pay again after a refused payment");
        check(orders.getOrder(groupId).isFullyPaid(), "Participants without dishes have nothing to pay");
        check(orders.submitOrder(groupId, owner.getCustomerId()).getStatus() == OrderStatus.ORDERED, "Submit the group order after all paid");
        expectFailure(() -> orders.joinGroupOrder(code, 5), "Reject joining a submitted order");
        expectFailure(() -> orders.removeItem(danaItem, 1), "Lock all dishes after the submission");

        // Kitchen.
        Order active = orders.getOrder(groupId);
        int item1 = active.getItems().stream().filter(i -> i.getStallNumber() == 1).findFirst().orElseThrow().getOrderItemId();
        check(kitchen.getKitchenQueue(1, 10006).stream().anyMatch(o -> o.getOrderId() == groupId), "Send the dishes to the kitchen of their stall");
        check(kitchen.getStallsForStaff(10001).size() == 105 && kitchen.getStallsForStaff(10006).size() == 2, "A manager sees all stalls; a representative sees theirs");
        check(kitchen.getStallsWithDishes().contains(1) && !kitchen.getStallsWithDishes().contains(2), "List only the stalls that have dishes in their queue");
        check(orders.getActiveOrders(10006).stream().anyMatch(o -> o.getOrderId() == groupId), "Show the submitted order to the staff");
        expectFailure(() -> orders.getActiveOrders(999999), "Reject an unknown employee on the serving list");
        expectFailure(() -> kitchen.startItem(item1, 10008), "Reject a representative of another stall");
        expectFailure(() -> kitchen.startItem(item1, 999999), "Reject an unknown employee");
        expectFailure(() -> kitchen.finishItem(item1, 10006), "A dish must start before it is ready");
        kitchen.startItem(item1, 10006);
        check(status(groupId) == OrderStatus.BEING_COOKED, "The order is being cooked when a dish starts");
        kitchen.pauseStall(1, 10006);
        check(kitchen.getStall(1).isPaused(), "Pause a stall kitchen");
        expectFailure(() -> kitchen.finishItem(item1, 10006), "Reject changes while the kitchen is paused");
        check(kitchen.enforceTimeLimits(LocalDateTime.now().plusMinutes(Consts.PAUSE_LIMIT_MINUTES - 1)) == 0, "A short pause cancels nothing");
        kitchen.resumeStall(1, 10006);
        check(itemStatus(item1) == ItemStatus.BEING_COOKED, "Each dish continues from its status after the pause");
        for (OrderItem item : orders.getOrder(groupId).getItems()) {
            if (item.getStatus() == ItemStatus.WAITING) kitchen.startItem(item.getOrderItemId(), 10001);
        }
        int calls = waiterCalls.size();
        for (OrderItem item : orders.getOrder(groupId).getItems()) kitchen.finishItem(item.getOrderItemId(), 10001);
        check(status(groupId) == OrderStatus.READY_TO_BE_SERVED && waiterCalls.size() == calls + 1 && waiterCalls.get(calls) == groupId,
                "Call a waiter when all dishes are ready");
        expectFailure(() -> orders.serveOrder(singleId, 10001), "Reject serving an order that is not ready");
        orders.serveOrder(groupId, 10006);
        check(status(groupId) == OrderStatus.SERVED && orders.getOrder(groupId).getItems().stream().allMatch(i -> i.getStatus() == ItemStatus.SERVED),
                "Serve the dishes and close the order");

        // Time limits: the 30-minute limit cancels and refunds the unready dishes of the individual order.
        Order late = orders.getOrder(singleId);
        double lateTotal = late.getTotal();
        int refundsBefore = count("SELECT COUNT(*) FROM Refund");
        refunds.clear();
        check(kitchen.enforceTimeLimits(late.getSubmittedDate().plusMinutes(Consts.PREPARATION_LIMIT_MINUTES - 1)) == 0, "No cancellation before the limit");
        check(kitchen.enforceTimeLimits(late.getSubmittedDate().plusMinutes(Consts.PREPARATION_LIMIT_MINUTES)) == 2, "Cancel unready dishes at the limit");
        check(status(singleId) == OrderStatus.CANCELED, "An order with all dishes canceled is canceled");
        check(count("SELECT COUNT(*) FROM Refund") == refundsBefore + 2 && Math.abs(refunds.stream().mapToDouble(Double::doubleValue).sum() - lateTotal) < 0.001,
                "Fully refund each canceled dish through PayMe");

        // Time limits: a pause of more than 10 minutes cancels the unready dishes of the stall; ready dishes stay.
        Order partial = orders.createOrder(owner.getCustomerId());
        orders.addItem(partial.getOrderId(), owner.getCustomerId(), dish1, 1);
        orders.addItem(partial.getOrderId(), owner.getCustomerId(), dish61, 1);
        payments.payShare(partial.getOrderId(), owner.getCustomerId());
        orders.submitOrder(partial.getOrderId(), owner.getCustomerId());
        Order submitted = orders.getOrder(partial.getOrderId());
        OrderItem first = submitted.getItems().get(0), second = submitted.getItems().get(1);
        kitchen.startItem(first.getOrderItemId(), 10006);
        kitchen.finishItem(first.getOrderItemId(), 10006);
        kitchen.pauseStall(61, 10006);
        calls = waiterCalls.size();
        check(kitchen.enforceTimeLimits(LocalDateTime.now().plusMinutes(Consts.PAUSE_LIMIT_MINUTES + 1)) == 1, "Cancel the dishes of a stall paused too long");
        check(itemStatus(second.getOrderItemId()) == ItemStatus.CANCELED && itemStatus(first.getOrderItemId()) == ItemStatus.READY, "Keep the dishes that are ready");
        check(status(partial.getOrderId()) == OrderStatus.READY_TO_BE_SERVED && waiterCalls.size() == calls + 1, "Call a waiter when the remaining dishes are ready");
        kitchen.resumeStall(61, 10006);

        // Yearly Revenue Report.
        ReportControl reports = ReportControl.getInstance();
        expectFailure(() -> reports.getYearlyRevenue(10006), "Only a market manager gets the report");
        ArrayList<YearlyStallRevenue> rows = reports.getYearlyRevenue(10001);
        boolean ascending = true;
        for (int i = 1; i < rows.size(); i++) ascending &= rows.get(i - 1).getYear() <= rows.get(i).getYear();
        check(ascending && rows.get(0).getYear() == 2023, "Order the report by year (ascending)");
        double sum2023 = rows.stream().filter(r -> r.getYear() == 2023).mapToDouble(YearlyStallRevenue::getRevenue).sum();
        check(Math.abs(sum2023 - decimal("SELECT SUM(a.Amount) FROM PaymentAllocation a INNER JOIN Payment p ON a.PaymentID=p.PaymentID WHERE p.PaymentStatus='CONFIRMED' AND YEAR(p.PaymentDate)=2023")) < 0.001,
                "Sum the confirmed allocations of a year");
        double percent2023 = rows.stream().filter(r -> r.getYear() == 2023).mapToDouble(YearlyStallRevenue::getPercentOfMarket).sum();
        check(Math.abs(percent2023 - 100) < 0.001, "The percentages of a year add up to 100");
        int year = LocalDateTime.now().getYear();
        double expected = decimal("SELECT SUM(a.Amount) FROM PaymentAllocation a INNER JOIN Payment p ON a.PaymentID=p.PaymentID WHERE p.PaymentStatus='CONFIRMED' AND a.StallNumber=1 AND YEAR(p.PaymentDate)=" + year)
                - decimal("SELECT SUM(Amount) FROM Refund WHERE StallNumber=1 AND YEAR(RefundDate)=" + year);
        check(Math.abs(rows.stream().filter(r -> r.getYear() == year && r.getStallNumber() == 1).findFirst().orElseThrow().getRevenue() - expected) < 0.001,
                "Subtract refunds from the stall revenue");
        Path pdf = reports.exportYearlyRevenuePdf(10001, database.resolveSibling("report.pdf"));
        check(new String(Files.readAllBytes(pdf), 0, 5).equals("%PDF-"), "Make the PDF report with JasperReports");
        check(emptyReportFills(), "Fill the report template when there is no data");
        JsonNode json = new ObjectMapper().readTree(reports.exportYearlyRevenueJson(10001, database.resolveSibling("report.json")).toFile());
        check(json.get("years").get(0).get("year").asInt() == 2023 && json.get("years").get(0).get("stalls").size() == rows.stream().filter(r -> r.getYear() == 2023).count(),
                "Make the JSON version for the accounting firm");
        System.out.println("Passed " + checks + " order checks. Database copy: " + database);
    }

    /** {@return true if the report template fills with an empty data set} The parameters are the same as in ReportControl. */
    private static boolean emptyReportFills() throws Exception {
        net.sf.jasperreports.engine.JasperReport report = net.sf.jasperreports.engine.JasperCompileManager.compileReport(
                ReportControl.class.getResourceAsStream("YearlyRevenueReport.jrxml"));
        java.util.Map<String, Object> parameters = new java.util.HashMap<>();
        parameters.put("MARKET_NAME", "FoodHub Market");
        parameters.put("GENERATED_AT", "-");
        parameters.put("TREND_STALLS", 10);
        parameters.put("TREND_DATA", new net.sf.jasperreports.engine.data.JRBeanCollectionDataSource(List.of()));
        parameters.put("MARKET_DATA", new net.sf.jasperreports.engine.data.JRBeanCollectionDataSource(List.of()));
        try {
            net.sf.jasperreports.engine.JasperFillManager.fillReport(report, parameters, new net.sf.jasperreports.engine.data.JRBeanCollectionDataSource(List.of()));
            return true;
        } catch (net.sf.jasperreports.engine.JRException e) { return false; }
    }

    private static OrderStatus status(int orderId) { return OrderControl.getInstance().getOrder(orderId).getStatus(); }

    private static ItemStatus itemStatus(int itemId) throws Exception {
        try (Connection c = DriverManager.getConnection(Consts.CONN_STR); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT ItemStatus FROM OrderItem WHERE OrderItemID=" + itemId)) {
            rs.next(); return ItemStatus.valueOf(rs.getString(1));
        }
    }

    private static int count(String sql) throws Exception { return (int) decimal(sql); }

    private static double decimal(String sql) throws Exception {
        try (Connection c = DriverManager.getConnection(Consts.CONN_STR); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next(); return rs.getDouble(1);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        checks++;
    }

    private static void expectFailure(Action action, String message) throws Exception {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException e) { checks++; return; }
        throw new AssertionError(message);
    }

    private interface Action { void run() throws Exception; }
}
