import { useState } from 'react';
import { feedbackApi } from '../api';
import { useAuth } from '../context/AuthContext.jsx';
import { useToast } from '../context/ToastContext.jsx';
import { useApi } from '../hooks/useApi';
import { Badge, Empty, ErrorState, Field, Loader, PageHead } from '../components/ui';
import { dateTime } from '../utils/format';

const CATEGORIES = [['GENERAL', 'General enquiry'], ['APPOINTMENT', 'Appointments'], ['BILLING', 'Billing'], ['TECHNICAL', 'Technical support'], ['SUGGESTION', 'Suggestion']];
const STATUSES = [['OPEN', 'Open', 'warning'], ['IN_PROGRESS', 'In progress', 'info'], ['RESOLVED', 'Resolved', 'success']];
const BLANK = { category: 'GENERAL', subject: '', message: '' };

export default function Support() {
  const { role } = useAuth();
  const toast = useToast();
  const isAdmin = role === 'ADMIN';
  const [form, setForm] = useState(BLANK);
  const [busy, setBusy] = useState(false);
  const { data, loading, error, refetch } = useApi(() => feedbackApi.list(isAdmin), [isAdmin]);
  const update = (key) => (event) => setForm({ ...form, [key]: event.target.value });

  const submit = async (event) => {
    event.preventDefault();
    setBusy(true);
    try {
      await feedbackApi.create(form);
      setForm(BLANK);
      toast.success('Your request was sent.');
      refetch();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusy(false);
    }
  };

  const setStatus = async (item, status) => {
    try {
      await feedbackApi.setStatus(item.id, status);
      toast.success('Status updated.');
      refetch();
    } catch (err) {
      toast.error(err.message);
    }
  };

  return (
    <div className="page">
      <PageHead eyebrow="Support" title="Help & feedback" description="Ask for help or share an idea. Please do not include medical details." />
      <div className="grid-2">
        <form className="card" onSubmit={submit}>
          <h2>New request</h2>
          <Field label="Category">
            <select value={form.category} onChange={update('category')}>{CATEGORIES.map(([value, label]) => <option key={value} value={value}>{label}</option>)}</select>
          </Field>
          <Field label="Subject"><input required maxLength={120} value={form.subject} onChange={update('subject')} /></Field>
          <Field label="Message"><textarea required rows={5} maxLength={2000} value={form.message} onChange={update('message')} /></Field>
          <button className="btn btn--primary" disabled={busy}>{busy ? 'Sending…' : 'Send request'}</button>
        </form>
        <section className="card">
          <h2>{isAdmin ? 'All requests' : 'My requests'}</h2>
          {loading ? <Loader label="Loading requests…" /> : error ? <ErrorState error={error} onRetry={refetch} />
            : !data?.length ? <Empty title="No requests yet" message="Requests and their progress appear here." />
              : data.map((item) => {
                const [, label, tone] = STATUSES.find(([value]) => value === item.status);
                return (
                  <article key={item.id} className="support-item">
                    <div className="row-gap"><Badge tone={tone}>{label}</Badge><span className="muted">{CATEGORIES.find(([value]) => value === item.category)?.[1]}</span></div>
                    <h3>{item.subject}</h3>
                    <p>{item.message}</p>
                    <p className="muted">{isAdmin ? `${item.userName} · ` : ''}{dateTime(item.createdAt)}</p>
                    {isAdmin ? (
                      <select aria-label={`Status of ${item.subject}`} value={item.status} onChange={(event) => setStatus(item, event.target.value)}>
                        {STATUSES.map(([value, text]) => <option key={value} value={value}>{text}</option>)}
                      </select>
                    ) : null}
                  </article>
                );
              })}
        </section>
      </div>
    </div>
  );
}
