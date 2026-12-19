"use client";

import Link from "next/link";
import { StatusBadge, TypeBadge } from "@/components/ui";
import { dayCount, formatDateTime, formatRange } from "@/lib/format";
import type { PrivateRequest } from "@/lib/types";

/** Table of private request views (own requests or requests assigned to the viewer). */
export function RequestTable({
  requests,
  showEmployee = false,
  actions,
}: {
  requests: PrivateRequest[];
  showEmployee?: boolean;
  actions?: (r: PrivateRequest) => React.ReactNode;
}) {
  return (
    <div className="table-wrap">
      <table className="table">
        <thead>
          <tr>
            {showEmployee && <th>Employee</th>}
            <th>Type</th>
            <th>Dates</th>
            <th>Days</th>
            <th>Status</th>
            <th>Submitted</th>
            <th aria-label="Actions" />
          </tr>
        </thead>
        <tbody>
          {requests.map((r) => (
            <tr key={r.id}>
              {showEmployee && <td>{r.employee.name}</td>}
              <td>
                <TypeBadge code={r.requestType.code} name={r.requestType.name} />
              </td>
              <td>{formatRange(r.startDate, r.endDate)}</td>
              <td>{dayCount(r.startDate, r.endDate)}</td>
              <td>
                <StatusBadge status={r.status} />
              </td>
              <td className="muted">{formatDateTime(r.submittedAt)}</td>
              <td className="cell-actions">
                {actions?.(r)}
                <Link className="btn btn-ghost btn-sm" href={`/requests/${r.id}`}>
                  Details
                </Link>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
