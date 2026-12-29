import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { environment } from '../../../environments/environment';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'tf-login',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="auth-wrapper" aria-labelledby="login-title">
      <div class="card auth-box">
        <div class="auth-head">
          <span class="badge">Keycloak OIDC / JWT</span>
          <h1 id="login-title">Connexion à TicketFlow</h1>
          <p class="muted">Authentifiez-vous pour réserver, gérer vos billets ou administrer le catalogue.</p>
        </div>

        <div class="quick-roles" aria-label="Comptes de démonstration rapides">
          <span class="muted quick-label">Accès rapide démo :</span>
          <div class="quick-btns">
            <button type="button" class="chip" (click)="fillDemo('client', 'client123')">👤 Client</button>
            <button type="button" class="chip" (click)="fillDemo('organizer', 'organizer123')">🎤 Organisateur</button>
            <button type="button" class="chip" (click)="fillDemo('admin', 'admin123')">🛡 Admin</button>
          </div>
        </div>

        @if (registeredSuccess()) {
          <div class="alert-success" role="status">
            ✅ Compte créé avec succès dans Keycloak ! Connectez-vous maintenant avec vos nouveaux identifiants.
          </div>
        }

        @if (error()) {
          <div class="alert-error" role="alert">{{ error() }}</div>
        }

        <form (ngSubmit)="submit()" class="form-stack">
          <label class="field">
            <span>Nom d'utilisateur</span>
            <input type="text" [(ngModel)]="username" name="username" required autocomplete="username" />
          </label>
          <label class="field">
            <span>Mot de passe</span>
            <input type="password" [(ngModel)]="password" name="password" required autocomplete="current-password" />
          </label>
          <button type="submit" class="btn full" [disabled]="loading()">
            {{ loading() ? 'Authentification...' : 'Se connecter →' }}
          </button>
        </form>

        <div class="register-box">
          <span class="muted">Pas encore de compte TicketFlow ?</span>
          <button type="button" class="btn btn-secondary full" (click)="goToRegister()">
            ✨ Créer un compte client (Keycloak)
          </button>
        </div>
      </div>
    </section>
  `,
  styles: [`
    .auth-wrapper { display: flex; justify-content: center; padding: 1.5rem 0 2.5rem; }
    .auth-box { width: 100%; max-width: 460px; padding: 2rem; box-shadow: var(--shadow-md); }
    .auth-head h1 { margin: 0.65rem 0 0.35rem; font-size: 1.6rem; }
    .auth-head p { margin: 0 0 1.25rem; font-size: 0.92rem; }
    .quick-roles { background: var(--surface-soft); border: 1px solid var(--border); border-radius: 10px; padding: 0.75rem 0.9rem; margin-bottom: 1.15rem; }
    .quick-label { display: block; font-size: 0.78rem; font-weight: 600; margin-bottom: 0.5rem; }
    .quick-btns { display: flex; gap: 0.45rem; flex-wrap: wrap; }
    .chip {
      border: 1px solid var(--border); background: #fff; border-radius: 8px;
      padding: 0.35rem 0.65rem; font: inherit; font-size: 0.82rem; font-weight: 600;
      cursor: pointer; transition: border-color 0.15s ease, background 0.15s ease;
    }
    .chip:hover { border-color: var(--primary); background: #eef2ff; color: var(--primary); }
    .form-stack { display: flex; flex-direction: column; gap: 0.95rem; }
    .full { width: 100%; padding: 0.72rem; }
    .register-box {
      margin-top: 1.35rem; padding-top: 1.15rem; border-top: 1px solid var(--border);
      display: flex; flex-direction: column; gap: 0.6rem; text-align: center; font-size: 0.88rem;
    }
  `],
})
export class LoginComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  username = 'client';
  password = '';
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly registeredSuccess = signal(false);

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    if (qp.get('registered') === '1' || qp.has('code')) {
      this.registeredSuccess.set(true);
      this.username = '';
    }
  }

  fillDemo(user: string, pass: string): void {
    this.username = user;
    this.password = pass;
  }

  async goToRegister(): Promise<void> {
    const registerBase = environment.keycloakTokenUrl.replace(/\/token$/, '/registrations');
    const redirectUri = `${window.location.origin}/login?registered=1`;
    const params = new URLSearchParams({
      client_id: 'ticketflow-web',
      response_type: 'code',
      scope: 'openid',
      redirect_uri: redirectUri,
    });
    if (window.crypto?.subtle) {
      const verifierBytes = new Uint8Array(32);
      window.crypto.getRandomValues(verifierBytes);
      const verifier = this.toBase64Url(verifierBytes);
      const digest = await window.crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
      params.set('code_challenge', this.toBase64Url(new Uint8Array(digest)));
      params.set('code_challenge_method', 'S256');
    }
    window.location.href = `${registerBase}?${params.toString()}`;
  }

  private toBase64Url(bytes: Uint8Array): string {
    let binary = '';
    for (const b of bytes) binary += String.fromCharCode(b);
    return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  }

  async submit(): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      await this.auth.loginWithPassword(this.username, this.password);
      if (this.auth.hasRole('ADMIN') || this.auth.hasRole('ORGANIZER')) {
        await this.router.navigateByUrl('/admin');
      } else {
        await this.router.navigateByUrl('/me/bookings');
      }
    } catch (err) {
      this.error.set(
        err instanceof Error && err.message !== 'Failed to fetch'
          ? err.message
          : 'Serveur Keycloak (http://localhost:8180) injoignable ou identifiants invalides.'
      );
    } finally {
      this.loading.set(false);
    }
  }
}
