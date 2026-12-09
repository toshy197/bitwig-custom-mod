# Kiến trúc Multi-Mod Loader (Không dùng Patchbay)

## 1. Tại sao không dùng `-javaagent` mà dùng `java.system.class.loader`?

JRE đi kèm Bitwig Studio (`F:\DAW2\jre`, OpenJDK Zulu 25.0.3) được build rút gọn bằng `jlink` và **không có module `java.instrument`**, nên cờ `-javaagent:...` bị JVM từ chối ngay lúc khởi động.

Giải pháp thay thế thuần Java (không cần viết DLL native JVMTI như Patchbay):
1. Đưa `modloader.jar` (chứa `ModClassLoader` + `ModTransformer` + `Log` + thư viện ASM 9.8) vào bootstrap classpath bằng `-Xbootclasspath/a:...`.
2. Đặt `-Djava.system.class.loader=modloader.ModClassLoader` thông qua biến môi trường `JAVA_TOOL_OPTIONS` (chỉ áp dụng riêng cho tiến trình Bitwig do `ModLauncher` khởi chạy).
3. `ModClassLoader` nạp class theo kiểu **child-first** cho các class ứng dụng (`bitwig.jar`, `libs.jar`), rồi chạy chuỗi `ModTransformer.transform(className, bytes)` của tất cả các mod đang bật trước khi gọi `defineClass(...)`.

---

## 2. Các thành phần của Loader (`loader\src\modloader\`)

- **`ModClassLoader.java`**
  - Đọc thư mục mod từ `-Dmodloader.dir=...` và file cấu hình bật/tắt từ `-Dmodloader.config=...` (`mods.properties`).
  - Quét mọi `*.jar`, đọc `META-INF/mod.properties`:
    ```properties
    id=ten-mod
    name=Tên hiển thị trên Launcher
    description=Mô tả ngắn
    transformer=package.TenTransformerClass
    ```
  - Khởi tạo các `ModTransformer` của các mod đang bật và chạy nối tiếp nhau trên mỗi class ứng dụng nạp từ classpath.
  - Phục vụ class của chính các mod qua `defineFromMods(...)`.

- **`ModTransformer.java`**
  - Interface 1 hàm duy nhất: `byte[] transform(String className, byte[] bytes)`. Trả về `null` nếu không sửa class đó.

- **`ModLauncher.java`**
  - Giao diện Swing tối màu mở bởi `launch-bitwig.cmd` (chạy bằng `F:\DAW2\jre\bin\javaw.exe`).
  - Liệt kê toàn bộ `mods\*.jar`, lưu cấu hình tick/untick vào `%LOCALAPPDATA%\BitwigMods\mods.properties`, copy `modloader.jar` và các mod đã chọn sang `%LOCALAPPDATA%\BitwigMods\`, rồi khởi chạy `Bitwig Studio.exe` kèm `JAVA_TOOL_OPTIONS`.
  - Có nút **Launch Vanilla** để mở Bitwig gốc không gắn `JAVA_TOOL_OPTIONS`.

- **`Log.java`**
  - Ghi log ra `%LOCALAPPDATA%\BitwigMods\modloader.log`.
  - **Lưu ý quan trọng:** Tuyệt đối **không dùng `java.time.LocalTime.now()`** trong `Log` vì `ZoneRulesProvider` gọi `ClassLoader.getSystemClassLoader()` khi `ModClassLoader` đang trong quá trình khởi tạo → sẽ gây `IllegalStateException` lúc boot JVM. Dùng `System.currentTimeMillis()` là an toàn 100%.

---

## 3. Các quy tắc & bẫy bytecode cần nhớ khi viết mod

1. **Bẫy ProGuard `chop_frame` / dead locals (`VerifyError`):**
   - Bitwig được obfuscate bằng ProGuard/tương đương, nên cuối hàm (ngay trước `RETURN`) hoặc giữa vòng lặp, một số local slot (kể cả `this` / `locals[0]`) có thể bị đánh dấu là `Top` (dead) trong `StackMapTable`.
   - **Cách tránh an toàn nhất:**
     - Hook ở **đầu hàm (`visitCode()`)** hoặc ngay trước/sau 1 lời gọi method bằng thao tác trên stack (`DUP`, `DUP2`, `SWAP`) thay vì `ALOAD` ở cuối hàm.
     - Dùng `new ClassWriter(cr, ClassWriter.COMPUTE_MAXS)` (không bật `COMPUTE_FRAMES` với stub `getCommonSuperClass` trừ khi thật sự cần).
     - Nếu có thêm nhánh nhảy (`IFEQ` + `RETURN`) ở `visitCode()`, chỉ cần gọi `mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null)` ngay sau label tiếp tục.

2. **Không đụng Swing/AWT bên trong JVM của Bitwig:**
   - `BitwigStudioApp.exe` truyền `-Djava.awt.headless=true` và dùng hệ thống cửa sổ Skia/Win32 riêng. Mọi UI trong mod nên dùng **widget gốc của Bitwig** (`dKd`, `dVD`, `dmM`, `dzk`, `dMN`, `ebP`, `rxJ`) thay vì mở `JFrame`.

3. **Biên dịch JDK 17 cho Bitwig Java 25:**
   - `bitwig.jar` là class version `69.0` (Java 25), còn `javac` trên máy là JDK 17 (`61.0`), nên các mod dùng **cached `java.lang.reflect.Method` / `Field`** (tra 1 lần trong `init(ClassLoader)`, gọi ở tốc độ native) để biên dịch hoàn toàn độc lập với `bitwig.jar` và không cần file stub.

4. **Hiệu năng & an toàn:**
   - Không có thread nền, không có timer/polling, không đụng `BitwigAudioEngine` (C++).
   - Mọi bản tham chiếu tới `DXq` / `aay` / `bAM` / `SAI` đều dùng `WeakHashMap` / `WeakReference` để không giữ rác bộ nhớ khi đóng/mở nhiều project.
