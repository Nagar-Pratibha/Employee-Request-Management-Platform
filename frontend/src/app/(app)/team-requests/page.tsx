"use client";

import { useEffect, useState } from "react";
import { Alert, EmptyState, Pagination, Spinner, StatusBadge, TypeBadge } from "@/components/ui";
import { api, errorMessage } from "@/lib/api";
import { dayCount, formatRange } from "@/lib/format";
import type { Page, PublicRequest, RequestType } from "@/lib/types";

/**
 * Team-wide visibility of basic request information. The API returns PublicRequestDto only:
 * reasons and manager comments are never sent to this page.
 */
export default function TeamRequestsPage() {
  const [types, setTypes] = useState<RequestType[]>([]);
  const [filters, setFilters] = useState({ from: "", to: "", type: "", status: "", employee: "" });
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<PublicRequest> | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    api.get<RequestType[]>("/api/request-types").then(setTypes).catch(() => undefined);
  }, []);

  useEffect(() => {
    const t = setTimeout(() => {
      api
        .get<Page<PublicRequest>>("/api/requests/public", { ...filters, page, size: 20 })
        .then(setData)
        .catch((e) => setError(errorMessage(e)));
    }, 250);
    return () => clearTimeout(t);
  }, [filters, page]);

  const update = (key: keyof typeof filters, value: string) => {
    setPage(0);
    setFilters((f) => ({ ...f, [key]: value }));
  };

  return (
    <>
      <header className="page-header">
        <div>
          <h1>Team calendar</h1>
          <p className="muted">Who is on leave or working from home. Reasons and comments are private.</p>
        </div>
      </header>

      <div className="card filters">
        <label className="field">
          <span>Employee</span>
          <input placeholder="Search by name" value={filters.employee} onChange={(e) => update("employee", e.target.value)} />
        </label>
        <label className="field">
          <span>From</span>
          <input type="date" value={filters.from} onChange={(e) => update("from", e.target.value)} />
        </label>
        <label className="field">
          <span>To</span>
          <input type="date" value={filters.to} onChange={(e) => update("to", e.target.value)} />
        </label>
        <label className="field">
          <span>Type</span>
          <select value={filters.type} onChange={(e) => update("type", e.target.value)}>
            <option value="">All</option>
            {types.map((t) => (
              <option key={t.id} value={t.code}>
                {t.name}
              </option>
            ))}
          </select>
        </label>
        <label className="field">
          <span>Status</span>
          <select value={filters.status} onChange={(e) => update("status", e.target.value)}>
            <option value="">All</option>
            <option value="PENDING">Pending</option>
            <option value="APPROVED">Approved</option>
            <option value="REJECTED">Rejected</option>
            <option value="CANCELLED">Cancelled</option>
          </select>
        </label>
      </div>

      <Alert>{error}</Alert>
      {!data ? (
        <Spinner />
      ) : data.content.length === 0 ? (
        <EmptyState title="No requests match these filters" />
      ) : (
        <div className="card flush">
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Employee</th>
                  <th>Type</th>
                  <th>Dates</th>
                  <th>Days</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((r, i) => (
                  <tr key={i}>
                    <td>{r.employeeName}</td>
                    <td>
                      <TypeBadge code={r.requestType} name={r.requestTypeName} />
                    </td>
                    <td>{formatRange(r.startDate, r.endDate)}</td>
                    <td>{dayCount(r.startDate, r.endDate)}</td>
                    <td>
                      <StatusBadge status={r.status} />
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
