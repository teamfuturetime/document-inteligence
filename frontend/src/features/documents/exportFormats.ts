// Add a format only with its implemented backend endpoint and download regressions.
export const exportFormats = [
  { value: 'json', label: 'JSON' },
  { value: 'xlsx', label: 'Excel (XLSX)' },
  { value: 'docx', label: 'Word (DOCX)' },
  { value: 'png', label: 'PNG' },
  { value: 'pptx', label: 'PowerPoint (PPTX)' },
] as const;
export type ExportFormat = (typeof exportFormats)[number]['value'];

export function exportFilename(documentId: string, revision: number, format: ExportFormat) {
  if (!exportFormats.some((item) => item.value === format))
    throw new Error('Định dạng xuất chưa được hỗ trợ.');
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(documentId) || !Number.isSafeInteger(revision) || revision < 1)
    throw new Error('Thông tin phiên bản xuất không hợp lệ.');
  return `document-${documentId}-r${revision}.${format}`;
}
