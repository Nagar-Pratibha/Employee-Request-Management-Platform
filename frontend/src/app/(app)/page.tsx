"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { useAuth } from "@/components/AuthProvider";
import { Alert, EmptyState, Spinner, StatusBadge, TypeBadge } from "@/components/ui";
import { api, errorMessage } from "@/lib/api";
import { formatRange, todayIso } from "@/lib/format";
import type { Page, PrivateRequest, PublicRequest } from "@/lib/types";

interface Summary {
  myPending: number;
  awaitingMyDecision: number;
}

export default function DashboardPage() {
  const { user, hasRole } = useAuth();
  const [summary, setSummary] = useState<Summary | null>(null);
  const [unread, setUnread] = useState(0);
  const [recent, setRecent] = useState<PrivateRequest[]>([]);
  const [outToday, setOutToday] = useState<PublicRequest[]>([]);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const today = todayIso();
    Promise.all([
      api.get<Summary>("/api/requests/summary"),
      api.get<{ unread: number }>("/api/notifications/unread-count"),
      api.get<Page<PrivateRequest>>("/api/requests/my", { size: 5 }),
      api.get<Page<PublicRequest>>("/api/requests/public", { from: today, to: today, status: "APPROVED", size: 10 }),
    ])
      .then(([s, n, mine, today]) => {
        setSummary(s);
        setUnread(n.unread);
        setRecent(mine.content);
        setOutToday(today.content);
      })
      .catch((e) => setError(errorMessage(e)))
      .finally(() => setLoading(false));
  }, []);

  if (loading) return <Spinner />;

  return (
    <>
      <header className="page-header">
        <div>
          <h1>Welcome, {user?.name.split(" ")[0]}</h1>
          <p className="muted">Here is what needs your attention today.</p>
        </div>
        <Link className="btn btn-primary" href="/requests/new">
          + New request
        </Link>
      </header>
      <Alert>{error}</Alert>

      <section className="stats">
        <Link href="/requests/my?status=PENDING" className="stat">
          <span className="stat-value">{summary?.myPending ?? 0}</span>
          <span className="stat-label">My pending requests</span>
        </Link>
        {hasRole("MANAGER") && (
          <Link href="/manager" className="stat stat-accent">
            <span className="stat-value">{summary?.awaitingMyDecision ?? 0}</span>
            <span className="stat-label">Awaiting my decision</span>
          </Link>
        )}
        <Link href="/notifications" className="stat">
          <span className="stat-value">{unread}</span>
          <span className="stat-label">Unread notifications</span>
        </Link>
      </section>

      <div className="grid-2">
        <section className="card">
          <div className="card-header">
            <h2>My recent requests</h2>
            <Link href="/requests/my">View all</Link>
          </div>
          {recent.length === 0 ? (
            <EmptyState title="No requests yet">Submit your first Leave or WFH request.</EmptyState>
          ) : (
            <ul className="list">
              {recent.map((r) => (
                <li key={r.id}>
                  <Link href={`/requests/${r.id}`} className="list-row">
                    <TypeBadge code={r.requestType.code} name={r.requestType.name} />
                    <span className="grow">{formatRange(r.startDate, r.endDate)}</span>
                    <StatusBadge status={r.status} />
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </section>

        <section className="card">
          <div className="card-header">
            <h2>Away or remote today</h2>
            <Link href="/team-requests">Team calendar</Link>
          </div>
          {outToday.length === 0 ? (
            <EmptyState title="Everyone is in the office today" />
          ) : (
            <ul className="list">
              {outToday.map((r, i) => (
                <li key={i} className="list-row">
                  <span className="grow">{r.employeeName}</span>
                  <TypeBadge code={r.requestType} name={r.requestTypeName} />
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </>
  );
}
