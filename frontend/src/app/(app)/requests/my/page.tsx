"use client";

import Link from "next/link";
import { Suspense, useCallback, useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { RequestTable } from "@/components/RequestTable";
import { Alert, EmptyState, Pagination, Spinner } from "@/components/ui";
import { api, errorMessage } from "@/lib/api";
import type { Page, PrivateRequest, RequestStatus } from "@/lib/types";

const FILTERS: { value: "" | RequestStatus; label: string }[] = [
  { value: "", label: "All" },
  { value: "PENDING", label: "Pending" },
  { value: "APPROVED", label: "Approved" },
  { value: "REJECTED", label: "Rejected" },
  { value: "CANCELLED", label: "Cancelled" },
];

function MyRequests() {
  const router = useRouter();
  const params = useSearchParams();
  const status = (params.get("status") ?? "") as "" | RequestStatus;
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<PrivateRequest> | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const load = useCallback(() => {
    setError("");
    api
      .get<Page<PrivateRequest>>("/api/requests/my", { status, page, size: 15 })
      .then(setData)
      .catch((e) => setError(errorMessage(e)));
  }, [status, page]);

  useEffect(load, [load]);

  async function cancel(r: PrivateRequest) {
    if (!confirm(`Cancel your ${r.requestType.name} request? This cannot be undone.`)) return;
    try {
      await api.patch(`/api/requests/${r.id}/cancel`);
      setNotice("Request cancelled.");
      load();
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <>
      <header className="page-header">
        <div>
          <h1>My requests</h1>
          <p className="muted">Pending requests can be edited or cancelled. Decided requests are read-only.</p>
        </div>
        <Link className="btn btn-primary" href="/requests/new">
          + New request
        </Link>
      </header>

      <div className="tabs">
        {FILTERS.map((f) => (
          <button
            key={f.value}
            className={status === f.value ? "tab active" : "tab"}
            onClick={() => {
              setPage(0);
              router.replace(f.value ? `/requests/my?status=${f.value}` : "/requests/my");
            }}
          >
            {f.label}
          </button>
        ))}
      </div>

      <Alert>{error}</Alert>
      <Alert kind="success">{notice}</Alert>

      {!data ? (
        <Spinner />
      ) : data.content.length === 0 ? (
        <EmptyState title="No requests found" />
      ) : (
        <div className="card flush">
          <RequestTable
            requests={data.content}
            actions={(r) =>
              r.permissions.canEdit && (
                <>
                  <Link className="btn btn-ghost btn-sm" href={`/requests/${r.id}?edit=1`}>
                    Edit
                  </Link>
                  <button className="btn btn-ghost btn-sm danger" onClick={() => cancel(r)}>
                    Cancel
                  </button>
                </>
              )
            }
          />
          <Pagination page={data.page} totalPages={data.totalPages} onChange={setPage} />
        </div>
      )}
    </>
  );
}

export default function MyRequestsPage() {
  return (
    <Suspense fallback={<Spinner />}>
      <MyRequests />
    </Suspense>
  );
}
