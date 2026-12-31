# UDP Socket Lab — 4 bài thực hành UDP qua Tailscale, có server duyệt

Ứng dụng Java 21 + Swing minh họa bốn bài lập trình mạng dùng UDP. Các máy kết nối
với nhau **qua Tailscale**; giao diện **Máy chủ (Server)** và **Máy khách (Client)** là
hai cửa sổ riêng. **Mọi thao tác của client đều gửi tới server và phải được người vận
hành server bấm Duyệt mới thực hiện**; server có thể Duyệt hoặc Từ chối từng yêu cầu.

| Bài | Nội dung | Cổng mặc định |
|---|---|---|
| Bài 1 | Client gửi chuỗi, server in hoa và trả kết quả (bể luồng) | 5001 |
| Bài 2 | Client gửi hai số nguyên và phép toán, server tính và trả kết quả (bể luồng) | 5002 |
| Bài 3 | FTP mô phỏng trên UDP: xem danh sách, tải lên, tải xuống theo khối 8 KB | 5003 |
| Bài 4 | Nhóm multicast **mô phỏng qua server**: tham gia, gửi, rời nhóm; server chuyển thông điệp bằng UDP unicast | 5004 (nhóm logic `230.0.0.1:4446`) |

Toàn bộ giao diện, thông điệp và tài liệu dùng tiếng Việt. Mã nguồn nằm trong `src/udp/socket`.

---

## 1. Kế hoạch thực hiện (Plan)

| Giai đoạn | Công việc | Kết quả |
|---|---|---|
| 1. Phân tích | Yêu cầu 4 bài; bổ sung yêu cầu kết nối qua Tailscale, tách giao diện Server/Client, mọi thao tác phải qua server và cần server duyệt | Kiến trúc mới, danh sách ràng buộc |
| 2. Tầng dùng chung | Server UDP đa luồng bind theo IP; phát hiện IP Tailscale; khung yêu cầu chờ duyệt; hàng đợi duyệt; client gửi yêu cầu và chờ duyệt | `common/*` |
| 3. Server duyệt | Lớp nền `ApprovalUdpServer`: kiểm tra dữ liệu, xếp hàng chờ, nhận quyết định Duyệt/Từ chối, trả kết quả, nhớ kết quả để trả lời gửi lặp | `common/ApprovalUdpServer` |
| 4. Bài 1, 2 | Gửi yêu cầu chờ duyệt; server chỉ in hoa / tính sau khi được duyệt | `bai1/*`, `bai2/*` |
| 5. Bài 3 | Duyệt theo thao tác (danh sách, mở tải lên, mở tải xuống); khối dữ liệu đi theo mã phiên / mã token đã được cấp | `bai3/*` |
| 6. Bài 4 | Thay multicast IP thật bằng nhóm mô phỏng qua server; duyệt tham gia / gửi / rời nhóm; server đẩy thông điệp bằng UDP unicast | `bai4/*` |
| 7. Giao diện | Cửa sổ chọn vai trò; `ServerFrame` và `ClientFrame` riêng, mỗi cửa sổ 4 tab; bảng yêu cầu chờ duyệt với nút Duyệt / Từ chối; huy hiệu trạng thái | `ui/*`, `ServerMain`, `ClientMain`, `UDPSocket` |
| 8. Kiểm thử và đóng gói | Kiểm thử duyệt/từ chối, đồng thời, FTP, nhóm; đóng gói JAR; viết tài liệu | `dist/*.jar`, `README.md` |

**Ngoài phạm vi:** xác thực người dùng, mã hóa, lưu trữ bền cho FTP, giao diện web, dịch vụ bên
thứ ba. Đây là bài thực hành mô phỏng giao thức, không phải FTP chuẩn RFC 959, không phải
multicast IP thật (Bài 4 mô phỏng qua server) và không phải dịch vụ production.

---

## 2. Kiến trúc mã nguồn

```text
src/udp/socket/
├── UDPSocket.java                 Cửa sổ chọn vai trò (Server / Client)
├── ServerMain.java                Chạy thẳng giao diện Máy chủ
├── ClientMain.java                Chạy thẳng giao diện Máy khách
├── common/
│   ├── AppException.java          Lỗi nghiệp vụ có thông điệp tiếng Việt
│   ├── TailscaleNet.java          Phát hiện IP Tailscale, chỉ cho phép dải 100.64.0.0/10
│   ├── UdpWorkerServer.java       Server UDP đa luồng, bind vào một địa chỉ cụ thể
│   ├── ApprovalProtocol.java      Khung yêu cầu / phản hồi chờ duyệt
│   ├── ApprovalQueue.java         Hàng đợi yêu cầu chờ duyệt (tối đa 50)
│   ├── ApprovalProvider.java      Giao diện để UI server xem hàng đợi và ra quyết định
│   ├── ApprovalUdpServer.java     Lớp nền server: kiểm tra → xếp hàng → duyệt/từ chối → trả kết quả
│   ├── ApprovalClient.java        Client gửi yêu cầu, nhận PENDING, gửi lại, chờ kết quả cuối
│   ├── UdpRequester.java          Hàm tiện ích kiểm tra cổng
│   ├── UdpText.java               Mã hóa/giải mã UTF-8 nghiêm ngặt, rút gọn chuỗi cho log
├── bai1/  UppercaseProtocol, UppercaseServer, UppercaseClient, UppercaseServerPanel, UppercaseClientPanel
├── bai2/  CalculatorProtocol, CalculatorServer, CalculatorClient, CalculatorServerPanel, CalculatorClientPanel
├── bai3/  FtpProtocol, RemoteFile, FtpServer, FtpClient, FtpServerPanel, FtpClientPanel
├── bai4/  GroupProtocol, GroupServer, GroupClient, GroupServerPanel, GroupClientPanel
└── ui/
    ├── UiKit.java                 Màu sắc, font, nút, thẻ, ô nhập, nhật ký
    ├── AppHeader.java             Thanh tiêu đề chung
    ├── ClientStatus.java          Trạng thái client: Sẵn sàng / Chờ server duyệt / Hoàn tất / Bị từ chối / Thất bại
    ├── ApprovalListPanel.java     Danh sách yêu cầu chờ duyệt + nút Duyệt / Từ chối
    ├── ServerFrame.java           Cửa sổ Máy chủ: 4 tab server
    ├── ClientFrame.java           Cửa sổ Máy khách: 4 tab client
    └── RoleChooserFrame.java      Cửa sổ chọn vai trò
```

---

## 3. Giao diện (UI)

### 3.1. Cửa sổ và vai trò

- **`UDPSocket`** mở cửa sổ chọn vai trò: **Mở giao diện Server** hoặc **Mở giao diện Client**.
  Chạy thẳng bằng `ServerMain` / `ClientMain` (hoặc `UDP_Server.jar` / `UDP_Client.jar`).
- **Cửa sổ Máy chủ** (`ServerFrame`): tiêu đề xanh, góc phải hiển thị IP Tailscale của máy; 4 tab
  server (Bài 1–4). Mỗi tab có cấu hình (cổng, số luồng, thư mục/tệp/nhóm), nút **Bắt đầu / Dừng
  server**, huy hiệu trạng thái (xám `Chưa chạy`, xanh lá `Đang nghe <IP Tailscale>:<cổng>`, đỏ khi
  lỗi), dòng IP Tailscale, thống kê số luồng đang xử lý, **bảng YÊU CẦU CHỜ SERVER DUYỆT** và nhật ký.
- **Cửa sổ Máy khách** (`ClientFrame`): 4 tab client (Bài 1–4); góc phải hiển thị tên máy, IP
  Tailscale và dòng nhắc “Mọi yêu cầu đều qua server và chờ server duyệt”. Mỗi tab có ô địa chỉ
  server (mặc định là IP Tailscale của chính máy này), cổng, vùng thao tác, huy hiệu trạng thái và nhật ký.
- Huy hiệu trạng thái client: xám **Sẵn sàng** → xanh dương **Chờ server duyệt** → xanh lá **Hoàn tất**
  hoặc đỏ **Bị từ chối** / **Thất bại**.
- Màu thẻ server: xám = chưa chạy, xanh lá = đang nghe, đỏ = lỗi cấu hình / không mở được cổng.
- Nhật ký nền tối, giờ `HH:mm:ss`, tự cuộn. Nút có bốn kiểu: chính (xanh), phụ (xám), nguy hiểm
  (đỏ nhạt), thành công (xanh lá — nút **Duyệt**). Thao tác mạng chạy nền bằng `SwingWorker`;
  callback từ luồng server được đưa về EDT bằng `SwingUtilities.invokeLater`.

### 3.2. Bảng yêu cầu chờ duyệt (trên từng tab server)

- Tiêu đề **YÊU CẦU CHỜ SERVER DUYỆT** kèm huy hiệu số yêu cầu (`0 yêu cầu` màu xám, `n yêu cầu` màu xanh).
- Mỗi yêu cầu là một thẻ gồm: tên thao tác (đậm), `Client: <tên máy> · <giờ>`, dòng chi tiết (nội dung
  chuỗi / phép tính / tên tệp và kích thước / nội dung thông điệp nhóm) và hai nút **Duyệt** / **Từ chối**.
- Bấm một nút thì hai nút của thẻ bị khóa; hàng đợi tự làm mới sau khi server xử lý quyết định.
- Danh sách rỗng hiển thị “Không có yêu cầu nào đang chờ duyệt.”.

### 3.3. Chi tiết từng tab

| Tab | Cửa sổ | Thành phần chính | Hành vi |
|---|---|---|---|
| Bài 1 | Server | Cổng 5001, số luồng, nút Bắt đầu/Dừng, huy hiệu, bảng duyệt, nhật ký | Khóa ô cổng và số luồng khi chạy |
| Bài 1 | Client | Địa chỉ server (Tailscale), cổng, ô chuỗi, nút Gửi, ô kết quả, huy hiệu, nhật ký | Enter trong ô chuỗi cũng gửi; kết quả hiện sau khi server duyệt |
| Bài 2 | Server | Cổng 5002, số luồng, nút Bắt đầu/Dừng, bảng duyệt, nhật ký | Yêu cầu hiển thị dạng `Phép tính: 12 + 8 = ?` |
| Bài 2 | Client | Địa chỉ, cổng, hai ô số, danh sách phép toán `+ - * /`, nút Gửi, ô kết quả, huy hiệu, nhật ký | Kết quả hiện `12 + 8 = 20` |
| Bài 3 | Server | Cổng 5003, số luồng, thư mục lưu tệp (`udp_ftp_files`), nút Bắt đầu/Dừng, Làm mới, bảng duyệt, danh sách tệp, nhật ký | Thư mục được tạo khi bắt đầu; danh sách tự cập nhật khi có tệp mới |
| Bài 3 | Client | Địa chỉ, cổng; mục Tải lên (đường dẫn, Chọn tệp, Tải lên, tiến độ); mục Tải xuống (danh sách tệp, Làm mới, Tải xuống, tiến độ); huy hiệu, nhật ký | Mỗi thao tác (xem danh sách, tải lên, tải xuống) chờ duyệt một lần |
| Bài 4 | Server | Cổng 5004, số luồng, địa chỉ nhóm logic (`230.0.0.1`), cổng nhóm logic (`4446`), nút Bắt đầu/Dừng, Làm mới, bảng duyệt, danh sách thành viên, nhật ký | Chỉ nhận đúng phòng đã cấu hình |
| Bài 4 | Client | Địa chỉ server, cổng server, địa chỉ nhóm, cổng nhóm, nút Tham gia/Rời nhóm, ghi chú, nhật ký; khung thông điệp nhận được, ô nội dung, nút Gửi | Khóa cấu hình khi đang trong nhóm; chỉ gửi được khi đã được duyệt tham gia |

---

## 4. Logic và giao thức

### 4.1. Ràng buộc Tailscale

- `TailscaleNet` tìm giao diện đang bật có tên chứa “tailscale” (ưu tiên) hoặc giao diện có IPv4
  trong dải `100.64.0.0/10`; trả về IP, tên giao diện.
- **Server** chỉ bind vào IP Tailscale của máy: `new DatagramSocket(new InetSocketAddress(ip, port))`.
  Nếu máy chưa bật Tailscale, server báo lỗi và không khởi động.
- **Client** chỉ chấp nhận địa chỉ server là IPv4 Tailscale (`100.64.0.0`–`100.127.255.255`).
  Địa chỉ khác (ví dụ `127.0.0.1`, `192.168.x.x`) bị từ chối với thông điệp nêu rõ “không phải IP Tailscale”.
- Tên client gửi kèm yêu cầu là tên máy (`COMPUTERNAME`/`HOSTNAME`), tối đa 40 ký tự.

### 4.2. Khung yêu cầu chờ duyệt (`ApprovalProtocol`)

| Gói | Byte | Nội dung |
|---|---|---|
| Yêu cầu | `1 + ...` | `0x41 ('A')` · `[tên client]` · `[mã yêu cầu]` · `payload` |
| Phản hồi | `2 + ...` | `0x52 ('R')` · `trạng thái` · `[mã yêu cầu]` · `payload` |

- Chuỗi dùng dạng `[int độ dài byte][byte UTF-8]`.
- Trạng thái: `0` = OK (payload là kết quả), `1` = ERROR (payload là thông điệp lỗi tiếng Việt),
  `2` = PENDING (server đã nhận, đang chờ người vận hành duyệt).
- Mã yêu cầu là UUID do client tạo cho mỗi lần thao tác; server nhận diện yêu cầu theo
  `(địa chỉ client, mã yêu cầu)`.
- Byte đầu `0x41` khác các loại gói FTP/nhóm trực tiếp (1..10 hoặc `0x47`) nên Bài 3 dùng chung
  một cổng UDP cho cả yêu cầu chờ duyệt và dữ liệu đã được cấp quyền.

### 4.3. Hàng đợi duyệt và vòng đời một yêu cầu (`ApprovalUdpServer`, `ApprovalQueue`, `ApprovalClient`)

```text
Client                             Server (luồng worker)                     Người vận hành
  │ gửi yêu cầu (0x41)               │
  ├────────────────────────────────▶│ giải mã khung
  │                                 │ đã có kết quả cuối? → gửi lại kết quả đó
  │                                 │ đang chờ duyệt?      → trả PENDING
  │                                 │ kiểm tra dữ liệu (describeJob)
  │                                 │   sai → trả ERROR ngay, KHÔNG vào hàng đợi
  │                                 │ đưa vào hàng đợi (tối đa 50)
  │◀────────────────────────────────┤ trả PENDING
  │ (chưa nhận PENDING trong 6 s → gửi lại mỗi 1,5 s)
  │                                 │
  │                                 │                    xem thẻ trong bảng chờ duyệt
  │                                 │◀─────────────────── bấm Duyệt / Từ chối
  │                                 │ (luồng nền) Duyệt  → executeApproved → OK + kết quả
  │                                 │              Từ chối → ERROR "… đã từ chối yêu cầu: <thao tác>."
  │◀────────────────────────────────┤ gửi phản hồi cuối
  │ nhận OK → hiển thị kết quả       │ lưu kết quả cuối vào bộ nhớ đệm 120 giây
  │ nhận ERROR → hiện lỗi / Bị từ chối│
```

- **Client** (`ApprovalClient`): gửi yêu cầu, chờ phản hồi đầu tối đa 6 giây (gửi lại mỗi 1,5 giây);
  sau khi nhận PENDING thì chờ tối đa 120 giây cho quyết định cuối. Chỉ nhận gói từ đúng IP và
  cổng server, đúng mã yêu cầu của mình.
- **Server** gửi lặp: yêu cầu gửi lại được nhận diện theo mã nên không tạo mục trùng trong hàng đợi;
  khi đã có kết quả cuối, server trả lại đúng phản hồi cũ (bộ nhớ đệm 120 giây) để client nhận được
  kể cả khi phản hồi trước bị mất.
- **Hàng đợi**: tối đa 50 yêu cầu; yêu cầu thứ 51 nhận lỗi “Hàng đợi duyệt của server đã đầy…”.
  Hàng đợi hiển thị theo thứ tự đến; quyết định xử lý trên luồng nền (`ForkJoinPool.commonPool`).
- **Dừng server**: mọi yêu cầu còn chờ bị Từ chối và client nhận được thông báo từ chối trước khi socket đóng.
- **Yêu cầu sai dữ liệu** bị trả lỗi ngay, không xuất hiện trong bảng duyệt.

### 4.4. Bài 1 — In hoa chuỗi

- Payload yêu cầu (trong khung chờ duyệt): chuỗi UTF-8 không rỗng, tối đa 4096 byte.
- Hàng đợi hiển thị: thao tác `In hoa chuỗi`, chi tiết `Chuỗi: "<rút gọn>"`.
- Sau khi duyệt: server in hoa bằng `Locale.forLanguageTag("vi")` (`đ → Đ`, `ườ → ƯỜ`…) và trả
  payload `[0][UTF-8 kết quả]`; phản hồi tối đa 16 KB.
- Từ chối: client nhận lỗi “Người vận hành server đã từ chối yêu cầu: In hoa chuỗi.” và huy hiệu **Bị từ chối**.
- Chuỗi rỗng bị loại ngay ở server (lỗi “Chuỗi không được để trống.”), không vào hàng đợi.

### 4.5. Bài 2 — Máy tính hai số nguyên

- Payload yêu cầu: chuỗi UTF-8 `a|op|b` (tối đa 256 byte), `op` ∈ `{+, -, *, /}`; `a`, `b` là số nguyên `int`.
- Hàng đợi hiển thị: thao tác `Tính toán`, chi tiết `Phép tính: 12 + 8 = ?`.
- Server tính bằng `long` để tránh tràn khi nhân/chia; phép chia lấy phần nguyên; chia cho 0 báo lỗi
  **Không thể chia cho 0.** sau khi duyệt (khi thực hiện).
- Dữ liệu sai định dạng / toán hạng ngoài miền `int` / phép toán lạ bị loại ngay, không vào hàng đợi.
- Client hiển thị `12 + 8 = 20`; từ chối hiển thị lỗi từ chối và huy hiệu **Bị từ chối**.

### 4.6. Bài 3 — FTP mô phỏng trên UDP có duyệt

**Duyệt theo thao tác, không duyệt từng khối:**

| Thao tác | Yêu cầu chờ duyệt (payload) | Sau khi duyệt |
|---|---|---|
| Xem danh sách | `LIST_REQ` (1) | Server trả `LIST_RESP` (2): danh sách tên + kích thước |
| Tải lên | `UPLOAD_START` (3): `transferId`, `fileName`, `fileSize` | Server tạo phiên tạm và trả `UPLOAD_RESP` (4); client gửi các khối `UPLOAD_CHUNK` (5) theo `transferId` |
| Tải xuống | `DOWNLOAD_OPEN` (7): `fileName` | Server cấp `token` duy nhất gắn với địa chỉ client, trả `DOWNLOAD_OPEN_RESP` (8); client gửi `DOWNLOAD_CHUNK_REQ` (9) kèm token |

**Các loại gói tin (số nguyên big-endian; chuỗi `[int độ dài byte][UTF-8]`):**

| Mã | Tên | Trường dữ liệu |
|---|---|---|
| 1 | `LIST_REQ` | (không) |
| 2 | `LIST_RESP` | `status`, `text` |
| 3 | `UPLOAD_START` | `transferId`, `fileName`, `fileSize` |
| 4 | `UPLOAD_RESP` | `transferId`, `status`, `nextOffset`, `message` |
| 5 | `UPLOAD_CHUNK` | `transferId`, `offset`, `length`, dữ liệu |
| 6 | `UPLOAD_ABORT` | `transferId` |
| 7 | `DOWNLOAD_OPEN` | `fileName` |
| 8 | `DOWNLOAD_OPEN_RESP` | `status`, `token`, `fileSize`, `message` |
| 9 | `DOWNLOAD_CHUNK_REQ` | `token`, `offset`, `maxLength` |
| 10 | `DOWNLOAD_CHUNK_RESP` | `status`, `offset`, `fileSize`, `length`, dữ liệu, `message` |

**Quy tắc bảo mật của mô hình duyệt:**

- Gói loại 1, 3, 7 gửi trực tiếp (không nằm trong khung `0x41`) bị server bỏ qua: muốn xem danh sách,
  tải lên hay tải xuống thì phải gửi yêu cầu chờ duyệt.
- `UPLOAD_CHUNK` / `UPLOAD_ABORT` chỉ được phục vụ khi khớp `(địa chỉ client, transferId)` của một
  phiên đã được duyệt; phiên lạ nhận `UPLOAD_RESP` trạng thái ERROR “Không tìm thấy phiên tải lên…”.
- `DOWNLOAD_CHUNK_REQ` chỉ được phục vụ khi `token` tồn tại và đúng địa chỉ client đã được duyệt;
  token lạ hoặc client khác nhận `DOWNLOAD_CHUNK_RESP` trạng thái ERROR.
- Tệp tải xuống không tồn tại bị báo lỗi ngay khi kiểm tra yêu cầu, không vào hàng đợi.

**Tải lên tin cậy (sau khi duyệt):**

1. Server tạo tệp tạm `.upload-<uuid>.part` và phiên trong `ConcurrentHashMap` khóa theo `(client, transferId)`.
2. Client đọc tệp thành từng khối tối đa 8192 byte, gửi `UPLOAD_CHUNK` với `offset` tăng dần và chờ ACK (`UPLOAD_RESP`).
3. Server ghi đúng `offset`, cập nhật `nextOffset`; khối gửi lặp (`offset < nextOffset`) được ACK lại,
   khối sai thứ tự hoặc vượt kích thước bị từ chối kèm `nextOffset` đang chờ.
4. Client hết thời gian chờ 2 giây thì gửi lại tối đa 4 lần cho mỗi gói; lỗi thì gửi `UPLOAD_ABORT`.
5. Khi nhận đủ, server đổi tệp tạm thành tệp đích (`Files.move`, ưu tiên `ATOMIC_MOVE`, `REPLACE_EXISTING`),
   đánh dấu hoàn tất và cập nhật danh sách tệp. Tệp rỗng (0 byte) được tạo ngay sau khi duyệt.
6. Phiên dở dang bị hủy sau 60 giây không hoạt động; phiên hoàn tất được giữ 120 giây; bộ dọn chạy mỗi 15 giây.

**Tải xuống theo khối (sau khi duyệt):**

1. Client nhận `token` và `fileSize` từ `DOWNLOAD_OPEN_RESP`, tạo tệp tạm trong `udp_ftp_downloads`.
2. Client gửi `DOWNLOAD_CHUNK_REQ(token, offset, 8192)`; server đọc tối đa 8192 byte tại `offset`,
   trả `DOWNLOAD_CHUNK_RESP` kèm `offset`, `fileSize`, dữ liệu.
3. Client kiểm tra đúng `offset`, đúng `fileSize` (tệp đổi giữa chừng thì báo lỗi), ghi vào tệp tạm,
   tăng `offset` đến khi đủ; hết hạn 2 giây thì gửi lại yêu cầu tối đa 4 lần.
4. Khi đủ, client đổi tên tệp tạm; nếu trùng tên thì tự đặt `ten (1).ext`, `ten (2).ext`…
5. Token hết hạn sau 60 giây không hoạt động; dừng server thì xóa mọi phiên tạm và token.

**Quy tắc tên tệp và thư mục:**

- Tên tệp tối đa 200 ký tự / 512 byte UTF-8; hỗ trợ tiếng Việt có dấu.
- Không rỗng, không bắt đầu/kết thúc bằng khoảng trắng hoặc dấu chấm, không bắt đầu bằng dấu chấm.
- Không chứa ký tự điều khiển và `< > : " / \ | ? *`; không trùng tên thiết bị đặc biệt của Windows
  (`CON`, `PRN`, `AUX`, `NUL`, `COM1`–`COM9`, `LPT1`–`LPT9`).
- Server chỉ đọc/ghi tệp thường nằm trực tiếp trong thư mục gốc; không theo liên kết tượng trưng,
  không nhận đường dẫn chứa thư mục.
- Tệp tạm của server bắt đầu bằng `.upload-`; tệp tạm tải xuống bắt đầu bằng `.part-`.

**Giới hạn Bài 3:**

| Hạng mục | Giá trị / điều kiện |
|---|---|
| Kích thước khối | Tối đa 8192 byte |
| Kích thước tệp | Tối đa 100 MB |
| Danh sách tệp | Tối đa 200 tệp, tối đa 16000 byte văn bản; phần dư bị cắt |
| Thời gian chờ mỗi lần gửi | 2000 ms (tối đa 4 lần thử cho mỗi gói dữ liệu) |
| Chờ server duyệt | Tối đa 120 giây; gửi lại yêu cầu mỗi 1,5 giây |
| Phiên tải lên / token tải xuống không hoạt động | Bị hủy sau 60 giây; bộ dọn chạy mỗi 15 giây |
| Phiên tải lên đã hoàn tất | Giữ 120 giây để trả ACK lặp |
| Thư mục server | Mặc định `udp_ftp_files` (tương đối theo thư mục làm việc), sửa được trước khi bắt đầu |
| Thư mục tải xuống | `udp_ftp_downloads` (tương đối theo thư mục làm việc của client) |
| Ghi đè khi tải lên | Cho phép; tệp hợp lệ mới thay thế tệp cùng tên trên server |
| Trùng tên khi tải xuống | Tự động thêm ` (1)`, ` (2)`, … trước phần mở rộng |
| Độ tin cậy | Có ACK, timeout, gửi lại theo từng khối; không checksum, không mã hóa, không xác thực |

### 4.7. Bài 4 — Nhóm multicast mô phỏng qua server

Tailscale không truyền gói tin IP multicast. Vì vậy Bài 4 **không dùng `MulticastSocket`**; địa chỉ
nhóm IPv4 multicast (`230.0.0.1`) và cổng nhóm (`4446`) chỉ là **định danh phòng logic**, phải trùng
cấu hình của server. Server chuyển thông điệp tới từng thành viên bằng UDP unicast.

**Gói tin nhóm (`GroupProtocol`):**

| Gói | Byte | Nội dung |
|---|---|---|
| Yêu cầu `JOIN` | `1` | `1` · `[địa chỉ nhóm]` · `int cổng nhóm` |
| Yêu cầu `SEND` | `2` | `2` · `[nội dung ≤ 4096 byte UTF-8]` |
| Yêu cầu `LEAVE` | `3` | `3` |
| Server đẩy `PUSH` | `0x47` | `0x47` · `[địa chỉ nhóm]` · `int cổng nhóm` · `[tên người gửi]` · `[địa chỉ người gửi]` · `int cổng người gửi` · `[nội dung]` |

Các yêu cầu `JOIN` / `SEND` / `LEAVE` nằm trong payload của khung chờ duyệt `0x41`.

**Luồng xử lý:**

- **Tham gia**: client gửi `JOIN`; server kiểm tra nhóm là IPv4 multicast hợp lệ và trùng phòng đã cấu
  hình (lệch phòng bị loại ngay, không vào hàng đợi); sau khi duyệt, client được ghi vào danh sách
  thành viên theo `(địa chỉ IP, cổng)`.
- **Gửi**: chỉ thành viên đã tham gia mới gửi được (người ngoài bị loại ngay ở server); sau khi duyệt,
  server tạo gói `PUSH` và gửi unicast tới **mọi thành viên, kể cả người gửi**, rồi trả số thành viên đã nhận.
  Nếu bị Từ chối, không thành viên nào nhận được thông điệp.
- **Rời nhóm**: sau khi duyệt, thành viên bị xóa khỏi danh sách và không nhận thông điệp nữa.
- **Thành viên** được xóa khi yêu cầu rời nhóm được duyệt hoặc khi server dừng; không có cơ chế tự
  phát hiện thành viên mất kết nối (không có heartbeat).
- `GroupClient` giữ một socket UDP cố định; luồng nhận phân biệt phản hồi duyệt `0x52` và thông điệp
  nhóm `0x47` do server đẩy về. Nếu gửi lại yêu cầu (chưa nhận PENDING trong 6 giây, gửi lại mỗi 1,5 giây),
  server vẫn nhận diện theo mã yêu cầu nên không tạo yêu cầu trùng.

**Ràng buộc Bài 4:**

- Địa chỉ nhóm IPv4 multicast `224.0.0.0`–`239.255.255.255`; cổng nhóm 1–65535; mọi client phải dùng
  cùng nhóm và cổng nhóm với server thì yêu cầu tham gia mới được xét duyệt.
- Thông điệp không rỗng, tối đa 4096 byte UTF-8.
- Không có bảo đảm thứ tự, không chống mất gói ở tầng ứng dụng nhóm; unicast do server gửi đi không
  được xác nhận lại từng thành viên.

---

## 5. Workflow (luồng sử dụng)

### 5.1. Chuẩn bị Tailscale

1. Cài Tailscale và đăng nhập **cùng một tailnet** trên mọi máy; kiểm tra bằng `tailscale status`.
2. Trên máy chạy server, xem IP Tailscale (dạng `100.x.y.z`) ở góc phải cửa sổ Server.
3. Nếu hệ điều hành hỏi quyền tường lửa khi Java mở cổng UDP, hãy cho phép với mạng riêng/tailnet.
4. Mở đúng cổng UDP cần dùng (mặc định 5001–5004) nếu tường lửa chặn lưu lượng đến.

### 5.2. Chạy ứng dụng

- Máy chủ: chạy `UDP_Server.jar` (hoặc `ServerMain`), bấm **Bắt đầu server** ở từng bài cần dùng.
- Máy khách: chạy `UDP_Client.jar` (hoặc `ClientMain`), nhập **IP Tailscale của máy chủ** vào ô địa chỉ server.
- Trên cùng một máy vẫn thử được cả hai vai trò: mở hai cửa sổ Server và Client, client nhập IP Tailscale của chính máy đó.

### 5.3. Bài 1 và Bài 2

```text
1. Cửa sổ Server: mở tab Bài 1 (hoặc Bài 2) → bấm “Bắt đầu server”.
   Huy hiệu chuyển xanh “Đang nghe 100.x.y.z:5001”.
2. Cửa sổ Client: mở tab tương ứng, nhập IP Tailscale của server và đúng cổng → nhập dữ liệu → bấm gửi.
3. Client chuyển huy hiệu xanh dương “Chờ server duyệt”; ô kết quả ghi “Đang chờ người vận hành server bấm Duyệt…”.
4. Cửa sổ Server xuất hiện thẻ yêu cầu trong bảng “YÊU CẦU CHỜ SERVER DUYỆT”.
5. Người vận hành bấm “Duyệt”: client nhận kết quả, huy hiệu xanh lá “Hoàn tất”.
   Bấm “Từ chối”: client nhận lỗi từ chối, huy hiệu đỏ “Bị từ chối”; không có kết quả nào được tính.
6. Làm lại với nhiều cửa sổ Client cùng lúc để thấy nhiều yêu cầu chờ duyệt độc lập.
7. Bấm “Dừng server” khi xong: yêu cầu còn chờ bị từ chối và client nhận được thông báo.
```

### 5.4. Bài 3

```text
1. Cửa sổ Server: tab Bài 3 → kiểm tra thư mục lưu tệp → “Bắt đầu server”.
2. Cửa sổ Client: nhập IP Tailscale của server, cổng 5003.
3. “Làm mới” → yêu cầu “Xem danh sách tệp” hiện ở Server → Duyệt → Client nhận danh sách tệp.
4. Tải lên: chọn tệp → “Tải lên” → Server hiện yêu cầu “Tải lên tệp "<tên>”" kèm kích thước và mã phiên.
   Duyệt → Client gửi các khối 8 KB theo mã phiên (không cần duyệt lại từng khối) → tiến độ 100%.
   Từ chối → không có tệp nào được tạo, không còn tệp tạm.
5. Tải xuống: chọn tệp trong danh sách → “Tải xuống” → Server hiện yêu cầu “Tải xuống tệp "<tên>”".
   Duyệt → Server cấp token gắn với client → Client nhận các khối theo token → lưu vào udp_ftp_downloads.
6. Nếu tệp không còn trên server, yêu cầu tải xuống bị báo lỗi ngay và không vào hàng đợi.
```

### 5.5. Bài 4

```text
1. Cửa sổ Server: tab Bài 4 → giữ nhóm logic 230.0.0.1:4446 (hoặc đổi cả hai phía) → “Bắt đầu server”.
2. Mỗi Cửa sổ Client: nhập IP Tailscale của server, cổng server 5004, nhóm 230.0.0.1, cổng nhóm 4446
   → bấm “Tham gia nhóm” → chờ duyệt → Server duyệt → Client báo “Đang trong nhóm”.
3. Client A gửi thông điệp → Server hiện yêu cầu “Gửi thông điệp nhóm” kèm nội dung → Duyệt
   → server đẩy unicast tới mọi thành viên (kể cả A) → mọi Client hiện “Từ <tên> (<IP>:<cổng>) → nội dung”.
   Từ chối → không thành viên nào nhận được thông điệp.
4. Một Client bấm “Rời nhóm” → Server duyệt → Client đó không còn nhận thông điệp nhóm.
```

---

## 6. Ràng buộc và điều kiện tổng hợp

| Hạng mục | Điều kiện |
|---|---|
| Mạng | Mọi máy bật Tailscale, cùng tailnet; server chỉ bind IP Tailscale; client chỉ nhận IP Tailscale |
| Cổng | Số nguyên 1–65535; server báo lỗi nếu cổng đang được dùng hoặc IP Tailscale chưa có |
| Số luồng server | 1–32; mặc định 4 |
| Thứ tự khởi động | Phải bấm bắt đầu server trước; client báo lỗi “Không nhận được phản hồi từ server…” nếu không có server |
| Địa chỉ server ở client | Chỉ chấp nhận IPv4 trong `100.64.0.0/10`; địa chỉ khác bị từ chối trước khi gửi |
| Yêu cầu chờ duyệt | Tối đa 50 yêu cầu trong hàng đợi; yêu cầu thứ 51 bị từ chối ngay |
| Thời gian chờ duyệt | PENDING đầu tiên tối đa 6 giây (gửi lại mỗi 1,5 giây); chờ quyết định tối đa 120 giây |
| Nhận diện yêu cầu | Theo `(địa chỉ client, mã yêu cầu)`; kết quả cuối được nhớ 120 giây; yêu cầu gửi lặp không tạo mục trùng |
| Bài 1 | Chuỗi không rỗng, ≤ 4096 byte UTF-8; phản hồi ≤ 16 KB; in hoa theo locale tiếng Việt |
| Bài 2 | a, b là số nguyên `int`; phép toán `+ - * /`; không chia 0; kết quả kiểu `long`; chia lấy phần nguyên |
| Bài 3 — duyệt | Duyệt một lần cho mỗi thao tác xem danh sách / mở tải lên / mở tải xuống; khối dữ liệu không duyệt lại |
| Bài 3 — tệp | Tệp thường, ≤ 100 MB; tên hợp lệ theo mục 4.6; khối ≤ 8192 byte; không truyền thư mục |
| Bài 3 — quyền | Phiên tải lên khớp `(client, transferId)`; token tải xuống khớp đúng client; hết hạn sau 60 giây không hoạt động |
| Bài 4 — nhóm | IPv4 multicast `224.0.0.0`–`239.255.255.255`; phải trùng địa chỉ và cổng nhóm của server |
| Bài 4 — thông điệp | Không rỗng, ≤ 4096 byte UTF-8; chỉ thành viên đã được duyệt tham gia mới gửi được |
| Giao diện | Thao tác mạng chạy nền; đóng cửa sổ Server sẽ dừng server, từ chối yêu cầu còn chờ và dọn tệp tạm |

---

## 7. Xây dựng và chạy

### Yêu cầu

- JDK 21 trở lên (`javac.source=21`, `javac.target=21`), Tailscale đang bật khi chạy.
- Không cần thư viện ngoài; chỉ dùng JDK và Swing.

### Cách 1: NetBeans

1. Mở thư mục dự án `UDP Socket`.
2. Chọn Run (F6) để mở cửa sổ chọn vai trò; lớp chính là `udp.socket.UDPSocket`.
3. Có thể chạy riêng `udp.socket.ServerMain` hoặc `udp.socket.ClientMain` (Set Configuration → Customize → Main Class).

### Cách 2: Dòng lệnh (Git Bash trên Windows)

```bash
mkdir -p build/classes dist
find src -name "*.java" -print0 | xargs -0 javac -encoding UTF-8 --release 21 -d build/classes
jar --create --file dist/UDP_Server.jar --main-class udp.socket.ServerMain -C build/classes .
jar --create --file dist/UDP_Client.jar --main-class udp.socket.ClientMain -C build/classes .
jar --create --file dist/UDP_Socket.jar --main-class udp.socket.UDPSocket -C build/classes .

java -jar dist/UDP_Server.jar   # trên máy chủ
java -jar dist/UDP_Client.jar   # trên máy khách (máy chủ cũng có thể là máy khách)
java -jar dist/UDP_Socket.jar   # cửa sổ chọn vai trò
```

### Cách 3: PowerShell trên Windows

```powershell
New-Item -ItemType Directory -Force build\classes, dist | Out-Null
javac -encoding UTF-8 --release 21 -d build\classes (Get-ChildItem -Recurse src -Filter *.java | ForEach-Object FullName)
jar --create --file dist\UDP_Server.jar --main-class udp.socket.ServerMain -C build\classes .
jar --create --file dist\UDP_Client.jar --main-class udp.socket.ClientMain -C build\classes .
jar --create --file dist\UDP_Socket.jar --main-class udp.socket.UDPSocket -C build\classes .
java -jar dist\UDP_Server.jar
```

### Lưu ý về thư mục làm việc

- `udp_ftp_files` và `udp_ftp_downloads` được tạo tương đối theo thư mục làm việc của tiến trình.
- Khi chạy từ NetBeans, thư mục làm việc thường là thư mục gốc dự án.
- Khi chạy JAR từ thư mục khác, hãy đổi thư mục làm việc hoặc sửa ô **Thư mục lưu tệp** của server.
- Có thể nhập đường dẫn tuyệt đối cho thư mục server, ví dụ `D:\UDP Socket\udp_ftp_files`.

---

## 8. Danh sách kiểm thử thủ công

| Bài | Thao tác | Kết quả mong đợi |
|---|---|---|
| Chung | Client nhập `127.0.0.1` | Báo địa chỉ không phải IP Tailscale; không gửi yêu cầu |
| Chung | Bật server khi chưa bật Tailscale | Server không khởi động, huy hiệu đỏ “Thiếu Tailscale”, nhật ký hướng dẫn bật Tailscale |
| Chung | Tắt server rồi client gửi | Sau ~6 giây báo “Không nhận được phản hồi từ server …” |
| Chung | Gửi yêu cầu, không bấm gì ở server | Client đứng ở “Chờ server duyệt”; server hiện thẻ yêu cầu |
| 1 | Server duyệt `xin chào đường phố` | Client nhận `XIN CHÀO ĐƯỜNG PHỐ`, huy hiệu “Hoàn tất” |
| 1 | Server từ chối | Client báo lỗi từ chối, huy hiệu “Bị từ chối”; server ghi “ĐÃ TỪ CHỐI” |
| 1 | Hai cửa sổ client gửi đồng thời | Server có 2 thẻ; duyệt/từ chối riêng từng thẻ, kết quả độc lập |
| 1 | Dừng server khi còn thẻ chờ | Client nhận thông báo từ chối |
| 2 | Duyệt `12 + 8` | Client hiển thị `12 + 8 = 20` |
| 2 | Duyệt `5 / 0` | Client nhận lỗi “Không thể chia cho 0.” |
| 2 | Từ chối `6 * 7` | Client báo từ chối |
| 3 | Client bấm Làm mới → Server từ chối | Client báo lỗi từ chối, danh sách không đổi |
| 3 | Duyệt tải lên tệp văn bản có dấu, tệp nhị phân, tệp rỗng | Tiến độ 100%, tệp xuất hiện trong thư mục server và danh sách; chỉ 1 yêu cầu duyệt cho cả tệp |
| 3 | Từ chối tải lên | Không có tệp mới, không còn tệp `.upload-*.part` |
| 3 | Duyệt tải xuống | Tệp lưu trong `udp_ftp_downloads`, nội dung và kích thước khớp |
| 3 | Tải xuống lại cùng tệp | Tên mới có ` (1)` trước phần mở rộng |
| 3 | Tải xuống tệp không tồn tại | Báo “Không tìm thấy tệp … trên server.” ngay, không có thẻ chờ duyệt |
| 4 | Client nhập nhóm `192.168.1.10` | Báo không phải địa chỉ multicast |
| 4 | Client nhập nhóm `239.9.9.9` khi server cấu hình `230.0.0.1` | Báo nhóm không khớp phòng của server, không vào hàng đợi |
| 4 | Server duyệt tham gia cho hai client | Danh sách thành viên server có 2 dòng |
| 4 | Client A gửi, server duyệt | Cả A và B đều thấy thông điệp kèm tên, IP, cổng người gửi |
| 4 | Client A gửi, server từ chối | Không client nào nhận được thông điệp; A thấy huy hiệu “Bị từ chối” |
| 4 | Client A rời nhóm được duyệt, B gửi tiếp | A không nhận được nữa; B thấy thông báo “Đã gửi tới 1 thành viên” |

---

## 9. Ghi chú và hạn chế

- Đây là mã nguồn phục vụ học tập và minh họa giao thức; không dùng trong môi trường thật khi chưa
  bổ sung xác thực, mã hóa, kiểm tra toàn vẹn và kiểm soát tắc nghẽn.
- Cơ chế “duyệt” nằm ở tầng ứng dụng: server chỉ thực hiện yêu cầu sau khi người vận hành bấm Duyệt.
  Không có đăng nhập hay phân quyền cho người vận hành; bất kỳ ai ngồi tại cửa sổ Server đều duyệt được.
- Bài 3 không phải FTP chuẩn RFC 959; tên “FTP mô phỏng” chỉ nhằm minh họa danh sách, tải lên, tải xuống trên nền UDP.
- Bài 4 không dùng IP multicast thật: Tailscale không truyền multicast nên server chuyển tiếp bằng UDP unicast
  tới từng thành viên theo danh sách đã duyệt. Không có heartbeat nên thành viên mất kết nối đột ngột
  vẫn nằm trong danh sách cho đến khi rời nhóm được duyệt hoặc server dừng.
- Bài 1 và Bài 2 có gửi lại yêu cầu khi quá hạn; nhờ mã yêu cầu và bộ nhớ đệm kết quả, gửi lại không
  tạo yêu cầu trùng và không thực hiện hai lần.
- Giao diện dùng Nimbus Look and Feel của JDK; font hiển thị tốt nhất trên Windows với Segoe UI và Consolas.
