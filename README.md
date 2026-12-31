# Bài 1: RMI cộng hai phân số

Ứng dụng Java RMI gồm server cung cấp đối tượng thư viện cộng phân số và client tạo 2 phân số rồi gọi từ xa.

## Cấu trúc

- `src/shared/Fraction.java` – lớp phân số (Serializable), có phép cộng và rút gọn.
- `src/shared/FractionInterface.java` – giao diện `Remote` của thư viện.
- `src/server/FractionImpl.java` – cài đặt thư viện trên server.
- `src/server/Server.java` – tạo registry, đăng ký đối tượng `FractionService`.
- `src/client/Client.java` – client dòng lệnh, nhập 2 phân số và gọi `add` từ xa.
- `src/client/ClientGUI.java` – client giao diện Swing, nhập 2 phân số và gọi `add` từ xa.

## Chạy bằng NetBeans

1. Mở project `Bai1FractionRMI` trong NetBeans.
2. Chạy `server.Server` (nút Run, main class mặc định là `server.Server`).
3. Chạy `client.ClientGUI` (chuột phải `ClientGUI.java` → Run File) để dùng giao diện, hoặc chạy `client.Client` để dùng dòng lệnh.
4. Trên giao diện: nhập tử/mẫu cho 2 phân số, ví dụ `1/2` và `1/3`, bấm **Cộng hai phân số** → kết quả `5/6`.

## Chạy bằng Ant / dòng lệnh

```bash
ant run-server
ant run-client-gui
```

Hoặc:

```bash
javac -d build/classes src/shared/*.java src/server/*.java src/client/*.java
java -cp build/classes server.Server
java -cp build/classes client.Client
```

Server mặc định dùng port `1099`, tên `FractionService`.
Có thể truyền tham số: `Server [port] [ten]`, `Client [host] [port] [ten]`.
