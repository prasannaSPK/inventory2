import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Subject, debounceTime, distinctUntilChanged, merge, startWith, switchMap, takeUntil, tap, catchError, of } from 'rxjs';
import { MatTableModule } from '@angular/material/table';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSortModule, Sort } from '@angular/material/sort';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar } from '@angular/material/snack-bar';
import { AuthService } from '../../core/auth.service';
import { PRIORITIES, STATUSES, Ticket, TicketPriority, TicketStatus, UserDto } from '../../core/models';
import { TicketFilter, TicketService } from '../../core/ticket.service';
import { describeError } from '../../core/errors';

/** assignee filter: '' = any, -1 = unassigned, 'me' = current user, otherwise a staff user id. */
type AssigneeOption = '' | 'me' | number;

@Component({
  selector: 'app-tickets',
  standalone: true,
  imports: [
    DatePipe, ReactiveFormsModule, RouterLink, MatTableModule, MatPaginatorModule, MatSortModule, MatFormFieldModule,
    MatInputModule, MatSelectModule, MatButtonModule, MatIconModule, MatProgressBarModule,
  ],
  template: `
    <div class="page">
      <div class="header">
        <h2>Tickets</h2>
        <span class="muted small">{{ total() }} result(s) in {{ auth.user()?.orgName }}</span>
        <span class="spacer"></span>
        <a mat-flat-button color="primary" routerLink="/tickets/new"><mat-icon>add</mat-icon> New ticket</a>
      </div>

      <form [formGroup]="filters" class="filters">
        <mat-form-field appearance="outline" class="search">
          <mat-label>Search title / description</mat-label>
          <mat-icon matPrefix>search</mat-icon>
          <input matInput formControlName="q" data-testid="search" />
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Status</mat-label>
          <mat-select formControlName="status">
            <mat-option value="">Any</mat-option>
            @for (s of statuses; track s) { <mat-option [value]="s">{{ s }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Priority</mat-label>
          <mat-select formControlName="priority">
            <mat-option value="">Any</mat-option>
            @for (p of priorities; track p) { <mat-option [value]="p">{{ p }}</mat-option> }
          </mat-select>
        </mat-form-field>
        @if (auth.isStaff()) {
          <mat-form-field appearance="outline">
            <mat-label>Assignee</mat-label>
            <mat-select formControlName="assignee">
              <mat-option value="">Anyone</mat-option>
              <mat-option value="me">Assigned to me</mat-option>
              <mat-option [value]="-1">Unassigned</mat-option>
              @for (u of staff(); track u.id) { <mat-option [value]="u.id">{{ u.fullName }}</mat-option> }
            </mat-select>
          </mat-form-field>
        }
        <button mat-button type="button" (click)="clear()">Clear</button>
      </form>

      @if (loading()) { <mat-progress-bar mode="indeterminate" /> }
      <table mat-table [dataSource]="rows()" matSort [matSortActive]="sort.active" [matSortDirection]="sort.direction"
             (matSortChange)="onSort($event)" class="mat-elevation-z1">
        <ng-container matColumnDef="id">
          <th mat-header-cell *matHeaderCellDef mat-sort-header>#</th>
          <td mat-cell *matCellDef="let t">{{ t.id }}</td>
        </ng-container>
        <ng-container matColumnDef="title">
          <th mat-header-cell *matHeaderCellDef mat-sort-header>Title</th>
          <td mat-cell *matCellDef="let t"><a [routerLink]="['/tickets', t.id]">{{ t.title }}</a></td>
        </ng-container>
        <ng-container matColumnDef="status">
          <th mat-header-cell *matHeaderCellDef mat-sort-header>Status</th>
          <td mat-cell *matCellDef="let t"><span class="chip status-{{ t.status }}">{{ t.status }}</span></td>
        </ng-container>
        <ng-container matColumnDef="priority">
          <th mat-header-cell *matHeaderCellDef mat-sort-header>Priority</th>
          <td mat-cell *matCellDef="let t"><span class="chip prio-{{ t.priority }}">{{ t.priority }}</span></td>
        </ng-container>
        <ng-container matColumnDef="requester">
          <th mat-header-cell *matHeaderCellDef>Requester</th>
          <td mat-cell *matCellDef="let t">{{ t.requester.fullName }}</td>
        </ng-container>
        <ng-container matColumnDef="assignee">
          <th mat-header-cell *matHeaderCellDef>Assignee</th>
          <td mat-cell *matCellDef="let t">{{ t.assignee?.fullName ?? '—' }}</td>
        </ng-container>
        <ng-container matColumnDef="updatedAt">
          <th mat-header-cell *matHeaderCellDef mat-sort-header>Updated</th>
          <td mat-cell *matCellDef="let t">{{ t.updatedAt | date: 'short' }}</td>
        </ng-container>
        <tr mat-header-row *matHeaderRowDef="columns"></tr>
        <tr mat-row *matRowDef="let row; columns: columns" class="row" (click)="open(row)"></tr>
        <tr class="mat-row" *matNoDataRow><td class="mat-cell empty" [attr.colspan]="columns.length">No tickets match.</td></tr>
      </table>
      <mat-paginator [length]="total()" [pageIndex]="page.index" [pageSize]="page.size" [pageSizeOptions]="[10, 20, 50, 100]"
                     (page)="onPage($event)" showFirstLastButtons />
    </div>
  `,
  styles: [
    `
      .header { display: flex; align-items: baseline; gap: 12px; }
      .filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; }
      .search { flex: 1 1 280px; }
      table { width: 100%; }
      .row { cursor: pointer; }
      .row:hover { background: rgba(0,0,0,.03); }
      .empty { padding: 24px; text-align: center; }
    `,
  ],
})
export class TicketsComponent implements OnInit, OnDestroy {
  readonly auth = inject(AuthService);
  private readonly tickets = inject(TicketService);
  private readonly router = inject(Router);
  private readonly snack = inject(MatSnackBar);

  readonly statuses = STATUSES;
  readonly priorities = PRIORITIES;
  readonly columns = ['id', 'title', 'status', 'priority', 'requester', 'assignee', 'updatedAt'];

  readonly rows = signal<Ticket[]>([]);
  readonly total = signal(0);
  readonly loading = signal(false);
  readonly staff = signal<UserDto[]>([]);

  sort: { active: string; direction: 'asc' | 'desc' } = { active: 'updatedAt', direction: 'desc' };
  page = { index: 0, size: 20 };

  readonly filters = inject(FormBuilder).nonNullable.group({
    q: [''],
    status: ['' as TicketStatus | ''],
    priority: ['' as TicketPriority | ''],
    assignee: ['' as AssigneeOption],
  });

  private readonly reload$ = new Subject<void>();
  private readonly destroy$ = new Subject<void>();

  ngOnInit(): void {
    if (this.auth.isStaff()) {
      this.tickets.staff().subscribe({ next: (s) => this.staff.set(s), error: () => undefined });
    }
    const q$ = this.filters.controls.q.valueChanges.pipe(debounceTime(300), distinctUntilChanged());
    const others$ = merge(
      this.filters.controls.status.valueChanges,
      this.filters.controls.priority.valueChanges,
      this.filters.controls.assignee.valueChanges,
    );
    // Any filter change resets to page 0; paging/sorting just reloads.
    merge(q$, others$)
      .pipe(tap(() => (this.page.index = 0)), takeUntil(this.destroy$))
      .subscribe(() => this.reload$.next());

    this.reload$
      .pipe(
        startWith(undefined),
        tap(() => this.loading.set(true)),
        switchMap(() =>
          this.tickets.search(this.buildFilter()).pipe(
            catchError((e) => {
              this.snack.open(describeError(e), 'Dismiss', { duration: 6000 });
              return of(null);
            }),
          ),
        ),
        takeUntil(this.destroy$),
      )
      .subscribe((page) => {
        this.loading.set(false);
        if (page) {
          this.rows.set(page.content);
          this.total.set(page.totalElements);
        }
      });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  private buildFilter(): TicketFilter {
    const v = this.filters.getRawValue();
    let assigneeId: number | null = null;
    if (v.assignee === 'me') assigneeId = this.auth.user()?.id ?? null;
    else if (typeof v.assignee === 'number') assigneeId = v.assignee;
    return {
      q: v.q,
      status: v.status,
      priority: v.priority,
      assigneeId,
      page: this.page.index,
      size: this.page.size,
      sort: this.sort.active,
      direction: this.sort.direction,
    };
  }

  onSort(s: Sort): void {
    this.sort = { active: s.active, direction: s.direction === 'asc' ? 'asc' : 'desc' };
    this.page.index = 0;
    this.reload$.next();
  }

  onPage(e: PageEvent): void {
    this.page = { index: e.pageIndex, size: e.pageSize };
    this.reload$.next();
  }

  clear(): void {
    this.filters.reset({ q: '', status: '', priority: '', assignee: '' });
  }

  open(t: Ticket): void {
    void this.router.navigate(['/tickets', t.id]);
  }
}
