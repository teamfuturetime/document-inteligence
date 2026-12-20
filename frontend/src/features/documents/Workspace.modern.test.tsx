import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SelectedFile } from '../../components/SelectedFile';
import { Workspace } from './Workspace';
import type { Capabilities } from '../../lib/api';
import type { DocumentDetail } from './api';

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

const sampleDetail: DocumentDetail = {
  document_id: 'doc-1',
  document_type: 'hoa_don',
  filename: 'hoa_don_001.png',
  data_origin: 'synthetic',
  input_sha256: 'a'.repeat(64),
  image_width: 400,
  image_height: 600,
  created_at: '2026-11-10T00:00:00Z',
  latest_run_id: 'run-1',
  status: 'succeeded',
  image_url: '/api/v1/documents/doc-1/source',
  is_latest_run: true,
  definitions: [
    { field_id: 'seller_name', label: 'Đơn vị bán hàng', value_type: 'text', required: true },
    { field_id: 'invoice_number', label: 'Số hóa đơn', value_type: 'text', required: true },
  ],
  run: {
    run_id: 'run-1',
    status: 'succeeded',
    created_at: '2026-11-10T00:00:00Z',
    fields: [
      {
        field_id: 'seller_name',
        raw_value: 'Công ty Mẫu',
        normalized_value: 'Công ty Mẫu',
        observation: 'found',
        evidence_span_ids: ['span-1'],
        confidence: {
          method: 'heuristic',
          policy_version: 'unit-test-explicit',
          score: 0.92,
          ocr_score: 0.92,
        },
      },
      {
        field_id: 'invoice_number',
        raw_value: '0012345',
        normalized_value: '0012345',
        observation: 'found',
        evidence_span_ids: ['span-2'],
        confidence: {
          method: 'heuristic',
          policy_version: 'unit-test-explicit',
          score: 0.88,
          ocr_score: 0.88,
        },
      },
    ],
    spans: [
      {
        span_id: 'span-1',
        text: 'Công ty Mẫu',
        page_index: 0,
        box: [20, 40, 180, 70],
        ocr_score: 0.92,
      },
      {
        span_id: 'span-2',
        text: '0012345',
        page_index: 0,
        box: [220, 90, 340, 120],
        ocr_score: 0.88,
      },
    ],
  },
  review: {
    revision: 1,
    review_status: 'draft',
    saved_at: '2026-11-10T00:00:00Z',
    fields: {
      seller_name: { is_reviewed: false, reviewed_value: null },
      invoice_number: { is_reviewed: false, reviewed_value: null },
    },
    effective_data: {
      seller_name: 'Công ty Mẫu',
      invoice_number: '0012345',
    },
    validation_issues: [],
  },
};

function stubWorkspaceFetch(options?: {
  onDocumentsQuery?: (params: URLSearchParams) => void;
  documents?: typeof sampleItems;
  holdDocuments?: Promise<Response>;
  detail?: DocumentDetail;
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
        const documents = options?.documents ?? sampleItems;
        const items = status ? documents.filter((item) => item.status === status) : documents;
        const offset = Number(searchParams.get('offset'));
        const limit = Number(searchParams.get('limit'));
        return jsonResponse({
          items: items.slice(offset, offset + limit),
          total: items.length,
          limit,
          offset,
        });
      }
      if (pathname === '/api/v1/documents/doc-1' && options?.detail) {
        return jsonResponse(options.detail);
      }
      if (pathname === '/api/v1/documents/doc-1/history' && options?.detail) {
        return jsonResponse({ runs: [], events: [] });
      }
      throw new Error(`Unexpected request: ${pathname}`);
    }),
  );
}

afterEach(() => {
  window.localStorage.clear();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe('Workspace modern upload and document list', () => {
  it('activates dropzone state on drag events and selects a dropped file', async () => {
    stubWorkspaceFetch();
    const { container } = render(
      <Workspace capabilities={baseCapabilities} onUnsavedChange={vi.fn()} />,
    );
    expect(screen.queryByRole('searchbox')).not.toBeInTheDocument();

    const dropzone = container.querySelector('.file-picker') as HTMLLabelElement;
    expect(dropzone).toHaveAttribute('data-drag-active', 'false');
    expect(within(dropzone).getByText('Kéo thả hoặc chọn tệp')).toBeInTheDocument();
    expect(within(dropzone).getByText(/PNG, JPEG, PDF 1 trang · Tối đa/)).toBeInTheDocument();

    fireEvent.dragEnter(dropzone);
    expect(dropzone).toHaveAttribute('data-drag-active', 'true');
    expect(within(dropzone).getByText('Thả tệp tại đây')).toBeInTheDocument();

    fireEvent.dragLeave(dropzone);
    expect(dropzone).toHaveAttribute('data-drag-active', 'false');

    const droppedFile = new File(['png-bytes'], 'dropped-invoice.png', { type: 'image/png' });
    fireEvent.dragOver(dropzone, { dataTransfer: { files: [droppedFile] } });
    expect(dropzone).toHaveAttribute('data-drag-active', 'true');

    fireEvent.drop(dropzone, { dataTransfer: { files: [droppedFile] } });
    expect(dropzone).toHaveAttribute('data-drag-active', 'false');
    expect(within(dropzone).getByText('Chọn tệp khác')).toBeInTheDocument();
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
    fireEvent.click(screen.getByRole('button', { name: 'Tài liệu của tôi' }));
    await screen.findByText('hoa_don_001.png');

    const searchInput = screen.getByRole('searchbox', { name: 'Tìm theo tên tệp trong trang này' });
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

  it('keeps the query and pagination when only document 11 matches', async () => {
    const documents = Array.from({ length: 11 }, (_, index) => ({
      ...sampleItems[0],
      document_id: `doc-${index + 1}`,
      filename: `invoice-${index + 1}.png`,
    }));
    stubWorkspaceFetch({ documents });
    render(<Workspace capabilities={baseCapabilities} onUnsavedChange={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: 'Tài liệu của tôi' }));
    await screen.findByText('invoice-1.png');
    const search = screen.getByRole('searchbox', { name: /Tìm theo tên tệp/ });
    fireEvent.change(search, { target: { value: 'invoice-11' } });
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Trang sau' }));
    expect(await screen.findByText('invoice-11.png')).toBeVisible();
    expect(search).toHaveValue('invoice-11');
    fireEvent.click(screen.getByRole('button', { name: 'Trang trước' }));
    expect(await screen.findByText(/Không tìm thấy tài liệu khớp/)).toBeVisible();
    expect(search).toHaveValue('invoice-11');
  });

  it('keeps quick status filter chips synced with the status select control', async () => {
    const requestedStatuses: Array<string | null> = [];
    stubWorkspaceFetch({
      onDocumentsQuery: (params) => requestedStatuses.push(params.get('status')),
    });
    render(<Workspace capabilities={baseCapabilities} onUnsavedChange={vi.fn()} />);
    fireEvent.click(screen.getByRole('button', { name: 'Tài liệu của tôi' }));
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
    fireEvent.click(screen.getByRole('button', { name: 'Tài liệu của tôi' }));
    const skeletonStatus = screen.getByRole('status', { name: 'Đang tải danh sách tài liệu' });
    expect(skeletonStatus).toBeVisible();
    expect(skeletonStatus.querySelectorAll('.document-skeleton-row')).toHaveLength(4);

    resolveDocuments(jsonResponse({ items: sampleItems, total: 2, limit: 10, offset: 0 }));
    await screen.findByText('hoa_don_001.png');
    expect(
      screen.queryByRole('status', { name: 'Đang tải danh sách tài liệu' }),
    ).not.toBeInTheDocument();
  });

  it('updates the active field indicator when clicking an evidence box in SourcePreview', async () => {
    stubWorkspaceFetch({ detail: sampleDetail });
    const { container } = render(
      <Workspace capabilities={baseCapabilities} onUnsavedChange={vi.fn()} />,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tài liệu của tôi' }));
    await screen.findByText('hoa_don_001.png');

    const firstRow = screen.getByRole('row', { name: /hoa_don_001\.png/ });
    fireEvent.click(within(firstRow).getByRole('button', { name: 'Mở tài liệu' }));

    await screen.findByRole('region', { name: 'Đối chiếu ảnh nguồn' });
    const evidenceFocus = container.querySelector('.evidence-focus') as HTMLElement;
    expect(evidenceFocus).toHaveTextContent('Đang đối chiếu: Đơn vị bán hàng');
    expect(
      screen.getByRole('img', { name: 'Bằng chứng OCR: Đơn vị bán hàng' }),
    ).toBeInTheDocument();

    const sellerInput = screen.getByRole('textbox', { name: 'Đơn vị bán hàng *' });
    fireEvent.change(sellerInput, { target: { value: 'Công ty Đã Sửa' } });
    expect(sellerInput).toHaveValue('Công ty Đã Sửa');

    const invoiceEvidenceBox = screen.getByRole('button', { name: 'Chọn trường Số hóa đơn' });
    fireEvent.click(invoiceEvidenceBox);

    expect(evidenceFocus).toHaveTextContent('Đang đối chiếu: Số hóa đơn');
    expect(screen.getByRole('img', { name: 'Bằng chứng OCR: Số hóa đơn' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Chọn trường Đơn vị bán hàng' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Tài liệu của tôi' }));
    expect(await screen.findByText(/trước khi chuyển trang/)).toBeVisible();
    expect(screen.queryByRole('searchbox')).not.toBeInTheDocument();
    expect(sellerInput).toHaveValue('Công ty Đã Sửa');
  });
});
it('restores library filters when returning from a document', async () => {
  stubWorkspaceFetch({ detail: sampleDetail });
  render(<Workspace capabilities={baseCapabilities} onUnsavedChange={vi.fn()} />);
  const enter = () => fireEvent.click(screen.getByRole('button', { name: 'Tài liệu của tôi' }));
  enter();
  await screen.findByText('hoa_don_001.png');
  fireEvent.click(screen.getByRole('button', { name: 'Đã xử lý' }));
  fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'Hóa đơn' } });
  fireEvent.click(await screen.findByRole('button', { name: 'Mở tài liệu' }));
  await screen.findByRole('region', { name: 'Đối chiếu ảnh nguồn' });
  enter();
  expect(screen.getByRole('searchbox')).toHaveValue('Hóa đơn');
  expect(screen.getByRole('button', { name: 'Đã xử lý' })).toHaveAttribute('aria-pressed', 'true');
  expect(await screen.findByRole('row', { name: /hoa_don_001/ })).toHaveAttribute(
    'aria-selected',
    'true',
  );
});
it('retries a failed list request while keeping the selected upload', async () => {
  let requests = 0;
  stubWorkspaceFetch({
    onDocumentsQuery: () => {
      if (++requests === 1) throw new Error('offline');
    },
  });
  const { container } = render(
    <Workspace capabilities={baseCapabilities} onUnsavedChange={vi.fn()} />,
  );
  fireEvent.change(container.querySelector('input[type=file]')!, {
    target: { files: [new File(['sample'], 'selected.png', { type: 'image/png' })] },
  });
  fireEvent.click(screen.getByRole('button', { name: 'Tài liệu của tôi' }));
  fireEvent.click(await screen.findByRole('button', { name: 'Tải lại danh sách' }));
  await screen.findByText('hoa_don_001.png');
  expect(requests).toBe(2);
  fireEvent.click(screen.getByRole('button', { name: 'Tài liệu mới' }));
  expect(screen.getByRole('group', { name: 'Tệp đã chọn' })).toHaveTextContent('selected.png');
  expect(screen.getByRole('button', { name: 'Xử lý' })).toBeEnabled();
});
