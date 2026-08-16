# QUY TẮC LÀM VIỆC — AppPhoneShop

## Ràng buộc chi phí — ƯU TIÊN CAO NHẤT
- Đây là đồ án demo, **không vận hành thương mại**. Mục tiêu: đủ chức năng và giao diện như một app thông thường.
- **KHÔNG dùng bất kỳ dịch vụ nào cần Blaze plan**, bây giờ và về sau. Giữ nguyên Firebase Spark.
- Cấm: nâng Blaze · `firebase deploy --only functions` · `firebase deploy` trần · Cloud Storage · Cloud Scheduler (scheduled function).
- Dùng được (free): Firestore + rules + indexes · Auth · FCM · Crashlytics · Analytics · Hosting · script Node chạy tay bằng Admin SDK · toàn bộ code Android.
- Khi một phase đòi dịch vụ trả phí → **BÁO TRƯỚC và đề xuất phương án miễn phí tương đương**, không tự làm rồi để đó không chạy được.
- Roadmap đang theo: [ROADMAP-V2-KHONG-TON-PHI.md](ROADMAP-V2-KHONG-TON-PHI.md)

## Ưu tiên khi cân nhắc đánh đổi
Chức năng và giao diện > tối ưu hạ tầng. Chạy được, nhìn được, demo được là đạt.

## Skill thiết kế giao diện
Khi làm frontend web (BREEZE/HOG hoặc trang tài liệu HTML), đọc
[.claude/skills/taste-skill/skills/taste-skill/SKILL.md](.claude/skills/taste-skill/skills/taste-skill/SKILL.md).
Đây là submodule, còn 12 skill khác trong cùng thư mục `skills/`.
Lưu ý: bộ skill này viết cho web (Tailwind/CSS), **không áp cho layout Android XML** của app này.

## Atomic phase-gate
- Mỗi lần chỉ thực hiện ĐÚNG MỘT phase. Không gộp phase.
- Kết thúc mỗi phase: DỪNG LẠI, in ra danh sách file đã đổi + tóm tắt 3 dòng, chờ tôi review.
- Không tự ý chuyển sang phase tiếp theo khi chưa được duyệt.

## Trước khi sửa
- Đọc file liên quan TRƯỚC khi sửa. Không đoán nội dung file.
- Nếu phát hiện phase làm hỏng chức năng khác → BÁO TRƯỚC, không tự sửa lan man.

## Sau khi sửa
- Chạy: ./gradlew assembleDebug
- Build fail → sửa cho pass rồi mới dừng.
- Không xoá file ngoài danh sách được liệt kê trong phase.

## Code style
- Java, ViewBinding (không dùng findViewById cho code mới).
- Comment tiếng Việt cho logic nghiệp vụ, tên biến/hàm tiếng Anh.
- Không hardcode chuỗi hiển thị — đưa vào strings.xml.
- Không hardcode secret/API key trong code Android.

## Git
- Mỗi phase = 1 commit. Message tiếng Việt, mô tả rõ thay đổi.
- Không commit google-services.json, local.properties, file .env.
