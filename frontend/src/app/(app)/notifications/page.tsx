"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { Alert, EmptyState, Pagination, Spinner } from "@/components/ui";
import { api, errorMessage } from "@/lib/api";
import { formatDateTime, humanize } from "@/lib/format";
import type { Notification, Page } from "@/lib/types";

export default function NotificationsPage() {
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<Notification> | null>(null);
  const [error, setError] = useState("");

  const load = useCallback(() => {
    api
      .get<Page<Notification>>("/api/notifications", { unreadOnly, page, size: 20 })
      .then(setData)
      .catch((e) => setError(errorMessage(e)));
  }, [unreadOnly, page]);

  useEffect(load, [load]);

  async function markRead(n: Notification) {
    if (n.read) return;
    try {
      await api.patch(`/api/notifications/${n.id}/read`);
      load();
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  async function markAll() {
    try {
      await api.patch("/api/notifications/read-all");
      load();
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <>
      <header className="page-header">
        <div>
          <h1>Notifications</h1>
          <p className="muted">Updates about your requests and approvals.</p>
        </div>
        <div className="actions">
          <label className="checkbox">
            <input
              type="checkbox"
              checked={unreadOnly}
              onChange={(e) => {
                setPage(0);
                setUnreadOnly(e.target.checked);
              }}
            />
            Unread only
          </label>
          <button className="btn btn-ghost" onClick={markAll}>
            Mark all as read
          </button>
        </div>
      </header>
      <Alert>{error}</Alert>

      {!data ? (
        <Spinner />
      ) : data.content.length === 0 ? (
        <EmptyState title="No notifications" />
      ) : (
        <div className="card flush">
          <ul className="notifications">
            {data.content.map((n) => (
              <li key={n.id} className={n.read ? "read" : "unread"}>
                <div className="grow">
                  <div className="small muted">
                    {humanize(n.notificationType)} · {formatDateTime(n.createdAt)}
                  </div>
                  <div>{n.message}</div>
                </div>
                <div className="cell-actions">
                  {n.requestId && (
                    <Link className="btn btn-ghost btn-sm" href={`/requests/${n.requestId}`} onClick={() => markRead(n)}>
                      Open
                    </Link>
                  )}
                  {!n.read && (
                    <button className="btn btn-ghost btn-sm" onClick={() => markRead(n)}>
                      Mark read
                    </button>
                  )}
                </div>
              </li>
            ))}
          </ul>
          <Pagination page={data.page} totalPages={data.totalPages} onChange={setPage} />
        </div>
      )}
    </>
  );
}
