import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SelectedFile } from '../../components/SelectedFile';
import { Workspace } from './Workspace';
import type { Capabilities } from '../../lib/api';

function jsonResponse(value: unknown): Response {
  return new Response(JSON.stringify(value), {
    headers: { 'Content-Type': 'application/json' },
  });
}

const baseCapabilities: Capabilities = {
  features: {},
  max_upload_bytes: 5_242_880,
  model_benchmark_status: 'not_measured',
  ocr_ready: true,
  provider_mode: 'tesseract',
  supported_schemas: [],
  upload_media_types: ['image/png', 'image/jpeg', 'application/pdf'],
};

const sampleItems = [
  {
    document_id: 'doc-1',
    document_type: 'hoa_don',
    filename: 'hoa_don_001.png',
    data_origin: 'synthetic',
    input_sha256: 'a'.repeat(64),
    image_width: 200,
    image_height: 200,
    created_at: '2026-11-10T00:00:00Z',
    latest_run_id: 'run-1',
    status: 'succeeded',
    review_status: 'confirmed',
  },
  {
    document_id: 'doc-2',
    document_type: 'don_de_nghi',
    filename: 'don_de_nghi_002.pdf',
    data_origin: 'sample',
    input_sha256: 'b'.repeat(64),
    image_width: 300,
    image_height: 400,
    created_at: '2026-11-11T00:00:00Z',
    latest_run_id: 'run-2',
    status: 'failed',
    review_status: null,
  },
];

function stubWorkspaceFetch(options?: {
  onDocumentsQuery?: (params: URLSearchParams) => void;
  holdDocuments?: Promise<Response>;
}) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string) => {
      const { pathname, searchParams } = new URL(url, 'http://localhost');
      if (pathname === '/api/v1/document-schemas') return jsonResponse([]);
      if (pathname === '/api/v1/insights') {
        return jsonResponse({
          documents: 2,
          completed_runs: 1,
          confirmed_documents: 1,
          corrected_fields: 3,
          notice: 'Thống kê vận hành mẫu.',
        });
      }
      if (pathname === '/api/v1/documents') {
        options?.onDocumentsQuery?.(searchParams);
        if (options?.holdDocuments) return options.holdDocuments;
        const status = searchParams.get('status');
        const items = status ? sampleItems.filter((item) => item.status === status) : sampleItems;
        return jsonResponse({ items, total: items.length, limit: 10, offset: 0 });
      }
      throw new Error(`Unexpected request: ${pathname}`);
    }),
  );
}

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe('Workspace modern upload and document list', () => {
  it('activates dropzone state on drag events and selects a dropped file', async () => {
    stubWorkspaceFetch();
    const { container } = render(
      <Workspace capabilities={baseCapabilities} onUnsavedChange={vi.fn()} />,
    );
    await screen.findByText('hoa_don_001.png');

    const dropzone = container.querySelector('.file-picker') as HTMLLabelElement;
    expect(dropzone).toHaveAttribute('data-drag-active', 'false');
    expect(within(dropzone).getByText('PDF 1 trang')).toBeInTheDocument();

    fireEvent.dragEnter(dropzone);
    expect(dropzone).toHaveAttribute('data-drag-active', 'true');
    expect(within(dropzone).getByText('Thả tệp vào đây để tải lên')).toBeInTheDocument();

    fireEvent.dragLeave(dropzone);
    expect(dropzone).toHaveAttribute('data-drag-active', 'false');

    const droppedFile = new File(['png-bytes'], 'dropped-invoice.png', { type: 'image/png' });
    fireEvent.dragOver(dropzone, { dataTransfer: { files: [droppedFile] } });
    expect(dropzone).toHaveAttribute('data-drag-active', 'true');

    fireEvent.drop(dropzone, { dataTransfer: { files: [droppedFile] } });
    expect(dropzone).toHaveAttribute('data-drag-active', 'false');
    expect(screen.getByRole('group', { name: 'Tệp đã chọn' })).toHaveTextContent(
      'dropped-invoice.png',
    );
    expect(screen.getByRole('status', { name: 'Trạng thái chọn tệp' })).toHaveTextContent(
      'Đã chọn tệp dropped-invoice.png',
    );
  });

  it('creates and revokes object URLs for image thumbnails and shows PDF badge without object URL', () => {
    const createUrl = vi
      .spyOn(URL, 'createObjectURL')
      .mockReturnValueOnce('blob:first-image')
      .mockReturnValueOnce('blob:second-image');
    const revokeUrl = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});

    const pngFile = new File(['a'.repeat(2048)], 'invoice.png', { type: 'image/png' });
    const jpegFile = new File(['b'.repeat(4096)], 'scan.jpg', { type: 'image/jpeg' });
    const pdfFile = new File(['%PDF-1.4'], 'form.pdf', { type: 'application/pdf' });

    const { rerender, unmount } = render(
      <SelectedFile file={pngFile} disabled={false} onClear={vi.fn()} />,
    );
    expect(createUrl).toHaveBeenCalledTimes(1);
    expect(createUrl).toHaveBeenCalledWith(pngFile);
    const firstImg = screen.getByRole('img', { name: 'Xem trước invoice.png' });
    expect(firstImg).toHaveAttribute('src', 'blob:first-image');
    expect(screen.getByRole('group', { name: 'Tệp đã chọn' })).toHaveTextContent('PNG');
    expect(screen.getByRole('group', { name: 'Tệp đã chọn' })).toHaveTextContent('2 KiB');

    rerender(<SelectedFile file={jpegFile} disabled={false} onClear={vi.fn()} />);
    expect(revokeUrl).toHaveBeenCalledWith('blob:first-image');
    expect(createUrl).toHaveBeenCalledTimes(2);
    expect(screen.getByRole('img', { name: 'Xem trước scan.jpg' })).toHaveAttribute(
      'src',
      'blob:second-image',
    );

    rerender(<SelectedFile file={pdfFile} disabled={false} onClear={vi.fn()} />);
    expect(revokeUrl).toHaveBeenCalledWith('blob:second-image');
    expect(createUrl).toHaveBeenCalledTimes(2);
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
    expect(screen.getByRole('group', { name: 'Tệp đã chọn' })).toHaveTextContent('PDF');

    unmount();
    expect(revokeUrl).toHaveBeenCalledTimes(2);
  });

  it('filters documents client-side by filename search and clears search results', async () => {
    stubWorkspaceFetch();
    render(<Workspace capabilities={baseCapabilities} onUnsavedChange={vi.fn()} />);
    await screen.findByText('hoa_don_001.png');

    const searchInput = screen.getByRole('searchbox', { name: 'Tìm theo tên tệp' });
    fireEvent.change(searchInput, { target: { value: 'don_de_nghi' } });

    expect(screen.queryByText('hoa_don_001.png')).not.toBeInTheDocument();
    expect(screen.getByText('don_de_nghi_002.pdf')).toBeVisible();

    fireEvent.change(searchInput, { target: { value: 'khong-ton-tai' } });
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
    expect(screen.getByText(/Không tìm thấy tài liệu khớp/)).toBeVisible();

    fireEvent.click(screen.getByRole('button', { name: 'Xóa từ khóa tìm kiếm' }));
    expect(searchInput).toHaveValue('');
    expect(screen.getByText('hoa_don_001.png')).toBeVisible();
    expect(screen.getByText('don_de_nghi_002.pdf')).toBeVisible();
  });

  it('keeps quick status filter chips synced with the status select control', async () => {
    const requestedStatuses: Array<string | null> = [];
    stubWorkspaceFetch({
      onDocumentsQuery: (params) => requestedStatuses.push(params.get('status')),
    });
    render(<Workspace capabilities={baseCapabilities} onUnsavedChange={vi.fn()} />);
    await screen.findByText('hoa_don_001.png');

    const chipGroup = screen.getByRole('group', { name: 'Lọc nhanh theo trạng thái' });
    const statusSelect = screen.getByRole('combobox', { name: 'Trạng thái' });

    const allChip = within(chipGroup).getByRole('button', { name: 'Tất cả' });
    const failedChip = within(chipGroup).getByRole('button', { name: 'Xử lý lỗi' });
    const succeededChip = within(chipGroup).getByRole('button', { name: 'Đã xử lý' });

    expect(allChip).toHaveAttribute('aria-pressed', 'true');
    expect(failedChip).toHaveAttribute('aria-pressed', 'false');

    fireEvent.click(failedChip);
    await waitFor(() => {
      expect(failedChip).toHaveAttribute('aria-pressed', 'true');
    });
    expect(statusSelect).toHaveValue('failed');
    expect(screen.queryByText('hoa_don_001.png')).not.toBeInTheDocument();
    expect(screen.getByText('don_de_nghi_002.pdf')).toBeVisible();

    fireEvent.change(statusSelect, { target: { value: 'succeeded' } });
    await waitFor(() => {
      expect(succeededChip).toHaveAttribute('aria-pressed', 'true');
    });
    expect(failedChip).toHaveAttribute('aria-pressed', 'false');
    expect(screen.getByText('hoa_don_001.png')).toBeVisible();
    expect(screen.queryByText('don_de_nghi_002.pdf')).not.toBeInTheDocument();
    expect(requestedStatuses).toEqual([null, 'failed', 'succeeded']);
  });

  it('renders skeleton loading rows while documents are loading', async () => {
    let resolveDocuments!: (value: Response) => void;
    const holdDocuments = new Promise<Response>((resolve) => {
      resolveDocuments = resolve;
    });
    stubWorkspaceFetch({ holdDocuments });

    render(<Workspace capabilities={baseCapabilities} onUnsavedChange={vi.fn()} />);
    const skeletonStatus = screen.getByRole('status', { name: 'Đang tải danh sách tài liệu' });
    expect(skeletonStatus).toBeVisible();
    expect(skeletonStatus.querySelectorAll('.document-skeleton-row')).toHaveLength(4);

    resolveDocuments(jsonResponse({ items: sampleItems, total: 2, limit: 10, offset: 0 }));
    await screen.findByText('hoa_don_001.png');
    expect(
      screen.queryByRole('status', { name: 'Đang tải danh sách tài liệu' }),
    ).not.toBeInTheDocument();
  });
});
