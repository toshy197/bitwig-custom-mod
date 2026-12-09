# Tài liệu kỹ thuật 7 Mod (Bitwig Studio 6.1.0)

Tài liệu này ghi lại chính xác các class, method, field obfuscated của **Bitwig Studio 6.1.0** (`bitwig.jar` SHA-256 `51516D54...`), điểm hook ASM và logic của từng mod để dễ bảo trì hoặc port sang phiên bản Bitwig mới.

---

## 1. `cue-lines` — Đường kẻ dọc tại mỗi Cue Marker

- **Mã nguồn:** `mods-src\cue-lines\src\cue\CueLinesTransformer.java`, `CueLines.java`
- **Điểm hook ASM:**
  - Class: `com.bitwig.flt.widget.core.timeline.QmE` (playhead overlay widget bọc timeline)
  - Method: `TUp(Lcom/bitwig/graphics/rxJ;)V`
  - Vị trí: Ngay **sau** `INVOKESPECIAL TUp(Lcom/bitwig/graphics/rxJ;)V` (`super.TUp(var1)`) — vẽ đường Cue nằm trên track/clip nhưng **dưới** playhead, đồng thời tránh `chop_frame` ở cuối hàm.
  - Tham số truyền vào `CueLines.drawOverlay(Object overlay, Object g, Object transport)`:
    - `overlay`: `this` (`QmE`)
    - `g`: `var1` (`com.bitwig.graphics.rxJ`)
    - `transport`: `this.tGW` (`Lmfy;`)
- **Mapping Reflection:**
  - `QmE.Nh()` → kiểm tra `instanceof com.bitwig.flt.widget.core.timeline.kid` (chỉ vẽ trong Arranger, không vẽ trong Clip Editor)
  - `QmE.TUp(double beat)` → đổi beat sang tọa độ X pixel
  - `mfy.NYl()` → `oAO` (Arranger cue marker timeline)
  - `oAO.UAA()` (số lượng marker), `oAO.v33(int)` (`SGB` marker)
  - `SGB.T1L()` → beat position (`double`)
  - `tFa.EwU()` → màu `Ieo` của marker; `Ieo.v33(float alpha)` → copy màu với độ mờ
  - `rxJ`: `ns_()` (clip rect `ERB`), `YLV()` (DPI scale), `AxB()` (save), `LHs()` (restore), `YLV(Ieo)` (setColor), `TUp(x, y, w, h)` (rect), `FSQ()` (fill)
  - `ERB`: `jaQ()` (left), `EwU()` (top), `tGW()` (right), `FHv()` (height)
- **Tùy chỉnh bằng System Property:** `cue.alpha` (mặc định `0.45`), `cue.width` (`1.0`), `cue.markerColor` (`true`).

---

## 2. `quick-sidechain` — Mục Recent ở đầu menu chọn Sidechain

- **Mã nguồn:** `mods-src\quick-sidechain\src\sidechain\QuickSidechainTransformer.java`, `QuickSidechain.java`
- **Điểm hook ASM:**
  1. `bhl.ncc(Ljava/lang/Object;)V` (chọn nguồn sidechain/routing) tại `visitCode()` → gọi `QuickSidechain.onSourceSelected(this, source)`.
  2. `bho.v33(LdKd;)V` (dựng menu dropdown routing) ngay **sau** lần gọi đầu tiên `INVOKEVIRTUAL v33(LdKd;LSAI;Z)V` (`"No input"`) → gọi `QuickSidechain.addRecentSection(this, menu, this.TUp)`.
- **Mapping Reflection:**
  - `bhl` (`bhp` subclass): `tQg()` → document `jTJ`; field `qKA` (`EnumSet<jRT>`) dùng làm key phân tách nguồn Audio vs Note.
  - `bhj` (superclass của `bho`): `v33(dKd, String)` (thêm tiêu đề nhóm `"Recent"`), `v33(dKd, SAI, boolean)` (thêm dòng nguồn routing gốc của Bitwig có sẵn icon/màu/checkmark).
  - `SAI`: interface của nguồn routing hợp lệ.
- **Lưu trữ:** `WeakHashMap<jTJ, Map<String, LinkedList<WeakReference<Object>>>>` (tối đa `sidechain.maxRecent`, mặc định `6`).

---

## 3. `quick-audio-event` — Popup nhanh Audio Event (Mode & Tempo)

- **Mã nguồn:** `mods-src\quick-audio-event\src\audioevent\QuickAudioEventTransformer.java`, `QuickAudioEvent.java`
- **Điểm hook ASM:**
  1. `aay.v33(LKIT;Lcom/bitwig/flt/document/core/master/DXq;ZLexV;)V` (`arranger_clip_properties`) tại `visitCode()` → gọi `QuickAudioEvent.registerClipProps(this, doc)` (lưu mới nhất lên đầu list, lọc bỏ `oJn.L_() == true`).
  2. `com.bitwig.flt.widget.core.timeline.VsV.v33(LdKd;DDLeoj;)V`:
     - Tại `visitCode()` → gọi `handleCtrlRightClick(this, menu, x, y, modifiers)`. Nếu `true` (đang giữ `Ctrl` + có audio event được chọn) thì `RETURN` sớm (phát kèm `F_SAME` frame) để chỉ hiện popup gọn.
     - Ngay **trước** `INVOKESPECIAL v33(LdKd;DDLeoj;)V` (`super.v33(...)`) → gọi `appendSubmenu(...)` để chèn submenu `Audio Event (Mode & Tempo)` vào menu chuột phải thường.
- **Mapping Reflection:**
  - Xác định sample hiện tại:
    - `kid.YLV()` (`bhS`) → `bhS.mQv()` (`List` các clip đang chọn trên Arranger)
    - `aay.L_()` (kiểm tra đã dispose chưa), `aay.bJ_()` (`List` clip mà `aay` đang trỏ tới — đối chiếu khớp với `bhS.mQv()`)
    - `H23.gJp()` → `FWk` (Audio Event properties)
  - Stretch Mode (`WHi` / `jGY`):
    - `FWk.hiO()` → `jGY`; `jGY.ff_()` (kiểm tra có audio event), `jGY.v33()` (`XB3[]`), `jGY.YLV(Object)` (set mode có Undo), `jGY.EwU()` (observable `XoB`)
    - `XB3.TUp()` → key chuỗi:
      - `GRANULAR`: `stretch` (Stretch), `stretch_subbands` (Stretch HD), `slice` (Slice), `cyclic` (Cyclic), `elastique_solo` (Elastique Solo)
      - `SPECTRAL`: `elastique` (Elastique), `elastique_eco` (Elastique Eco), `elastique_pro` (Elastique Pro)
      - `UNSTRETCHED`: `raw` (Raw), `repitch` (Repitch)
      - *(Lưu ý: `stretch_next`, `stretch_subbands_24`, `stretch_complex` là các mode ẩn/nội bộ của Bitwig, không phải Stretch HD.)*
    - Nút toggle gốc: `dzk.NKN(String)` + `dzk.YLV(Runnable)` + bind `dzk.fvB()` với `new THC(warpObs, modeObj)` qua `duh.TUp(fwq, XoB)` → bấm đổi mode vẫn giữ popup mở!
  - Tempo (`bPa` / `dMN`):
    - `FWk.HON()` → `bPa`; `FWk.AFm()` → `Match Project Tempo`
    - Ô nhập số màu cam gốc: `dMN.yRw()`, `dDz(20.0)`, `ATl(9999.0)`, style `Qcn.MZH().FSQ()`, bind `dMN.eel()` ↔ `bPa.EwU()` và `dMN.lWr()` ↔ `bPa.XQF()`.
  - Layout & menu: `dKd.jaQ(duh)`, `dKd.TUp(String)` (header cam), `dKd.v33(String, Runnable)`, `dKd.v33(String, dKd)`, `dKd.FHv(duh)` (nhúng widget), `dKd.w2l()` (separator), `dVD.EwU(int)` (HBox), `dVD.qKA(int)` (VBox), `dmM.v33(duh, l, r, t, b)`, `duh.a_(new CVP(long))` (tham số `tsb`).

---

## 4. `group-track-color` — Track mới trong Group ăn màu Group cha

- **Mã nguồn:** `mods-src\group-track-color\src\groupcolor\GroupTrackColorTransformer.java`, `GroupTrackColor.java`
- **Điểm hook ASM:**
  1. `com.bitwig.flt.document.core.master.stI` — trước `ARETURN` (`DUP; ALOAD 0; INVOKESTATIC applyParentColor`) ở 4 hàm tạo track:
     - `TUp(Lfn;)Lyyk;` (Audio / Instrument / Hybrid)
     - `YLV(Lfn;)Lyyk;` (Effect)
     - `AtZ()Lcom/bitwig/flt/document/core/master/stI;` (Group)
     - `niE()Lcom/bitwig/flt/document/core/iface/RN;` (Group)
  2. `TXP.TUp(Lfn;)V` (đường đi của phím tắt **`Ctrl+T`** & **`Ctrl+Shift+T`**) — ngay **trước** `NEW com/bitwig/flt/document/core/iface/clipboard/track/TrackHeaderInsertionPoint`:
     - `ALOAD 3` (`yyk` track mới), `ALOAD 6` (`stI` Group đích) → `applyParentColor(newTrack, parentGroup)`.
- **Mapping Reflection:**
  - `stI.JOT()` → Group cha (`null` nếu là root project → bỏ qua; khác `null` → đang trong Group).
  - `Ca.hBa()` → lấy màu hiển thị `Ieo` của Group cha.
  - `Ca.v33(Ieo)` → gán màu cho track mới (đồng bộ UI + Undo).

---

## 5. `dock-master-fx` — Ghim Master & FX ở đáy Arranger

- **Mã nguồn:** `mods-src\dock-master-fx\src\dockmaster\DockMasterFxTransformer.java`, `DockMasterFx.java`
- **Kiến trúc bố cục trong Bitwig Arranger:**
  - `aEY` là lớp cha chung cho cả 3 cột Arranger: Track Headers (`aFf`), Clip Launcher (`aES`), Timeline (`aFb`).
  - Trong `aEY.jaQ`, `var5` là `dVD` dọc nằm **bên trong** `aEY.TUp(var5)` (tức là nằm trong `kid` → `QmE` → `XWp` cuộn ngang + playhead + Cue Lines ở Timeline), còn `aEY.FHv` (`dTa`) mới là khung **cuộn dọc**.
  - `bAM` (root dọc trong Arranger có `bTk() == true`, `RJF() == null`) chứa `var9` (bên trong `dTa` cuộn dọc), trong đó có `fxWrapper` (`dWW` bọc `bAM.FHv`) và `masterWidget` (`bAM.tGW`).
  - Mod thêm 1 `dockBox` vào cuối `var5` (ngoài `dTa` cuộn dọc, trong `kid`/`QmE`/`XWp`) rồi di chuyển trực tiếp `fxWrapper` và `masterWidget` giữa `var9` và `dockBox`.
- **Điểm hook ASM (tất cả đều stack-only):**
  1. `bAM.TUp(RN, aXS)`:
     - Sau `INVOKESTATIC dWW.v33(Lduh;Lcom/bitwig/base/geom/TwT;)LdWW;` → gọi `onBamDww(bam, dww)` (bắt `fxWrapper` khi `bam.FHv != null`).
     - Trước `INVOKEVIRTUAL v33(LdxH;)V` → `DUP2` + `onBamLayout(bam, var9)` (bắt `scrollBox` & `masterWidget`).
  2. `aEY.jaQ(RN, aXY)`:
     - Trước `INVOKEVIRTUAL TUp(Lduh;)Lduh;` → `DUP2` + `onAeyLayout(aey, var5)` (gắn `dockBox` vào `var5`, riêng `aFf` bọc thêm `dmM.v33(dockBox, 1, 0, 0, 0)` để khớp lề trái 1px).
  3. `aFf.v33(LdKd;DDLeoj;)V`:
     - Sau `INVOKEVIRTUAL dKd.w2l()V` → `appendTrackMenu(menu, headerWidget)` để thêm 2 nút toggle `Dock Master at Bottom` / `Dock FX Tracks at Bottom`.
- **Ghi chú nhỏ đã biết:** Hiện 2 nút toggle chỉ hiện khi chuột phải vào header **Master** (do `RN.NYl()` trả về `XfD` thay vì `Collection`; nếu muốn hiện cả khi chuột phải vào header **FX**, đổi `rnGetEffects` sang `RN.UQt()`).
- **File config:** `%LOCALAPPDATA%\BitwigMods\dock-master-fx.properties`.

---

## 6. `fold-selected-group` — Gập/mở riêng Group Track đang chọn (kiểu phím `U` Ableton)

- **Mã nguồn:** `mods-src\fold-selected-group\src\foldgroup\FoldSelectedGroupTransformer.java`, `FoldSelectedGroup.java`
- **Điểm hook ASM:**
  1. `doS.TUp(Ldme;)V` (trước `RETURN`) → khi Bitwig đăng ký action `"toggle_all_track_groups_expanded"` (`aBI.oWc`) lúc khởi động, đăng ký thêm action native `dme("Fold/Unfold Selected Group Track", aBI.TUp, false)` vào `doS.mNs()` (hiện trong **Settings → Shortcuts → Project**).
  2. `aBI.H_()V` (ngay sau `INVOKESPECIAL H_()V`) → bind action vào từng cửa sổ project qua `aBI.v33(dme, Runnable)`.
- **Mapping Reflection:**
  - `aBI.TUp` → category `dma("project")`; `aBI.QSj()` → `jTJ`; `jTJ.OOF()` → `ZDB`; `ZDB.zeN()` → `oyg` (`TXP`) selection model.
  - `oyg.jaQ()` (list track đang chọn), `oyg.Vdp()` (primary track), `oyg.qKA(kkr)` (chọn track).
  - `kkr.JOT()` → Group cha (`stI`, `null` nếu là root project); `stI.MOG()` → thuộc tính boolean mở/gập (`v33()` getter, `TUp(boolean)` setter).
- **Hành vi:** Nếu chọn Group Track thì gập/mở các Group đó; nếu chọn track con bên trong Group thì gập Group cha và chọn luôn Group cha đó để bấm lại phím tắt sẽ mở ra ngay.

---

## 7. `save-new-version` — Lưu bản mới trong menu `FILE` (kiểu FL Studio)

- **Mã nguồn:** `mods-src\save-new-version\src\savever\SaveNewVersionTransformer.java`, `SaveNewVersion.java`
- **Điểm hook ASM:**
  1. `doS.TUp(Ldme;)V` (trước `RETURN`) → khi Bitwig đăng ký `"Save as"` (`dtd.qKA`), đăng ký thêm `dme("Save as New Version", dtd.v33, "action/save_as.svg", false)` vào **Settings → Shortcuts → File**.
  2. `drp.TUp(Ljava/lang/String;Ldrg;[Ldme;)Ldrm;` (tại `visitCode()`) → khi nhóm `"Project"` chứa `"Save as"` (`dtd.qKA`), tạo action ủy quyền `drg.TUp(dme)` nếu chưa có và chèn `Save as New Version` ngay sau `Save as...` trong mảng `dme[]` (có sẵn icon gốc và nút pin ra toolbar).
  3. `aBI.H_()V` (ngay sau `INVOKESPECIAL H_()V`) → tạo `dlY.v33(dme, Runnable, doc.RpF().v33())` và đăng ký lên `aBI` qua `aBI.a_(dlY)`.
- **Mapping Reflection:**
  - `aBQ.kD()` → `aBq`; `aBq.FHv()` → `jTJ`; `jTJ.jDA()` (đường dẫn file `.bwproject` hiện tại), `jTJ.GaO()` (chưa từng lưu), `jTJ.RpF().v33()` (can-save observable `ab`).
  - `CRe.TUp(File)` → kiểm tra file có nằm trong thư mục `auto-backups` không.
  - `iOF.d3J()` → singleton app (runtime là `com.bitwig.flt.app.Wfd`):
    - `iOF.TUp(aBq, boolean, boolean, duh, Tl3)` → mở hộp thoại **Save as...** (fallback khi project chưa lưu hoặc mở từ `auto-backups`).
    - `Wfd.v33(aBq, File, boolean, boolean, Tl3)` → lưu trực tiếp qua `RQA` vào file mới trong **cùng thư mục project**, tự động cập nhật tên tab, đường dẫn active (`Ctrl+S` lưu vào bản mới) và Recent Projects.
