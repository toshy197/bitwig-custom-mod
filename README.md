# Bitwig Studio 6.1 Standalone Mods

Bộ mod giao diện & workflow độc lập cho **Bitwig Studio 6.1.0** (Windows), chạy trực tiếp bằng custom `ClassLoader` + ASM bytecode patching — **không cần Patchbay** và **không sửa đổi file `bitwig.jar` trên ổ cứng**.

- **Phiên bản Bitwig mục tiêu:** `6.1.0.22652`
- **SHA-256 `F:\DAW2\bin\bitwig.jar`:** `51516D5488942C8752BB1C4572EE8C7F86FD3238CCE183E8B30A1E31443FAC4C`
- **JRE đi kèm Bitwig:** OpenJDK Zulu `25.0.3` (không có module `java.instrument`)
- **JDK dùng để biên dịch:** JDK 17 (`--release 17`)

---

## Cách sử dụng nhanh

1. **Build lại loader & toàn bộ mod** (sau khi sửa code):
   ```powershell
   powershell -ExecutionPolicy Bypass -File build.ps1
   ```
   Output: `build\modloader.jar` và các file mod độc lập trong `mods\*.jar`.

2. **Chạy Bitwig với Launcher chọn mod:**
   - Đóng Bitwig Studio nếu đang mở.
   - Mở `launch-bitwig.cmd` → tick chọn các mod muốn bật → bấm **Launch Bitwig** (hoặc **Launch Vanilla** để mở bản gốc không mod).

---

## Danh sách 5 mod hiện có (`mods\*.jar`)

| Mod JAR | ID | Chức năng chính |
|---|---|---|
| `mods\cue-lines.jar` | `cue-lines` | Vẽ đường kẻ dọc Ableton-style xuyên qua toàn bộ Arranger tại mỗi Cue Marker (ăn theo màu Cue). |
| `mods\quick-sidechain.jar` | `quick-sidechain` | Thêm mục **Recent** (tối đa 6 nguồn gần nhất theo project & loại Audio/Note) ngay đầu menu chọn Sidechain. |
| `mods\quick-audio-event.jar` | `quick-audio-event` | Truy cập nhanh **Stretch Mode** (đủ 3 nhóm `GRANULAR` / `SPECTRAL` / `UNSTRETCHED` kèm mô tả, bấm giữ nguyên popup) và **ô nhập Tempo gốc** ngay trong menu Chuột phải hoặc popup gọn khi **Ctrl + Chuột phải** vào clip trên Arranger. |
| `mods\group-track-color.jar` | `group-track-color` | Track mới tạo bên trong Group (nút `+`, `Ctrl+T`, `Ctrl+Shift+T`, Create Group/Effect) tự động lấy màu của Group cha. |
| `mods\dock-master-fx.jar` | `dock-master-fx` | Ghim cố định kênh **Master** và **FX** ở đáy Arranger (giống Ableton) đồng bộ cả 3 cột (Header, Clip Launcher, Timeline cuộn ngang + Playhead + Cue Lines), có toggle bật/tắt khi chuột phải vào Master. |

---

## Cấu trúc thư mục

```text
f:\AI STUFF\Cue\
├── build.ps1                    # Script biên dịch loader + tất cả mods-src/*
├── launch-bitwig.cmd            # Mở giao diện checkbox ModLauncher
├── README.md                    # File này
├── docs\
│   ├── ARCHITECTURE.md          # Kiến trúc ModClassLoader, ModLauncher, lưu ý ASM/JVM
│   ├── MODS-REFERENCE.md        # Chi tiết kỹ thuật & bảng mapping 5 mod (Bitwig 6.1.0)
│   └── UPDATING-FOR-NEW-BITWIG.md # Cách tìm lại class khi Bitwig update & cách viết mod mới
├── loader\src\modloader\        # Mã nguồn multi-mod loader & checkbox launcher
├── mods-src\<mod-id>\           # Mã nguồn độc lập cho từng mod
├── mods\                        # File .jar đã build của từng mod
├── build\                       # build\modloader.jar và class tạm
├── tools\                       # asm.jar, asm-tree.jar, vineflower.jar
└── research\                    # cpscan.py, decomp.py, file decompile tham khảo
```

---

## Vị trí Log & Config khi chạy (Runtime)

Toàn bộ dữ liệu runtime nằm trong `%LOCALAPPDATA%\BitwigMods\`:

- `modloader.log` — Log khởi tạo loader, danh sách class đã patch và mọi lỗi/exception của từng mod.
- `mods.properties` — Trạng thái bật/tắt (`true`/`false`) của từng mod lưu bởi `ModLauncher`.
- `dock-master-fx.properties` — Trạng thái `dockMaster` và `dockFx` của mod `dock-master-fx`.
- `modloader.jar` & `mods\*.jar` — Bản copy dùng lúc khởi chạy Bitwig (tránh khóa file trong thư mục build).
- Log chung của Bitwig: `%LOCALAPPDATA%\Bitwig Studio\BitwigStudio.log` (và `BitwigStudio-previous-run.log`).
