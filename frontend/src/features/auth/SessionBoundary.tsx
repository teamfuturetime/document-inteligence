import { Icon } from '../../components/Icon';
import { useEffect, useState, useSyncExternalStore } from 'react';
import type { ReactNode } from 'react';
import { TextInput } from '../../components/FormControl';
import { ReviewIdentityContext } from '../../lib/reviewDrafts';
import {
  getSessionSnapshot,
  login,
  logout,
  refreshSession,
  subscribeSession,
  watchSession,
} from '../../lib/session';

export function SessionBoundary({
  children,
  unsaved,
  onReset,
}: {
  children: ReactNode;
  unsaved: boolean;
  onReset: () => void;
}) {
  const { session, error, revision, uncertain } = useSyncExternalStore(
    subscribeSession,
    getSessionSnapshot,
  );
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [actionError, setActionError] = useState('');
  const [ready, setReady] = useState(false);
  useEffect(() => {
    let active = true;
    const controller = new AbortController();
    void refreshSession(controller.signal).finally(() => {
      if (active) setReady(true);
    });
    const stop = watchSession();
    return () => {
      active = false;
      controller.abort();
      stop();
    };
  }, []);
  useEffect(() => {
    onReset();
    setPassword('');
    setActionError('');
  }, [revision, onReset]);

  if (!ready || !session) {
    return (
      <section className="section auth-state" aria-label="Phiên đăng nhập" aria-busy={!error}>
        <div className="auth-mark">
          <Icon name="lock" size={26} />
        </div>
        {error ? (
          <>
            <p role="alert">{error}</p>
            <button onClick={() => void refreshSession()}>Thử lại phiên</button>
          </>
        ) : (
          <p role="status">Đang kiểm tra phiên…</p>
        )}
      </section>
    );
  }
  if (session.mode === 'session' && !session.user) {
    return (
      <section className="section auth-panel" aria-label="Đăng nhập">
        <div className="auth-header">
          <div className="auth-mark">
            <Icon name="lock" size={26} />
          </div>
          <p className="eyebrow">Không gian riêng của bạn</p>
          <h1>Đăng nhập để xử lý tài liệu</h1>
          <p>
            Mỗi tài khoản chỉ truy cập tài liệu của mình. Liên hệ người quản lý để được cấp tài
            khoản.
          </p>
        </div>
        {(error || actionError) && (
          <p role="alert" className="notice">
            {actionError || error}
          </p>
        )}
        <form
          onSubmit={(event) => {
            event.preventDefault();
            setBusy(true);
            setActionError('');
            void login(username, password)
              .catch((reason: Error) => setActionError(reason.message))
              .finally(() => {
                setPassword('');
                setBusy(false);
              });
          }}
        >
          <label>
            Tên đăng nhập
            <TextInput
              name="username"
              autoComplete="username"
              required
              pattern="[a-z][a-z0-9_-]{2,31}"
              maxLength={32}
              value={username}
              disabled={busy}
              onChange={(event) => setUsername(event.target.value)}
            />
          </label>
          <label>
            Mật khẩu
            <TextInput
              name="password"
              type="password"
              autoComplete="current-password"
              required
              minLength={12}
              maxLength={128}
              value={password}
              disabled={busy}
              onChange={(event) => setPassword(event.target.value)}
            />
          </label>
          <button className="primary" disabled={busy} type="submit">
            {busy ? 'Đang đăng nhập…' : 'Đăng nhập'}
          </button>
        </form>
      </section>
    );
  }
  return (
    <ReviewIdentityContext.Provider key={revision} value={session.user?.id ?? 'local'}>
      <div>
        {error && (
          <p role="status" className="session-verification" aria-label="Xác minh phiên">
            Chưa xác minh lại được phiên. Bản nháp vẫn được giữ; đang chờ kết nối.
          </p>
        )}
        {session.mode === 'session' && session.user && (
          <section
            className="session-bar"
            aria-label="Tài khoản hiện tại"
            data-session-state={uncertain ? 'verifying' : 'active'}
          >
            <div className="account-identity">
              <span className="account-avatar" aria-hidden="true">
                {session.user.username.charAt(0).toUpperCase()}
              </span>
              <div className="account-details">
                <span className="account-label">
                  Đang đăng nhập: <strong>{session.user.username}</strong>
                </span>
                <span className="session-pill" data-state={uncertain ? 'verifying' : 'active'}>
                  <span className="session-pill-dot" aria-hidden="true" />
                  {uncertain ? 'Đang xác minh phiên' : 'Phiên hoạt động'}
                </span>
              </div>
            </div>
            <button
              className="session-logout"
              disabled={busy || unsaved || uncertain}
              onClick={() => {
                setBusy(true);
                setActionError('');
                void logout()
                  .catch((reason: Error) => setActionError(reason.message))
                  .finally(() => setBusy(false));
              }}
            >
              Đăng xuất
            </button>
            {unsaved && (
              <span className="session-hint">Hãy lưu hoặc bỏ chỉnh sửa trước khi đăng xuất.</span>
            )}
            {actionError && (
              <p role="alert" className="notice">
                {actionError}
              </p>
            )}
          </section>
        )}
        {children}
      </div>
    </ReviewIdentityContext.Provider>
  );
}
