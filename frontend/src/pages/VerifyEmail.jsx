import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AuthPhotoPanel from '../components/AuthPhotoPanel';
import CodeInput from '../components/CodeInput.jsx';
import { authApi } from '../api';

const KEY = 'meridian.hms.pendingRegistration';

/** Survives a page refresh. Holds only an opaque id and the address, never the password. */
export function savePending(data) {
  sessionStorage.setItem(KEY, JSON.stringify({
    registrationId: data.registrationId,
    email: data.email,
    resendAt: Date.now() + (data.resendAfterSeconds || 60) * 1000,
  }));
}

function readPending() {
  try { return JSON.parse(sessionStorage.getItem(KEY)); } catch { return null; }
}

export default function VerifyEmail() {
  const navigate = useNavigate();
  const [pending, setPending] = useState(readPending);
  const [code, setCode] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [now, setNow] = useState(Date.now());
  const wait = pending ? Math.max(0, Math.ceil((pending.resendAt - now) / 1000)) : 0;

  useEffect(() => {
    if (wait <= 0) return undefined;
    const timer = setTimeout(() => setNow(Date.now()), 1000);
    return () => clearTimeout(timer);
  }, [wait, now]);

  const submit = async (event) => {
    event.preventDefault();
    setError(''); setNotice(''); setBusy(true);
    try {
      const { data } = await authApi.verify({ registrationId: pending.registrationId, code });
      sessionStorage.removeItem(KEY);
      navigate('/login', { replace: true, state: { registered: true, pending: data.approvalStatus === 'PENDING' } });
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  };

  const resend = async () => {
    setError(''); setNotice(''); setBusy(true);
    try {
      const { data } = await authApi.resendCode({ registrationId: pending.registrationId });
      savePending(data);
      setPending(readPending()); setNow(Date.now()); setCode('');
      setNotice('A new code was sent. The earlier code no longer works.');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="auth">
      <div className="auth__card auth__card--split">
        <AuthPhotoPanel signup />
        <div className="auth__form">
          <h1>Check your email</h1>
          {!pending ? (
            <>
              <p className="muted">There is no sign-up waiting on this device.</p>
              <Link className="btn btn--primary btn--block btn--lg" to="/register">Create an account</Link>
            </>
          ) : (
            <>
              <p className="muted">We sent a 6-digit code to <strong>{pending.email}</strong>. Enter it within 10 minutes. Check your spam folder too.</p>
              <form onSubmit={submit}>
                {error ? <div id="code-error" className="error-box" role="alert" style={{ marginBottom: 16 }}>{error}</div> : null}
                {notice ? <p role="status">{notice}</p> : null}
                <CodeInput value={code} onChange={setCode} describedBy={error ? 'code-error' : undefined} />
                <button type="submit" className="btn btn--primary btn--block btn--lg" disabled={busy || code.length !== 6}>
                  {busy ? <><span className="spinner" /> Please wait…</> : 'Confirm email'}
                </button>
              </form>
              <button type="button" className="btn btn--block" style={{ marginTop: 12 }} disabled={busy || wait > 0} onClick={resend}>
                {wait > 0 ? `Send a new code in ${wait}s` : 'Send a new code'}
              </button>
              <p className="auth__foot">Wrong address? <Link to="/register">Register again</Link></p>
            </>
          )}
          <p className="auth__foot"><Link to="/login" className="muted">← Back to sign in</Link></p>
        </div>
      </div>
    </div>
  );
}
