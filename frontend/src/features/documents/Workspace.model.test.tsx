import { fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Capabilities } from '../../lib/api';
import { Workspace } from './Workspace';
import type { DocumentDetail, DocumentHistory } from './api';

const GEMINI_MODELS = [
  'gemini-3.5-flash-lite',
  'gemini-3.6-flash',
  'gemini-3.8-flash',
  'gemma-4-31b-it',
];

function capabilities(overrides: Partial<Capabilities> = {}): Capabilities {
  return {
    features: {},
    max_upload_bytes: 5_242_880,
    model_benchmark_status: 'not_measured',
    ocr_ready: true,
    gemini_model: 'gemini-3.5-flash-lite',
    gemini_fallback_model: 'gemma-4-31b-it',
    gemini_models: GEMINI_MODELS,
    provider_mode: 'tesseract',
    supported_schemas: [],
    upload_media_types: ['image/png', 'image/jpeg'],
    ...overrides,
  };
}

function makeDocument(
  id: string,
  metadata?: Record<string, unknown>,
  runId = `run-${id}`,
): DocumentDetail {
  return {
    document_id: id,
    document_type: 'hoa_don',
    filename: `${id}.png`,
    data_origin: 'synthetic',
    input_sha256: 'a'.repeat(64),
    image_width: 100,
    image_height: 100,
    created_at: '2026-11-09T00:00:00Z',
    latest_run_id: runId,
    status: 'succeeded',
    image_url: `/api/v1/documents/${id}/image`,
    is_latest_run: true,
    review: null,
    definitions: [
      { field_id: 'seller_name', label: 'Đơn vị bán hàng', value_type: 'text', required: true },
    ],
    run: {
      run_id: runId,
      status: 'succeeded',
      created_at: '2026-11-09T00:00:00Z',
      ...(metadata ? { metadata } : {}),
    },
  };
}

function jsonResponse(value: unknown, status = 200): Response {
  return new Response(JSON.stringify(value), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function selectFile() {
  fireEvent.change(screen.getByLabelText('Ảnh PNG/JPG một trang'), {
    target: { files: [new File(['sample'], 'invoice.png', { type: 'image/png' })] },
  });
}

function stubWorkspaceFetch({
  documents = [],
  history = { runs: [], events: [] },
  onUpload,
  onReprocess,
}: {
  documents?: DocumentDetail[];
  history?: DocumentHistory;
  onUpload?: (url: URL, options?: RequestInit) => Response | Promise<Response>;
  onReprocess?: (url: URL, options?: RequestInit) => Response | Promise<Response>;
}) {
  const byId = new Map(documents.map((doc) => [doc.document_id, doc]));
  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: string, options?: RequestInit) => {
      const url = new URL(input, 'http://localhost');
      const { pathname } = url;
      if (pathname === '/api/v1/document-schemas') return jsonResponse([]);
      if (pathname === '/api/v1/insights') return jsonResponse({ documents: documents.length });
      if (pathname === '/api/v1/documents') {
        if (options?.method === 'POST' && onUpload) return onUpload(url, options);
        return jsonResponse({ items: documents, total: documents.length, offset: 0, limit: 10 });
      }
      if (pathname.endsWith('/history')) return jsonResponse(history);
      if (pathname.endsWith('/runs') && options?.method === 'POST' && onReprocess) {
        return onReprocess(url, options);
      }
      const match = /^\/api\/v1\/documents\/([^/]+)$/.exec(pathname);
      if (match && byId.has(match[1])) return jsonResponse(byId.get(match[1]));
      throw new Error(`Unexpected request: ${input}`);
    }),
  );
}

async function openDocument(id: string) {
  fireEvent.click(screen.getByRole('button', { name: 'Tài liệu của tôi' }));
  const row = await screen.findByRole('row', { name: new RegExp(`${id}\\.png`) });
  fireEvent.click(within(row).getByRole('button', { name: 'Mở tài liệu' }));
  await screen.findByRole('heading', { name: `${id}.png` });
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('Workspace model selection', () => {
  it('keeps 2 provider radios, omits model in auto upload, and hides checklist for Local', async () => {
    const uploaded: URL[] = [];
    stubWorkspaceFetch({
      onUpload: (url) => {
        uploaded.push(url);
        return jsonResponse(
          makeDocument('uploaded', {
            provider: 'gemini',
            model: 'gemini-3.5-flash-lite',
            model_selection: 'auto',
          }),
        );
      },
    });

    render(<Workspace capabilities={capabilities()} onUnsavedChange={vi.fn()} />);

    const group = screen.getByRole('radiogroup', { name: 'Nơi xử lý' });
    const radios = within(group).getAllByRole('radio');
    expect(radios).toHaveLength(2);
    expect(within(group).getByRole('radio', { name: 'Local' })).toBeInTheDocument();
    expect(within(group).getByRole('radio', { name: 'Server' })).toBeChecked();
    expect(screen.getByRole('button', { name: 'Model: Tự động (auto)' })).toBeVisible();

    fireEvent.click(within(group).getByRole('radio', { name: 'Local' }));
    expect(screen.queryByRole('button', { name: /^Model:/ })).not.toBeInTheDocument();

    fireEvent.click(within(group).getByRole('radio', { name: 'Server' }));
    expect(screen.getByRole('button', { name: 'Model: Tự động (auto)' })).toBeVisible();

    selectFile();
    fireEvent.click(screen.getByRole('button', { name: 'Xử lý' }));
    await screen.findByRole('heading', { name: 'uploaded.png' });

    expect(uploaded).toHaveLength(1);
    expect(uploaded[0].searchParams.get('provider')).toBe('gemini');
    expect(uploaded[0].searchParams.get('send_to_google')).toBe('true');
    expect(uploaded[0].searchParams.has('model')).toBe(false);
  });

  it('sends explicit model on upload, shows hint, and rotates Idempotency-Key when model changes', async () => {
    const calls: { url: URL; key: string | null }[] = [];
    stubWorkspaceFetch({
      onUpload: (url, options) => {
        calls.push({
          url,
          key: new Headers(options?.headers).get('Idempotency-Key'),
        });
        if (calls.length === 1) {
          return jsonResponse(
            {
              error: {
                code: 'GEMINI_INVALID_MODEL',
                message: 'Model không khả dụng.',
              },
            },
            400,
          );
        }
        return jsonResponse(
          makeDocument('uploaded-explicit', {
            provider: 'gemini',
            model: 'gemini-3.8-flash',
            model_selection: 'explicit',
          }),
        );
      },
    });

    render(<Workspace capabilities={capabilities()} onUnsavedChange={vi.fn()} />);
    selectFile();

    fireEvent.click(screen.getByRole('button', { name: 'Model: Tự động (auto)' }));
    fireEvent.click(screen.getByRole('radio', { name: /gemini-3\.6-flash/ }));
    expect(screen.getByRole('button', { name: 'Model: gemini-3.6-flash' })).toBeVisible();
    expect(
      screen.getByText(
        /Tệp sẽ được gửi đến dịch vụ bên ngoài bằng gemini-3\.6-flash và có thể phát sinh phí\./,
      ),
    ).toBeVisible();

    fireEvent.click(screen.getByRole('button', { name: 'Xử lý' }));
    await screen.findByRole('alert');

    fireEvent.click(screen.getByRole('button', { name: 'Model: gemini-3.6-flash' }));
    fireEvent.click(screen.getByRole('radio', { name: /gemini-3\.8-flash/ }));

    fireEvent.click(screen.getByRole('button', { name: 'Xử lý' }));
    await screen.findByRole('heading', { name: 'uploaded-explicit.png' });

    expect(calls).toHaveLength(2);
    expect(calls[0].url.searchParams.get('provider')).toBe('gemini');
    expect(calls[0].url.searchParams.get('send_to_google')).toBe('true');
    expect(calls[0].url.searchParams.get('model')).toBe('gemini-3.6-flash');
    expect(calls[1].url.searchParams.get('model')).toBe('gemini-3.8-flash');
    expect(calls[0].key).toBeTruthy();
    expect(calls[1].key).toBeTruthy();
    expect(calls[0].key).not.toBe(calls[1].key);
  });

  it('switches Local run to Server with explicit model on reprocess', async () => {
    const localDoc = makeDocument('inv-local', { provider: 'tesseract' }, 'run-local-1');
    const reprocessPayloads: unknown[] = [];
    stubWorkspaceFetch({
      documents: [localDoc],
      onReprocess: (_url, options) => {
        reprocessPayloads.push(JSON.parse(String(options?.body)));
        return jsonResponse(
          makeDocument(
            'inv-local',
            {
              provider: 'gemini',
              model: 'gemini-3.8-flash',
              model_selection: 'explicit',
            },
            'run-gemini-2',
          ),
        );
      },
    });

    render(<Workspace capabilities={capabilities()} onUnsavedChange={vi.fn()} />);
    await openDocument('inv-local');

    const group = screen.getByRole('radiogroup', { name: 'Nơi xử lý lại' });
    expect(within(group).getByRole('radio', { name: 'Local' })).toBeChecked();
    fireEvent.click(within(group).getByRole('radio', { name: 'Server' }));

    const modelButton = screen.getByRole('button', { name: 'Model: Tự động (auto)' });
    fireEvent.click(modelButton);
    const checklist = screen.getByRole('radiogroup', { name: 'Chọn model xử lý lại' });
    fireEvent.click(within(checklist).getByRole('radio', { name: /gemini-3\.8-flash/ }));

    fireEvent.click(screen.getByRole('button', { name: 'Xử lý lại' }));
    await screen.findByText(/Server · gemini-3\.8-flash/);

    expect(reprocessPayloads).toEqual([
      {
        expected_run_id: 'run-local-1',
        provider: 'gemini',
        send_to_google: true,
        model: 'gemini-3.8-flash',
      },
    ]);
  });

  it('switches Server run to Local on reprocess', async () => {
    const serverDoc = makeDocument(
      'inv-server',
      { provider: 'gemini', model: 'gemini-3.6-flash', model_selection: 'auto' },
      'run-srv-1',
    );
    const reprocessPayloads: unknown[] = [];
    stubWorkspaceFetch({
      documents: [serverDoc],
      onReprocess: (_url, options) => {
        reprocessPayloads.push(JSON.parse(String(options?.body)));
        return jsonResponse(makeDocument('inv-server', { provider: 'tesseract' }, 'run-loc-2'));
      },
    });

    render(<Workspace capabilities={capabilities()} onUnsavedChange={vi.fn()} />);
    await openDocument('inv-server');

    const group = screen.getByRole('radiogroup', { name: 'Nơi xử lý lại' });
    expect(within(group).getByRole('radio', { name: 'Server' })).toBeChecked();
    fireEvent.click(within(group).getByRole('radio', { name: 'Local' }));

    fireEvent.click(screen.getByRole('button', { name: 'Xử lý lại' }));
    await screen.findByText(/^Local · Đã xử lý$/);

    expect(reprocessPayloads).toEqual([{ expected_run_id: 'run-srv-1' }]);
  });

  it('defaults explicit Server run model on reprocess and omits model after switching to auto', async () => {
    const explicitDoc = makeDocument(
      'inv-explicit',
      { provider: 'gemini', model: 'gemini-3.6-flash', model_selection: 'explicit' },
      'run-exp-1',
    );
    const reprocessPayloads: unknown[] = [];
    stubWorkspaceFetch({
      documents: [explicitDoc],
      onReprocess: (_url, options) => {
        reprocessPayloads.push(JSON.parse(String(options?.body)));
        return jsonResponse(
          makeDocument(
            'inv-explicit',
            { provider: 'gemini', model: 'gemini-3.5-flash-lite', model_selection: 'auto' },
            'run-exp-2',
          ),
        );
      },
    });

    render(<Workspace capabilities={capabilities()} onUnsavedChange={vi.fn()} />);
    await openDocument('inv-explicit');

    const trigger = screen.getByRole('button', { name: 'Model: gemini-3.6-flash' });
    fireEvent.click(trigger);
    const checklist = screen.getByRole('radiogroup', { name: 'Chọn model xử lý lại' });
    fireEvent.click(within(checklist).getByRole('radio', { name: /Tự động \(auto\)/ }));

    fireEvent.click(screen.getByRole('button', { name: 'Xử lý lại' }));
    await screen.findByText(/Server · gemini-3\.5-flash-lite/);

    expect(reprocessPayloads).toEqual([
      {
        expected_run_id: 'run-exp-1',
        provider: 'gemini',
        send_to_google: true,
      },
    ]);
  });

  it('shows fallback model details in document header and history panel', async () => {
    const fallbackMeta = {
      provider: 'gemini',
      model: 'gemma-4-31b-it',
      primary_model: 'gemini-3.5-flash-lite',
      model_selection: 'auto',
    };
    const doc = makeDocument('inv-fallback', fallbackMeta, 'run-fallback-2');
    const history: DocumentHistory = {
      runs: [
        {
          run_id: 'run-fallback-2',
          status: 'succeeded',
          created_at: '2026-11-09T01:00:00Z',
          metadata: fallbackMeta,
        },
        {
          run_id: 'run-local-1',
          status: 'succeeded',
          created_at: '2026-11-09T00:00:00Z',
          metadata: { provider: 'tesseract' },
        },
      ],
      events: [],
    };
    stubWorkspaceFetch({ documents: [doc], history });

    render(<Workspace capabilities={capabilities()} onUnsavedChange={vi.fn()} />);
    await openDocument('inv-fallback');

    const fallbackLabel = 'Server · gemma-4-31b-it (dự phòng từ gemini-3.5-flash-lite)';
    expect(screen.getByText(new RegExp(fallbackLabel.replace(/[()]/g, '\\$&')))).toBeVisible();

    fireEvent.click(screen.getByText('Lịch sử xử lý và thay đổi'));
    const table = await screen.findByRole('table', { name: 'Các lần xử lý của tài liệu' });
    expect(within(table).getByText(fallbackLabel)).toBeVisible();
    expect(within(table).getByText('Local')).toBeVisible();
  });
});

describe('Changes to the server model list', () => {
  const removed = 'gemini-3.6-flash';
  const replacement = 'gemini-3.8-flash';
  function workspace(models = GEMINI_MODELS) {
    return (
      <Workspace
        capabilities={capabilities({
          gemini_models: models,
          gemini_model: models[0],
          gemini_fallback_model: null,
        })}
        onUnsavedChange={vi.fn()}
      />
    );
  }
  function choose(current: string, next: string | null) {
    fireEvent.click(screen.getByRole('button', { name: 'Model: ' + current }));
    fireEvent.click(screen.getByRole('radio', { name: next ?? /Tự động/ }));
  }
  const original = makeDocument('original', {
    provider: 'gemini',
    model: removed,
    model_selection: 'explicit',
  });
  it.each([replacement, null])('keeps the upload until choosing %s', async (next) => {
    const onUpload = vi.fn<(url: URL, options?: RequestInit) => Response>(() =>
      jsonResponse(makeDocument('sent')),
    );
    stubWorkspaceFetch({ onUpload });
    const { rerender } = render(workspace());
    selectFile();
    const file = (screen.getByLabelText('Ảnh PNG/JPG một trang') as HTMLInputElement).files![0];
    choose('Tự động (auto)', removed);
    rerender(workspace([replacement]));
    const submit = screen.getByRole('button', { name: 'Xử lý' });
    expect(submit).toBeDisabled();
    expect(screen.getByText(/không còn khả dụng/)).toHaveTextContent(removed);
    fireEvent.click(submit);
    expect(onUpload).not.toHaveBeenCalled();
    choose(removed, next);
    expect(onUpload).not.toHaveBeenCalled();
    fireEvent.click(submit);
    await screen.findByRole('heading', { name: 'sent.png' });
    expect(onUpload).toHaveBeenCalledTimes(1);
    const [url, opts] = onUpload.mock.calls[0];
    expect(opts?.body).toBe(file);
    expect(url.searchParams.get('model')).toBe(next);
    expect(url.searchParams.get('provider')).toBe('gemini');
  });
  it.each([replacement, null])('keeps the run until choosing %s for reprocessing', async (next) => {
    const onReprocess = vi.fn<(url: URL, options?: RequestInit) => Response>(() =>
      jsonResponse(makeDocument('updated')),
    );
    stubWorkspaceFetch({ documents: [original], onReprocess });
    const { rerender } = render(workspace());
    await openDocument('original');
    rerender(workspace([replacement]));
    const submit = screen.getByRole('button', { name: 'Xử lý lại' });
    expect(submit).toBeDisabled();
    expect(screen.getByText(/không còn khả dụng/)).toHaveTextContent(removed);
    fireEvent.click(submit);
    expect(onReprocess).not.toHaveBeenCalled();
    choose(removed, next);
    expect(onReprocess).not.toHaveBeenCalled();
    fireEvent.click(submit);
    await screen.findByRole('heading', { name: 'updated.png' });
    expect(onReprocess).toHaveBeenCalledTimes(1);
    const [url, opts] = onReprocess.mock.calls[0];
    expect(url.pathname).toBe('/api/v1/documents/original/runs');
    expect(JSON.parse(String(opts?.body))).toEqual({
      expected_run_id: original.latest_run_id,
      provider: 'gemini',
      send_to_google: true,
      ...(next ? { model: next } : {}),
    });
  });
  it('blocks an archived model on reopening even if the server reports no choices', async () => {
    const onReprocess = vi.fn();
    stubWorkspaceFetch({ documents: [original], onReprocess });
    const { rerender } = render(workspace([replacement]));
    await openDocument('original');
    const submit = screen.getByRole('button', { name: 'Xử lý lại' });
    expect(submit).toBeDisabled();
    rerender(workspace([]));
    expect(submit).toBeDisabled();
    rerender(workspace([replacement]));
    expect(screen.getByRole('button', { name: 'Model: ' + removed })).toBeVisible();
    expect(submit).toBeDisabled();
    expect(onReprocess).not.toHaveBeenCalled();
  });
});
