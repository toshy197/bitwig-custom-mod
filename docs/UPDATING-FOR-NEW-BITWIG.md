# Hướng dẫn Cập nhật khi Bitwig Update & Tạo Mod Mới

## 1. Cập nhật mapping khi Bitwig lên phiên bản mới

Mỗi bản cập nhật Bitwig sẽ đổi tên các class/method obfuscated (như `QmE`, `bAM`, `aEY`, `bhl`, `TXP`, `aay`...). Các bước tìm lại cực nhanh bằng bộ tool có sẵn trong `research\`:

### Bước 1: Dùng `research\cpscan.py` quét theo chuỗi cố định (không bao giờ bị obfuscate)
```powershell
cd "f:\AI STUFF\Cue\research"
python cpscan.py F:\DAW2\bin\bitwig.jar "<regex>"
# Hoặc thêm --refs để tìm các class tham chiếu tới tên class/method cụ thể:
python cpscan.py F:\DAW2\bin\bitwig.jar "^TenClass$" --refs
```

**Từ khóa neo để tìm lại từng mod:**

| Mod | Từ khóa neo (`cpscan.py`) | Cần tìm lại |
|---|---|---|
| `cue-lines` | `arranger_overview_timeline_section_widget` | Mở class trả về từ `YLV()` → tìm dòng `QmE.v33(this.cSc, var3)` → tên mới của `QmE`, `kid`, `rxJ`, `mfy`, `oAO`, `SGB`, `tFa`, `Ieo`, `ERB` |
| `quick-sidechain` | `mouse.routing.sidechain_selector.desc` | Trong widget sidechain → tìm `bhl.v33(...)` → `bhl.ncc(Object)`, `bho.v33(dKd)`, `bhj.v33(dKd, String)`, `bhj.v33(dKd, SAI, boolean)` |
| `quick-audio-event` | `arranger_clip_properties`, `float_core.warp_mode`, `reset_to_project_tempo` | Tìm lại `aay`, `H23`, `FWk`, `jGY`, `bPa`, `WHi`, `dMN`, `dzk`, `THC`, `VsV` (superclass của `kid`) |
| `group-track-color` | `track_group.operations.insert_tracks`, `Create Audio Track` | Tìm lại `stI` (factory methods + `JOT()`), `TXP` (handler của `Create Audio Track`), và `Ca` (`hBa()`, `v33(Ieo)`) |
| `dock-master-fx` | `arranger_overview_track_headers_section_widget`, `arranger_track_timelines_widget` | Từ `aFf` → superclass `aEY` (`jaQ`, `TUp`, `FHv`, `hBa`); từ `btY` → superclass `bAM` (`TUp`, `FHv`, `tGW`, `bTk`, `RJF`) |
| `fold-selected-group` | `toggle_all_track_groups_expanded` | Tìm lại `aBI` (`TUp`, `H_()`, `QSj()`), `doS` (`TUp(dme)`), `dme`/`dmg` (`tGW()`), `ZDB`/`oyg` (`jaQ()`, `Vdp()`, `qKA(kkr)`), `stI` (`JOT()`, `MOG()`) |
| `save-new-version` | `Save as`, `action/save_as.svg`, `cannot_save_in_auto_backups_folder` | Tìm lại `dtd` (`v33`, `qKA`), `doS` (`TUp(dme)`), `drp` (`TUp(String, drg, dme[])`), `aBI`/`aBQ` (`kD()`, `H_()`), `Wfd` (`v33(aBq, File, boolean, boolean, Tl3)`), `iOF` (`d3J()`, `TUp(aBq, boolean, boolean, duh, Tl3)`), `CRe` (`TUp(File)`) |
| `close-plugin-windows` | `Full screen`, `device/Zq` hoặc `ysX` (plugin window manager) | Tìm lại `dtj` (`v33`, `EwU`), `aCe` (`H_()`, `QS()`), `DXq.jZK()` → `Zq` (`YLV`, `jaQ`), `ysX` (`jqF()`, `cBX()`, `NRV(boolean)`) |
| `browser-instant-sample-preview` | `Error loading `, `FilePreviewPlayer`, `(I)LrZG;` + `sipush 300` | Tìm lại `file_preview/bgM` (`TUp(String, boolean)` với `100L`, `v33(String, boolean, Ixq, boolean)` với `YeF()`), class throttle `rZG`, factory `Es.v33(int)` và browser session `In.TUp(BW)` |
| `commit-typed-values` | `Text field popup`, `mouse.type_value.desc` | Tìm lại `dKK` (popup số), `dKj` (popup chữ phụ), và hàm kiểm tra mouse press `dmm.cSc()LdqX;` trong lambda của `jM_()` |
| `loop-to-time-selection` | `arranger_loop_region_selection`, `action.Loop Time Selection.name`, `action/convert_to_time_selection.svg` | Tìm lại `aBI.jaQ`, `VsV`, `bhU.v33(dKd, duh)`, `blP`/`bjP`, `bhW`, `exV`/`eW1`, `UpC` (`T1L()`, `IVb()`), `pxE` (`jaQ()`, `v33(Collection)`, `v33(double, double)`) |
| `consolidate-notes` | `arranger_instrument_note`, `arranger_instrument_and_audio_note`, `action.Consolidate.name` | Tìm lại `aBI.qKA`, `VsV` + 4 note editors (`jTJ`, `tZ`, `aMH`, `aMX`), `bhU.v33(dKd, duh)`, `fOD` (`YXc()`, `QmM()`, `NRV()`, `uYK()`), `gnS` (`dy_()`, `XyG()`), `fen` (`cfn()`, `YLV(...)`, `v33(...)`) |

### Bước 2: Decompile đúng 1–3 class cần xem bằng `research\decomp.py`
```powershell
cd "f:\AI STUFF\Cue\research"
python decomp.py com/bitwig/flt/widget/core/timeline/QmE bAM aEY
```
File Java decompile được xuất ra `research\decomp\*.java` (chỉ mất ~3–5 giây).

### Bước 3: Kiểm tra chính xác bytecode & chữ ký method bằng `javap`
```powershell
& "C:\Program Files\Java\jdk-17\bin\javap.exe" -cp F:\DAW2\bin\bitwig.jar -c -p <TenClass>
```
Luôn kiểm tra `javap -v` (bao gồm `StackMapTable`) trước khi viết hook ASM để chắc chắn descriptor và tránh đụng `chop_frame` / `full_frame` xóa dead locals. Sau khi build, nên chạy thử kiểm duyệt trực tiếp bằng **Bitwig JRE 25** với `-Xverify:all -Xlog:verification=info` qua `ModClassLoader` để đảm bảo 0 lỗi `VerifyError` trước khi mở Bitwig.

### Bước 4: Build lại và test
```powershell
cd "f:\AI STUFF\Cue"
powershell -ExecutionPolicy Bypass -File build.ps1
```
Sau đó chạy `launch-bitwig.cmd` và xem `%LOCALAPPDATA%\BitwigMods\modloader.log` (cũng như `%LOCALAPPDATA%\Bitwig Studio\BitwigStudio.log` nếu có lỗi).

---

## 2. Cách thêm một Mod mới (#6, #7...)

`build.ps1` tự động quét mọi thư mục con trong `mods-src\`, nên bạn chỉ cần tạo đúng cấu trúc:

```text
mods-src\ten-mod-moi\
├── resources\META-INF\mod.properties
└── src\tenpkg\
    ├── MyModTransformer.java   (implements modloader.ModTransformer)
    └── MyMod.java              (logic chạy runtime + cached reflection)
```

Ví dụ `META-INF\mod.properties`:
```properties
id=ten-mod-moi
name=Tên Mod Hiển Thị
description=Mô tả ngắn gọn chức năng của mod.
transformer=tenpkg.MyModTransformer
```

Chạy `powershell -ExecutionPolicy Bypass -File build.ps1` → file `mods\ten-mod-moi.jar` sẽ tự được đóng gói và xuất hiện ngay trong cửa sổ checkbox của `launch-bitwig.cmd`!
