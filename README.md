# MaiQuocLoi — Java RMI

## Bài 1 — Cộng hai phân số

Mở project trong NetBeans. Bài 1 không cần MySQL.

1. Dừng bản cũ. Trong **Source Packages → maiquocloi**, chạy `Bai1Server.java` bằng **Shift+F6**. Nhập **IP hoặc tên miền Server** và cổng (mặc định 11991), rồi bấm **Khởi động**. Bấm **Dừng Server** để đổi địa chỉ.
2. Trên máy khác, chạy `maiquocloi.ui.Bai1Client` bằng **Shift+F6** và nhập cùng địa chỉ Server và cổng. Nút **Mở Client** trên Server mở Client tại máy đó và điền sẵn hai ô.
3. Nhập hai phân số rồi nhấn **Cộng hai phân số**. Ví dụ `1/2 + 1/3 = 5/6`.

Khi chạy cùng máy, dùng `localhost`. Trong cùng mạng LAN, dùng IP LAN của máy Server. Nếu khác mạng, kết nối hai máy vào cùng mạng VPN riêng rồi nhập IP VPN của máy Server trên cả hai máy. Cho phép TCP 11991 (hoặc cổng đã chọn) từ máy Client qua VPN nếu tường lửa đang chặn. Registry và dịch vụ dùng chung cổng này.

Địa chỉ nhập là địa chỉ RMI gửi cho Client để gọi dịch vụ. Ô này không tự tạo đường kết nối giữa hai mạng và không giới hạn giao diện mạng lắng nghe. Bài tập chưa có xác thực hay mã hóa riêng, tránh mở trực tiếp cổng RMI ra Internet.

Client tạo hai đối tượng `PhanSo` và gọi `ThuVien.cong` qua RMI. Mỗi lần bấm cộng gửi mã cửa sổ Client và bốn giá trị gốc. Server ghi thời gian, IP kết nối, mã Client, hai tử số, hai mẫu số và kết quả tối giản hoặc lỗi. Chọn dòng để xem chi tiết. Lịch sử chỉ giữ trong bộ nhớ đến khi đóng cửa sổ Server.

## Bài 2 — ATM Server (F6)

Project Java Application dùng **Java Swing + Java RMI + Ant**, lưu dữ liệu bằng MySQL/MariaDB của XAMPP qua JDBC. Đã kèm MySQL Connector/J 9.2.0 trong `lib`.
Mã nguồn dùng UTF-8; nên sử dụng NetBeans với JDK 17 hoặc 21 (mã nguồn tương thích cú pháp Java 8).

## 1. Mở project trong NetBeans

1. Mở XAMPP Control Panel và bật **MySQL** nếu chưa chạy. Chỉ cần bật Apache khi dùng phpMyAdmin.
2. Trong NetBeans chọn **File → Open Project...**.
3. Chọn nguyên thư mục **MaiQuocLoi** chứa `build.xml`, `nbproject`, `src`.
4. Chọn **Open Project**.
5. Bấm **Run Project (F6)** để mở cửa sổ ATM Server. Main class: `maiquocloi.Main`.
6. Lần đầu, đặt và xác nhận mật khẩu 8–128 ký tự cho tài khoản `admin`. Sau đó đăng nhập bằng `admin` và mật khẩu vừa tạo. Không có mật khẩu quản trị mặc định. Bước này thực hiện trên máy Server.
7. Sau khi đăng nhập, Server mặc định tự khởi động tại cổng RMI **1099**. Bấm **Mở ATM Client** để đăng ký hoặc đăng nhập.

### Duyệt và quản lý tài khoản

- Khi nâng cấp, dừng tất cả Server cũ trước khi chạy phiên bản mới. Tài khoản cũ giữ nguyên số dư, lịch sử và được duyệt sẵn.
- Đăng ký từ Client sẽ vào nhóm **Chờ duyệt** ở đầu danh sách. Chọn dòng cần xử lý, kiểm tra CMND/CCCD rồi bấm **Duyệt** và xác nhận. Tài khoản tạo trực tiếp bởi admin được duyệt ngay.
- **Khóa giao dịch** chặn gửi và rút, vẫn cho đăng nhập và xem lịch sử. Chọn **Mở giao dịch** để cho phép lại.
- **Khóa tài khoản** chặn đăng nhập và các yêu cầu từ phiên đang mở. Chọn **Mở tài khoản** để khôi phục truy cập. Khóa giao dịch được quản lý riêng.
- Client bấm **Làm mới** để cập nhật trạng thái. Server kiểm tra quyền ở mỗi yêu cầu. Đóng cửa sổ Server để kết thúc phiên quản trị và dừng RMI.

### Đăng ký trên ATM Client

1. Nhập tên đăng nhập, CMND 9 số hoặc CCCD 12 số, mật khẩu từ 4 đến 128 ký tự và nhập lại mật khẩu. Nhập mã PIN đúng 6 chữ số vào cả hai ô PIN. Có thể bắt đầu bằng số 0.
   Tên đăng nhập dài 6–100 ký tự ASCII hiển thị được, không dấu, không khoảng trắng và không trùng tên đã dùng (kể cả khác chữ hoa, chữ thường). Ví dụ `mailoi01`. Tài khoản cũ vẫn đăng nhập được như trước.
2. Bấm **Đăng ký**. Server tạo tài khoản với số dư 0 đồng và lãi suất 0%. Chỉ quản trị viên tạo tài khoản tại Server mới có thể đặt số dư ban đầu và lãi suất.
3. Sau khi đăng ký, Client chuyển sang đăng nhập và điền sẵn CMND/CCCD. Sau khi admin duyệt, nhập lại mật khẩu rồi bấm **Đăng nhập** để giao dịch.
4. Nếu đã có tài khoản, chọn **Đã có tài khoản? Đăng nhập** ngay khi mở Client.

Khi nâng cấp bản cũ, hãy khởi động lại cả Server và Client bằng cùng phiên bản vì giao diện RMI đã thay đổi.

Nếu NetBeans hỏi chọn Main Class, chọn `maiquocloi.Main`.
Nếu báo thiếu Java Platform, cài JDK (không chỉ JRE) và chọn JDK đã cài trong Tools → Java Platforms / Project Properties → Libraries.
Không cần chạy rmiregistry riêng vì chương trình tự tạo Registry.

### Cấu hình MySQL trên máy Server

Server tự tạo CSDL `atm_maiquocloi` và ba bảng `administrators`, `accounts`, `transactions` khi khởi động. Không cần import SQL thủ công. Có thể xem cấu trúc tại [schema.sql](src/maiquocloi/server/schema.sql). Dữ liệu từ file `accounts.dat` cũ không được tự động nhập.

Mặc định kết nối `127.0.0.1:3307` bằng `root` với mật khẩu trống theo XAMPP trên máy này. Nếu dùng máy khác, xem cổng trong MySQL → Config → my.ini và đặt các biến môi trường tương ứng trước khi mở NetBeans hoặc chạy Server. Có thể đổi `ATM_DB_HOST`, `ATM_DB_PORT`, `ATM_DB_USER`, `ATM_DB_PASSWORD`. Ví dụ trong PowerShell nếu MySQL chạy ở cổng 3306

```powershell
$env:ATM_DB_PORT = "3306"
java -jar dist/MaiQuocLoi.jar
```

Giữ thư mục `dist/lib` cạnh file JAR. Máy Client chỉ kết nối RMI. Để xem dữ liệu, mở phpMyAdmin trỏ đúng cổng MySQL và chọn `atm_maiquocloi`.

## 2. Kiểm tra nhanh

Để thử bằng tài khoản mẫu, bấm **Tạo tài khoản mẫu** trên Server và chọn **Đã có tài khoản? Đăng nhập** trên Client.

| Thông tin | Giá trị |
|---|---|
| Tên đăng nhập | nguyenvana |
| CMND | 123456789 |
| Mật khẩu | 123456 |
| PIN mẫu | 654321 |
| Số dư ban đầu | 2.500.000 VND |
| Lãi suất năm | 4,5% |

- ATM Client: IP `127.0.0.1`, cổng `1099`.
- Đăng nhập bằng tên đăng nhập **nguyenvana** hoặc CMND **123456789** cùng mật khẩu.
- Gửi `500000` VND → số dư 3.000.000 VND (nếu chưa giao dịch trước đó).
- Rút `200000` VND và nhập PIN `654321` → số dư 2.800.000 VND.
- Lịch sử hiển thị ngày, kiểu (gửi/rút), số tiền và số dư sau giao dịch.
- Server tự cập nhật dữ liệu tài khoản/giao dịch mỗi 1,5 giây.
- Thử rút nhiều hơn số dư, nhập sai mật khẩu, nhập số tiền âm, nhập CMND đã tồn tại để thấy lỗi được kiểm tra ở Server.

### Mã PIN và hạn mức

- Khi khởi động, Server tự bổ sung cột `pin_salt` và `pin_hash` vào bảng `accounts` cũ. PIN được băm bằng PBKDF2 với salt riêng.
- Tài khoản cũ chưa có PIN cần đăng nhập, chọn **Tạo PIN**, nhập hai lần rồi xác nhận. Thao tác này chỉ dùng một lần và chưa trừ tiền.
- Mỗi lần rút, nhập số tiền nguyên từ 1 đến 10.000.000 đồng, chọn **Rút tiền**, nhập PIN và bấm **OK**. Sai PIN hoặc vượt hạn mức thì số dư và lịch sử giữ nguyên. Gửi tiền không yêu cầu PIN.
- Dừng các bản Server cũ trước khi chạy bản mới và cập nhật Client trên các máy cùng nhóm.

Có thể tạo người sử dụng mới bằng biểu mẫu của Server. CMND 9 số hoặc CCCD 12 số; mật khẩu tối thiểu 4 ký tự. Số tiền VND là số nguyên, không nhập dấu phân cách hàng nghìn. Ví dụ: 1500000.

## 3. Chạy ATM Client độc lập

Trong NetBeans, mở `Source Packages → maiquocloi → AtmClientMain.java`, nhấn chuột phải **Run File** (Shift+F6).

Một cách khác: chạy target `run-client` trong build.xml (Ant), hoặc dùng file JAR đã biên dịch trong dist:

```bash
java -jar dist/MaiQuocLoi.jar
java -cp dist/MaiQuocLoi.jar maiquocloi.AtmClientMain
```

Lệnh đầu mở Server, lệnh sau chạy ATM Client ở tiến trình riêng.

### Chạy trên hai máy cùng mạng LAN

1. Xác định địa chỉ IPv4 của máy Server, ví dụ bằng `ipconfig` trên Windows.
2. Ở Server, dừng dịch vụ nếu đã chạy, nhập IP của máy Server vào ô IP Server và khởi động lại (hoặc khởi động lại chương trình để chắc chắn RMI dùng IP mới).
3. Server dùng cổng 1099 cho Registry và cổng 1100 cho đối tượng remote; nếu thay cổng Registry là N, đối tượng remote dùng N+1. Cho phép hai cổng này trên tường lửa của máy Server trong mạng LAN tin cậy.
4. Máy Client chạy AtmClientMain, nhập IP máy Server và cổng Registry, rồi đăng nhập.
5. Có thể mở nhiều ATM Client trên cùng máy hoặc nhiều máy.

## 4. Các chức năng theo đề bài

- Thêm tài khoản người dùng vào danh sách quản lý.
- Tìm/xác thực tài khoản bằng tên đăng nhập + mật khẩu hoặc CMND/CCCD + mật khẩu.
- Gửi/rút tiền theo tài khoản đã xác thực.
- Lưu tên đăng nhập, CMND/CCCD, mật khẩu dạng băm có salt, số dư, lãi suất và lịch sử.
- Lưu ngày giao dịch, số tiền và loại giao dịch.
- Đồng bộ giao dịch khi nhiều ATM làm việc đồng thời, kiểm tra rút tiền không vượt số dư.
- Khóa bản ghi khi gửi/rút và lưu số dư cùng lịch sử trong một giao dịch InnoDB.

**Lãi suất:** lưu và hiển thị phần trăm theo năm; đề bài không yêu cầu tính/cộng lãi tự động.
**Xác thực:** yêu cầu mật khẩu kể cả khi dùng CMND để tránh rút tiền chỉ với số giấy tờ.

## 5. Cấu trúc chương trình

```text
src/maiquocloi/
  Main.java                    Điểm chạy Server
  AtmClientMain.java           Điểm chạy Client độc lập
  model/
    UserInfo.java              Thông tin tài khoản gửi qua RMI
    Transaction.java           Thông tin giao dịch
  rmi/
    AtmService.java            Remote interface
    AtmException.java          Lỗi nghiệp vụ từ Server
  server/
    AdminAccess.java           Đăng nhập quản trị, duyệt và quản lý khóa
    Account.java               Dữ liệu tài khoản nội bộ
    AtmServiceImpl.java        Xử lý nghiệp vụ và truy vấn SQL
    Database.java              Kết nối JDBC và quản lý giao dịch
    schema.sql                 Cấu trúc bảng MySQL
    ServerRuntime.java         Tạo Registry, export và bind remote object
  ui/
    Launcher.java              Khởi tạo Java Swing
    ServerFrame.java           Giao diện quản lý Server
    ClientFrame.java           Giao diện ATM
    Ui.java                    Các thành phần giao diện dùng chung
test/maiquocloi/
  RmiIntegrationTest.java       Kiểm thử gọi RMI, giao dịch, lưu dữ liệu
```

ATM Client tra cứu `ATMService` trong Registry bằng `LocateRegistry.getRegistry(...).lookup(...)`, gọi các phương thức trên stub. Server xử lý nghiệp vụ, lưu và trả `UserInfo` đã cập nhật.
Chỉ Server có phương thức nội bộ `listUsers()` để hiển thị toàn bộ tài khoản.

## 6. Build và kiểm thử

Có thể dùng **Clean and Build** hoặc dòng lệnh Ant:

```bash
ant clean jar
ant test
```

Bật MySQL trước khi chạy `ant test`. Kiểm thử dùng CSDL tạm `atm_test_...` và tự xóa sau khi chạy. Tài khoản MySQL cần quyền tạo và xóa CSDL kiểm thử.

Đây là project học tập, không phải ATM ngân hàng thực tế. RMI chưa cấu hình TLS, phân quyền quản trị từ xa hoặc bảo vệ chống tấn công; hãy dùng dữ liệu mẫu trong môi trường tin cậy.
