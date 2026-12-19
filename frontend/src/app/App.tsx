import { Introduction } from '../features/Introduction';
import { BackendStatus } from '../components/BackendStatus';
import { Notice } from '../components/Notice';
import { useCallback, useEffect, useRef, useState } from 'react';
import { FixtureViewer } from '../features/FixtureViewer';
import { AppNavigation } from '../components/AppNavigation';
import { Workspace } from '../features/documents/Workspace';
import { SessionBoundary } from '../features/auth/SessionBoundary';
import { useLiveReadiness } from '../lib/readiness';

export function App() {
  const [page, setPage] = useState<'intro' | 'demo' | 'workspace'>('intro');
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
      <AppNavigation active={page} onNavigate={navigate} blockedMessage={navigationError} />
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
            <p className="eyebrow">PHÒNG MẪU</p>
            <h1>Đối chiếu theo từng trường</h1>
            <p className="lead">
              Xem hợp đồng dữ liệu và các tình huống cần kiểm tra trước khi xây luồng review đầy đủ.
            </p>
            {capabilities ? (
              <FixtureViewer mode={capabilities.provider_mode} />
            ) : (
              <p>Đang chờ khả năng backend.</p>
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
          {capabilities
            ? ` · Provider: ${capabilities.gemini_model ?? capabilities.provider_mode}`
            : ''}
        </span>
      </footer>
    </div>
  );
}
