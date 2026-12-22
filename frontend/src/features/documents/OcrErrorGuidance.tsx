import { Icon } from '../../components/Icon';

const guidance: Record<string, string> = {
  GEMINI_QUOTA: 'Đã hết lượt xử lý trên server. Vui lòng thử lại sau.',
  GEMINI_NETWORK: 'Không kết nối được với server. Hãy kiểm tra mạng rồi thử lại.',
  GEMINI_TIMEOUT: 'Server phản hồi quá chậm. Vui lòng thử lại sau.',
  GEMINI_AUTH: 'Chưa có quyền xử lý trên server. Hãy liên hệ người quản lý.',
  GEMINI_INVALID_RESPONSE: 'Chưa đọc được hóa đơn. Hãy thử ảnh rõ hơn.',
  GEMINI_TRUNCATED: 'Chưa đọc được hết nội dung. Hãy thử lại.',
  GEMINI_BLOCKED: 'Server từ chối xử lý nội dung này.',
  GEMINI_UNAVAILABLE: 'Server tạm thời không khả dụng.',
  GEMINI_CONFIG_CHANGED: 'Dịch vụ đã thay đổi. Bấm Xử lý lại để tiếp tục.',
  GEMINI_MODEL_UNAVAILABLE: 'Dịch vụ này tạm thời không khả dụng.',
  GEMINI_INVALID_MODEL: 'Model đã chọn không còn khả dụng. Hãy chọn model khác hoặc tải lại trang.',
  GEMINI_BAD_REQUEST: 'Server không xử lý được tệp. Hãy kiểm tra định dạng ảnh.',
  PROVIDER_UNAVAILABLE: 'Dịch vụ chưa sẵn sàng. Vui lòng thử lại sau.',
  MODEL_HASH_MISMATCH: 'Dịch vụ cần được cập nhật. Hãy liên hệ người quản lý.',
  INPUT_CHANGED: 'Tệp gốc đã thay đổi. Hãy chọn lại tệp.',
  PROCESSING_INTERRUPTED: 'Quá trình xử lý bị gián đoạn. Bấm Xử lý lại để tiếp tục.',
  PROCESSING_TIMEOUT: 'Xử lý mất quá nhiều thời gian. Hãy thử lại hoặc chọn tệp nhỏ hơn.',
  INVALID_OCR_OUTPUT: 'Kết quả không hợp lệ. Hãy thử lại với ảnh rõ hơn.',
  PROVIDER_FAILED: 'Không đọc được nội dung. Hãy kiểm tra tệp rồi thử lại.',
  INVALID_DOCUMENT: 'Không đọc được tài liệu. Hãy chọn tệp khác.',
  UNSUPPORTED_MEDIA_TYPE: 'Hãy chọn ảnh PNG/JPEG hoặc PDF một trang.',
  INVALID_PDF: 'Không đọc được PDF. Hãy chọn tệp khác.',
  PDF_ENCRYPTED: 'Hãy chọn PDF một trang không mã hóa.',
  PDF_PAGE_COUNT: 'PDF phải có đúng một trang.',
  FILE_TOO_LARGE: 'Tệp vượt giới hạn dung lượng. Hãy chọn tệp nhỏ hơn.',
  IMAGE_TOO_LARGE: 'Ảnh quá lớn. Hãy giảm kích thước ảnh rồi thử lại.',
  UNSUPPORTED_SCHEMA: 'Loại tài liệu này chưa được hỗ trợ.',
  PROCESSING_FAILED: 'Có lỗi xử lý tài liệu. Vui lòng thử lại.',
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
        <strong className="ocr-error-title">Chưa thể xử lý tài liệu</strong>
        <p>
          {code && Object.hasOwn(guidance, code)
            ? guidance[code]
            : 'Chưa xác định được nguyên nhân. Hãy liên hệ người quản lý.'}
        </p>
        <p className="ocr-error-note">Bản đã lưu vẫn được giữ nguyên.</p>
        {requestId && /^[a-zA-Z0-9_-]{1,128}$/.test(requestId) && (
          <p className="ocr-error-request">
            Mã yêu cầu hỗ trợ: <code>{requestId}</code>
          </p>
        )}
      </div>
    </div>
  );
}
