/** Accepts typing or pasting a code, including one copied with spaces. */
export default function CodeInput({ value, onChange, describedBy }) {
  return (
    <label className="field">
      <span>6-digit code</span>
      <input
        className="code-input"
        required
        autoFocus
        inputMode="numeric"
        autoComplete="one-time-code"
        placeholder="000000"
        value={value}
        aria-describedby={describedBy}
        aria-invalid={describedBy ? true : undefined}
        onChange={(event) => onChange(event.target.value.replace(/\D/g, '').slice(0, 6))}
      />
    </label>
  );
}
