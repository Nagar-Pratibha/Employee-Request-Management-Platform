// Mirrors the backend DTOs. Public and private request shapes are distinct types: the public
// one has no reason/comment fields at all, matching what the API actually returns.

export type RequestStatus = "PENDING" | "APPROVED" | "REJECTED" | "CANCELLED";
export type RoleName = "EMPLOYEE" | "MANAGER" | "HR" | "ADMIN";

export interface AuthUser {
  id: number;
  name: string;
  email: string;
  roles: RoleName[];
}

export interface EmployeeSummary {
  id: number;
  employeeCode: string;
  name: string;
  email: string;
}

export interface EmployeeProfile extends EmployeeSummary {
  active: boolean;
  roles: RoleName[];
  manager: EmployeeSummary | null;
  createdAt: string;
}

export interface Team {
  manager: EmployeeSummary | null;
  peers: EmployeeSummary[];
  directReports: EmployeeSummary[];
}

export interface RequestType {
  id: number;
  code: string;
  name: string;
}

export interface PublicRequest {
  employeeName: string;
  requestType: string;
  requestTypeName: string;
  startDate: string;
  endDate: string;
  status: RequestStatus;
}

export interface Decision {
  decision: "APPROVED" | "REJECTED";
  decidedBy: EmployeeSummary;
  decidedAt: string;
  comments: string | null;
}

export interface PrivateRequest {
  id: number;
  employee: EmployeeSummary;
  requestType: RequestType;
  startDate: string;
  endDate: string;
  reason: string | null;
  status: RequestStatus;
  assignedApprover: EmployeeSummary;
  submittedAt: string;
  updatedAt: string;
  version: number;
  decision: Decision | null;
  permissions: { canEdit: boolean; canCancel: boolean; canDecide: boolean };
}

export interface HistoryEntry {
  action: string;
  actor: EmployeeSummary | null;
  timestamp: string;
  details: Record<string, unknown>;
}

export interface Notification {
  id: number;
  requestId: number | null;
  message: string;
  notificationType: string;
  read: boolean;
  createdAt: string;
}

export interface AuditLog {
  id: number;
  actor: EmployeeSummary | null;
  action: string;
  entityType: string;
  entityId: number | null;
  metadata: Record<string, unknown> | null;
  createdAt: string;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
