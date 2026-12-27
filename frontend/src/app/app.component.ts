import { CommonModule } from '@angular/common';
import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './services/auth.service';

@Component({
  selector: 'tf-root',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <a class="skip-link" href="#main-content">Aller au contenu principal</a>
    <header class="topbar">
      <div class="container nav-row">
        <a class="brand" routerLink="/">TicketFlow</a>
        <nav aria-label="Navigation principale" class="nav-links">
          <a routerLink="/" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: true }">Catalogue</a>
          <a routerLink="/assistant" routerLinkActive="active">Assistant IA</a>
          @if (auth.isAuthenticated()) {
            <a routerLink="/me/bookings" routerLinkActive="active">Mes réservations</a>
            <a routerLink="/me/tickets" routerLinkActive="active">Mes billets</a>
            @if (auth.hasRole('ORGANIZER') || auth.hasRole('ADMIN')) {
              <a routerLink="/admin" routerLinkActive="active">Console Gestion</a>
            }
            <span class="muted user-pill">{{ auth.username() }}</span>
            <button type="button" class="btn btn-secondary" (click)="auth.logout()">Déconnexion</button>
          } @else {
            <a routerLink="/login" routerLinkActive="active" class="btn">Connexion</a>
          }
        </nav>
      </div>
    </header>
    <main id="main-content" class="container">
      <router-outlet></router-outlet>
    </main>
  `,
  styles: [`
    .skip-link { position: absolute; left: -999px; }
    .skip-link:focus { position: static; padding: 0.5rem; background: var(--primary); color: #fff; }
    .topbar { background: var(--surface); border-bottom: 1px solid var(--border); }
    .nav-row { display: flex; justify-content: space-between; align-items: center; gap: 1rem; flex-wrap: wrap; }
    .brand { font-size: 1.25rem; font-weight: 800; color: var(--primary); }
    .nav-links { display: flex; align-items: center; gap: 1rem; flex-wrap: wrap; }
    .nav-links a.active { font-weight: 700; text-decoration: underline; }
    .user-pill { font-size: 0.9rem; }
  `],
})
export class AppComponent {
  readonly auth = inject(AuthService);
}
