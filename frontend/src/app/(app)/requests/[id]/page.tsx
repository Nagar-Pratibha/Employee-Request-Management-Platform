"use client";

import Link from "next/link";
import { Suspense, useCallback, useEffect, useState } from "react";
import { useParams, useRouter, useSearchParams } from "next/navigation";
import { DecisionDialog } from "@/components/DecisionDialog";
import { RequestForm } from "@/components/RequestForm";
import { Alert, Spinner, StatusBadge, TypeBadge } from "@/components/ui";
import { api, ApiError, errorMessage } from "@/lib/api";
import { dayCount, formatDateTime, formatRange, humanize } from "@/lib/format";
import type { HistoryEntry, PrivateRequest } from "@/lib/types";

function describe(entry: HistoryEntry): string {
  const d = entry.details ?? {};
  switch (entry.action) {
    case "REQUEST_UPDATED": {
      const fields = (d.changedFields as string[] | undefined) ?? [];
      return fields.length ? `Changed: ${fields.map(humanize).join(", ")}` : "Saved without changes";
    }
    case "REQUEST_APPROVED":
    case "REQUEST_REJECTED":
      return d.hasComments ? "Decision recorded with comments" : "Decision recorded";
    default:
      return "";
  }
}

function RequestDetails() {
  const { id } = useParams<{ id: string }>();
  const router = useRouter();
  const params = useSearchParams();
  const [request, setRequest] = useState<PrivateRequest | null>(null);
  const [history, setHistory] = useState<HistoryEntry[]>([]);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState(params.get("created") ? "Request submitted. Your approver has been notified." : "");
  const [editing, setEditing] = useState(params.get("edit") === "1");
  const [decision, setDecision] = useState<"approve" | "reject" | null>(null);
  const [denied, setDenied] = useState(false);

  const load = useCallback(async () => {
    try {
      const [r, h] = await Promise.all([
        api.get<PrivateRequest>(`/api/requests/${id}`),
        api.get<HistoryEntry[]>(`/api/requests/${id}/history`),
      ]);
      setRequest(r);
      setHistory(h);
      if (!r.permissions.canEdit) setEditing(false);
    } catch (e) {
      if (e instanceof ApiError && e.status === 403) setDenied(true);
      setError(errorMessage(e));
    }
  }, [id]);

  useEffect(() => {
    load();
  }, [load]);

  async function cancel() {
    if (!request || !confirm("Cancel this request? This cannot be undone.")) return;
    try {
      const updated = await api.patch<PrivateRequest>(`/api/requests/${request.id}/cancel`);
      setRequest(updated);
      setNotice("Request cancelled.");
      load();
    } catch (e) {
      setError(errorMessage(e));
      load();
    }
  }

  if (denied) {
    return (
      <div className="card narrow">
        <h1>Private request</h1>
        <p className="muted">
          Only the requester, their assigned approver and authorized HR can view the details of this request. Basic
          information is available in the <Link href="/team-requests">team calendar</Link>.
        </p>
      </div>
    );
  }
  if (!request) return error ? <Alert>{error}</Alert> : <Spinner />;

  const { permissions: can } = request;

  return (
    <>
      <header className="page-header">
        <div>
          <p className="muted small">
            <button className="link" onClick={() => router.back()}>
              ← Back
            </button>
          </p>
          <h1>
            {request.requestType.name} request #{request.id}
          </h1>
        </div>
        <div className="actions">
          {can.canEdit && !editing && (
            <button className="btn btn-ghost" onClick={() => setEditing(true)}>
              Edit
            </button>
          )}
          {can.canCancel && (
            <button className="btn btn-ghost danger" onClick={cancel}>
              Cancel request
            </button>
          )}
          {can.canDecide && (
            <>
              <button className="btn btn-danger" onClick={() => setDecision("reject")}>
                Reject
              </button>
              <button className="btn btn-success" onClick={() => setDecision("approve")}>
                Approve
              </button>
            </>
          )}
        </div>
      </header>

      <Alert>{error}</Alert>
      <Alert kind="success">{notice}</Alert>

      <div className="grid-2">
        <section className="card">
          {editing ? (
            <>
              <h2>Edit request</h2>
              <RequestForm
                initial={{
                  requestTypeId: request.requestType.id,
                  startDate: request.startDate,
                  endDate: request.endDate,
                  reason: request.reason ?? "",
                }}
                submitLabel="Save changes"
                onCancel={() => setEditing(false)}
                onSubmit={async (v) => {
                  const updated = await api.put<PrivateRequest>(`/api/requests/${request.id}`, {
                    requestTypeId: v.requestTypeId,
                    startDate: v.startDate,
                    endDate: v.endDate,
                    reason: v.reason.trim() || null,
                    version: request.version,
                  });
                  setRequest(updated);
                  setEditing(false);
                  setNotice("Changes saved.");
                  load();
                }}
              />
            </>
          ) : (
            <dl className="details">
              <dt>Status</dt>
              <dd>
                <StatusBadge status={request.status} />
              </dd>
              <dt>Type</dt>
              <dd>
                <TypeBadge code={request.requestType.code} name={request.requestType.name} />
              </dd>
              <dt>Dates</dt>
              <dd>
                {formatRange(request.startDate, request.endDate)}{" "}
                <span className="muted">({dayCount(request.startDate, request.endDate)} day(s))</span>
              </dd>
              <dt>Employee</dt>
              <dd>
                {request.employee.name} <span className="muted">({request.employee.employeeCode})</span>
              </dd>
              <dt>Approver</dt>
              <dd>{request.assignedApprover.name}</dd>
              <dt>Submitted</dt>
              <dd>{formatDateTime(request.submittedAt)}</dd>
              <dt>Last updated</dt>
              <dd>{formatDateTime(request.updatedAt)}</dd>
              <dt>Reason</dt>
              <dd className="pre">{request.reason || <span className="muted">No reason given</span>}</dd>
            </dl>
          )}
        </section>

        <div className="stack">
          {request.decision && (
            <section className={`card decision decision-${request.decision.decision.toLowerCase()}`}>
              <h2>{request.decision.decision === "APPROVED" ? "Approved" : "Rejected"}</h2>
              <p className="muted small">
                by {request.decision.decidedBy.name} on {formatDateTime(request.decision.decidedAt)}
              </p>
              {request.decision.comments ? (
                <blockquote className="quote pre">{request.decision.comments}</blockquote>
              ) : (
                <p className="muted">No comments.</p>
              )}
            </section>
          )}
          {request.status === "PENDING" && (
            <section className="card">
              <h2>Awaiting decision</h2>
              <p className="muted">
                Waiting for {request.assignedApprover.name}. Requests are never approved automatically.
              </p>
            </section>
          )}
          <section className="card">
            <h2>History</h2>
            <ol className="timeline">
              {history.map((h, i) => (
                <li key={i}>
                  <div className="timeline-title">{humanize(h.action.replace(/^REQUEST_/, ""))}</div>
                  <div className="muted small">
                    {h.actor?.name ?? "System"} · {formatDateTime(h.timestamp)}
                  </div>
                  {describe(h) && <div className="small">{describe(h)}</div>}
                </li>
              ))}
            </ol>
          </section>
        </div>
      </div>

      {decision && (
        <DecisionDialog
          request={request}
          decision={decision}
          onClose={() => setDecision(null)}
          onDone={(updated) => {
            setRequest(updated);
            setDecision(null);
            setNotice(`Request ${updated.status.toLowerCase()}. The employee has been notified.`);
            load();
          }}
        />
      )}
    </>
  );
}

export default function RequestDetailsPage() {
  return (
    <Suspense fallback={<Spinner />}>
      <RequestDetails />
    </Suspense>
  );
}
