import java.util.concurrent.*;
import java.util.*;

public class ReservationTest {
    static void check(String id, int stock, int qty, boolean vip, String expected, int res, int left) {
        InventoryService s = new InventoryService(stock);
        var r = s.reserve(qty, vip);
        boolean ok = r.status().name().equals(expected) && r.reserved() == res && s.available() == left;
        System.out.println(id + (ok ? " PASS " : " FAIL ") + r.status() + " reserved=" + r.reserved() + " left=" + s.available());
    }

    public static void main(String[] args) throws Exception {
        check("P1", 10, 0, false, "REJECTED_INVALID_QTY", 0, 10);
        check("P2", 0, 5, false, "INSUFFICIENT_STOCK", 0, 0);
        check("P3", 10, 2, false, "CONFIRMED", 2, 8);
        check("P4", 3, 5, true, "BACKORDERED_VIP", 3, 0);
        check("P5", 3, 5, false, "INSUFFICIENT_STOCK", 0, 3);

        InventoryService s = new InventoryService(50);
        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<InventoryService.Result>> out = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            out.add(pool.submit(() -> { start.await(); return s.reserve(10, false); }));
        }
        start.countDown();
        int confirmed = 0, refused = 0, units = 0;
        for (var f : out) {
            var r = f.get();
            if (r.status() == InventoryService.Status.CONFIRMED) confirmed++; else refused++;
            units += r.reserved();
        }
        pool.shutdown();
        boolean ok = confirmed == 5 && refused == 5 && units == 50 && s.available() == 0;
        System.out.println("TC-RES-004 " + (ok ? "PASS" : "FAIL") + " confirmed=" + confirmed
                + " refused=" + refused + " units=" + units + " left=" + s.available());
    }
}
class InventoryService {
    enum Status { CONFIRMED, BACKORDERED_VIP, INSUFFICIENT_STOCK, REJECTED_INVALID_QTY }
    record Result(Status status, int reserved) {}

    private int available;
    InventoryService(int stock) { available = stock; }
    synchronized int available() { return available; }

    synchronized Result reserve(int requested, boolean vip) {
        if (requested <= 0) {
            return new Result(Status.REJECTED_INVALID_QTY, 0);
        }
        int reserved = 0;
        while (reserved < requested && available > 0) {
            available--;
            reserved++;
        }
        if (reserved == requested) {
            return new Result(Status.CONFIRMED, reserved);
        }
        if (vip && reserved > 0) {   // VIP keeps the part in stock
            return new Result(Status.BACKORDERED_VIP, reserved);
        }
        available += reserved;       // all-or-nothing: give units back
        return new Result(Status.INSUFFICIENT_STOCK, 0);
    }
}
