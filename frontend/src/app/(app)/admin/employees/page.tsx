"use client";

import { useCallback, useEffect, useState } from "react";
import { useAuth } from "@/components/AuthProvider";
import { Alert, Modal, Pagination, Spinner } from "@/components/ui";
import { api, errorMessage } from "@/lib/api";
import type { EmployeeProfile, Page, RoleName } from "@/lib/types";

const ROLES: RoleName[] = ["EMPLOYEE", "MANAGER", "HR", "ADMIN"];

type Dialog =
  | { kind: "create" }
  | { kind: "manager"; employee: EmployeeProfile }
  | { kind: "roles"; employee: EmployeeProfile };

export default function AdminEmployeesPage() {
  const { hasRole, user } = useAuth();
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<EmployeeProfile> | null>(null);
  const [managers, setManagers] = useState<EmployeeProfile[]>([]);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [dialog, setDialog] = useState<Dialog | null>(null);

  const load = useCallback(() => {
    api
      .get<Page<EmployeeProfile>>("/api/admin/employees", { search, page, size: 20 })
      .then(setData)
      .catch((e) => setError(errorMessage(e)));
  }, [search, page]);

  useEffect(() => {
    const t = setTimeout(load, 250);
    return () => clearTimeout(t);
  }, [load]);

  useEffect(() => {
    api
      .get<Page<EmployeeProfile>>("/api/admin/employees", { size: 100 })
      .then((p) => setManagers(p.content.filter((e) => e.active && e.roles.includes("MANAGER"))))
      .catch(() => undefined);
  }, [notice]);

  if (!hasRole("ADMIN")) return <Alert>Administrator access is required.</Alert>;

  async function toggleActive(e: EmployeeProfile) {
    const verb = e.active ? "Deactivate" : "Reactivate";
    if (!confirm(`${verb} ${e.name}?`)) return;
    try {
      await api.put(`/api/admin/employees/${e.id}/status`, { active: !e.active });
      setNotice(`${e.name} ${e.active ? "deactivated" : "reactivated"}.`);
      load();
    } catch (err) {
      setError(errorMessage(err));
    }
  }

  const done = (message: string) => {
    setDialog(null);
    setNotice(message);
    setError("");
    load();
  };

  return (
    <>
      <header className="page-header">
        <div>
          <h1>Employees</h1>
          <p className="muted">
            Manage the reporting hierarchy and roles. Changing a manager affects new requests only; existing requests
            keep their original approver.
          </p>
        </div>
        <button className="btn btn-primary" onClick={() => setDialog({ kind: "create" })}>
          + Add employee
        </button>
      </header>

      <div className="card filters">
        <label className="field grow">
          <span>Search</span>
          <input
            placeholder="Name, email or employee ID"
            value={search}
            onChange={(e) => {
              setPage(0);
              setSearch(e.target.value);
            }}
          />
        </label>
      </div>

      <Alert>{error}</Alert>
      <Alert kind="success">{notice}</Alert>

      {!data ? (
        <Spinner />
      ) : (
        <div className="card flush">
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Name</th>
                  <th>Email</th>
                  <th>Manager</th>
                  <th>Roles</th>
                  <th>Status</th>
                  <th aria-label="Actions" />
                </tr>
              </thead>
              <tbody>
                {data.content.map((e) => (
                  <tr key={e.id} className={e.active ? "" : "inactive"}>
                    <td>{e.employeeCode}</td>
                    <td>{e.name}</td>
                    <td className="muted">{e.email}</td>
                    <td>{e.manager?.name ?? <span className="muted">—</span>}</td>
                    <td className="small">{e.roles.join(", ")}</td>
                    <td>{e.active ? "Active" : "Inactive"}</td>
                    <td className="cell-actions">
                      <button className="btn btn-ghost btn-sm" onClick={() => setDialog({ kind: "manager", employee: e })}>
                        Manager
                      </button>
                      <button className="btn btn-ghost btn-sm" onClick={() => setDialog({ kind: "roles", employee: e })}>
                        Roles
                      </button>
                      {e.id !== user?.id && (
                        <button className="btn btn-ghost btn-sm danger" onClick={() => toggleActive(e)}>
                          {e.active ? "Deactivate" : "Reactivate"}
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination page={data.page} totalPages={data.totalPages} onChange={setPage} />
        </div>
      )}

      {dialog?.kind === "create" && (
        <CreateEmployeeDialog managers={managers} onClose={() => setDialog(null)} onDone={done} />
      )}
      {dialog?.kind === "manager" && (
        <ManagerDialog employee={dialog.employee} managers={managers} onClose={() => setDialog(null)} onDone={done} />
      )}
      {dialog?.kind === "roles" && (
        <RolesDialog employee={dialog.employee} onClose={() => setDialog(null)} onDone={done} />
      )}
    </>
  );
}

function RoleCheckboxes({ value, onChange }: { value: RoleName[]; onChange: (r: RoleName[]) => void }) {
  return (
    <div className="checks">
      {ROLES.map((r) => (
        <label key={r} className="checkbox">
          <input
            type="checkbox"
            checked={value.includes(r)}
            disabled={r === "EMPLOYEE"}
            onChange={(e) => onChange(e.target.checked ? [...value, r] : value.filter((x) => x !== r))}
          />
          {r}
        </label>
      ))}
    </div>
  );
}

function CreateEmployeeDialog({
  managers,
  onClose,
  onDone,
}: {
  managers: EmployeeProfile[];
  onClose: () => void;
  onDone: (msg: string) => void;
}) {
  const [form, setForm] = useState({ employeeCode: "", name: "", email: "", password: "", managerId: "" });
  const [roles, setRoles] = useState<RoleName[]>(["EMPLOYEE"]);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const set = (k: keyof typeof form, v: string) => setForm((f) => ({ ...f, [k]: v }));

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      await api.post("/api/admin/employees", {
        ...form,
        managerId: form.managerId ? Number(form.managerId) : null,
        roles,
      });
      onDone(`${form.name} was added.`);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal title="Add employee" onClose={onClose}>
      <form className="form" onSubmit={submit}>
        <Alert>{error}</Alert>
        <div className="row">
          <label className="field">
            <span>Employee ID</span>
            <input required maxLength={50} value={form.employeeCode} onChange={(e) => set("employeeCode", e.target.value)} />
          </label>
          <label className="field">
            <span>Name</span>
            <input required maxLength={150} value={form.name} onChange={(e) => set("name", e.target.value)} />
          </label>
        </div>
        <label className="field">
          <span>Email</span>
          <input type="email" required value={form.email} onChange={(e) => set("email", e.target.value)} />
        </label>
        <label className="field">
          <span>Initial password (min. 8 characters)</span>
          <input type="password" required minLength={8} value={form.password} onChange={(e) => set("password", e.target.value)} />
        </label>
        <label className="field">
          <span>Reporting manager</span>
          <select value={form.managerId} onChange={(e) => set("managerId", e.target.value)}>
            <option value="">None</option>
            {managers.map((m) => (
              <option key={m.id} value={m.id}>
                {m.name} ({m.employeeCode})
              </option>
            ))}
          </select>
        </label>
        <fieldset className="field">
          <legend>Roles</legend>
          <RoleCheckboxes value={roles} onChange={setRoles} />
        </fieldset>
        <div className="actions">
          <button type="button" className="btn btn-ghost" onClick={onClose}>
            Cancel
          </button>
          <button className="btn btn-primary" disabled={busy}>
            {busy ? "Saving…" : "Add employee"}
          </button>
        </div>
      </form>
    </Modal>
  );
}

function ManagerDialog({
  employee,
  managers,
  onClose,
  onDone,
}: {
  employee: EmployeeProfile;
  managers: EmployeeProfile[];
  onClose: () => void;
  onDone: (msg: string) => void;
}) {
  const [managerId, setManagerId] = useState(employee.manager ? String(employee.manager.id) : "");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit() {
    setBusy(true);
    setError("");
    try {
      await api.put(`/api/admin/employees/${employee.id}/manager`, { managerId: managerId ? Number(managerId) : null });
      onDone(`Reporting manager for ${employee.name} updated.`);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal title={`Reporting manager · ${employee.name}`} onClose={onClose}>
      <Alert>{error}</Alert>
      <label className="field">
        <span>Manager</span>
        <select value={managerId} onChange={(e) => setManagerId(e.target.value)}>
          <option value="">None (top of hierarchy)</option>
          {managers
            .filter((m) => m.id !== employee.id)
            .map((m) => (
              <option key={m.id} value={m.id}>
                {m.name} ({m.employeeCode})
              </option>
            ))}
        </select>
      </label>
      <p className="muted small">
        Existing requests keep their original approver. Circular reporting lines are rejected.
      </p>
      <div className="actions">
        <button className="btn btn-ghost" onClick={onClose}>
          Cancel
        </button>
        <button className="btn btn-primary" onClick={submit} disabled={busy}>
          Save
        </button>
      </div>
    </Modal>
  );
}

function RolesDialog({
  employee,
  onClose,
  onDone,
}: {
  employee: EmployeeProfile;
  onClose: () => void;
  onDone: (msg: string) => void;
}) {
  const [roles, setRoles] = useState<RoleName[]>(employee.roles);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit() {
    setBusy(true);
    setError("");
    try {
      await api.put(`/api/admin/employees/${employee.id}/roles`, { roles });
      onDone(`Roles for ${employee.name} updated.`);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal title={`Roles · ${employee.name}`} onClose={onClose}>
      <Alert>{error}</Alert>
      <RoleCheckboxes value={roles} onChange={setRoles} />
      <div className="actions">
        <button className="btn btn-ghost" onClick={onClose}>
          Cancel
        </button>
        <button className="btn btn-primary" onClick={submit} disabled={busy}>
          Save
        </button>
      </div>
    </Modal>
  );
}
