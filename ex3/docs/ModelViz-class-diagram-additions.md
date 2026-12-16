# ModelViz class diagram: additions after the Serving and Kitchen fixes

The fixes of the Serving tab and the Kitchen tab changed two operations in the Control layer.
Update the class diagram in ModelViz so that it agrees with the code.

## 1. `OrderControl`

Change the operation:

| Before | After |
|---|---|
| `+ getActiveOrders() : ArrayList<Order>` | `+ getActiveOrders(employeeId : int) : ArrayList<Order>` |

- The operation returns the submitted orders that are not served and not canceled.
- It first checks that `employeeId` belongs to a staff member. If not, it throws `IllegalArgumentException`.
- Caller: `ServingPanel`. The Serving tab shows the orders only after the staff member enters a valid employee ID
  and clicks **Load orders** (or presses Enter).
- If the diagram does not show `getActiveOrders()` yet, add the new operation.

## 2. `KitchenControl`

Add the operation:

`+ getStallsWithDishes() : ArrayList<Integer>`

- The operation returns the numbers of the stalls that have dishes in their kitchen queue
  (dishes that are not canceled, in orders with the status `ORDERED`, `BEING_COOKED` or `READY_TO_BE_SERVED`).
- Caller: `KitchenPanel`. After **Load my stalls**, the Kitchen tab selects the first stall that has dishes.

## 3. Relations

No new classes or associations. The existing dependencies `ServingPanel → OrderControl` and
`KitchenPanel → KitchenControl` cover the new calls.

The Boundary classes changed too, if the diagram shows their members:

- `ServingPanel`: new attribute `- employeeId : int`, new operation `- loadOrders() : void`.
- `KitchenPanel`: new attribute `- empty : JLabel` (the message for an empty queue).

The sequence diagram (Yearly Revenue Report) does not change.
