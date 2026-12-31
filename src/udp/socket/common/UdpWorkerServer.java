package udp.socket.common;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.SocketException;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Server UDP đa luồng: một luồng nhận gói tin, một bể luồng xử lý yêu cầu.
 * Server có thể bind vào một địa chỉ cụ thể (ví dụ IP Tailscale) thay vì mọi giao diện.
 */
public abstract class UdpWorkerServer implements AutoCloseable {

    public static final int MAX_DATAGRAM_BYTES = 65507;

    public interface Listener {
        void onLog(String message);

        void onStateChanged(boolean running, String message);

        void onActiveWorkersChanged(int active);

        /**
         * Gọi khi hàng đợi yêu cầu chờ duyệt thay đổi (thêm, duyệt hoặc từ chối).
         */
        default void onApprovalsChanged() {
        }
    }

    private final InetAddress bindAddress;
    private final int port;
    private final int workerCount;
    private final Listener listener;
    private final Object lifecycleLock = new Object();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicInteger activeWorkers = new AtomicInteger();

    private volatile DatagramSocket socket;
    private volatile ExecutorService workers;
    private volatile Thread receiverThread;

    protected UdpWorkerServer(int port, int workerCount, Listener listener) {
        this(null, port, workerCount, listener);
    }

    protected UdpWorkerServer(InetAddress bindAddress, int port, int workerCount, Listener listener) {
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Cổng phải nằm trong khoảng 1 đến 65535.");
        }
        if (workerCount < 1 || workerCount > 64) {
            throw new IllegalArgumentException("Số luồng xử lý phải nằm trong khoảng 1 đến 64.");
        }
        if (listener == null) {
            throw new IllegalArgumentException("Listener không được null.");
        }
        this.bindAddress = bindAddress;
        this.port = port;
        this.workerCount = workerCount;
        this.listener = listener;
    }

    public InetAddress getBindAddress() {
        return bindAddress;
    }

    public int getPort() {
        return port;
    }

    public int getWorkerCount() {
        return workerCount;
    }

    public boolean isRunning() {
        return running.get();
    }

    public String listenLabel() {
        String host = bindAddress == null ? "0.0.0.0" : bindAddress.getHostAddress();
        return host + ":" + port;
    }

    /**
     * Mở socket, tạo bể luồng và bắt đầu luồng nhận gói tin.
     */
    public void start() throws IOException {
        synchronized (lifecycleLock) {
            if (running.get()) {
                return;
            }

            DatagramSocket newSocket = null;
            ExecutorService newPool = null;
            try {
                newSocket = bindAddress == null
                        ? new DatagramSocket(port)
                        : new DatagramSocket(new InetSocketAddress(bindAddress, port));
                AtomicInteger sequence = new AtomicInteger();
                newPool = Executors.newFixedThreadPool(workerCount, task -> {
                    Thread thread = new Thread(task,
                            "udp-worker-" + port + "-" + sequence.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                });

                socket = newSocket;
                workers = newPool;
                activeWorkers.set(0);
                running.set(true);

                final DatagramSocket boundSocket = newSocket;
                final ExecutorService boundPool = newPool;
                Thread receiver = new Thread(() -> receiveLoop(boundSocket, boundPool),
                        "udp-receiver-" + port);
                receiver.setDaemon(true);
                receiverThread = receiver;
                receiver.start();
            } catch (IOException | RuntimeException e) {
                running.set(false);
                if (newSocket != null) {
                    newSocket.close();
                }
                if (newPool != null) {
                    newPool.shutdownNow();
                }
                socket = null;
                workers = null;
                receiverThread = null;
                throw e;
            }
        }

        listener.onStateChanged(true, "Đang nghe " + listenLabel());
        listener.onLog("Server đã khởi động · " + listenLabel() + " · "
                + workerCount + " luồng xử lý.");
    }

    private void receiveLoop(DatagramSocket receiveSocket, ExecutorService pool) {
        while (running.get() && !receiveSocket.isClosed()) {
            try {
                byte[] buffer = new byte[MAX_DATAGRAM_BYTES];
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                receiveSocket.receive(packet);

                byte[] request = Arrays.copyOfRange(packet.getData(), packet.getOffset(),
                        packet.getOffset() + packet.getLength());
                SocketAddress client = packet.getSocketAddress();

                int active = activeWorkers.incrementAndGet();
                listener.onActiveWorkersChanged(active);
                try {
                    pool.execute(() -> {
                        try {
                            handleRequest(request, client, receiveSocket);
                        } catch (Exception e) {
                            if (running.get()) {
                                listener.onLog("Lỗi khi xử lý gói tin từ " + describeClient(client) + ": "
                                        + UdpText.errorMessage(e));
                            }
                        } finally {
                            listener.onActiveWorkersChanged(activeWorkers.decrementAndGet());
                        }
                    });
                } catch (RejectedExecutionException e) {
                    listener.onActiveWorkersChanged(activeWorkers.decrementAndGet());
                }
            } catch (SocketException e) {
                if (!running.get() || receiveSocket.isClosed() || receiveSocket != socket) {
                    break;
                }
                listener.onLog("Lỗi socket khi nhận gói tin: " + UdpText.errorMessage(e));
            } catch (IOException e) {
                if (!running.get() || receiveSocket.isClosed()) {
                    break;
                }
                listener.onLog("Lỗi nhận gói tin: " + UdpText.errorMessage(e));
            }
        }
    }

    /**
     * Xử lý một gói tin yêu cầu trên một luồng worker. Gói tin dịch vụ UDP nên xử lý
     * theo kiểu không trạng thái hoặc tự đồng bộ phần trạng thái dùng chung.
     */
    protected abstract void handleRequest(byte[] request, SocketAddress client,
            DatagramSocket serverSocket) throws Exception;

    protected final void log(String message) {
        listener.onLog(message);
    }

    /**
     * Socket đang hoạt động, dùng để gửi kết quả sau khi người vận hành duyệt yêu cầu.
     */
    protected final DatagramSocket serverSocket() {
        return socket;
    }

    protected final void sendToClient(SocketAddress client, byte[] data) {
        DatagramSocket active = socket;
        if (active == null || active.isClosed() || !running.get()) {
            return;
        }
        try {
            send(active, data, client);
        } catch (IOException e) {
            if (running.get()) {
                log("Không gửi được phản hồi tới " + describeClient(client) + ": "
                        + UdpText.errorMessage(e));
            }
        }
    }

    @Override
    public void close() {
        DatagramSocket oldSocket;
        ExecutorService oldPool;
        boolean wasRunning;
        synchronized (lifecycleLock) {
            wasRunning = running.getAndSet(false);
            oldSocket = socket;
            oldPool = workers;
            socket = null;
            workers = null;
            receiverThread = null;
        }

        if (oldSocket != null) {
            oldSocket.close();
        }
        if (oldPool != null) {
            oldPool.shutdownNow();
        }
        activeWorkers.set(0);
        if (wasRunning) {
            listener.onActiveWorkersChanged(0);
            listener.onStateChanged(false, "Đã dừng");
            listener.onLog("Server đã dừng.");
        }
    }

    /**
     * Gửi một gói tin UDP tới địa chỉ client. Socket dùng chung nên hàm này an toàn
     * khi nhiều luồng worker gọi đồng thời.
     */
    protected static void send(DatagramSocket socket, byte[] data, SocketAddress client) throws IOException {
        socket.send(new DatagramPacket(data, data.length, client));
    }

    protected static String describeClient(SocketAddress client) {
        if (client instanceof InetSocketAddress inet) {
            return inet.getAddress().getHostAddress() + ":" + inet.getPort();
        }
        return String.valueOf(client);
    }
}
