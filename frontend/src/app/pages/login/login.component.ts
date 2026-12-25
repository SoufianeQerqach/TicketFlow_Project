import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'tf-login',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="card auth-box" aria-labelledby="login-title">
      <h1 id="login-title">Connexion TicketFlow</h1>
      <p class="muted">Connectez-vous avec un compte Keycloak local (ex. <code>client</code> / <code>client123</code>, <code>organizer</code> / <code>organizer123</code>, <code>admin</code> / <code>admin123</code>).</p>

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
        <button type="submit" class="btn" [disabled]="loading()">
          {{ loading() ? 'Connexion...' : 'Se connecter' }}
        </button>
      </form>
    </section>
  `,
  styles: [`
    .auth-box { max-width: 440px; margin: 2rem auto; }
    .form-stack { display: flex; flex-direction: column; gap: 0.9rem; margin-top: 1rem; }
  `],
})
export class LoginComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  username = 'client';
  password = '';
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);

  async submit(): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    try {
      await this.auth.loginWithPassword(this.username, this.password);
      await this.router.navigateByUrl('/me/bookings');
    } catch (err) {
      this.error.set(err instanceof Error ? err.message : 'Erreur de connexion.');
    } finally {
      this.loading.set(false);
    }
  }
}
