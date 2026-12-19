import { Icon } from '../../components/Icon';

const guidance: Record<string, string> = {
  GEMINI_QUOTA: 'Đã hết hạn mức Google. Kiểm tra quota trước khi chạy lại.',
  GEMINI_NETWORK: 'Không kết nối được Google. Kiểm tra mạng rồi chạy lại.',
  GEMINI_TIMEOUT: 'Google phản hồi quá chậm. Thử lại sau.',
  GEMINI_AUTH: 'Khóa API không hợp lệ hoặc thiếu quyền. Kiểm tra .env.gemini.',
  GEMINI_INVALID_RESPONSE: 'Kết quả chưa đúng cấu trúc hóa đơn. Kiểm tra ảnh và model.',
  GEMINI_TRUNCATED: 'Phản hồi bị cắt. Kiểm tra giới hạn token.',
  GEMINI_BLOCKED: 'Google từ chối xử lý nội dung này.',
  GEMINI_UNAVAILABLE: 'Dịch vụ Google tạm thời không khả dụng.',
  GEMINI_CONFIG_CHANGED: 'Cấu hình model đã thay đổi. Hãy xác nhận lại khi chạy OCR.',
  GEMINI_MODEL_UNAVAILABLE: 'Model không khả dụng. Kiểm tra tên model trong .env.gemini.',
  GEMINI_BAD_REQUEST: 'Google từ chối yêu cầu. Kiểm tra model và định dạng ảnh.',
  PROVIDER_UNAVAILABLE:
    'OCR chưa sẵn sàng. Nhờ người quản lý kiểm tra Tesseract và model vie/eng theo README. Sau khi khắc phục, chọn Chạy OCR lại.',
  MODEL_HASH_MISMATCH:
    'Model OCR không đúng phiên bản. Nhờ người quản lý kiểm tra checksum và cài lại model đã pin theo README trước khi chạy lại.',
  INPUT_CHANGED:
    'Tệp nguồn đã thay đổi so với bản lưu. Chạy lại trên bản này sẽ không khắc phục được. Giữ bản nháp, nhờ người quản lý kiểm tra hoặc tự chọn tải lên tệp gốc thành tài liệu mới.',
  PROCESSING_INTERRUPTED:
    'OCR bị gián đoạn khi ứng dụng dừng. Sau khi ứng dụng ổn định, chọn Chạy OCR lại để tạo lần xử lý mới.',
  PROCESSING_TIMEOUT:
    'OCR vượt thời gian xử lý. Thử ảnh rõ nét hoặc PDF một trang có kích thước nhỏ hơn trong giới hạn tải lên; hoặc chọn Chạy OCR lại. Nếu lặp lại, nhờ người quản lý kiểm tra tài nguyên.',
  INVALID_OCR_OUTPUT:
    'Kết quả OCR không hợp lệ. Chọn Chạy OCR lại; nếu lỗi lặp lại, nhờ người quản lý kiểm tra engine và model.',
  PROVIDER_FAILED:
    'Engine OCR không xử lý được tài liệu. Kiểm tra tệp có đọc được và chọn Chạy OCR lại; nếu vẫn lỗi, nhờ người quản lý kiểm tra engine.',
  INVALID_DOCUMENT:
    'Không đọc được tài liệu. Giữ bản nháp và tự chọn tải lên ảnh PNG/JPEG hoặc PDF một trang hợp lệ thành tài liệu mới.',
  UNSUPPORTED_MEDIA_TYPE:
    'Định dạng tệp chưa được hỗ trợ. Tự chọn ảnh PNG/JPEG hoặc PDF một trang hợp lệ. Chỉ đổi phần mở rộng không chuyển đổi định dạng.',
  INVALID_PDF: 'Không đọc được PDF. Tự chọn bản PDF một trang hợp lệ hoặc ảnh PNG/JPEG.',
  PDF_ENCRYPTED: 'PDF có mã hóa. Tự chọn bản PDF một trang không mã hóa.',
  PDF_PAGE_COUNT: 'PDF phải có đúng một trang. Tự chọn bản PDF một trang phù hợp.',
  FILE_TOO_LARGE:
    'Tệp vượt giới hạn dung lượng. Tự chọn tệp nhỏ hơn trong giới hạn tải lên; tài liệu và bản nháp hiện tại được giữ.',
  IMAGE_TOO_LARGE:
    'Tài liệu vượt giới hạn số điểm ảnh. Tự chọn ảnh hoặc PDF một trang có kích thước nhỏ hơn và giữ tệp gốc để đối chiếu.',
  UNSUPPORTED_SCHEMA:
    'Loại tài liệu chưa được hỗ trợ. Tự chọn loại tài liệu được hỗ trợ khi tải ảnh mới.',
  PROCESSING_FAILED:
    'OCR chưa hoàn tất do lỗi xử lý. Chọn Chạy OCR lại khi đã sẵn sàng; nếu lặp lại, nhờ người quản lý kiểm tra.',
};

export function OcrErrorGuidance({
  code,
  requestId,
}: {
  code?: string | null;
  requestId?: string;
}) {
  return (
    <div className="notice tone-danger ocr-error-card" role="alert" aria-atomic="true">
      <span className="ocr-error-icon" aria-hidden="true">
        <Icon name="alert" size={20} />
      </span>
      <div className="ocr-error-body">
        <strong className="ocr-error-title">Cần xử lý lỗi OCR</strong>
        <p>
          {code && Object.hasOwn(guidance, code)
            ? guidance[code]
            : 'Chưa xác định được lỗi OCR. Giữ bản nháp và nhờ người quản lý kiểm tra trước khi chọn Chạy OCR lại.'}
        </p>
        <p className="ocr-error-note">
          Bản lưu và chỉnh sửa hiện tại được giữ. Hệ thống không tự gửi lại thao tác ghi. Hãy lưu
          hoặc đối chiếu chỉnh sửa trước khi chạy OCR lại.
        </p>
        {requestId && /^[a-zA-Z0-9_-]{1,128}$/.test(requestId) && (
          <p className="ocr-error-request">
            Mã yêu cầu hỗ trợ: <code>{requestId}</code>
          </p>
        )}
      </div>
    </div>
  );
}
