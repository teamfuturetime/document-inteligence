import { Introduction } from '../features/Introduction';
import { BackendStatus } from '../components/BackendStatus';
import { Notice } from '../components/Notice';
import { lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react';
import { FixtureViewer } from '../features/FixtureViewer';
import { AppNavigation } from '../components/AppNavigation';
import { Workspace } from '../features/documents/Workspace';
import { SessionBoundary } from '../features/auth/SessionBoundary';
import { useLiveReadiness } from '../lib/readiness';

const DocumentDemo = lazy(() => import('../features/DocumentDemo'));

export function App() {
  const [page, setPage] = useState<'intro' | 'demo' | 'workspace'>('workspace');
  const previousPage = useRef(page);
  useEffect(() => {
    if (previousPage.current !== page) {
      window.document.getElementById('main-content')?.focus();
      previousPage.current = page;
    }
  }, [page]);
  const [unsaved, setUnsaved] = useState(false);
  const [navigationError, setNavigationError] = useState('');
  const resetSession = useCallback(() => {
    setUnsaved(false);
    setNavigationError('');
  }, []);
  function navigate(next: 'intro' | 'demo' | 'workspace') {
    if (unsaved && next !== page) {
      setNavigationError('Hãy lưu nháp hoặc bỏ chỉnh sửa trước khi chuyển trang.');
      return false;
    }
    setNavigationError('');
    setPage(next);
    return true;
  }
  const connection = useLiveReadiness();
  const { capabilities } = connection;
  return (
    <div className="shell app-layout">
      <a className="skip-link" href="#main-content">
        Đi đến nội dung
      </a>
      <AppNavigation
        showDemo={capabilities?.provider_mode === 'fixture'}
        active={page}
        onNavigate={navigate}
        blockedMessage={navigationError}
      />
      <main id="main-content" tabIndex={-1}>
        {navigationError && <Notice tone="danger" message={navigationError} />}
        <BackendStatus connection={connection} />
        {page === 'intro' ? (
          <Introduction
            capabilities={capabilities}
            connectionStatus={connection.status}
            onStart={() => navigate('workspace')}
            onDemo={() => navigate('demo')}
          />
        ) : page === 'workspace' ? (
          <SessionBoundary unsaved={unsaved} onReset={resetSession}>
            <Workspace
              capabilities={capabilities}
              backendReady={connection.status === 'ready'}
              recovery={connection.recovery}
              onUnsavedChange={setUnsaved}
            />
          </SessionBoundary>
        ) : (
          <section className="section demo-section">
            <div className="panel-heading">
              <h1>Đối chiếu theo từng trường</h1>
              <button type="button" onClick={() => navigate('intro')}>
                Về giới thiệu
              </button>
            </div>
            {capabilities?.provider_mode === 'fixture' ? (
              <FixtureViewer mode="fixture" />
            ) : (
              <Suspense fallback={<p role="status">Đang mở tài liệu mẫu…</p>}>
                <DocumentDemo />
              </Suspense>
            )}
          </section>
        )}
      </main>
      <footer>
        <span>AI-02 · Document Intelligence</span>
        <span>
          OCR thật:{' '}
          {connection.status === 'reconnecting'
            ? 'đang kết nối lại'
            : connection.status === 'ready' &&
                (capabilities?.ocr_ready || capabilities?.gemini_model)
              ? 'sẵn sàng'
              : 'chưa sẵn sàng'}{' '}
          · Confidence chưa hiệu chỉnh
        </span>
      </footer>
    </div>
  );
}
