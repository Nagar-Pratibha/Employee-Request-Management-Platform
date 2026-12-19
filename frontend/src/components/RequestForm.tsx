"use client";

import { useEffect, useState } from "react";
import { Alert } from "@/components/ui";
import { api, ApiError, errorMessage } from "@/lib/api";
import { dayCount } from "@/lib/format";
import type { RequestType } from "@/lib/types";

export interface RequestFormValues {
  requestTypeId: number | "";
  startDate: string;
  endDate: string;
  reason: string;
}

const MAX_REASON = 2000;

/**
 * Shared create/edit form. Only the employee-editable fields exist here (type, dates, reason);
 * owner, approver and status are decided by the server.
 */
export function RequestForm({
  initial,
  submitLabel,
  onSubmit,
  onCancel,
}: {
  initial: RequestFormValues;
  submitLabel: string;
  onSubmit: (values: RequestFormValues & { requestTypeId: number }) => Promise<void>;
  onCancel?: () => void;
}) {
  const [types, setTypes] = useState<RequestType[]>([]);
  const [values, setValues] = useState(initial);
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    api
      .get<RequestType[]>("/api/request-types")
      .then((t) => {
        setTypes(t);
        setValues((v) => (v.requestTypeId === "" && t.length > 0 ? { ...v, requestTypeId: t[0].id } : v));
      })
      .catch((e) => setError(errorMessage(e)));
  }, []);

  const set = <K extends keyof RequestFormValues>(key: K, value: RequestFormValues[K]) =>
    setValues((v) => ({ ...v, [key]: value }));

  const rangeValid = !values.startDate || !values.endDate || values.endDate >= values.startDate;

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError("");
    setFieldErrors({});
    if (values.requestTypeId === "") return setError("Please choose a request type.");
    if (!rangeValid) return setError("End date must be on or after the start date.");
    setBusy(true);
    try {
      await onSubmit({ ...values, requestTypeId: values.requestTypeId });
    } catch (err) {
      setError(errorMessage(err));
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="form" onSubmit={handleSubmit} noValidate>
      <Alert>{error}</Alert>

      <fieldset className="field">
        <legend>Request type</legend>
        <div className="segmented">
          {types.map((t) => (
            <label key={t.id} className={values.requestTypeId === t.id ? "segment active" : "segment"}>
              <input
                type="radio"
                name="requestType"
                value={t.id}
                checked={values.requestTypeId === t.id}
                onChange={() => set("requestTypeId", t.id)}
              />
              {t.name}
            </label>
          ))}
        </div>
      </fieldset>

      <div className="row">
        <label className="field">
          <span>Start date</span>
          <input type="date" required value={values.startDate} onChange={(e) => {
            const start = e.target.value;
            setValues((v) => ({ ...v, startDate: start, endDate: !v.endDate || v.endDate < start ? start : v.endDate }));
          }} />
          {fieldErrors.startDate && <small className="error-text">{fieldErrors.startDate}</small>}
        </label>
        <label className="field">
          <span>End date</span>
          <input type="date" required min={values.startDate || undefined} value={values.endDate} onChange={(e) => set("endDate", e.target.value)} />
          {fieldErrors.endDate && <small className="error-text">{fieldErrors.endDate}</small>}
        </label>
      </div>
      {values.startDate && values.endDate && rangeValid && (
        <p className="muted small">
          {dayCount(values.startDate, values.endDate)} calendar day(s)
        </p>
      )}

      <label className="field">
        <span>
          Reason <span className="muted">(optional, private)</span>
        </span>
        <textarea
          rows={4}
          maxLength={MAX_REASON}
          value={values.reason}
          onChange={(e) => set("reason", e.target.value)}
          placeholder="Only you, your approver and authorized HR can see this."
        />
        <small className="muted">
          {values.reason.length}/{MAX_REASON}
        </small>
      </label>

      <div className="actions">
        {onCancel && (
          <button type="button" className="btn btn-ghost" onClick={onCancel} disabled={busy}>
            Discard
          </button>
        )}
        <button className="btn btn-primary" disabled={busy || types.length === 0}>
          {busy ? "Saving…" : submitLabel}
        </button>
      </div>
    </form>
  );
}
