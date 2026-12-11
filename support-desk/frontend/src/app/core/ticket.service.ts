import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_URL } from './config';
import { AuditEvent, Comment, Page, Ticket, TicketPriority, TicketStatus, UserDto } from './models';

export interface TicketFilter {
  q?: string;
  status?: TicketStatus | '';
  priority?: TicketPriority | '';
  assigneeId?: number | null;
  page: number;
  size: number;
  sort: string;
  direction: 'asc' | 'desc';
}

@Injectable({ providedIn: 'root' })
export class TicketService {
  private readonly http = inject(HttpClient);
  private readonly base = `${API_URL}/api/tickets`;

  search(f: TicketFilter): Observable<Page<Ticket>> {
    let params = new HttpParams().set('page', f.page).set('size', f.size).set('sort', `${f.sort},${f.direction}`);
    if (f.q?.trim()) params = params.set('q', f.q.trim());
    if (f.status) params = params.set('status', f.status);
    if (f.priority) params = params.set('priority', f.priority);
    if (f.assigneeId !== null && f.assigneeId !== undefined) params = params.set('assigneeId', f.assigneeId);
    return this.http.get<Page<Ticket>>(this.base, { params });
  }

  get(id: number): Observable<Ticket> {
    return this.http.get<Ticket>(`${this.base}/${id}`);
  }

  create(body: { title: string; description: string; priority: TicketPriority }): Observable<Ticket> {
    return this.http.post<Ticket>(this.base, body);
  }

  update(id: number, body: { title?: string; description?: string; priority?: TicketPriority; version?: number }) {
    return this.http.patch<Ticket>(`${this.base}/${id}`, body);
  }

  setStatus(id: number, status: TicketStatus): Observable<Ticket> {
    return this.http.put<Ticket>(`${this.base}/${id}/status`, { status });
  }

  assign(id: number, assigneeId: number | null): Observable<Ticket> {
    return this.http.put<Ticket>(`${this.base}/${id}/assignee`, { assigneeId });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }

  comments(id: number): Observable<Comment[]> {
    return this.http.get<Comment[]>(`${this.base}/${id}/comments`);
  }

  addComment(id: number, body: string, internal: boolean): Observable<Comment> {
    return this.http.post<Comment>(`${this.base}/${id}/comments`, { body, internal });
  }

  audit(id: number): Observable<AuditEvent[]> {
    return this.http.get<AuditEvent[]>(`${this.base}/${id}/audit`);
  }

  staff(): Observable<UserDto[]> {
    return this.http.get<UserDto[]>(`${API_URL}/api/users`, { params: { staffOnly: true } });
  }
}
