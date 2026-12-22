import { act, createEvent, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { StrictMode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { logout, refreshSession, sessionFetch } from '../../lib/session';
import { SessionBoundary } from '../auth/SessionBoundary';
import { HistoryPanel } from './HistoryPanel';
import { ReviewPanel } from './ReviewPanel';
import { SourcePreview } from './SourcePreview';
import type { DocumentDetail } from './api';

function document(revision = 1): DocumentDetail {
  return {
    document_id: 'doc',
    document_type: 'hoa_don',
    filename: 'sample.png',
    data_origin: 'synthetic',
    input_sha256: 'a'.repeat(64),
    image_width: 100,
    image_height: 100,
    created_at: '2026-10-24T00:00:00Z',
    latest_run_id: 'run',
    status: 'succeeded',
    image_url: '/source',
    is_latest_run: true,
    definitions: [
      { field_id: 'seller_name', label: 'Đơn vị bán hàng', value_type: 'text', required: true },
    ],
    run: {
      run_id: 'run',
      status: 'succeeded',
      created_at: '2026-10-24T00:00:00Z',
      fields: [
        {
          field_id: 'seller_name',
          raw_value: 'Công ty Mẫu',
          normalized_value: 'Công ty Mẫu',
          observation: 'found',
          evidence_span_ids: [],
          confidence: {
            method: 'heuristic',
            policy_version: 'unit-test-explicit',
            score: 0.8,
            ocr_score: 0.8,
          },
        },
      ],
      spans: [],
    },
    review: {
      revision,
      review_status: 'draft',
      saved_at: '2026-10-24T00:00:00Z',
      fields: { seller_name: { is_reviewed: false, reviewed_value: null } },
      effective_data: { seller_name: 'Công ty Mẫu' },
      validation_issues: [],
    },
  };
}

describe('Keyboard focus and announcements', () => {
  it('describes evidence and returns preview focus after image retry', () => {
    render(<SourcePreview document={document()} active="seller_name" />);
    expect(
      screen.getByRole('img', { name: 'Bằng chứng OCR: Đơn vị bán hàng' }),
    ).toHaveAccessibleDescription(/chưa có bằng chứng/);
    fireEvent.error(screen.getByRole('img', { name: 'Ảnh nguồn sample.png' }));
    fireEvent.click(screen.getByRole('button', { name: 'Thử tải lại ảnh' }));
    expect(screen.getByRole('region', { name: 'Đối chiếu ảnh nguồn' })).toHaveFocus();
  });
  it('focuses manual save error and returns to editor after explicit retry', async () => {
    const mock = vi
      .fn()
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ error: { code: 'FAIL', message: 'Failed' } }), {
          status: 500,
        }),
      )
      .mockResolvedValueOnce(new Response(JSON.stringify(document(2))));
    vi.stubGlobal('fetch', mock);
    mountReview();
    fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), { target: { value: 'Keep me' } });
    const save = screen.getByRole('button', { name: 'Lưu nháp' });
    save.focus();
    fireEvent.click(save);
    await waitFor(() =>
      expect(screen.getByRole('alert', { name: 'Lỗi lưu bản rà soát' })).toHaveFocus(),
    );
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Keep me');
    fireEvent.click(save);
    await waitFor(() => expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveFocus());
    expect(mock).toHaveBeenCalledTimes(2);
  });
  function mountReview() {
    return render(
      <ReviewPanel
        document={document()}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
  }
  it('does not restore stale focus when the user moves during a manual save', async () => {
    vi.useFakeTimers();
    let finishSave!: (value: Response) => void;
    vi.stubGlobal(
      'fetch',
      vi.fn(() => new Promise<Response>((resolve) => (finishSave = resolve))),
    );
    mountReview();
    const input = screen.getByLabelText('Đơn vị bán hàng *');
    fireEvent.change(input, { target: { value: 'Keep me' } });
    const save = screen.getByRole('button', { name: 'Lưu nháp' });
    save.focus();
    fireEvent.click(save);
    const next = screen.getByRole('button', { name: 'Xem vùng nguồn: Đơn vị bán hàng' });
    next.focus();
    // The later edit must survive the older ACK as well as keep the user's focus.
    fireEvent.change(input, { target: { value: 'Newer draft' } });
    await act(async () => {
      finishSave(new Response(JSON.stringify(document(2))));
    });
    await act(async () => {
      await vi.advanceTimersByTimeAsync(0);
    });
    expect(next).toHaveFocus();
    expect(input).toHaveValue('Newer draft');
    expect(Object.values(localStorage).some((raw) => raw.includes('Newer draft'))).toBe(true);
  });
  it.each([false, true])(
    'focuses export after confirm only while focus remains in place (%s)',
    async (moveFocus) => {
      let finishBody!: (value: DocumentDetail) => void;
      const body = new Promise<DocumentDetail>((resolve) => (finishBody = resolve));
      const readBody = vi.fn(() => body);
      vi.stubGlobal(
        'fetch',
        vi.fn().mockResolvedValue({ ok: true, status: 200, json: readBody } as unknown as Response),
      );
      const onUpdated = (next: DocumentDetail) => view.rerender(renderReview(next));
      const renderReview = (detail: DocumentDetail) => (
        <>
          <button type="button">Điểm đến khác</button>
          <ReviewPanel
            document={detail}
            onUpdated={onUpdated}
            onDirtyChange={vi.fn()}
            onFieldChange={vi.fn()}
          />
        </>
      );
      const view = render(renderReview(document()));
      const confirmButton = screen.getByRole('button', { name: 'Xác nhận bản lưu' });
      const other = screen.getByRole('button', { name: 'Điểm đến khác' });
      act(() => confirmButton.focus());
      fireEvent.click(confirmButton);
      if (moveFocus) act(() => other.focus());
      await waitFor(() => expect(readBody).toHaveBeenCalledOnce());
      // HTTP headers are not a completed confirm. Hold JSON delivery explicitly
      // so act covers the operation, parent refresh and passive focus effects.
      expect(confirmButton).toBeDisabled();
      expect(screen.getByRole('button', { name: 'Xuất JSON đã xác nhận' })).toBeDisabled();
      const confirmed = document(2);
      confirmed.review!.review_status = 'confirmed';
      await act(async () => {
        finishBody(confirmed);
        await body;
      });
      const exportButton = screen.getByRole('button', { name: 'Xuất JSON đã xác nhận' });
      expect(screen.getByRole('status', { name: 'Trạng thái lưu' })).toHaveTextContent(
        'Đã xác nhận bản lưu. Có thể xuất tệp.',
      );
      expect(exportButton).toBeEnabled();
      expect(moveFocus ? other : exportButton).toHaveFocus();
    },
  );

  it('does not override a rapid focus move after discard', async () => {
    vi.useFakeTimers();
    mountReview();
    fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), {
      target: { value: 'Discard me' },
    });
    const discard = screen.getByRole('button', { name: 'Bỏ chỉnh sửa' });
    discard.focus();
    fireEvent.click(discard);
    const next = screen.getByRole('button', { name: 'Xem vùng nguồn: Đơn vị bán hàng' });
    next.focus();
    await act(async () => {
      await vi.advanceTimersByTimeAsync(0);
    });
    expect(next).toHaveFocus();
  });
  it('does not focus after discard and unmount', async () => {
    vi.useFakeTimers();
    const view = mountReview();
    fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), {
      target: { value: 'Discard me' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Bỏ chỉnh sửa' }));
    view.unmount();
    render(<input aria-label="Next screen" />);
    const next = screen.getByLabelText('Next screen');
    next.focus();
    await act(async () => {
      await vi.advanceTimersByTimeAsync(0);
    });
    expect(next).toHaveFocus();
  });
  it.each(['document', 'run'])('ignores a manual save ACK after switching %s', async (switchBy) => {
    vi.useFakeTimers();
    let finishSave!: (value: Response) => void;
    vi.stubGlobal(
      'fetch',
      vi.fn(() => new Promise<Response>((resolve) => (finishSave = resolve))),
    );
    const updated = vi.fn();
    function editor(value: DocumentDetail) {
      return (
        <StrictMode>
          <ReviewPanel
            key={`${value.document_id}-${value.run.run_id}`}
            document={value}
            onUpdated={updated}
            onDirtyChange={vi.fn()}
            onFieldChange={vi.fn()}
          />
        </StrictMode>
      );
    }
    const view = render(editor(document()));
    fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), {
      target: { value: 'Previous document draft' },
    });
    const save = screen.getByRole('button', { name: 'Lưu nháp' });
    save.focus();
    fireEvent.click(save);
    const nextDocument = document();
    if (switchBy === 'document') nextDocument.document_id = 'next-doc';
    else nextDocument.run.run_id = nextDocument.latest_run_id = 'next-run';
    view.rerender(editor(nextDocument));
    const next = screen.getByRole('button', { name: 'Xem vùng nguồn: Đơn vị bán hàng' });
    next.focus();
    await act(async () => {
      finishSave(new Response(JSON.stringify(document(2))));
      await vi.advanceTimersByTimeAsync(0);
    });
    expect(next).toHaveFocus();
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Công ty Mẫu');
    expect(updated).not.toHaveBeenCalled();
    expect(Object.values(localStorage).some((raw) => raw.includes('Previous document draft'))).toBe(
      true,
    );
    expect(vi.getTimerCount()).toBe(0);
  });
  it('focuses the review heading, names status, and does not repeat announcements per keystroke', () => {
    mountReview();
    expect(screen.getByRole('heading', { name: 'Kiểm tra dữ liệu' })).toHaveFocus();
    const status = screen.getByRole('status', { name: 'Trạng thái lưu' });
    expect(status).toHaveAttribute('aria-atomic', 'true');
    const input = screen.getByLabelText('Đơn vị bán hàng *');
    input.focus();
    fireEvent.change(input, { target: { value: 'A' } });
    const first = status.textContent;
    fireEvent.change(input, { target: { value: 'AB' } });
    expect(status.textContent).toBe(first);
    expect(input).toHaveFocus();
  });
  it('focuses recovered draft error, compare region and then editor after discard, preserving foreign draft ownership', async () => {
    const key = 'field-review:doc:run:another-editor';
    const raw = JSON.stringify({
      at: Date.now(),
      fields: { seller_name: { is_reviewed: true, reviewed_value: null } },
    });
    localStorage.setItem(key, raw);
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => new Response(JSON.stringify(document(2)))),
    );
    mountReview();
    expect(screen.getByRole('alert', { name: 'Lỗi lưu bản rà soát' })).toHaveFocus();
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('');
    fireEvent.click(screen.getByRole('button', { name: 'Đối chiếu bản mới' }));
    await waitFor(() =>
      expect(screen.getByRole('region', { name: 'Đối chiếu chỉnh sửa với máy chủ' })).toHaveFocus(),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Bỏ chỉnh sửa, tải bản máy chủ' }));
    await waitFor(() => expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveFocus());
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Công ty Mẫu');
    expect(localStorage.getItem(key)).toBe(raw);
  });
  it('does not steal editor focus on background save errors', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(
        async () =>
          new Response(JSON.stringify({ error: { code: 'FAIL', message: 'Failed' } }), {
            status: 500,
          }),
      ),
    );
    mountReview();
    const input = screen.getByLabelText('Đơn vị bán hàng *');
    input.focus();
    fireEvent.change(input, { target: { value: 'Keep edits' } });
    await screen.findByRole('alert', { name: 'Lỗi lưu bản rà soát' });
    expect(input).toHaveFocus();
    expect(input).toHaveValue('Keep edits');
    fireEvent.click(screen.getByRole('button', { name: /^Bỏ chỉnh sửa$/ }));
    await waitFor(() => expect(input).toHaveFocus());
  });
});

beforeEach(async () => {
  // These standalone autosave cases exercise local mode, as the app boundary would establish.
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => ({
      ok: true,
      json: async () => ({ mode: 'local', user: null, csrf_token: null }),
    })),
  );
  await refreshSession();
  vi.unstubAllGlobals();
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
  sessionStorage.clear();
  localStorage.clear();
  window.document.documentElement.removeAttribute('data-theme');
});

describe('Connectivity interruption', () => {
  it('still requires comparison when a recovered-draft comparison is canceled by disconnect', async () => {
    localStorage.setItem(
      'field-review:doc:run:source',
      JSON.stringify({
        at: Date.now(),
        fields: { seller_name: { is_reviewed: true, reviewed_value: null } },
      }),
    );
    let finish!: (value: Response) => void;
    vi.stubGlobal(
      'fetch',
      vi.fn(
        () =>
          new Promise((resolve) => {
            finish = resolve;
          }),
      ),
    );
    const editor = (backendReady: boolean) => (
      <ReviewPanel
        document={document()}
        backendReady={backendReady}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />
    );
    const view = render(editor(true));
    fireEvent.click(screen.getByRole('button', { name: 'Đối chiếu bản mới' }));
    view.rerender(editor(false));
    view.rerender(editor(true));
    await act(async () => {
      finish(new Response(JSON.stringify(document(2))));
    });
    expect(screen.getByRole('button', { name: 'Lưu nháp' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Đối chiếu bản mới' })).toBeEnabled();
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('');
  });
  it('keeps a pending null draft when an ACK arrives after readiness drops', async () => {
    let finish!: (value: Response) => void;
    const updated = vi.fn();
    vi.stubGlobal(
      'fetch',
      vi.fn(
        () =>
          new Promise((resolve) => {
            finish = resolve;
          }),
      ),
    );
    const editor = (backendReady: boolean) => (
      <ReviewPanel
        document={document()}
        backendReady={backendReady}
        onUpdated={updated}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />
    );
    const view = render(editor(true));
    fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
    view.rerender(editor(false));
    const acknowledged = document(2);
    acknowledged.review!.fields.seller_name = { is_reviewed: true, reviewed_value: null };
    acknowledged.review!.effective_data.seller_name = null;
    await act(async () => {
      finish(new Response(JSON.stringify(acknowledged)));
    });
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('');
    expect(updated).not.toHaveBeenCalled();
    expect(
      Object.values(localStorage).some(
        (raw) => JSON.parse(raw).fields.seller_name.reviewed_value === null,
      ),
    ).toBe(true);
  });
  it('ignores a confirm ACK after the editor has unmounted', async () => {
    let finish!: (value: Response) => void;
    const updated = vi.fn();
    vi.stubGlobal(
      'fetch',
      vi.fn(
        () =>
          new Promise((resolve) => {
            finish = resolve;
          }),
      ),
    );
    const view = render(
      <ReviewPanel
        document={document()}
        onUpdated={updated}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận bản lưu' }));
    view.unmount();
    await act(async () => {
      finish(new Response(JSON.stringify(document(2))));
    });
    expect(updated).not.toHaveBeenCalled();
  });
  it('does not download a delayed export after unmount', async () => {
    let finish!: (value: Blob) => void;
    vi.stubGlobal('URL', { createObjectURL: vi.fn(() => 'blob:test'), revokeObjectURL: vi.fn() });
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => ({
        ok: true,
        blob: () =>
          new Promise((resolve) => {
            finish = resolve;
          }),
      })),
    );
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
    const confirmed = document();
    confirmed.review!.review_status = 'confirmed';
    const view = render(
      <ReviewPanel
        document={confirmed}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Xuất JSON đã xác nhận' }));
    await act(async () => {});
    view.unmount();
    await act(async () => {
      finish(new Blob(['{}']));
    });
    expect(click).not.toHaveBeenCalled();
    click.mockRestore();
  });
  it.each([null, 'Pending text'])(
    'keeps %s without replaying a queued autosave after reconnect',
    async (value) => {
      vi.useFakeTimers();
      const saved = vi.fn();
      vi.stubGlobal(
        'fetch',
        vi.fn(async () => new Response(JSON.stringify(document(2)))),
      );
      const editor = (backendReady: boolean) => (
        <ReviewPanel
          document={document()}
          backendReady={backendReady}
          onUpdated={saved}
          onDirtyChange={vi.fn()}
          onFieldChange={vi.fn()}
        />
      );
      const view = render(editor(true));
      const input = screen.getByLabelText('Đơn vị bán hàng *');
      fireEvent.change(input, { target: { value: value ?? '' } });
      view.rerender(editor(false));
      await act(async () => {
        await vi.advanceTimersByTimeAsync(3000);
      });
      expect(input).toBeEnabled();
      expect(input).toHaveValue(value ?? '');
      expect(screen.getByRole('button', { name: 'Lưu nháp' })).toBeDisabled();
      expect(
        Object.values(localStorage).some(
          (raw) => JSON.parse(raw).fields.seller_name.reviewed_value === value,
        ),
      ).toBe(true);
      view.rerender(editor(true));
      await act(async () => {
        await vi.advanceTimersByTimeAsync(3000);
      });
      expect(fetch).not.toHaveBeenCalled();
      await act(async () => {
        fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
      });
      const body = JSON.parse(String(vi.mocked(fetch).mock.calls[0][1]?.body));
      expect(body).toEqual({
        run_id: 'run',
        expected_revision: 1,
        expected_status: 'draft',
        fields: { seller_name: { is_reviewed: true, reviewed_value: value } },
      });
      expect(saved).toHaveBeenCalledTimes(1);
    },
  );
});

describe('Authenticated draft recovery', () => {
  const alpha = { id: 'a'.repeat(32), username: 'alpha' };
  const beta = { id: 'b'.repeat(32), username: 'beta' };
  const ownerPrefix = (id: string) => `field-review:user:${id}:doc:run:`;
  const rawDraft = (value: string) =>
    JSON.stringify({
      at: Date.now(),
      fields: { seller_name: { is_reviewed: true, reviewed_value: value } },
    });
  function mountSession() {
    return render(
      <SessionBoundary unsaved={false} onReset={vi.fn()}>
        <ReviewPanel
          document={document()}
          onUpdated={vi.fn()}
          onDirtyChange={vi.fn()}
          onFieldChange={vi.fn()}
        />
      </SessionBoundary>,
    );
  }
  function server() {
    let user: typeof alpha | null = alpha;
    const fetchMock = vi.fn(async (path: string) => {
      if (path.endsWith('/logout')) {
        user = null;
        return { ok: true, status: 204 } as Response;
      }
      return {
        ok: true,
        status: 200,
        json: async () =>
          path.endsWith('/auth/session')
            ? { mode: 'session', user, csrf_token: user ? user.id + 'csrf' : null }
            : document(),
      } as Response;
    });
    vi.stubGlobal('fetch', fetchMock);
    return {
      fetchMock,
      setUser: (next: typeof alpha) => {
        user = next;
      },
    };
  }

  it('recovers only the current owner, excluding legacy and another account with the same resource IDs', async () => {
    const api = server();
    localStorage.setItem('field-review:doc:run:legacy', rawDraft('Unattributed legacy'));
    localStorage.setItem(ownerPrefix(alpha.id) + 'alpha-tab', rawDraft('Alpha private draft'));
    localStorage.setItem(ownerPrefix(beta.id) + 'beta-tab', rawDraft('Beta private draft'));
    mountSession();
    expect(await screen.findByLabelText('Đơn vị bán hàng *')).toHaveValue('Alpha private draft');
    expect(screen.getByRole('alert')).toHaveTextContent('RECOVERED_DRAFT');
    expect(api.fetchMock.mock.calls.filter(([path]) => path.endsWith('/review'))).toHaveLength(0);
  });

  it('namespaces changed fields and recovers the same account after a remount', async () => {
    server();
    const view = mountSession();
    fireEvent.change(await screen.findByLabelText('Đơn vị bán hàng *'), {
      target: { value: 'Alpha pending' },
    });
    const keys = Object.keys(localStorage).filter((key) => key.startsWith('field-review:'));
    expect(keys).toHaveLength(1);
    expect(keys[0]).toMatch(new RegExp('^' + ownerPrefix(alpha.id)));
    view.unmount();
    mountSession();
    expect(await screen.findByLabelText('Đơn vị bán hàng *')).toHaveValue('Alpha pending');
    expect(screen.getByRole('alert')).toHaveTextContent('RECOVERED_DRAFT');
  });

  it.each(['logout', 'expiry', 'account-change'])(
    'clears only the previous account draft on %s',
    async (change) => {
      const api = server();
      const alphaKey = ownerPrefix(alpha.id) + 'alpha-tab';
      const betaKey = ownerPrefix(beta.id) + 'beta-tab';
      localStorage.setItem(alphaKey, rawDraft('Alpha private draft'));
      localStorage.setItem(betaKey, rawDraft('Beta private draft'));
      mountSession();
      await screen.findByLabelText('Đơn vị bán hàng *');
      if (change === 'logout')
        await act(async () => {
          await logout();
        });
      else if (change === 'expiry') {
        api.fetchMock.mockResolvedValueOnce({
          ok: false,
          status: 401,
          json: async () => ({ error: { code: 'AUTH_REQUIRED' } }),
        } as Response);
        await act(async () => {
          await sessionFetch('/api/v1/documents');
        });
      } else {
        api.setUser(beta);
        await act(async () => {
          await refreshSession();
        });
      }
      expect(localStorage.getItem(alphaKey)).toBeNull();
      expect(localStorage.getItem(betaKey)).not.toBeNull();
      if (change !== 'account-change') {
        api.setUser(beta);
        await act(async () => {
          await refreshSession();
        });
      }
      expect(await screen.findByLabelText('Đơn vị bán hàng *')).toHaveValue('Beta private draft');
    },
  );

  it('does not recreate a cleared owner draft when an autosave ACK arrives after account change', async () => {
    const api = server();
    mountSession();
    fireEvent.change(await screen.findByLabelText('Đơn vị bán hàng *'), {
      target: { value: 'Late alpha ACK' },
    });
    let finishSave!: (value: Response) => void;
    api.fetchMock.mockImplementationOnce(
      () =>
        new Promise<Response>((resolve) => {
          finishSave = resolve;
        }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
    api.setUser(beta);
    await act(async () => {
      await refreshSession();
    });
    const next = screen.getByRole('button', { name: 'Xem vùng nguồn: Đơn vị bán hàng' });
    next.focus();
    await act(async () => {
      finishSave({ ok: true, status: 200, json: async () => document(2) } as Response);
    });
    expect(next).toHaveFocus();
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Công ty Mẫu');
    expect(
      Object.keys(localStorage).filter((key) => key.startsWith(ownerPrefix(alpha.id))),
    ).toHaveLength(0);
  });
});

describe('Autosave ordering', () => {
  it('discarding a recovered draft does not delete the source owned by another editor', () => {
    const key = 'field-review:doc:run:tab-a';
    const raw = JSON.stringify({
      at: Date.now(),
      fields: { seller_name: { is_reviewed: true, reviewed_value: 'Tab A' } },
    });
    localStorage.setItem(key, raw);
    render(
      <ReviewPanel
        document={document()}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Tab A');
    fireEvent.click(screen.getByRole('button', { name: 'Bỏ chỉnh sửa' }));
    expect(localStorage.getItem(key)).toBe(raw);
  });
  it('migrates the previous session draft without applying it to the server', () => {
    sessionStorage.setItem(
      'field-review:doc:run',
      JSON.stringify({
        at: Date.now(),
        fields: { seller_name: { is_reviewed: true, reviewed_value: 'Previous session' } },
      }),
    );
    render(
      <ReviewPanel
        document={document()}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Previous session');
    expect(screen.getByRole('alert')).toHaveTextContent('RECOVERED_DRAFT');
    expect(localStorage.getItem('field-review:doc:run:legacy')).not.toBeNull();
  });
  it('ignores expired drafts and never overwrites a newer server from recovery', async () => {
    vi.useFakeTimers();
    vi.stubGlobal('fetch', vi.fn());
    localStorage.setItem(
      'field-review:doc:run:old',
      JSON.stringify({
        at: Date.now() - 86_400_001,
        fields: { seller_name: { is_reviewed: true, reviewed_value: 'Expired' } },
      }),
    );
    const view = render(
      <ReviewPanel
        document={document(5)}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Công ty Mẫu');
    view.unmount();
    localStorage.setItem(
      'field-review:doc:run:old',
      JSON.stringify({
        at: Date.now(),
        fields: { seller_name: { is_reviewed: true, reviewed_value: 'Stale' } },
      }),
    );
    render(
      <ReviewPanel
        document={document(5)}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Stale');
    await act(async () => {
      await vi.advanceTimersByTimeAsync(3000);
    });
    expect(fetch).not.toHaveBeenCalled();
    expect(screen.getByRole('alert')).toHaveTextContent('RECOVERED_DRAFT');
  });
  function mount() {
    return render(
      <ReviewPanel
        document={document()}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
  }
  function edit(value: string) {
    fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), { target: { value } });
  }
  it.each([401, 403, 422, 500])(
    'retains draft and stops automatic retries after HTTP %s',
    async (status) => {
      vi.useFakeTimers();
      const fetchMock = vi.fn().mockResolvedValue({
        ok: false,
        status,
        json: async () => ({ error: { code: 'REJECTED', message: 'Rejected' } }),
      });
      vi.stubGlobal('fetch', fetchMock);
      mount();
      edit('Keep me');
      await act(async () => {
        await vi.advanceTimersByTimeAsync(800);
      });
      expect(screen.getByRole('alert')).toHaveTextContent('Rejected');
      edit('Keep me too');
      await act(async () => {
        await vi.advanceTimersByTimeAsync(3000);
      });
      expect(fetchMock).toHaveBeenCalledTimes(1);
      expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Keep me too');
    },
  );
  it('retains an ambiguous network failure and allows one explicit retry', async () => {
    vi.useFakeTimers();
    const fetchMock = vi
      .fn()
      .mockRejectedValueOnce(new TypeError('Network failed'))
      .mockResolvedValue({ ok: true, json: async () => document(2) });
    vi.stubGlobal('fetch', fetchMock);
    mount();
    edit('Retry');
    await act(async () => {
      await vi.advanceTimersByTimeAsync(800);
    });
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Retry');
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
    });
    await act(async () => {
      await vi.advanceTimersByTimeAsync(3000);
    });
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(JSON.parse(fetchMock.mock.calls[1][1].body).expected_revision).toBe(1);
  });
  it('does not autosave edits to a confirmed review until explicit manual save', async () => {
    vi.useFakeTimers();
    const fetchMock = vi.fn().mockResolvedValue({ ok: true, json: async () => document(2) });
    vi.stubGlobal('fetch', fetchMock);
    const confirmed = document();
    confirmed.review!.review_status = 'confirmed';
    render(
      <ReviewPanel
        document={confirmed}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    edit('Reopened');
    await act(async () => {
      await vi.advanceTimersByTimeAsync(3000);
    });
    expect(fetchMock).not.toHaveBeenCalled();
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
    });
    expect(JSON.parse(fetchMock.mock.calls[0][1].body).expected_status).toBe('confirmed');
  });
  it('debounces edits and does not create a save loop', async () => {
    vi.useFakeTimers();
    const fetchMock = vi.fn().mockResolvedValue({ ok: true, json: async () => document(2) });
    vi.stubGlobal('fetch', fetchMock);
    mount();
    edit('A');
    edit('AB');
    await act(async () => {
      await vi.advanceTimersByTimeAsync(799);
    });
    expect(fetchMock).not.toHaveBeenCalled();
    await act(async () => {
      await vi.advanceTimersByTimeAsync(1);
    });
    expect(JSON.parse(fetchMock.mock.calls[0][1].body).fields.seller_name.reviewed_value).toBe(
      'AB',
    );
    await act(async () => {
      await vi.advanceTimersByTimeAsync(3000);
    });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
  it('keeps typing enabled during save and serializes the newer snapshot after ACK', async () => {
    vi.useFakeTimers();
    let resolve!: (value: unknown) => void;
    const fetchMock = vi
      .fn()
      .mockImplementationOnce(
        () =>
          new Promise((r) => {
            resolve = r;
          }),
      )
      .mockResolvedValue({ ok: true, json: async () => document(3) });
    vi.stubGlobal('fetch', fetchMock);
    mount();
    edit('A');
    await act(async () => {
      await vi.advanceTimersByTimeAsync(800);
    });
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toBeEnabled();
    edit('AB');
    await act(async () => {
      await vi.advanceTimersByTimeAsync(1600);
    });
    expect(fetchMock).toHaveBeenCalledTimes(1);
    await act(async () => {
      resolve({ ok: true, json: async () => document(2) });
    });
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('AB');
    expect(screen.getByRole('button', { name: 'Xác nhận bản lưu' })).toBeDisabled();
    await act(async () => {
      await vi.advanceTimersByTimeAsync(800);
    });
    const body = JSON.parse(fetchMock.mock.calls[1][1].body);
    expect(body.expected_revision).toBe(2);
    expect(body.fields.seller_name.reviewed_value).toBe('AB');
  });
  it('recovers edits after unmount without sending a background write', async () => {
    vi.useFakeTimers();
    vi.stubGlobal('fetch', vi.fn());
    const view = mount();
    edit('Draft');
    view.unmount();
    await act(async () => {
      await vi.advanceTimersByTimeAsync(1600);
    });
    expect(fetch).not.toHaveBeenCalled();
    mount();
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Draft');
    expect(screen.getByRole('button', { name: 'Xác nhận bản lưu' })).toBeDisabled();
  });
});

describe('Review product data', () => {
  it('sends explicit null and disables confirm until edits are saved', async () => {
    const updated = vi.fn();
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, json: async () => document(2) }));
    render(
      <ReviewPanel
        document={document()}
        onUpdated={updated}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Xóa giá trị' }));
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('');
    expect(screen.getByRole('button', { name: 'Xác nhận bản lưu' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
    await waitFor(() => expect(updated).toHaveBeenCalled());
    const body = JSON.parse(vi.mocked(fetch).mock.calls[0][1]!.body as string);
    expect(body.fields.seller_name).toEqual({ is_reviewed: true, reviewed_value: null });
    expect(body.expected_revision).toBe(1);
  });

  it('retains user edits on 409 and compares server values before rebasing', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce({
        ok: false,
        status: 409,
        json: async () => ({ error: { code: 'REVISION_CONFLICT', message: 'Bản đã thay đổi' } }),
      })
      .mockResolvedValueOnce({ ok: true, json: async () => document(2) })
      .mockResolvedValueOnce({ ok: true, json: async () => document(3) });
    vi.stubGlobal('fetch', fetchMock);
    render(
      <ReviewPanel
        document={document()}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), {
      target: { value: 'Bản của tôi' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Bản đã thay đổi');
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toHaveValue('Bản của tôi');
    fireEvent.click(screen.getByRole('button', { name: 'Đối chiếu bản mới' }));
    fireEvent.click(
      await screen.findByRole('button', { name: 'Giữ chỉnh sửa, dùng revision mới' }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(3));
    const body = JSON.parse(fetchMock.mock.calls[2][1].body);
    expect(body.expected_revision).toBe(2);
    expect(body.fields.seller_name.reviewed_value).toBe('Bản của tôi');
  });

  it('preserves a review conflict when comparison fails and blocks saving until compared', async () => {
    vi.useFakeTimers();
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(
        Response.json(
          {
            error: {
              code: 'REVISION_CONFLICT',
              message: 'Review conflict.',
              request_id: 'review-A',
            },
          },
          { status: 409 },
        ),
      )
      .mockResolvedValueOnce(
        Response.json(
          {
            error: {
              code: 'NETWORK_ERROR',
              message: 'Comparison failed.',
              request_id: 'compare-B',
            },
          },
          { status: 500 },
        ),
      );
    vi.stubGlobal('fetch', fetch);
    render(
      <ReviewPanel
        document={document()}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    const input = screen.getByLabelText('Đơn vị bán hàng *');
    fireEvent.change(input, { target: { value: 'Keep my edits' } });
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
    });
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Đối chiếu bản mới' }));
    });
    const error = screen.getByRole('alert', { name: 'Lỗi lưu bản rà soát' });
    expect(error).toHaveTextContent('REVISION_CONFLICT');
    expect(error).toHaveTextContent('review-A');
    expect(error).not.toHaveTextContent('compare-B');
    expect(input).toHaveValue('Keep my edits');
    expect(screen.getByRole('button', { name: 'Lưu nháp' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Đối chiếu bản mới' })).toBeEnabled();
    fireEvent.change(input, { target: { value: 'More edits' } });
    await act(async () => {
      await vi.advanceTimersByTimeAsync(1000);
    });
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it('old runs are read-only and cannot export or overwrite current review', () => {
    render(
      <ReviewPanel
        document={{ ...document(), is_latest_run: false }}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    expect(screen.getByLabelText('Đơn vị bán hàng *')).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Lưu nháp' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Xuất JSON đã xác nhận' })).toBeDisabled();
  });
});

describe('Review progress, shortcuts, and history timeline', () => {
  function multiFieldDocument(revision = 1): DocumentDetail {
    const base = document(revision);
    return {
      ...base,
      definitions: [
        { field_id: 'seller_name', label: 'Đơn vị bán hàng', value_type: 'text', required: true },
        {
          field_id: 'invoice_number',
          label: 'Số hóa đơn',
          value_type: 'text',
          required: true,
        },
      ],
      review: {
        ...base.review!,
        fields: {
          seller_name: { is_reviewed: false, reviewed_value: null },
          invoice_number: { is_reviewed: false, reviewed_value: null },
        },
        effective_data: {
          seller_name: 'Công ty Mẫu',
          invoice_number: '',
        },
        validation_issues: [
          {
            field_path: 'invoice_number',
            code: 'REQUIRED',
            message: 'Thiếu số hóa đơn',
            severity: 'error',
          },
        ],
      },
    };
  }

  it('tracks reviewed field progress including explicit null deletions and invalid counts', () => {
    render(
      <ReviewPanel
        document={multiFieldDocument()}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    const bar = screen.getByRole('progressbar', { name: 'Tiến độ đối chiếu trường' });
    expect(bar).toHaveAttribute('aria-valuemin', '0');
    expect(bar).toHaveAttribute('aria-valuemax', '2');
    expect(bar).toHaveAttribute('aria-valuenow', '0');
    expect(screen.getByText('1 trường lỗi')).toBeVisible();

    fireEvent.click(screen.getAllByRole('button', { name: 'Xóa giá trị' })[0]);
    expect(bar).toHaveAttribute('aria-valuenow', '1');
    expect(screen.getByLabelText('Đơn vị bán hàng *').closest('article')).toHaveAttribute(
      'data-reviewed',
      'true',
    );

    fireEvent.click(screen.getAllByRole('checkbox', { name: 'Đã đối chiếu trường này' })[1]);
    expect(bar).toHaveAttribute('aria-valuenow', '2');
  });

  it('renders visual OCR confidence meter alongside OCR score text', () => {
    const view = render(
      <ReviewPanel
        document={document()}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    expect(screen.getByText('OCR nhỏ nhất: 80/100')).toBeVisible();
    const row = view.container.querySelector('.evidence-row');
    expect(row).toHaveAttribute('data-score-tone', 'high');
    expect(view.container.querySelector('.evidence-meter-fill')).toHaveStyle({ width: '80%' });
  });

  it('supports Ctrl+S save, Alt+Arrow navigation, IME guard, and shortcut guide toggle', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => multiFieldDocument(2),
    });
    vi.stubGlobal('fetch', fetchMock);
    const onFieldChange = vi.fn();
    render(
      <ReviewPanel
        document={multiFieldDocument()}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={onFieldChange}
      />,
    );

    const toggle = screen.getByRole('button', { name: 'Phím tắt' });
    expect(toggle).toHaveAttribute('aria-expanded', 'false');
    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByRole('region', { name: 'Hướng dẫn phím tắt' })).toBeVisible();
    fireEvent.click(toggle);
    expect(screen.queryByRole('region', { name: 'Hướng dẫn phím tắt' })).not.toBeInTheDocument();

    const sellerInput = screen.getByLabelText('Đơn vị bán hàng *');
    const invoiceInput = screen.getByLabelText('Số hóa đơn *');
    act(() => sellerInput.focus());
    fireEvent.keyDown(sellerInput, { key: 'ArrowDown', altKey: true });
    expect(invoiceInput).toHaveFocus();
    expect(onFieldChange).toHaveBeenCalledWith('invoice_number');

    fireEvent.keyDown(invoiceInput, { key: 'ArrowUp', altKey: true, keyCode: 229 });
    expect(invoiceInput).toHaveFocus();

    fireEvent.keyDown(invoiceInput, { key: 'ArrowUp', altKey: true });
    expect(sellerInput).toHaveFocus();

    act(() => invoiceInput.focus());
    fireEvent.change(invoiceInput, { target: { value: 'HD-001' } });
    const saveShortcut = createEvent.keyDown(invoiceInput, { key: 's', ctrlKey: true });
    fireEvent(invoiceInput, saveShortcut);
    expect(saveShortcut.defaultPrevented).toBe(true);
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
    expect(invoiceInput).toHaveFocus();
  });

  it('highlights differing fields in conflict comparison view', async () => {
    const serverDoc = document(2);
    serverDoc.review!.effective_data.seller_name = 'Công ty Máy chủ';
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce({
        ok: false,
        status: 409,
        json: async () => ({ error: { code: 'REVISION_CONFLICT', message: 'Bản đã thay đổi' } }),
      })
      .mockResolvedValueOnce({ ok: true, status: 200, json: async () => serverDoc });
    vi.stubGlobal('fetch', fetchMock);
    const view = render(
      <ReviewPanel
        document={document()}
        onUpdated={vi.fn()}
        onDirtyChange={vi.fn()}
        onFieldChange={vi.fn()}
      />,
    );
    fireEvent.change(screen.getByLabelText('Đơn vị bán hàng *'), {
      target: { value: 'Bản của tôi' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Đối chiếu bản mới' }));
    await screen.findByRole('region', { name: 'Đối chiếu chỉnh sửa với máy chủ' });
    const diffRow = view.container.querySelector('.conflict-box tbody tr');
    expect(diffRow).toHaveAttribute('data-differs', 'true');
    expect(screen.getByText('Khác')).toBeVisible();
  });

  it('renders HistoryPanel timeline events and run switcher cleanly in dark mode', async () => {
    window.document.documentElement.setAttribute('data-theme', 'dark');
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => ({
        ok: true,
        status: 200,
        json: async () => ({
          runs: [
            { run_id: 'run', status: 'succeeded', created_at: '2026-10-24T00:00:00Z' },
            { run_id: 'run-old', status: 'failed', created_at: '2026-10-23T00:00:00Z' },
          ],
          events: [
            { action: 'uploaded', occurred_at: '2026-10-24T00:00:00Z', revision: null },
            { action: 'confirmed', occurred_at: '2026-10-24T00:05:00Z', revision: 2 },
          ],
        }),
      })),
    );
    const onSelectRun = vi.fn();
    render(<HistoryPanel document={document()} onSelectRun={onSelectRun} />);
    fireEvent.click(screen.getByText('Lịch sử xử lý và thay đổi'));
    const timeline = await screen.findByRole('list', { name: 'Dòng thời gian sự kiện' });
    expect(timeline).toBeVisible();
    expect(screen.getByText('Tải tài liệu')).toBeVisible();
    expect(screen.getByText('Xác nhận')).toBeVisible();
    expect(screen.getByText('Revision 2')).toBeVisible();
    const items = timeline.querySelectorAll('li');
    expect(items[0]).toHaveAttribute('data-event-tone', 'info');
    expect(items[1]).toHaveAttribute('data-event-tone', 'success');
    const buttons = screen.getAllByRole('button', { name: 'Xem bản này' });
    expect(buttons[0]).toBeDisabled();
    fireEvent.click(buttons[1]);
    expect(onSelectRun).toHaveBeenCalledWith('run-old');
  });
});

it('saves row identity and explicit null edits alongside the current revision', async () => {
  const doc = document();
  const row_id = 'a'.repeat(32);
  doc.run.invoice = {
    header: {},
    rows: [
      {
        row_id,
        cells: {
          product_code: {
            observation: 'found',
            raw_value: '001',
            normalized_value: '001',
          },
        },
      },
    ],
  };
  doc.review!.invoice_edits = { header: {}, rows: [{ row_id, cells: {} }] };
  const updated = vi.fn();
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => new Response(JSON.stringify(doc))),
  );
  render(
    <ReviewPanel
      document={doc}
      onUpdated={updated}
      onDirtyChange={vi.fn()}
      onFieldChange={vi.fn()}
    />,
  );
  const cell = screen.getByLabelText('Mã hàng dòng 1');
  expect(cell).toHaveValue('001');
  fireEvent.change(cell, { target: { value: '' } });
  expect(cell).toHaveValue('');
  fireEvent.click(screen.getByText('+ Thêm dòng'));
  expect(screen.getByLabelText('Mã hàng dòng 2')).toHaveValue('');
  fireEvent.click(screen.getByLabelText('Xóa dòng 2'));
  await act(async () => fireEvent.click(screen.getByRole('button', { name: 'Lưu nháp' })));
  const request = vi.mocked(fetch).mock.calls.find(([, init]) => init?.method === 'PUT');
  expect(JSON.parse(String(request?.[1]?.body))).toMatchObject({
    expected_revision: 1,
    fields: {},
    invoice_edits: {
      rows: [{ row_id, cells: { product_code: { is_reviewed: true, reviewed_value: null } } }],
    },
  });
  vi.unstubAllGlobals();
});

it('collapses empty invoice groups, keeps zero visible and opens the requested fields', () => {
  const doc = document();
  doc.run.invoice = {
    header: {
      buyer_name: { observation: 'found', raw_value: 'Mẫu', normalized_value: 'Mẫu' },
      service_fee: { observation: 'found', raw_value: '0', normalized_value: 0 },
    },
    rows: [],
  };
  doc.review!.invoice_edits = {
    header: { buyer_name: { is_reviewed: true, reviewed_value: null } },
    rows: [],
  };
  render(
    <ReviewPanel
      document={doc}
      onUpdated={vi.fn()}
      onDirtyChange={vi.fn()}
      onFieldChange={vi.fn()}
    />,
  );
  const buyer = screen.getByLabelText('Tên bên mua');
  expect(buyer).not.toBeVisible();
  expect(screen.getByLabelText('Phí dịch vụ')).toBeVisible();
  expect(screen.getByLabelText('Phí dịch vụ')).toHaveValue('0');
  expect(screen.getByText('+ Thêm dòng')).not.toBeVisible();
  fireEvent.click(screen.getByText('Bên bán và bên mua').closest('summary')!);
  expect(buyer).toBeVisible();
  expect(buyer).toHaveValue('');
  fireEvent.change(buyer, { target: { value: 'Khách' } });
  fireEvent.change(buyer, { target: { value: '' } });
  expect(buyer).toBeVisible();
  const items = screen.getByRole('heading', { name: 'Hàng hóa' });
  items.scrollIntoView = vi.fn();
  fireEvent.change(screen.getByLabelText('Đi đến mục'), { target: { value: 'invoice-items' } });
  expect(items).toHaveFocus();
  expect(screen.getByText('+ Thêm dòng')).toBeVisible();
});
