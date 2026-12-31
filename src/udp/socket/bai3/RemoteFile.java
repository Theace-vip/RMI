package udp.socket.bai3;

/**
 * Một tệp đang có trên server FTP, dùng để hiển thị trong danh sách tải xuống.
 */
public record RemoteFile(String name, long size) {

    @Override
    public String toString() {
        return name + "  (" + FtpProtocol.formatSize(size) + ")";
    }
}
