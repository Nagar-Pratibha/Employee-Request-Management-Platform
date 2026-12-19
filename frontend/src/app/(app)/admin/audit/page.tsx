"use client";

import { useEffect, useState } from "react";
import { useAuth } from "@/components/AuthProvider";
import { Alert, EmptyState, Pagination, Spinner } from "@/components/ui";
import { api, errorMessage } from "@/lib/api";
import { formatDateTime, humanize } from "@/lib/format";
import type { AuditLog, Page } from "@/lib/types";

const ACTIONS = [
  "REQUEST_CREATED",
  "REQUEST_UPDATED",
  "REQUEST_CANCELLED",
  "REQUEST_APPROVED",
  "REQUEST_REJECTED",
  "EMPLOYEE_CREATED",
  "EMPLOYEE_MANAGER_CHANGED",
  "EMPLOYEE_ROLES_CHANGED",
  "EMPLOYEE_STATUS_CHANGED",
];

/** Read-only, append-only audit trail (ADMIN / HR). */
export default function AuditPage() {
  const { hasRole } = useAuth();
  const [action, setAction] = useState("");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<AuditLog> | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    api
      .get<Page<AuditLog>>("/api/admin/audit-logs", { action, page, size: 50 })
      .then(setData)
      .catch((e) => setError(errorMessage(e)));
  }, [action, page]);

  if (!hasRole("ADMIN") && !hasRole("HR")) return <Alert>Administrator or HR access is required.</Alert>;

  return (
    <>
      <header className="page-header">
        <div>
          <h1>Audit log</h1>
          <p className="muted">Append-only record of important actions. Private reasons and comments are never logged here.</p>
        </div>
      </header>
      <div className="card filters">
        <label className="field">
          <span>Action</span>
          <select
            value={action}
            onChange={(e) => {
              setPage(0);
              setAction(e.target.value);
            }}
          >
            <option value="">All actions</option>
            {ACTIONS.map((a) => (
              <option key={a} value={a}>
                {humanize(a)}
              </option>
            ))}
          </select>
        </label>
      </div>
      <Alert>{error}</Alert>
      {!data ? (
        <Spinner />
      ) : data.content.length === 0 ? (
        <EmptyState title="No audit entries" />
      ) : (
        <div className="card flush">
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>When</th>
                  <th>Actor</th>
                  <th>Action</th>
                  <th>Entity</th>
                  <th>Details</th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((a) => (
                  <tr key={a.id}>
                    <td className="muted nowrap">{formatDateTime(a.createdAt)}</td>
                    <td>{a.actor?.name ?? "System"}</td>
                    <td>{humanize(a.action)}</td>
                    <td className="nowrap">
                      {humanize(a.entityType)} #{a.entityId}
                    </td>
                    <td>
                      <code className="meta">{a.metadata ? JSON.stringify(a.metadata) : ""}</code>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination page={data.page} totalPages={data.totalPages} onChange={setPage} />
        </div>
      )}
    </>
  );
}
