"use client";

import { useState } from "react";
import { Alert, Modal } from "@/components/ui";
import { api, errorMessage } from "@/lib/api";
import { formatRange } from "@/lib/format";
import type { PrivateRequest } from "@/lib/types";

/** Approve / reject dialog with optional private comments. */
export function DecisionDialog({
  request,
  decision,
  onClose,
  onDone,
}: {
  request: PrivateRequest;
  decision: "approve" | "reject";
  onClose: () => void;
  onDone: (updated: PrivateRequest) => void;
}) {
  const [comments, setComments] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const approve = decision === "approve";

  async function submit() {
    setBusy(true);
    setError("");
    try {
      const updated = await api.post<PrivateRequest>(`/api/manager/requests/${request.id}/${decision}`, {
        comments: comments.trim() || null,
      });
      onDone(updated);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal title={approve ? "Approve request" : "Reject request"} onClose={onClose}>
      <p>
        <strong>{request.employee.name}</strong> · {request.requestType.name} ·{" "}
        {formatRange(request.startDate, request.endDate)}
      </p>
      {request.reason && (
        <blockquote className="quote">
          <span className="muted small">Reason (private)</span>
          <br />
          {request.reason}
        </blockquote>
      )}
      <Alert>{error}</Alert>
      <label className="field">
        <span>
          Comments <span className="muted">(optional, private)</span>
        </span>
        <textarea rows={3} maxLength={2000} value={comments} onChange={(e) => setComments(e.target.value)} />
      </label>
      <p className="muted small">This decision is final and will be recorded in the approval history.</p>
      <div className="actions">
        <button className="btn btn-ghost" onClick={onClose} disabled={busy}>
          Back
        </button>
        <button className={approve ? "btn btn-success" : "btn btn-danger"} onClick={submit} disabled={busy}>
          {busy ? "Saving…" : approve ? "Approve" : "Reject"}
        </button>
      </div>
    </Modal>
  );
}
