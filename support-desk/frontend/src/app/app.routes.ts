import { Routes } from '@angular/router';
import { authGuard } from './core/auth.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'tickets' },
  { path: 'login', loadComponent: () => import('./pages/login/login.component').then((m) => m.LoginComponent) },
  {
    path: 'tickets',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/tickets/tickets.component').then((m) => m.TicketsComponent),
  },
  {
    path: 'tickets/new',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/new-ticket/new-ticket.component').then((m) => m.NewTicketComponent),
  },
  {
    path: 'tickets/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/ticket-detail/ticket-detail.component').then((m) => m.TicketDetailComponent),
  },
  { path: '**', redirectTo: 'tickets' },
];
