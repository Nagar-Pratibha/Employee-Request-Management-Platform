"use client";

import { useCallback, useEffect, useState } from "react";
import { useAuth } from "@/components/AuthProvider";
import { DecisionDialog } from "@/components/DecisionDialog";
import { RequestTable } from "@/components/RequestTable";
import { Alert, EmptyState, Pagination, Spinner } from "@/components/ui";
import { api, errorMessage } from "@/lib/api";
import type { Page, PrivateRequest, RequestStatus } from "@/lib/types";

type View = "pending" | "all" | RequestStatus;

export default function ManagerPage() {
  const { hasRole } = useAuth();
  const [view, setView] = useState<View>("pending");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<PrivateRequest> | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [dialog, setDialog] = useState<{ request: PrivateRequest; decision: "approve" | "reject" } | null>(null);

  const load = useCallback(() => {
    const path = view === "pending" ? "/api/manager/requests/pending" : "/api/manager/requests";
    const status = view === "pending" || view === "all" ? undefined : view;
    api
      .get<Page<PrivateRequest>>(path, { status, page, size: 15 })
      .then(setData)
      .catch((e) => setError(errorMessage(e)));
  }, [view, page]);

  useEffect(load, [load]);

  if (!hasRole("MANAGER")) return <Alert>Only managers can access approvals.</Alert>;

  const tabs: { value: View; label: string }[] = [
    { value: "pending", label: "Pending" },
    { value: "APPROVED", label: "Approved" },
    { value: "REJECTED", label: "Rejected" },
    { value: "CANCELLED", label: "Cancelled" },
    { value: "all", label: "All assigned" },
  ];

  return (
    <>
      <header className="page-header">
        <div>
          <h1>Approvals</h1>
          <p className="muted">Requests assigned to you as approver. Oldest pending requests are shown first.</p>
        </div>
      </header>

      <div className="tabs">
        {tabs.map((t) => (
          <button
            key={t.value}
            className={view === t.value ? "tab active" : "tab"}
            onClick={() => {
              setPage(0);
              setView(t.value);
            }}
          >
            {t.label}
          </button>
        ))}
      </div>

      <Alert>{error}</Alert>
      <Alert kind="success">{notice}</Alert>

      {!data ? (
        <Spinner />
      ) : data.content.length === 0 ? (
        <EmptyState title={view === "pending" ? "You're all caught up" : "No requests"}>
          {view === "pending" && "There are no requests waiting for your decision."}
        </EmptyState>
      ) : (
        <div className="card flush">
          <RequestTable
            requests={data.content}
            showEmployee
            actions={(r) =>
              r.permissions.canDecide && (
                <>
                  <button className="btn btn-success btn-sm" onClick={() => setDialog({ request: r, decision: "approve" })}>
                    Approve
                  </button>
                  <button className="btn btn-danger btn-sm" onClick={() => setDialog({ request: r, decision: "reject" })}>
                    Reject
                  </button>
                </>
              )
            }
          />
          <Pagination page={data.page} totalPages={data.totalPages} onChange={setPage} />
        </div>
      )}

      {dialog && (
        <DecisionDialog
          request={dialog.request}
          decision={dialog.decision}
          onClose={() => setDialog(null)}
          onDone={(updated) => {
            setDialog(null);
            setNotice(`${updated.employee.name}'s request was ${updated.status.toLowerCase()}.`);
            load();
          }}
        />
      )}
    </>
  );
}
