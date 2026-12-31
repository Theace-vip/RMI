package udp.socket.common;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/**
 * Phát hiện và kiểm tra địa chỉ IPv4 Tailscale (dải 100.64.0.0/10).
 *
 * Ứng dụng chỉ cho phép server bind vào IP Tailscale và client chỉ gửi tới IP
 * Tailscale, nhờ đó lưu lượng đi trong tailnet thay vì LAN thông thường.
 */
public final class TailscaleNet {

    public record Info(String ipv4, String interfaceName, String displayName) {

        public boolean available() {
            return ipv4 != null && !ipv4.isBlank();
        }

        public String label() {
            return available()
                    ? ipv4 + " · " + (displayName == null || displayName.isBlank() ? interfaceName : displayName)
                    : "Không tìm thấy giao diện Tailscale";
        }
    }

    private TailscaleNet() {
    }

    /**
     * Tìm IPv4 Tailscale đang bật. Ưu tiên giao diện có tên chứa "tailscale";
     * nếu không có thì chấp nhận giao diện bật có địa chỉ trong dải 100.64.0.0/10.
     */
    public static Info detect() {
        Info fallback = null;
        try {
            Enumeration<NetworkInterface> all = NetworkInterface.getNetworkInterfaces();
            if (all == null) {
                return new Info(null, null, null);
            }
            for (NetworkInterface networkInterface : Collections.list(all)) {
                try {
                    if (!networkInterface.isUp()) {
                        continue;
                    }
                    String displayName = networkInterface.getDisplayName();
                    String rawName = networkInterface.getName() + " "
                            + (displayName == null ? "" : displayName);
                    boolean namedTailscale = rawName.toLowerCase(Locale.ROOT).contains("tailscale");
                    List<Inet4Address> addresses = new ArrayList<>();
                    for (InetAddress address : Collections.list(networkInterface.getInetAddresses())) {
                        if (address instanceof Inet4Address ipv4 && isTailscaleAddress(ipv4)) {
                            addresses.add(ipv4);
                        }
                    }
                    for (Inet4Address address : addresses) {
                        Info info = new Info(address.getHostAddress(), networkInterface.getName(),
                                displayName == null || displayName.isBlank()
                                        ? networkInterface.getName()
                                        : displayName);
                        if (namedTailscale) {
                            return info;
                        }
                        if (fallback == null) {
                            fallback = info;
                        }
                    }
                } catch (SocketException ignored) {
                    // Bỏ qua giao diện không đọc được.
                }
            }
        } catch (SocketException ignored) {
            // Không liệt kê được giao diện.
        }
        return fallback == null ? new Info(null, null, null) : fallback;
    }

    public static String localIpv4() {
        return detect().ipv4();
    }

    /**
     * IP Tailscale IPv4 hợp lệ nằm trong 100.64.0.0/10 (100.64.x.x đến 100.127.x.x).
     */
    public static boolean isTailscaleAddress(InetAddress address) {
        if (!(address instanceof Inet4Address)) {
            return false;
        }
        byte[] bytes = address.getAddress();
        int first = bytes[0] & 0xFF;
        int second = bytes[1] & 0xFF;
        return first == 100 && second >= 64 && second <= 127;
    }

    /**
     * Phân giải địa chỉ server và bắt buộc phải là IP Tailscale.
     */
    public static InetAddress resolveServer(String host) throws AppException {
        if (host == null || host.isBlank()) {
            throw new AppException("Địa chỉ server (Tailscale) không được để trống.");
        }
        String trimmed = host.trim();
        InetAddress address;
        try {
            address = InetAddress.getByName(trimmed);
        } catch (UnknownHostException e) {
            throw new AppException("Không phân giải được địa chỉ Tailscale \"" + trimmed + "\".");
        }
        if (!isTailscaleAddress(address)) {
            throw new AppException("Địa chỉ \"" + address.getHostAddress()
                    + "\" không phải IP Tailscale (100.64.0.0 đến 100.127.255.255). "
                    + "Ứng dụng chỉ kết nối qua Tailscale.");
        }
        return address;
    }

    /**
     * Địa chỉ để server bind. Báo lỗi nếu máy chưa bật Tailscale.
     */
    public static InetAddress localBindAddress() throws AppException {
        Info info = detect();
        if (!info.available()) {
            throw new AppException("Không tìm thấy IP Tailscale trên máy này. "
                    + "Hãy bật Tailscale và đăng nhập cùng tailnet trước khi bật server.");
        }
        try {
            return InetAddress.getByName(info.ipv4());
        } catch (UnknownHostException e) {
            throw new AppException("Không đọc được IP Tailscale " + info.ipv4() + ".");
        }
    }

    /**
     * Tên máy dùng để hiển thị trong hàng đợi duyệt và thông điệp nhóm.
     */
    public static String clientName() {
        String name = System.getenv("COMPUTERNAME");
        if (name == null || name.isBlank()) {
            name = System.getenv("HOSTNAME");
        }
        if (name == null || name.isBlank()) {
            name = System.getProperty("user.name", "client");
        }
        name = name.trim();
        if (name.length() > 40) {
            name = name.substring(0, 40);
        }
        return name.isBlank() ? "client" : name;
    }

    public static String defaultServerHost() {
        String ip = localIpv4();
        return ip == null ? "" : ip;
    }
}
