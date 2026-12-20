import { fireEvent, render, screen } from '@testing-library/react';
import type { ComponentProps } from 'react';
import { expect, it, vi } from 'vitest';
import { ExportControls } from './ExportControls';

function controls(overrides: Partial<ComponentProps<typeof ExportControls>> = {}) {
  const props = {
    buttonRef: { current: null },
    disabled: false,
    downloading: false,
    failed: false,
    onExport: vi.fn(),
    onFormatChange: vi.fn(),
    ...overrides,
  };
  render(<ExportControls {...props} />);
  return props;
}

it('keeps JSON default and passes an explicitly selected Excel format to the caller', () => {
  const props = controls();
  const select = screen.getByRole('combobox', { name: 'Định dạng xuất' });
  expect(select).toHaveValue('json');
  fireEvent.click(screen.getByRole('button', { name: 'Xuất JSON đã xác nhận' }));
  expect(props.onExport).toHaveBeenLastCalledWith('json');
  fireEvent.change(select, { target: { value: 'xlsx' } });
  expect(props.onFormatChange).toHaveBeenCalledOnce();
  expect(props.onExport).toHaveBeenCalledTimes(1);
  fireEvent.click(screen.getByRole('button', { name: 'Xuất Excel (XLSX) đã xác nhận' }));
  expect(props.onExport).toHaveBeenLastCalledWith('xlsx');
});

it.each(['disabled', 'downloading'] as const)('locks selector and action while %s', (state) => {
  const props = controls({ [state]: true });
  const select = screen.getByRole('combobox', { name: 'Định dạng xuất' });
  expect(select).toBeDisabled();
  expect(screen.getByRole('button')).toBeDisabled();
  fireEvent.change(select, { target: { value: 'xlsx' } });
  fireEvent.click(screen.getByRole('button'));
  expect(select).toHaveValue('json');
  expect(props.onExport).not.toHaveBeenCalled();
  expect(props.onFormatChange).not.toHaveBeenCalled();
});

it('describes Word as an editable confirmed-data report and requires explicit export', () => {
  const props = controls();
  const select = screen.getByRole('combobox', { name: 'Định dạng xuất' });
  expect(select).toHaveValue('json');
  fireEvent.change(select, { target: { value: 'docx' } });
  expect(screen.getByText(/Word là báo cáo chỉnh sửa được từ dữ liệu đã xác nhận/)).toBeVisible();
  expect(props.onExport).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Xuất Word (DOCX) đã xác nhận' }));
  expect(props.onExport).toHaveBeenCalledExactlyOnceWith('docx');
  fireEvent.change(select, { target: { value: 'xlsx' } });
  expect(screen.queryByText(/Word là báo cáo chỉnh sửa được/)).not.toBeInTheDocument();
});

it('describes PNG as a confirmed-data receipt and requires explicit export', () => {
  const props = controls();
  const select = screen.getByRole('combobox', { name: 'Định dạng xuất' });
  fireEvent.change(select, { target: { value: 'png' } });
  expect(screen.getByText(/PNG là phiếu kết quả từ dữ liệu đã xác nhận/)).toBeVisible();
  expect(props.onExport).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Xuất PNG đã xác nhận' }));
  expect(props.onExport).toHaveBeenCalledExactlyOnceWith('png');
  fireEvent.change(select, { target: { value: 'xlsx' } });
  expect(screen.queryByText(/PNG là phiếu kết quả/)).not.toBeInTheDocument();
});

it('describes PowerPoint as an editable single-document report and requires explicit export', () => {
  const props = controls();
  const select = screen.getByRole('combobox', { name: 'Định dạng xuất' });
  expect(select).toHaveValue('json');
  fireEvent.change(select, { target: { value: 'pptx' } });
  expect(screen.getByText(/PowerPoint là báo cáo chỉnh sửa được/)).toHaveTextContent(
    'của tài liệu đang chọn, chưa phải dashboard tổng hợp nhiều tài liệu',
  );
  expect(props.onExport).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Xuất PowerPoint (PPTX) đã xác nhận' }));
  expect(props.onExport).toHaveBeenCalledExactlyOnceWith('pptx');
  fireEvent.change(select, { target: { value: 'json' } });
  expect(screen.queryByText(/PowerPoint là báo cáo chỉnh sửa được/)).not.toBeInTheDocument();
});
