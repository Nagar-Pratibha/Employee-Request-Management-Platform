"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { useAuth } from "@/components/AuthProvider";
import { Spinner } from "@/components/ui";
import { api } from "@/lib/api";
import type { RoleName } from "@/lib/types";

interface NavItem {
  href: string;
  label: string;
  role?: RoleName;
  anyRole?: RoleName[];
}

const NAV: NavItem[] = [
  { href: "/", label: "Dashboard" },
  { href: "/requests/new", label: "New request" },
  { href: "/requests/my", label: "My requests" },
  { href: "/team-requests", label: "Team calendar" },
  { href: "/team", label: "My team" },
  { href: "/manager", label: "Approvals", role: "MANAGER" },
  { href: "/notifications", label: "Notifications" },
  { href: "/admin/employees", label: "Employees", role: "ADMIN" },
  { href: "/admin/audit", label: "Audit log", anyRole: ["ADMIN", "HR"] },
];

/** Authenticated layout: redirects to /login when there is no session. */
export function AppShell({ children }: { children: React.ReactNode }) {
  const { user, loading, logout, hasRole } = useAuth();
  const router = useRouter();
  const pathname = usePathname();
  const [unread, setUnread] = useState(0);

  useEffect(() => {
    if (!loading && !user) router.replace(`/login?next=${encodeURIComponent(pathname)}`);
  }, [loading, user, router, pathname]);

  useEffect(() => {
    if (!user) return;
    let active = true;
    const load = () =>
      api
        .get<{ unread: number }>("/api/notifications/unread-count")
        .then((r) => active && setUnread(r.unread))
        .catch(() => undefined);
    load();
    const timer = setInterval(load, 30_000);
    return () => {
      active = false;
      clearInterval(timer);
    };
  }, [user, pathname]);

  if (loading || !user) return <Spinner label="Checking your session…" />;

  const visible = NAV.filter(
    (n) => (!n.role || hasRole(n.role)) && (!n.anyRole || n.anyRole.some((r) => hasRole(r))),
  );
  const isActive = (href: string) => (href === "/" ? pathname === "/" : pathname.startsWith(href));

  return (
    <div className="shell">
      <aside className="sidebar">
        <div className="brand">
          <span className="brand-mark">ER</span>
          <span>Employee Requests</span>
        </div>
        <nav>
          {visible.map((n) => (
            <Link key={n.href} href={n.href} className={isActive(n.href) ? "nav-link active" : "nav-link"}>
              {n.label}
              {n.href === "/notifications" && unread > 0 && <span className="nav-count">{unread}</span>}
            </Link>
          ))}
        </nav>
        <div className="sidebar-footer">
          <div className="user-name">{user.name}</div>
          <div className="user-roles">{user.roles.join(" · ")}</div>
          <button
            className="btn btn-ghost btn-block"
            onClick={async () => {
              await logout();
              router.replace("/login");
            }}
          >
            Sign out
          </button>
        </div>
      </aside>
      <main className="content">{children}</main>
    </div>
  );
}
