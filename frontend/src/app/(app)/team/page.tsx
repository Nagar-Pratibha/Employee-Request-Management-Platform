"use client";

import { useEffect, useState } from "react";
import { Alert, EmptyState, Spinner } from "@/components/ui";
import { api, errorMessage } from "@/lib/api";
import type { EmployeeProfile, EmployeeSummary, Team } from "@/lib/types";

function People({ people }: { people: EmployeeSummary[] }) {
  if (people.length === 0) return <EmptyState title="Nobody here" />;
  return (
    <ul className="people">
      {people.map((p) => (
        <li key={p.id}>
          <span className="avatar">{p.name.charAt(0)}</span>
          <div>
            <div>{p.name}</div>
            <div className="muted small">
              {p.employeeCode} · {p.email}
            </div>
          </div>
        </li>
      ))}
    </ul>
  );
}

export default function TeamPage() {
  const [profile, setProfile] = useState<EmployeeProfile | null>(null);
  const [team, setTeam] = useState<Team | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    Promise.all([api.get<EmployeeProfile>("/api/employees/me"), api.get<Team>("/api/employees/team")])
      .then(([p, t]) => {
        setProfile(p);
        setTeam(t);
      })
      .catch((e) => setError(errorMessage(e)));
  }, []);

  if (error) return <Alert>{error}</Alert>;
  if (!profile || !team) return <Spinner />;

  return (
    <>
      <header className="page-header">
        <div>
          <h1>My team</h1>
          <p className="muted">Your reporting line. Requests are routed to your reporting manager.</p>
        </div>
      </header>

      <div className="grid-2">
        <section className="card">
          <h2>My profile</h2>
          <dl className="details">
            <dt>Name</dt>
            <dd>{profile.name}</dd>
            <dt>Employee ID</dt>
            <dd>{profile.employeeCode}</dd>
            <dt>Email</dt>
            <dd>{profile.email}</dd>
            <dt>Roles</dt>
            <dd>{profile.roles.join(", ")}</dd>
            <dt>Reporting manager</dt>
            <dd>{profile.manager?.name ?? <span className="muted">None assigned</span>}</dd>
          </dl>
        </section>
        <section className="card">
          <h2>Manager</h2>
          <People people={team.manager ? [team.manager] : []} />
          <h2>Peers</h2>
          <People people={team.peers} />
          <h2>Direct reports</h2>
          <People people={team.directReports} />
        </section>
      </div>
    </>
  );
}
