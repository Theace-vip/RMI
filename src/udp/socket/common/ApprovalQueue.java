package udp.socket.common;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ForkJoinPool;
import java.util.function.Consumer;

/**
 * Hàng đợi yêu cầu chờ server duyệt. Yêu cầu chỉ được xử lý sau khi người vận hành
 * bấm Duyệt; nếu bấm Từ chối, handler nhận approved = false để gửi thông báo từ chối.
 */
public final class ApprovalQueue<T> {

    public static final int MAX_PENDING = 50;

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    public interface ChangedListener {
        void onChanged();
    }

    @FunctionalInterface
    public interface Decision<T> {
        void apply(T payload, boolean approved);
    }

    public enum SubmitResult {
        ADDED, ALREADY_PENDING, FULL
    }

    public record View(String id, String client, String action, String details, String time) {
    }

    private record Pending<T>(View view, T payload, Decision<T> decision) {
    }

    private final Map<String, Pending<T>> pending = new LinkedHashMap<>();
    private final ChangedListener changedListener;
    private final Consumer<Throwable> errorHandler;

    public ApprovalQueue(ChangedListener changedListener, Consumer<Throwable> errorHandler) {
        this.changedListener = changedListener == null ? () -> {
        } : changedListener;
        this.errorHandler = errorHandler == null ? error -> {
        } : errorHandler;
    }

    public SubmitResult submit(String id, String client, String action, String details, T payload,
            Decision<T> decision) {
        SubmitResult result;
        synchronized (this) {
            if (pending.containsKey(id)) {
                result = SubmitResult.ALREADY_PENDING;
            } else if (pending.size() >= MAX_PENDING) {
                result = SubmitResult.FULL;
            } else {
                View view = new View(id, client, action, details,
                        LocalTime.now().format(TIME_FORMAT));
                pending.put(id, new Pending<>(view, payload, decision));
                result = SubmitResult.ADDED;
            }
        }
        if (result == SubmitResult.ADDED) {
            changedListener.onChanged();
        }
        return result;
    }

    public synchronized boolean isPending(String id) {
        return pending.containsKey(id);
    }

    public synchronized int size() {
        return pending.size();
    }

    public synchronized List<View> snapshot() {
        List<View> views = new ArrayList<>(pending.size());
        for (Pending<T> item : pending.values()) {
            views.add(item.view());
        }
        return views;
    }

    /**
     * Duyệt hoặc từ chối một yêu cầu. Việc xử lý chạy nền để không chặn giao diện.
     */
    public void decide(String id, boolean approved) {
        Pending<T> item;
        synchronized (this) {
            item = pending.remove(id);
        }
        if (item == null) {
            return;
        }
        changedListener.onChanged();
        ForkJoinPool.commonPool().execute(() -> safeApply(item, approved));
    }

    /**
     * Duyệt/từ chối toàn bộ yêu cầu đang chờ (dùng khi dừng server). Chạy đồng bộ
     * để gói từ chối được gửi đi trước khi socket đóng.
     */
    public void decideAll(boolean approved) {
        List<Pending<T>> items;
        synchronized (this) {
            if (pending.isEmpty()) {
                return;
            }
            items = new ArrayList<>(pending.values());
            pending.clear();
        }
        changedListener.onChanged();
        for (Pending<T> item : items) {
            safeApply(item, approved);
        }
    }

    private void safeApply(Pending<T> item, boolean approved) {
        try {
            item.decision().apply(item.payload(), approved);
        } catch (RuntimeException e) {
            errorHandler.accept(e);
        }
    }
}
