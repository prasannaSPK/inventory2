export type Role = 'ADMIN' | 'AGENT' | 'CUSTOMER';
export type TicketStatus = 'OPEN' | 'IN_PROGRESS' | 'WAITING_ON_CUSTOMER' | 'RESOLVED' | 'CLOSED';
export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';

export const STATUSES: TicketStatus[] = ['OPEN', 'IN_PROGRESS', 'WAITING_ON_CUSTOMER', 'RESOLVED', 'CLOSED'];
export const PRIORITIES: TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'URGENT'];

export interface Me { id: number; email: string; fullName: string; role: Role; orgId: number; orgName: string }
export interface TokenResponse { accessToken: string; tokenType: string; expiresIn: number; user: Me }
export interface UserRef { id: number; fullName: string }
export interface UserDto { id: number; email: string; fullName: string; role: Role; active: boolean }
export interface Ticket {
  id: number; title: string; description: string; status: TicketStatus; priority: TicketPriority;
  requester: UserRef; assignee?: UserRef; version: number; createdAt: string; updatedAt: string;
}
export interface Comment { id: number; author: UserRef; body: string; internal: boolean; createdAt: string }
export interface AuditEvent {
  id: number; ticketId: number; actorId: number; actorName: string; action: string;
  field?: string; oldValue?: string; newValue?: string; createdAt: string;
}
export interface Page<T> { content: T[]; totalElements: number; totalPages: number; number: number; size: number }
export interface Problem { status: number; code?: string; detail?: string; errors?: { field: string; message: string }[] }
