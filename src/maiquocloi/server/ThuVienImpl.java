package maiquocloi.server;

import java.math.BigInteger;
import java.rmi.server.RemoteServer;
import java.rmi.server.ServerNotActiveException;
import java.time.LocalDateTime;
import maiquocloi.model.PhanSo;
import maiquocloi.rmi.ThuVien;

public final class ThuVienImpl implements ThuVien {
    public interface NhatKy {
        void ghi(LocalDateTime luc, String ip, String client, PhanSo a, PhanSo b, String ketQua);
    }

    private final NhatKy nhatKy;

    public ThuVienImpl(NhatKy nhatKy) {
        this.nhatKy = nhatKy;
    }

    @Override
    public PhanSo cong(PhanSo a, PhanSo b) {
        return cong("RMI", a, b);
    }

    @Override
    public PhanSo cong(String client, PhanSo a, PhanSo b) {
        LocalDateTime luc = LocalDateTime.now();
        String ip;
        try {
            ip = RemoteServer.getClientHost();
        } catch (ServerNotActiveException ex) {
            ip = "Nội bộ";
        }
        try {
            BigInteger x = a.getTu(), y = a.getMau(), u = b.getTu(), v = b.getMau();
            PhanSo tong = new PhanSo(x.multiply(v).add(u.multiply(y)), y.multiply(v));
            nhatKy.ghi(luc, ip, client, a, b, tong.toString());
            return tong;
        } catch (IllegalArgumentException ex) {
            String loi = ex instanceof NumberFormatException
                    ? "Tử và mẫu phải là số nguyên." : ex.getMessage();
            nhatKy.ghi(luc, ip, client, a, b, "Lỗi • " + loi);
            throw new IllegalArgumentException(loi);
        }
    }
}
