"use client";

import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { RequestForm } from "@/components/RequestForm";
import { Alert } from "@/components/ui";
import { api } from "@/lib/api";
import { todayIso } from "@/lib/format";
import type { EmployeeProfile, PrivateRequest } from "@/lib/types";

export default function NewRequestPage() {
  const router = useRouter();
  const [profile, setProfile] = useState<EmployeeProfile | null>(null);

  useEffect(() => {
    api.get<EmployeeProfile>("/api/employees/me").then(setProfile).catch(() => undefined);
  }, []);

  const today = todayIso();

  return (
    <>
      <header className="page-header">
        <div>
          <h1>New request</h1>
          <p className="muted">Submit a Leave or Work From Home request for approval.</p>
        </div>
      </header>

      <div className="card narrow">
        {profile && !profile.manager && (
          <Alert kind="info">
            You do not have a reporting manager assigned, so requests cannot be routed for approval yet. Please contact
            HR or an administrator.
          </Alert>
        )}
        {profile?.manager && (
          <p className="muted small">
            This request will be sent to <strong>{profile.manager.name}</strong> for approval.
          </p>
        )}
        <RequestForm
          initial={{ requestTypeId: "", startDate: today, endDate: today, reason: "" }}
          submitLabel="Submit request"
          onSubmit={async (v) => {
            const created = await api.post<PrivateRequest>("/api/requests", {
              requestTypeId: v.requestTypeId,
              startDate: v.startDate,
              endDate: v.endDate,
              reason: v.reason.trim() || null,
            });
            router.push(`/requests/${created.id}?created=1`);
          }}
          onCancel={() => router.back()}
        />
      </div>
    </>
  );
}
