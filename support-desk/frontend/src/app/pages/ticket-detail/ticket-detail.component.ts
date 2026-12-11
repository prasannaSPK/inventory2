import { Component, OnInit, inject, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSnackBar } from '@angular/material/snack-bar';
import { AuthService } from '../../core/auth.service';
import { AuditEvent, Comment, PRIORITIES, STATUSES, Ticket, TicketPriority, TicketStatus, UserDto } from '../../core/models';
import { TicketService } from '../../core/ticket.service';
import { describeError } from '../../core/errors';

@Component({
  selector: 'app-ticket-detail',
  standalone: true,
  imports: [
    DatePipe, FormsModule, RouterLink, MatCardModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    MatButtonModule, MatIconModule, MatSlideToggleModule,
  ],
  template: `
    <div class="page">
      <a mat-button routerLink="/tickets"><mat-icon>arrow_back</mat-icon> Back to tickets</a>
      @if (notFound()) {
        <mat-card><mat-card-content>
          <h3>Ticket not found</h3>
          <p class="muted">It does not exist or you are not allowed to see it.</p>
        </mat-card-content></mat-card>
      }
      @if (ticket(); as t) {
        <div class="layout">
          <div class="main">
            <mat-card>
              <mat-card-header>
                <mat-card-title>#{{ t.id }} · {{ t.title }}</mat-card-title>
                <mat-card-subtitle>
                  Opened by {{ t.requester.fullName }} · {{ t.createdAt | date: 'medium' }} · v{{ t.version }}
                </mat-card-subtitle>
              </mat-card-header>
              <mat-card-content>
                <div class="chips">
                  <span class="chip status-{{ t.status }}">{{ t.status }}</span>
                  <span class="chip prio-{{ t.priority }}">{{ t.priority }}</span>
                  <span class="muted small">Assignee: {{ t.assignee?.fullName ?? 'Unassigned' }}</span>
                </div>
                <p class="description">{{ t.description }}</p>
              </mat-card-content>
            </mat-card>

            <mat-card>
              <mat-card-header><mat-card-title>Comments ({{ comments().length }})</mat-card-title></mat-card-header>
              <mat-card-content>
                @for (c of comments(); track c.id) {
                  <div class="comment" [class.internal]="c.internal">
                    <div class="small">
                      <strong>{{ c.author.fullName }}</strong>
                      <span class="muted"> · {{ c.createdAt | date: 'short' }}</span>
                      @if (c.internal) { <span class="chip internal-chip">internal</span> }
                    </div>
                    <div class="body">{{ c.body }}</div>
                  </div>
                } @empty {
                  <p class="muted">No comments yet.</p>
                }
                <mat-form-field appearance="outline" class="full">
                  <mat-label>Add a comment</mat-label>
                  <textarea matInput rows="3" [(ngModel)]="newComment" maxlength="5000"></textarea>
                </mat-form-field>
                <div class="actions">
                  @if (auth.isStaff()) {
                    <mat-slide-toggle [(ngModel)]="internal">Internal note (hidden from customer)</mat-slide-toggle>
                  }
                  <span class="spacer"></span>
                  <button mat-flat-button color="primary" [disabled]="!newComment.trim()" (click)="addComment(t)">Post</button>
                </div>
              </mat-card-content>
            </mat-card>
          </div>

          <div class="side">
            @if (auth.isStaff()) {
              <mat-card>
                <mat-card-header><mat-card-title>Manage</mat-card-title></mat-card-header>
                <mat-card-content class="manage">
                  <mat-form-field appearance="outline">
                    <mat-label>Status</mat-label>
                    <mat-select [value]="t.status" (selectionChange)="changeStatus(t, $event.value)">
                      @for (s of statuses; track s) { <mat-option [value]="s">{{ s }}</mat-option> }
                    </mat-select>
                  </mat-form-field>
                  <mat-form-field appearance="outline">
                    <mat-label>Priority</mat-label>
                    <mat-select [value]="t.priority" (selectionChange)="changePriority(t, $event.value)">
                      @for (p of priorities; track p) { <mat-option [value]="p">{{ p }}</mat-option> }
                    </mat-select>
                  </mat-form-field>
                  <mat-form-field appearance="outline">
                    <mat-label>Assignee</mat-label>
                    <mat-select [value]="t.assignee?.id ?? null" (selectionChange)="changeAssignee(t, $event.value)">
                      <mat-option [value]="null">Unassigned</mat-option>
                      @for (u of staff(); track u.id) { <mat-option [value]="u.id">{{ u.fullName }} ({{ u.role }})</mat-option> }
                    </mat-select>
                  </mat-form-field>
                  @if (auth.isAdmin()) {
                    <button mat-stroked-button color="warn" (click)="remove(t)"><mat-icon>delete</mat-icon> Delete ticket</button>
                  }
                </mat-card-content>
              </mat-card>

              <mat-card>
                <mat-card-header><mat-card-title>Audit history</mat-card-title></mat-card-header>
                <mat-card-content>
                  <ol class="timeline" data-testid="audit">
                    @for (a of audit(); track a.id) {
                      <li>
                        <div class="small muted">{{ a.createdAt | date: 'medium' }}</div>
                        <div>
                          <strong>{{ a.actorName }}</strong> {{ a.action.toLowerCase().replaceAll('_', ' ') }}
                          @if (a.field) {
                            <span>: <code>{{ a.field }}</code> {{ a.oldValue ?? '∅' }} → {{ a.newValue ?? '∅' }}</span>
                          }
                        </div>
                      </li>
                    } @empty {
                      <li class="muted">No history.</li>
                    }
                  </ol>
                </mat-card-content>
              </mat-card>
            }
          </div>
        </div>
      }
    </div>
  `,
  styles: [
    `
      .layout { display: grid; grid-template-columns: 2fr 1fr; gap: 16px; margin-top: 8px; }
      @media (max-width: 900px) { .layout { grid-template-columns: 1fr; } }
      .main, .side { display: flex; flex-direction: column; gap: 16px; }
      .chips { display: flex; gap: 8px; align-items: center; margin: 8px 0; }
      .description { white-space: pre-wrap; }
      .comment { border-left: 3px solid #90caf9; padding: 6px 12px; margin-bottom: 10px; }
      .comment.internal { border-left-color: #ffb300; background: #fff8e1; }
      .internal-chip { background: #ffe082; margin-left: 6px; }
      .body { white-space: pre-wrap; }
      .full { width: 100%; }
      .actions { display: flex; align-items: center; gap: 8px; }
      .manage { display: flex; flex-direction: column; }
      .timeline { list-style: none; padding: 0; margin: 0; border-left: 2px solid #ccc; }
      .timeline li { padding: 0 0 12px 12px; position: relative; }
      .timeline li::before { content: ''; width: 8px; height: 8px; border-radius: 50%; background: #1976d2;
        position: absolute; left: -5px; top: 5px; }
    `,
  ],
})
export class TicketDetailComponent implements OnInit {
  /** Bound from the :id route param (withComponentInputBinding). */
  readonly id = input.required<string>();

  readonly auth = inject(AuthService);
  private readonly tickets = inject(TicketService);
  private readonly router = inject(Router);
  private readonly snack = inject(MatSnackBar);

  readonly statuses = STATUSES;
  readonly priorities = PRIORITIES;
  readonly ticket = signal<Ticket | null>(null);
  readonly comments = signal<Comment[]>([]);
  readonly audit = signal<AuditEvent[]>([]);
  readonly staff = signal<UserDto[]>([]);
  readonly notFound = signal(false);

  newComment = '';
  internal = false;

  private get ticketId(): number {
    return Number(this.id());
  }

  ngOnInit(): void {
    this.tickets.get(this.ticketId).subscribe({
      next: (t) => {
        this.ticket.set(t);
        this.loadSide();
      },
      error: (e) => {
        if (e?.status === 404) this.notFound.set(true);
        else this.toast(e);
      },
    });
    if (this.auth.isStaff()) {
      this.tickets.staff().subscribe({ next: (s) => this.staff.set(s), error: () => undefined });
    }
  }

  private loadSide(): void {
    this.tickets.comments(this.ticketId).subscribe({ next: (c) => this.comments.set(c), error: (e) => this.toast(e) });
    if (this.auth.isStaff()) {
      this.tickets.audit(this.ticketId).subscribe({ next: (a) => this.audit.set(a), error: (e) => this.toast(e) });
    }
  }

  changeStatus(t: Ticket, status: TicketStatus): void {
    this.apply(this.tickets.setStatus(t.id, status), `Status → ${status}`);
  }

  changePriority(t: Ticket, priority: TicketPriority): void {
    // Sends the version we rendered: a concurrent edit by someone else yields 409.
    this.apply(this.tickets.update(t.id, { priority, version: t.version }), `Priority → ${priority}`);
  }

  changeAssignee(t: Ticket, assigneeId: number | null): void {
    this.apply(this.tickets.assign(t.id, assigneeId), 'Assignee updated');
  }

  remove(t: Ticket): void {
    if (!confirm(`Delete ticket #${t.id}? This cannot be undone.`)) return;
    this.tickets.delete(t.id).subscribe({
      next: () => {
        this.snack.open(`Ticket #${t.id} deleted`, 'OK', { duration: 3000 });
        void this.router.navigate(['/tickets']);
      },
      error: (e) => this.toast(e),
    });
  }

  addComment(t: Ticket): void {
    const body = this.newComment.trim();
    if (!body) return;
    this.tickets.addComment(t.id, body, this.auth.isStaff() && this.internal).subscribe({
      next: () => {
        this.newComment = '';
        this.internal = false;
        this.loadSide();
      },
      error: (e) => this.toast(e),
    });
  }

  private apply(op: Observable<Ticket>, msg: string): void {
    op.subscribe({
      next: (updated) => {
        this.ticket.set(updated);
        this.snack.open(msg, 'OK', { duration: 2500 });
        this.loadSide();
      },
      error: (e) => {
        this.toast(e);
        // Reload to show the authoritative state (e.g. after a 409 version conflict).
        this.tickets.get(this.ticketId).subscribe({ next: (t) => this.ticket.set(t), error: () => undefined });
      },
    });
  }

  private toast(e: unknown): void {
    this.snack.open(describeError(e), 'Dismiss', { duration: 6000 });
  }
}
