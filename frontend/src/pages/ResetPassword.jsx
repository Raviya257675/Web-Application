import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import AuthPhotoPanel from '../components/AuthPhotoPanel';
import CodeInput from '../components/CodeInput.jsx';
import { authApi } from '../api';

export default function ResetPassword() {
  const navigate = useNavigate();
  const { state } = useLocation();
  const [email, setEmail] = useState(state?.email || '');
  const [code, setCode] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (event) => {
    event.preventDefault();
    setError('');
    if (password !== confirm) { setError('Passwords do not match.'); return; }
    setBusy(true);
    try {
      await authApi.resetPassword({ email, code, newPassword: password });
      navigate('/login', { replace: true, state: { passwordReset: true } });
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  };

  return (
    <div className="auth">
      <div className="auth__card auth__card--split">
        <AuthPhotoPanel />
        <div className="auth__form">
          <h1>Set a new password</h1>
          <p className="muted" role="status">{state?.sent
            ? 'If an account uses that address, a 6-digit code is on its way. It works for 10 minutes. Check your spam folder too.'
            : 'Enter the 6-digit code from your email.'}</p>
          <form onSubmit={submit}>
            {error ? <div id="code-error" className="error-box" role="alert" style={{ marginBottom: 16 }}>{error}</div> : null}
            <label className="field">
              <span>Email address</span>
              <input type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
            </label>
            <CodeInput value={code} onChange={setCode} describedBy={error ? 'code-error' : undefined} />
            <label className="field">
              <span>New password</span>
              <input type="password" required minLength={8} maxLength={72} autoComplete="new-password" placeholder="At least 8 characters" value={password} onChange={(e) => setPassword(e.target.value)} />
            </label>
            <label className="field">
              <span>Confirm new password</span>
              <input type="password" required autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />
            </label>
            <button type="submit" className="btn btn--primary btn--block btn--lg" disabled={busy || code.length !== 6}>
              {busy ? <><span className="spinner" /> Saving…</> : 'Save new password'}
            </button>
          </form>
          <p className="auth__foot"><Link to="/forgot-password">Send a new code</Link></p>
          <p className="auth__foot"><Link to="/login" className="muted">← Back to sign in</Link></p>
        </div>
      </div>
    </div>
  );
}
