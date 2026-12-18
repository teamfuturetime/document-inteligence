import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { SourcePreview } from './SourcePreview';
import type { DocumentDetail } from './api';

function buildDocument(): DocumentDetail {
  return {
    document_id: 'doc-1',
    document_type: 'hoa_don',
    filename: 'hoa_don_test.png',
    data_origin: 'synthetic',
    input_sha256: 'a'.repeat(64),
    image_width: 400,
    image_height: 600,
    created_at: '2026-10-24T00:00:00Z',
    latest_run_id: 'run-1',
    status: 'succeeded',
    image_url: '/api/v1/documents/doc-1/source',
    is_latest_run: true,
    definitions: [
      { field_id: 'seller_name', label: 'Đơn vị bán hàng', value_type: 'text', required: true },
      { field_id: 'invoice_number', label: 'Số hóa đơn', value_type: 'text', required: true },
      { field_id: 'total_amount', label: 'Tổng tiền', value_type: 'currency', required: true },
    ],
    run: {
      run_id: 'run-1',
      status: 'succeeded',
      created_at: '2026-10-24T00:00:00Z',
      fields: [
        {
          field_id: 'seller_name',
          raw_value: 'Công ty Mẫu',
          normalized_value: 'Công ty Mẫu',
          observation: 'found',
          evidence_span_ids: ['span-1', 'span-2'],
          confidence: {
            method: 'heuristic',
            policy_version: 'unit-test-explicit',
            score: 0.9,
            ocr_score: 0.9,
          },
        },
        {
          field_id: 'invoice_number',
          raw_value: '0012345',
          normalized_value: '0012345',
          observation: 'found',
          evidence_span_ids: ['span-3'],
          confidence: {
            method: 'heuristic',
            policy_version: 'unit-test-explicit',
            score: 0.85,
            ocr_score: 0.85,
          },
        },
        {
          field_id: 'total_amount',
          raw_value: null,
          normalized_value: null,
          observation: 'not_found',
          evidence_span_ids: [],
          confidence: {
            method: 'heuristic',
            policy_version: 'unit-test-explicit',
            score: 0.1,
            ocr_score: null,
          },
        },
      ],
      spans: [
        {
          span_id: 'span-1',
          text: 'Công ty',
          page_index: 0,
          box: [20, 40, 120, 70],
          ocr_score: 0.9,
        },
        { span_id: 'span-2', text: 'Mẫu', page_index: 0, box: [125, 40, 190, 70], ocr_score: 0.9 },
        {
          span_id: 'span-3',
          text: '0012345',
          page_index: 0,
          box: [240, 100, 340, 130],
          ocr_score: 0.85,
        },
      ],
    },
    review: {
      revision: 1,
      review_status: 'draft',
      saved_at: '2026-10-24T00:00:00Z',
      fields: {
        seller_name: { is_reviewed: false, reviewed_value: null },
        invoice_number: { is_reviewed: false, reviewed_value: null },
        total_amount: { is_reviewed: false, reviewed_value: null },
      },
      effective_data: {
        seller_name: 'Công ty Mẫu',
        invoice_number: '0012345',
        total_amount: null,
      },
      validation_issues: [],
    },
  };
}

describe('SourcePreview', () => {
  it('supports extended zoom presets, stepper buttons, fit-to-width, and 100% reset', () => {
    const { container } = render(<SourcePreview document={buildDocument()} active="seller_name" />);
    const select = screen.getByLabelText('Thu phóng') as HTMLSelectElement;
    const zoomOutBtn = screen.getByRole('button', { name: 'Thu nhỏ ảnh' });
    const zoomInBtn = screen.getByRole('button', { name: 'Phóng to ảnh' });
    const fitBtn = screen.getByRole('button', { name: 'Vừa chiều rộng' });
    const resetBtn = screen.getByRole('button', { name: 'Về 100%' });
    const canvas = container.querySelector('.source-canvas') as HTMLDivElement;

    expect(Array.from(select.options).map((option) => option.textContent)).toEqual([
      '75%',
      '100%',
      '125%',
      '150%',
      '200%',
      '250%',
    ]);
    expect(select.value).toBe('1');
    expect(canvas.style.width).toBe('100%');

    fireEvent.click(zoomInBtn);
    expect(select.value).toBe('1.25');
    expect(canvas.style.width).toBe('125%');

    fireEvent.click(zoomInBtn);
    fireEvent.click(zoomInBtn);
    fireEvent.click(zoomInBtn);
    expect(select.value).toBe('2.5');
    expect(zoomInBtn).toBeDisabled();

    fireEvent.change(select, { target: { value: '0.75' } });
    expect(canvas.style.width).toBe('75%');
    expect(zoomOutBtn).toBeDisabled();

    fireEvent.change(select, { target: { value: '1.5' } });
    expect(canvas.style.width).toBe('150%');

    const scrollRegion = screen.getByRole('region', { name: 'Vùng cuộn ảnh nguồn' });
    scrollRegion.scrollLeft = 80;
    scrollRegion.scrollTop = 60;

    fireEvent.click(fitBtn);
    expect(select.value).toBe('1');
    expect(canvas.style.width).toBe('100%');
    expect(scrollRegion.scrollLeft).toBe(0);
    expect(scrollRegion.scrollTop).toBe(0);

    fireEvent.change(select, { target: { value: '2' } });
    expect(canvas.style.width).toBe('200%');
    fireEvent.click(resetBtn);
    expect(select.value).toBe('1');
    expect(canvas.style.width).toBe('100%');
  });

  it('supports keyboard zoom shortcuts when the scroll region is focused', () => {
    render(<SourcePreview document={buildDocument()} active="seller_name" />);
    const select = screen.getByLabelText('Thu phóng') as HTMLSelectElement;
    const scrollRegion = screen.getByRole('region', { name: 'Vùng cuộn ảnh nguồn' });

    scrollRegion.focus();
    expect(scrollRegion).toHaveFocus();

    fireEvent.keyDown(scrollRegion, { key: '+' });
    expect(select.value).toBe('1.25');

    fireEvent.keyDown(scrollRegion, { key: '=' });
    expect(select.value).toBe('1.5');

    fireEvent.keyDown(scrollRegion, { key: '-', ctrlKey: true });
    expect(select.value).toBe('1.5');

    fireEvent.keyDown(scrollRegion, { key: '-' });
    expect(select.value).toBe('1.25');

    fireEvent.keyDown(scrollRegion, { key: '0' });
    expect(select.value).toBe('1');
  });

  it('supports pointer drag-to-pan only when zoomed above 100%', () => {
    render(<SourcePreview document={buildDocument()} active="seller_name" />);
    const select = screen.getByLabelText('Thu phóng');
    const scrollRegion = screen.getByRole('region', { name: 'Vùng cuộn ảnh nguồn' });

    expect(scrollRegion).not.toHaveAttribute('data-pan-ready');
    fireEvent.pointerDown(scrollRegion, { pointerId: 1, button: 0, clientX: 100, clientY: 100 });
    expect(scrollRegion).not.toHaveAttribute('data-panning');

    fireEvent.change(select, { target: { value: '1.5' } });
    expect(scrollRegion).toHaveAttribute('data-pan-ready', 'true');

    scrollRegion.scrollLeft = 50;
    scrollRegion.scrollTop = 40;
    fireEvent.pointerDown(scrollRegion, { pointerId: 1, button: 0, clientX: 100, clientY: 100 });
    fireEvent.pointerMove(scrollRegion, { pointerId: 1, clientX: 98, clientY: 99 });
    expect(scrollRegion).not.toHaveAttribute('data-panning');
    expect(scrollRegion.scrollLeft).toBe(50);
    expect(scrollRegion.scrollTop).toBe(40);

    fireEvent.pointerMove(scrollRegion, { pointerId: 1, clientX: 70, clientY: 85 });
    expect(scrollRegion).toHaveAttribute('data-panning', 'true');
    expect(scrollRegion.scrollLeft).toBe(80);
    expect(scrollRegion.scrollTop).toBe(55);

    fireEvent.pointerUp(scrollRegion, { pointerId: 1 });
    expect(scrollRegion).not.toHaveAttribute('data-panning');
  });

  it('toggles evidence overlays with aria-pressed and hides/restores SVG rects', () => {
    const { container } = render(
      <SourcePreview document={buildDocument()} active="seller_name" onSelectField={vi.fn()} />,
    );
    const toggle = screen.getByRole('button', { name: 'Ẩn vùng bằng chứng' });
    expect(toggle).toHaveAttribute('aria-pressed', 'true');
    expect(
      screen.getByRole('img', { name: 'Bằng chứng OCR: Đơn vị bán hàng' }),
    ).toBeInTheDocument();
    expect(container.querySelectorAll('.source-canvas svg rect')).toHaveLength(3);

    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-pressed', 'false');
    expect(toggle).toHaveTextContent('Hiện vùng bằng chứng');
    expect(screen.queryByRole('img', { name: 'Bằng chứng OCR: Đơn vị bán hàng' })).toBeNull();
    expect(container.querySelectorAll('.source-canvas svg rect')).toHaveLength(0);

    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-pressed', 'true');
    expect(toggle).toHaveTextContent('Ẩn vùng bằng chứng');
    expect(container.querySelectorAll('.source-canvas svg rect')).toHaveLength(3);
  });

  it('renders active and inactive field evidence boxes and calls onSelectField on click or keyboard', () => {
    const onSelectField = vi.fn();
    render(
      <SourcePreview
        document={buildDocument()}
        active="seller_name"
        onSelectField={onSelectField}
      />,
    );

    const activeSvg = screen.getByRole('img', { name: 'Bằng chứng OCR: Đơn vị bán hàng' });
    expect(activeSvg).toHaveAttribute('viewBox', '0 0 400 600');
    expect(activeSvg.querySelectorAll('rect')).toHaveLength(2);

    const inactiveBox = screen.getByRole('button', { name: 'Chọn trường Số hóa đơn' });
    expect(inactiveBox).toHaveAttribute('x', '240');
    expect(inactiveBox).toHaveAttribute('y', '100');
    expect(inactiveBox).toHaveAttribute('width', '100');
    expect(inactiveBox).toHaveAttribute('height', '30');

    fireEvent.click(inactiveBox);
    expect(onSelectField).toHaveBeenCalledWith('invoice_number');

    fireEvent.keyDown(inactiveBox, { key: 'Enter' });
    expect(onSelectField).toHaveBeenCalledTimes(2);
    expect(onSelectField).toHaveBeenLastCalledWith('invoice_number');
  });

  it('suppresses click-to-select immediately after drag-panning', () => {
    const onSelectField = vi.fn();
    render(
      <SourcePreview
        document={buildDocument()}
        active="seller_name"
        onSelectField={onSelectField}
      />,
    );
    fireEvent.change(screen.getByLabelText('Thu phóng'), { target: { value: '1.5' } });
    const scrollRegion = screen.getByRole('region', { name: 'Vùng cuộn ảnh nguồn' });
    const inactiveBox = screen.getByRole('button', { name: 'Chọn trường Số hóa đơn' });

    fireEvent.pointerDown(scrollRegion, { pointerId: 2, button: 0, clientX: 250, clientY: 110 });
    fireEvent.pointerMove(scrollRegion, { pointerId: 2, clientX: 200, clientY: 110 });
    fireEvent.pointerUp(scrollRegion, { pointerId: 2 });
    fireEvent.click(inactiveBox);
    expect(onSelectField).not.toHaveBeenCalled();
  });
});
