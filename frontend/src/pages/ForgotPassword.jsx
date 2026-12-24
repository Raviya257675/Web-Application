import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AuthPhotoPanel from '../components/AuthPhotoPanel';
import { authApi } from '../api';

export default function ForgotPassword() {
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (event) => {
    event.preventDefault();
    setError(''); setBusy(true);
    try {
      await authApi.forgotPassword({ email });
      navigate('/reset-password', { state: { email, sent: true } });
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
          <h1>Forgot your password?</h1>
          <p className="muted">Enter your email address and we will send you a code to set a new one.</p>
          <form onSubmit={submit}>
            {error ? <div className="error-box" role="alert" style={{ marginBottom: 16 }}>{error}</div> : null}
            <label className="field">
              <span>Email address</span>
              <input type="email" autoComplete="email" required placeholder="you@example.com" value={email} onChange={(e) => setEmail(e.target.value)} />
            </label>
            <button type="submit" className="btn btn--primary btn--block btn--lg" disabled={busy}>
              {busy ? <><span className="spinner" /> Sending…</> : 'Send code'}
            </button>
          </form>
          <p className="auth__foot"><Link to="/reset-password" state={{ email }}>I already have a code</Link></p>
          <p className="auth__foot"><Link to="/login" className="muted">← Back to sign in</Link></p>
        </div>
      </div>
    </div>
  );
}
