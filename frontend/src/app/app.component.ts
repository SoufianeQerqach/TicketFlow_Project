import { CommonModule } from '@angular/common';
import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './services/auth.service';

@Component({
  selector: 'tf-root',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <a class="skip-link" href="#main-content">Aller au contenu principal</a>
    <header class="topbar">
      <div class="container nav-row">
        <a class="brand" routerLink="/">
          <span class="brand-icon" aria-hidden="true">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2">
              <path d="M2 9a3 3 0 0 1 0 6v2a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-2a3 3 0 0 1 0-6V7a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2Z"/>
              <path d="M13 5v2"/><path d="M13 17v2"/><path d="M13 11v2"/>
            </svg>
          </span>
          <span>Ticket<strong>Flow</strong></span>
        </a>

        <nav aria-label="Navigation principale" class="nav-links">
          <a routerLink="/" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: true }">Catalogue</a>
          <a routerLink="/assistant" routerLinkActive="active">Assistant IA</a>
          @if (auth.isAuthenticated()) {
            <a routerLink="/me/bookings" routerLinkActive="active">Mes réservations</a>
            <a routerLink="/me/tickets" routerLinkActive="active">Mes billets</a>
            @if (auth.hasRole('ORGANIZER') || auth.hasRole('ADMIN')) {
              <a routerLink="/admin" routerLinkActive="active">Console Gestion</a>
            }
          }
        </nav>

        <div class="nav-auth">
          @if (auth.isAuthenticated()) {
            <div class="user-chip">
              <span class="avatar">{{ (auth.username() || 'U').charAt(0).toUpperCase() }}</span>
              <span class="user-name">{{ auth.username() }}</span>
              @if (auth.hasRole('ADMIN')) {
                <span class="badge">ADMIN</span>
              } @else if (auth.hasRole('ORGANIZER')) {
                <span class="badge badge-warn">ORG</span>
              }
            </div>
            <button type="button" class="btn btn-secondary btn-sm" (click)="logout()">Déconnexion</button>
          } @else {
            <a routerLink="/register" routerLinkActive="active" class="btn btn-secondary btn-sm">Créer un compte</a>
            <a routerLink="/login" routerLinkActive="active" class="btn btn-sm">Connexion</a>
          }
        </div>
      </div>
    </header>

    <main id="main-content" class="container main-area">
      <router-outlet></router-outlet>
    </main>

    <footer class="footer">
      <div class="container footer-row">
        <span><strong>TicketFlow</strong> · Plateforme de billetterie distribuée</span>
        <span class="muted">Spring Boot 4 · Spring Cloud · Kafka · Keycloak · MCP · Angular 19</span>
      </div>
    </footer>
  `,
  styles: [`
    .skip-link { position: absolute; left: -999px; }
    .skip-link:focus { position: static; padding: 0.5rem 1rem; background: var(--primary); color: #fff; }
    .topbar {
      position: sticky; top: 0; z-index: 40;
      background: rgba(255, 255, 255, 0.88);
      backdrop-filter: blur(12px);
      border-bottom: 1px solid var(--border);
    }
    .nav-row { display: flex; justify-content: space-between; align-items: center; gap: 1rem; flex-wrap: wrap; padding-top: 0.8rem; padding-bottom: 0.8rem; }
    .brand { display: inline-flex; align-items: center; gap: 0.55rem; font-family: 'Plus Jakarta Sans', sans-serif; font-size: 1.25rem; color: var(--text); font-weight: 700; }
    .brand strong { color: var(--primary); }
    .brand-icon {
      width: 34px; height: 34px; border-radius: 10px;
      display: inline-flex; align-items: center; justify-content: center;
      background: linear-gradient(135deg, var(--primary), var(--accent)); color: #fff;
      box-shadow: 0 4px 10px rgba(79, 70, 229, 0.3);
    }
    .nav-links { display: flex; align-items: center; gap: 0.35rem; flex-wrap: wrap; }
    .nav-links a { padding: 0.45rem 0.8rem; border-radius: 8px; color: #334155; font-weight: 500; font-size: 0.92rem; }
    .nav-links a:hover { background: #f1f5f9; color: var(--text); }
    .nav-links a.active { background: #eef2ff; color: var(--primary); font-weight: 600; }
    .nav-auth { display: flex; align-items: center; gap: 0.65rem; }
    .user-chip { display: inline-flex; align-items: center; gap: 0.45rem; background: var(--surface-soft); border: 1px solid var(--border); padding: 0.25rem 0.6rem 0.25rem 0.3rem; border-radius: 999px; }
    .avatar { width: 26px; height: 26px; border-radius: 50%; background: linear-gradient(135deg, var(--primary), var(--accent)); color: #fff; font-weight: 700; font-size: 0.8rem; display: inline-flex; align-items: center; justify-content: center; }
    .user-name { font-size: 0.86rem; font-weight: 600; color: var(--text); }
    .btn-sm { padding: 0.45rem 0.9rem; font-size: 0.86rem; }
    .main-area { min-height: calc(100vh - 150px); }
    .footer { border-top: 1px solid var(--border); background: var(--surface); margin-top: 2.5rem; }
    .footer-row { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 0.5rem; font-size: 0.85rem; padding-top: 1rem; padding-bottom: 1rem; }
  `],
})
export class AppComponent {
  readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  logout(): void {
    this.auth.logout();
    this.router.navigateByUrl('/');
  }
}
