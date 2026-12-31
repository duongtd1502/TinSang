# Tin Sáng

App Android cá nhân: ba lần mỗi ngày (7:00, 12:00, 17:00) lấy tin từ RSS, mỗi lần chọn tối đa 12 tin mới thuộc 4 chủ đề (tài chính cá nhân, AI, chính sách, bóng đá), cho AI đọc bài gốc và tóm tắt theo ba câu hỏi: chuyện gì, vì sao, ảnh hưởng gì tới mình. Có widget và lịch xem lại các ngày trước.

- Khóa API nhập trong app, mã hóa bằng Android Keystore. Không có khóa nào trong repo này.
- Nội dung tóm tắt chỉ để tự đọc, luôn ghi nguồn và dẫn về bài gốc.

## Sửa gì ở đâu

- Nguồn RSS, số tin mỗi mảng, cách nhận ra tin Man United: `News.java`
- Tên model AI: `Ai.java`
- Lời dặn AI khi chọn và tóm tắt: cuối `Maker.java`
- Giao diện: `app/src/main/assets`
- Thông báo khi có tin mới: `Notify.java`
- Lấy lại tin, giữ tin đã đọc: `Slots.replace`, `Fetch.workRedo`; file lưu và mục lục: `Days.java`

## Build và phát hành

Mỗi lần đẩy lên `main`, GitHub Actions chạy kiểm tra rồi build:

- **Bản thử** (`TinSang-thu.apk`): cài song song, không tự cập nhật, khóa ký đổi mỗi lần build nên chỉ để xem thử.
- **Bản chính** (`TinSang.apk` + `update.json`): cần secret `TINSANG_SIGNING` dạng `mật-khẩu:nội-dung-p12-dạng-base64`, alias `tinsang`.

Ra bản mới: tăng `versionCode` và `versionName` trong `app/build.gradle`, sửa `RELEASE_NOTES.md`, đẩy lên `main`.
