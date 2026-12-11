import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { AuthService } from '../../core/auth.service';
import { describeError } from '../../core/errors';

interface DemoAccount { label: string; email: string }

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [ReactiveFormsModule, MatCardModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatProgressBarModule],
  template: `
    <div class="page login">
      <mat-card>
        @if (loading()) { <mat-progress-bar mode="indeterminate" /> }
        <mat-card-header><mat-card-title>Sign in</mat-card-title></mat-card-header>
        <mat-card-content>
          <form [formGroup]="form" (ngSubmit)="submit()">
            <mat-form-field appearance="outline" class="full">
              <mat-label>Email</mat-label>
              <input matInput formControlName="email" type="email" autocomplete="username" />
              @if (form.controls.email.hasError('email')) { <mat-error>Enter a valid email</mat-error> }
            </mat-form-field>
            <mat-form-field appearance="outline" class="full">
              <mat-label>Password</mat-label>
              <input matInput formControlName="password" type="password" autocomplete="current-password" />
            </mat-form-field>
            @if (error()) { <p class="error" data-testid="login-error">{{ error() }}</p> }
            <button mat-flat-button color="primary" class="full" [disabled]="form.invalid || loading()">Sign in</button>
          </form>

          <h4>Demo accounts <span class="muted small">(password: Password123!)</span></h4>
          @for (group of demo; track group.org) {
            <div class="muted small">{{ group.org }}</div>
            <div class="demo-row">
              @for (a of group.accounts; track a.email) {
                <button mat-stroked-button type="button" (click)="quick(a)">{{ a.label }}</button>
              }
            </div>
          }
        </mat-card-content>
      </mat-card>
    </div>
  `,
  styles: [
    `
      .login { display: flex; justify-content: center; padding-top: 48px; }
      mat-card { width: 440px; }
      .full { width: 100%; }
      .error { color: #b3261e; }
      .demo-row { display: flex; flex-wrap: wrap; gap: 6px; margin: 4px 0 12px; }
    `,
  ],
})
export class LoginComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);

  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });

  readonly demo: { org: string; accounts: DemoAccount[] }[] = [
    {
      org: 'Acme Corp',
      accounts: [
        { label: 'Admin', email: 'admin@acme.test' },
        { label: 'Agent', email: 'agent@acme.test' },
        { label: 'Customer', email: 'customer@acme.test' },
        { label: 'Customer 2', email: 'customer2@acme.test' },
      ],
    },
    {
      org: 'Globex',
      accounts: [
        { label: 'Admin', email: 'admin@globex.test' },
        { label: 'Agent', email: 'agent@globex.test' },
        { label: 'Customer', email: 'customer@globex.test' },
      ],
    },
  ];

  quick(a: DemoAccount): void {
    this.form.setValue({ email: a.email, password: 'Password123!' });
    this.submit();
  }

  submit(): void {
    if (this.form.invalid) return;
    const { email, password } = this.form.getRawValue();
    this.loading.set(true);
    this.error.set(null);
    this.auth.login(email, password).subscribe({
      next: () => void this.router.navigate(['/tickets']),
      error: (e) => {
        this.error.set(describeError(e));
        this.loading.set(false);
      },
      complete: () => this.loading.set(false),
    });
  }
}
