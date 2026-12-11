import { Component, inject } from '@angular/core';
import { RouterLink, RouterOutlet } from '@angular/router';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from './core/auth.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, RouterLink, MatToolbarModule, MatButtonModule, MatIconModule],
  template: `
    <mat-toolbar color="primary" class="toolbar">
      <mat-icon>support_agent</mat-icon>
      <a routerLink="/tickets" class="brand">Support Desk</a>
      @if (auth.user(); as u) {
        <span class="org-chip" data-testid="org-name">{{ u.orgName }}</span>
      }
      <span class="spacer"></span>
      @if (auth.user(); as u) {
        <span class="user">{{ u.fullName }}</span>
        <span class="chip role-chip" data-testid="role">{{ u.role }}</span>
        <button mat-button (click)="auth.logout()"><mat-icon>logout</mat-icon> Logout</button>
      }
    </mat-toolbar>
    <router-outlet />
  `,
  styles: [
    `
      .toolbar { gap: 12px; position: sticky; top: 0; z-index: 10; background: #1565c0; color: #fff; }
      .toolbar button { color: #fff; }
      .brand { color: inherit; text-decoration: none; font-weight: 600; }
      .org-chip { font-size: 13px; padding: 2px 10px; border-radius: 12px; background: rgba(255,255,255,.2); }
      .user { font-size: 14px; }
      .role-chip { background: rgba(255,255,255,.85); color: #333; }
    `,
  ],
})
export class AppComponent {
  readonly auth = inject(AuthService);
}
