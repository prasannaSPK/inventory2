import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatSnackBar } from '@angular/material/snack-bar';
import { PRIORITIES, TicketPriority } from '../../core/models';
import { TicketService } from '../../core/ticket.service';
import { describeError } from '../../core/errors';

@Component({
  selector: 'app-new-ticket',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, MatCardModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule],
  template: `
    <div class="page">
      <mat-card>
        <mat-card-header><mat-card-title>New ticket</mat-card-title></mat-card-header>
        <mat-card-content>
          <form [formGroup]="form" (ngSubmit)="submit()">
            <mat-form-field appearance="outline" class="full">
              <mat-label>Title</mat-label>
              <input matInput formControlName="title" maxlength="200" />
              @if (form.controls.title.hasError('required')) { <mat-error>Title is required</mat-error> }
            </mat-form-field>
            <mat-form-field appearance="outline" class="full">
              <mat-label>Description</mat-label>
              <textarea matInput rows="6" formControlName="description"></textarea>
              @if (form.controls.description.hasError('required')) { <mat-error>Description is required</mat-error> }
            </mat-form-field>
            <mat-form-field appearance="outline">
              <mat-label>Priority</mat-label>
              <mat-select formControlName="priority">
                @for (p of priorities; track p) { <mat-option [value]="p">{{ p }}</mat-option> }
              </mat-select>
            </mat-form-field>
            <div class="actions">
              <a mat-button routerLink="/tickets">Cancel</a>
              <button mat-flat-button color="primary" [disabled]="form.invalid || saving()">Create</button>
            </div>
          </form>
        </mat-card-content>
      </mat-card>
    </div>
  `,
  styles: [`.full { width: 100%; } .actions { display: flex; gap: 8px; justify-content: flex-end; }`],
})
export class NewTicketComponent {
  private readonly tickets = inject(TicketService);
  private readonly router = inject(Router);
  private readonly snack = inject(MatSnackBar);
  readonly priorities = PRIORITIES;
  readonly saving = signal(false);
  readonly form = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(200)]],
    description: ['', [Validators.required, Validators.maxLength(10000)]],
    priority: ['MEDIUM' as TicketPriority],
  });

  submit(): void {
    if (this.form.invalid) return;
    this.saving.set(true);
    this.tickets.create(this.form.getRawValue()).subscribe({
      next: (t) => {
        this.snack.open(`Ticket #${t.id} created`, 'OK', { duration: 3000 });
        void this.router.navigate(['/tickets', t.id]);
      },
      error: (e) => {
        this.snack.open(describeError(e), 'Dismiss', { duration: 6000 });
        this.saving.set(false);
      },
    });
  }
}
