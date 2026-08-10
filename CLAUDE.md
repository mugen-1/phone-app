# QUY TẮC LÀM VIỆC — AppPhoneShop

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
