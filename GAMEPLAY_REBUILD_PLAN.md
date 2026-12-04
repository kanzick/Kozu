# Kế hoạch xây lại gameplay Mania

## Trạng thái

Kế hoạch đang triển khai; các mục chưa được xác minh vẫn để trống. Không coi việc
build thành công là đủ để kết luận gameplay hoặc skin đã hoàn thành.

Phạm vi đã chọn: gameplay Mania cốt lõi, skin `.osk` và các mod HT, NF, DT,
HD, FL được yêu cầu; không bao gồm replay, editor hoặc chuyển đổi beatmap. Luật tính điểm và phán định hướng theo
osu!lazer; giữ điểm cũ và tách khỏi bảng xếp hạng điểm mới.

## Mod Mania

- [ ] Giao diện chọn HT, NF, DT, HD và FL cạnh Your charts, xử lý tổ hợp hợp lệ.
- [ ] HT 0,75x và DT 1,5x đồng bộ đồng hồ, nhạc, nốt và input.
- [ ] Thanh máu, fail và NF theo cơ chế Mania; kiểm chứng hold.
- [ ] HD và FL theo tham chiếu; theo yêu cầu, bật đồng thời sẽ ẩn toàn bộ nốt.
- [ ] Tính điểm và lưu thông tin mod, không trộn kết quả không tương thích.
- [ ] Kiểm thử logic và giao diện; chưa coi build là kiểm thử gameplay.

Tiến độ kỹ thuật: đã thêm model tổ hợp mod, hệ số điểm tham chiếu và nền tảng
clock/hit window/audio có hỗ trợ tốc độ và truyền tốc độ vào phiên chơi. Bộ tạo
phiên tạm từ chối mod cho đến khi gameplay và lưu điểm hoàn chỉnh, tránh ghi sai
điểm. Chưa có giao diện chọn mod hoặc kiểm chứng đồng bộ trên thiết bị; chưa có mod
nào sẵn sàng sử dụng. Các mục trên vẫn chưa hoàn thành.

## Checkpoint

- [x] Sao lưu toàn bộ `gamestage` trước khi thay đổi vào
  `C:\Users\TKoWB\.copilot\session-state\a797cb4a-b5c1-48dd-809c-811ffee03170\files\gameplay-checkpoint-20261205.zip`.
  Đã đối chiếu SHA-256 của `Landscape3DPerspective.kt` trong ZIP với file gốc.
- [ ] Trước khi phục hồi, giải nén checkpoint vào thư mục riêng và đối chiếu
  những thay đổi hiện tại; không ghi đè các thay đổi của người dùng.
- ZIP `app/src/main/kotlin/vn/kozu/game.zip` đã tồn tại trước tác vụ và không
  được chỉnh sửa.

## Những điểm tham chiếu đã xác nhận

Thư mục `osu.Game.Rulesets.Mania` là nguồn tham khảo cục bộ, đang được
`.gitignore` loại trừ; không xóa hoặc sửa thư mục này. Các điểm sau là hành vi
cần nghiên cứu và kiểm chứng, không phải tuyên bố đã hỗ trợ đầy đủ:

- `Scoring/ManiaHitWindows.cs`: cửa sổ phán định phụ thuộc OD; lazer và
  Classic có quy tắc khác nhau, còn tốc độ có ảnh hưởng tới quy đổi thời gian.
- `Scoring/ManiaScoreProcessor.cs`: điểm, accuracy, combo và rank có quy tắc
  riêng; không tương đương mặc định với `gamestage/scoring/ScoreTracker.kt`.
  Điểm Perfect cơ sở là 305; tổng điểm phụ thuộc accuracy, combo và bonus. Cần
  xét cả `ScoreProcessor` dùng chung của osu! vì thư mục ruleset này chỉ chứa
  phần ghi đè. Tham khảo `osu.Game/Rulesets/Scoring/ScoreProcessor.cs` của
  osu!: accuracy là tổng điểm phán định chia tổng điểm tối đa của những
  phán định đã thực hiện; combo progress chia tổng combo score hiện tại cho
  tối đa khi mô phỏng autoplay, accuracy progress là số phán định có ảnh hưởng
  accuracy đã thực hiện chia tổng số phán định đó của chart. Hold có nhiều
  phán định nên không thể thay mỗi công thức `ScoreTracker` mà giữ engine cũ.
- `Objects/Drawables/DrawableHoldNote.cs`: hold có đầu, thân và đuôi, theo dõi
  nhấn/thả và hold break; không thể xem như một note thường kéo dài. Với chart
  legacy, `Objects/TailNote.cs` dùng hệ số nới cửa sổ thả 1,5; đuôi bị giới hạn
  tối đa Meh khi đầu bị miss hoặc thân bị ngắt.
- `UI/OrderedHitPolicy.cs`: note-lock theo cột; khi hit một object, những object
  trước đó đủ điều kiện chưa được chấm phải được xử lý miss. Cần kiểm thử cả
  các note sát nhau và hold xen note.
- `Scoring/ManiaHealthProcessor.cs`: không có HP drain theo thời gian trong
  processor này; mức thay đổi HP phụ thuộc loại judgement và object. Quy tắc
  fail và các phần kế thừa cần được xác minh trước khi triển khai.
- `Skinning/Legacy/ManiaLegacySkinTransformer.cs`: skin Mania có các thành phần
  note, hold head/body/tail, phím, cột, sân chơi, hiệu ứng và judgement; tra
  cấu hình theo số phím và cột. `LegacyNotePiece.cs` và `LegacyBodyPiece.cs`
  mô tả tên texture dự phòng theo cột, ảnh động, hướng cuộn và thân kéo giãn.
- `UI/DrawableManiaRuleset.cs`: có tốc độ cuộn, hướng cuộn, timing/control
  points, barline và thay đổi skin; cần tách vận tốc hiển thị khỏi thời điểm
  chấm note.
- `UI/ManiaPlayfield.cs`, `UI/Column.cs` và `UI/ManiaTouchInputArea.cs`:
  playfield gồm stage/cột, từng cột gắn input, skin và hiệu ứng. Theo
  `ManiaRuleset.cs`, một stage hỗ trợ tối đa 10 phím; cần xác minh xử lý
  chart nhiều hơn 10 phím thay vì giả định một stage duy nhất.
- `Beatmaps`, `UI`, `Mods`, `Replays`, `Difficulty`, `Configuration` và các
  thành phần khác cần tiếp tục khảo sát để phân biệt chức năng cốt lõi với
  tính năng cần quyết định phạm vi.
- 3D hiện tại dùng hình chiếu theo tiến độ, chiều rộng làn và gia tốc trong
  `gamestage/playtype/Landscape3DPerspective.kt`; skin cần tuân theo hình chiếu
  này thay vì thay đổi cảm giác di chuyển.
- Bộ chọn map hiện có các mục Sort/Group thu gọn tại
  `previewstage/ui/PreviewStageScreen.kt`; phần Skin cần có thể dùng ngay cả
  khi thư viện chưa có map.
- `previewstage/storage/ScoreDatabase.kt` lưu bảng điểm và personal best theo
  bài/độ khó/người chơi nhưng chưa có phiên bản luật. Không được ghi điểm
  lazer vào cùng bảng xếp hạng như điểm cũ trước khi bổ sung phân vùng, migration
  không mất dữ liệu và kiểm thử backup/restore.

## Mốc kiểm chứng ban đầu

- [x] `.\gradlew.bat :app:compileDebugKotlin --console=plain` thành công trước
  khi thay đổi gameplay.
- [x] Kiểm tra `adb devices`: không có thiết bị hoặc giả lập kết nối tại thời
  điểm khảo sát; chưa có kiểm chứng gameplay thực tế.
- `.gitignore` đang có thay đổi sẵn của người dùng và loại trừ `app/src/test`;
  không tự sửa hoặc ghi đè thay đổi này. Khi thêm test phải bảo đảm test được
  lưu/chia sẻ phù hợp, không chỉ tồn tại dưới một đường dẫn bị ignore.

## Tiến độ triển khai

- Đã thêm mục Skin trong thư viện game, lưu lựa chọn, nhập archive có giới hạn
  và từ chối đường dẫn không an toàn; đã nối ảnh note/hold/phím vào renderer
  2D và hình chiếu 3D hiện tại. Đã bổ sung đọc các khung hình ảnh động,
  nhưng thời điểm và cách phát chưa được đối chiếu đầy đủ với osu!.
- 8 kiểm thử đơn vị về lưu/nhập skin, cấu hình theo số phím và hình chiếu 3D
  đã chạy thành công bằng `.\gradlew.bat :app:testDebugUnitTest --console=plain`.
  Test nằm trong `app/src/gameplayTest/kotlin` để không bị ignore.
- Đã build và khởi động một bản APK thử nghiệm có application ID riêng trên
  giả lập. Mục Skin hiển thị ngay cả khi chưa có map. Chưa xác minh thao tác
  nhập/chọn skin và gameplay trên giả lập; thao tác touch qua adb chưa làm
  thay đổi giao diện.
- Ở giai đoạn skin ban đầu, gameplay và công thức điểm lazer chưa được xây lại.
- Tiếp tục chỉnh parser: làm tròn số phím và chia đôi stage theo converter
  tham chiếu, từ chối giá trị không hợp lệ thay vì bỏ qua note/hold, không dùng
  timing point trong tương lai cho note trước timing point đầu tiên. Chưa xác
  minh tương thích với bộ beatmap thực tế.
- Đồng hồ không khởi động audio hoặc nhận anchor khi đang pause; lỗi audio và
  timeout đồng bộ được báo thay vì âm thầm tiếp tục tính điểm không có đồng bộ.
  Các thay đổi này chưa được xác minh trên thiết bị.
- Theo yêu cầu mới, không chạy test cho lượt thay đổi này. Các test parser,
  đồng hồ và đa chạm đã viết trước yêu cầu đó nhưng chưa có kết quả xác minh.
- `.\gradlew.bat :app:assembleDebug --console=plain` thành công sau những thay
  đổi này; build không xác minh logic gameplay, audio hoặc bảo toàn dữ liệu.
- Cơ sở dữ liệu điểm đã có schema 8 và phân vùng `legacy`/`lazer` cho điểm,
  personal best, lịch sử chơi và bảng xếp hạng; migration đưa dữ liệu cũ vào
  `legacy`. Tại thời điểm đó gameplay vẫn ghi `legacy`. Chưa xác minh toàn bộ
  luồng backup/restore hoặc thao tác trên thiết bị.
- Test migration schema 7, phân tách bảng điểm và bản sao database bằng
  Robolectric đã chạy thành công; đây không thay thế kiểm thử backup/restore
  thực tế trong ứng dụng.
- Fallback texture skin đã chọn cột đặc biệt ở giữa stage lẻ và lặp quy tắc
  theo từng stage của chart nhiều hơn 10 phím, theo tham chiếu Mania.
- Lần chạy gần nhất `:app:testDebugUnitTest :app:assembleDebug` thành công:
  20 test, gồm 3 test cơ sở dữ liệu. Chưa kiểm thử gameplay, import skin và
  backup/restore trên giả lập trong lượt này.
- Đã xây lại bước đầu judgement và tính điểm theo tham chiếu lazer: cửa sổ
  theo OD, đầu/đuôi hold riêng, hold break, note-lock và công thức điểm. Đây
  chưa phải bằng chứng tương thích hoàn toàn với osu!lazer.
- Điểm gameplay mới hiện lưu riêng dưới `rebuild_v1` và được gắn nhãn thử
  nghiệm; không ghi vào phân vùng `legacy` hoặc `lazer`. Danh sách, personal
  best và lịch sử dùng cùng phân vùng; dữ liệu cũ không bị chuyển đổi.
- Lần kiểm tra mới nhất `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
  --console=plain` thành công với 32 test, không lỗi hoặc bỏ qua; `git diff
  --check` thành công. Test bao gồm hold, note-lock, công thức điểm và phân
  vùng dữ liệu, nhưng không thay thế kiểm thử thao tác thực tế.
- Giả lập `emulator-5554` đang kết nối nhưng chưa kiểm tra gameplay, pause,
  nhập/chọn skin hay backup/restore thực tế trong lượt này. Đặc biệt, nhả tay
  khi pause và đồng bộ audio sau pause cần kiểm tra và xử lý trước khi hoàn tất.
- Đã kiểm tra trên `emulator-5554`: mở map One day sky, chọn độ khó Starry Sky,
  bảng thông tin xuất hiện và nút Play đưa tới màn hình Ready to play. Chưa
  kiểm chứng một lượt chơi hoàn chỉnh. Đã sửa bố cục các nút lọc điểm bị vỡ chữ.
- Đã sửa và kiểm tra trên giả lập lỗi skin có ảnh hold 128 × 40.000 px: ảnh
  được lấy mẫu trong giới hạn bộ nhớ, chart vào được Ready to play và hiển thị
  note/hold sau khi bắt đầu. Đã cài bản debug giữ nguyên dữ liệu và kiểm tra
  bố cục nút lọc điểm; chưa kiểm chứng chất lượng ảnh ở mọi skin hoặc chế độ 3D.
- Đã điều chỉnh hiển thị ba chế độ theo checkpoint: chỉ vẽ làn, nốt/hold,
  phím và đường hit; bỏ ảnh nền, lớp trang trí skin và HUD trong lúc chơi. Ảnh
  nốt/phím được giới hạn vào vùng gameplay, thân hold theo làn và 3D giữ phép
  chiếu cũ. Có nút tạm dừng trên màn hình và nút Quay lại của Android.
- Đã xem trên giả lập một chart 4K với skin đang chọn ở cả portrait, landscape
  và 3D; đây là kiểm tra hiển thị ngắn, chưa chứng minh mọi skin, số phím hoặc
  chất lượng gameplay/input. Không đánh dấu checklist hiển thị hoàn tất.
- Đã sửa phím skin nằm tại đường phán định, ẩn đường ở làn có ảnh phím;
  phím 3D căn tâm theo làn tại đường này. Portrait dùng nốt tròn và vẽ đầu hold
  sau thân/đuôi. Cần tiếp tục kiểm tra nhiều skin, hold và thiết bị thực tế.
- Landscape cuộn dọc dùng nốt tròn thay vì kéo ảnh theo khung dẹt; phím 3D
  được chiếu lên mặt phẳng làn quanh đường phán định, không thay đổi input.
- Thân hold lấy màu gần tâm và chiều rộng phần ảnh nốt nhìn thấy trong cả ba
  kiểu hiển thị. Riêng 3D, mép thân dịch lên 10 px ở cả đầu và đuôi; chưa
  kiểm tra thay đổi này trực tiếp trong gameplay trên giả lập. Các test render
  và hình học liên quan cùng build debug đã chạy thành công.
- Thân hold 3D dùng cùng vị trí gia tốc với đầu/đuôi; khi nhấn sớm, thân
  nối theo đầu đã ghim ở vạch phán định. Độ lệch 10 px phía đầu được giới hạn
  khi nốt quá nhỏ để tránh tách thân; đã kiểm thử render và build, chưa kiểm
  tra trực tiếp trên giả lập.
- Đã sửa thêm điểm nối thân với đuôi: dùng tâm vùng ảnh hiển thị sau phép
  chiếu thay vì chỉ dựa vào độ lệch 10 px cố định. Test render gồm ảnh có
  khoảng trong suốt và phép chiếu; đã cài bản debug giữ dữ liệu, xem hold 3D
  trên giả lập và thoát lượt chơi thử không lưu điểm. Chưa xác minh mọi skin.
- Sort và Group trong thư viện game lưu lựa chọn riêng và tải lại khi mở màn
  hình; đã kiểm thử lưu/đọc độc lập, chưa kiểm tra khởi động lại trên giả lập.
- Đã bổ sung vẽ ảnh note, đầu/đuôi hold và phím theo tỷ lệ ảnh, ảnh sân dưới
  và judgement của skin; trong 3D ảnh note giữ tỷ lệ, vị trí và kích thước
  theo hình chiếu hiện có. Thân hold vẫn được kéo giãn theo chiều dài hold.
- Đã cài bản debug bằng `adb install -r`, chạy thử ngắn skin đang chọn ở
  portrait và 3D trên `emulator-5554`, rồi thoát không lưu điểm. Ảnh note tròn
  không bị kéo thành hình elip; tuy nhiên ảnh sân và phím trong 3D còn chiếm
  quá nhiều diện tích, cần sửa bố cục và đối chiếu osu! trước khi coi là đạt.
- Lần kiểm tra mới nhất `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
  --console=plain` và `git diff --check` thành công. Chưa xác minh đầy đủ
  hiệu ứng, màu/kích thước cột, ảnh sân hai bên, font, thứ tự lớp, animation,
  fallback và tương thích với nhiều skin; không tuyên bố skin giống hoàn toàn
  osu!.

## Checklist thực hiện

- [ ] Khảo sát đầy đủ luồng hiện tại, các phụ thuộc, dữ liệu điểm đã lưu và
  phạm vi thực tế của ruleset tham chiếu; ghi rõ những khác biệt quan trọng.
- [x] Chốt quy tắc tính điểm và cách xử lý điểm cũ, cùng phạm vi mods/replay.
- [ ] Xác định và thay thế sạch các file thực sự thuộc runtime gameplay; giữ
  các hợp đồng kết nối thư viện, cài đặt, audio, kết quả và lưu trữ tương thích.
- [ ] Xây lại parse chart Mania, timing, note/hold, cột và hitsound; báo lỗi
  rõ ràng với dữ liệu không hợp lệ.
- [ ] Xây lại đồng hồ, đồng bộ audio, input đa chạm, pause/resume và kết thúc.
- [ ] Xây lại judgement, hold break, combo, accuracy, điểm, rank và kết quả
  theo quy tắc đã chọn; bảo vệ tính toàn vẹn dữ liệu điểm cũ.
- [ ] Tách phiên bản luật trong cả leaderboard, personal best, lọc/sắp xếp và
  backup/restore; bảo toàn lịch sử cũ, kiểm thử nâng cấp từ schema hiện tại.
- [ ] Xây lại cách vẽ gameplay và trạng thái playfield, bao gồm portrait,
  landscape và 3D; giữ hình học/chuyển động 3D hiện tại.
- [ ] Tạo mục Skin có thể mở rộng như Sort/Group, nút nhập `.osk` ở trên,
  danh sách skin bên dưới và dấu tích cho lựa chọn hiện tại.
- [ ] Nhập `.osk` an toàn, có thông báo lỗi; hỗ trợ `skin.ini`, texture và
  fallback phù hợp cho số phím; lưu lựa chọn qua lần khởi động lại.
- [ ] Vẽ skin cho note, hold và phím theo layout 2D/3D; kiểm tra texture không
  làm thay đổi phép chiếu 3D hoặc thời điểm hit.
- [ ] Kiểm thử tập trung parser, timing, judgement/hold, score, đa chạm,
  nhập skin lỗi và chọn/lưu/khôi phục skin.
- [ ] Build ứng dụng; chạy kiểm thử có sẵn và kiểm thử chức năng trên thiết bị
  hoặc giả lập nếu có; ghi rõ phần chưa xác minh.
- [ ] Đối chiếu từng mục và chỉ đánh dấu hoàn thành khi có bằng chứng; xác nhận
  lại toàn bộ checklist cuối cùng.
