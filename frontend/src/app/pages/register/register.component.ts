import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { TicketFlowApiService } from '../../services/api.service';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'tf-register',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <section class="auth-wrapper" aria-labelledby="register-title">
      <div class="card auth-box">
        <div class="auth-head">
          <span class="badge">Inscription TicketFlow</span>
          <h1 id="register-title">Créer votre compte</h1>
          <p class="muted">Rejoignez TicketFlow pour réserver vos billets, payer en ligne et suivre vos événements.</p>
        </div>

        @if (error()) {
          <div class="alert-error" role="alert">{{ error() }}</div>
        }

        @if (success()) {
          <div class="alert-success" role="status">{{ success() }}</div>
        }

        <form (ngSubmit)="submit()" class="form-stack">
          <div class="grid-2">
            <label class="field">
              <span>Prénom</span>
              <input type="text" [(ngModel)]="firstName" name="firstName" required placeholder="Yahia" autocomplete="given-name" />
            </label>
            <label class="field">
              <span>Nom</span>
              <input type="text" [(ngModel)]="lastName" name="lastName" required placeholder="Benali" autocomplete="family-name" />
            </label>
          </div>

          <label class="field">
            <span>Nom d'utilisateur <small class="muted">(sans espaces, ex. yahia.hantouli)</small></span>
            <input type="text" [(ngModel)]="username" name="username" required minlength="3"
                   placeholder="ex. yahia.hantouli" autocomplete="username" />
          </label>

          <label class="field">
            <span>Adresse email</span>
            <input type="email" [(ngModel)]="email" name="email" required
                   placeholder="yahia@example.com" autocomplete="email" />
          </label>

          <label class="field">
            <span>Téléphone <small class="muted">(optionnel)</small></span>
            <input type="tel" [(ngModel)]="phone" name="phone" placeholder="+212 6 00 00 00 00" autocomplete="tel" />
          </label>

          <div class="grid-2">
            <label class="field">
              <span>Mot de passe</span>
              <input type="password" [(ngModel)]="password" name="password" required minlength="6"
                     placeholder="Min. 6 caractères" autocomplete="new-password" />
            </label>
            <label class="field">
              <span>Confirmer le mot de passe</span>
              <input type="password" [(ngModel)]="confirmPassword" name="confirmPassword" required minlength="6"
                     placeholder="Répéter" autocomplete="new-password" />
            </label>
          </div>

          <button type="submit" class="btn full" [disabled]="loading()">
            {{ loading() ? 'Création du compte...' : '✨ Créer mon compte →' }}
          </button>
        </form>

        <div class="switch-box">
          <span class="muted">Vous avez déjà un compte ?</span>
          <a routerLink="/login" class="btn btn-secondary full">Se connecter</a>
        </div>
      </div>
    </section>
  `,
  styles: [`
    .auth-wrapper { display: flex; justify-content: center; padding: 1.5rem 0 2.5rem; }
    .auth-box { width: 100%; max-width: 520px; padding: 2rem; box-shadow: var(--shadow-md); }
    .auth-head h1 { margin: 0.65rem 0 0.35rem; font-size: 1.6rem; }
    .auth-head p { margin: 0 0 1.25rem; font-size: 0.92rem; }
    .form-stack { display: flex; flex-direction: column; gap: 0.95rem; }
    .grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 0.85rem; }
    @media (max-width: 540px) { .grid-2 { grid-template-columns: 1fr; } }
    .full { width: 100%; padding: 0.72rem; text-align: center; }
    .switch-box {
      margin-top: 1.35rem; padding-top: 1.15rem; border-top: 1px solid var(--border);
      display: flex; flex-direction: column; gap: 0.6rem; text-align: center; font-size: 0.88rem;
    }
  `],
})
export class RegisterComponent {
  private readonly api = inject(TicketFlowApiService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  firstName = '';
  lastName = '';
  username = '';
  email = '';
  phone = '';
  password = '';
  confirmPassword = '';

  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly success = signal<string | null>(null);

  async submit(): Promise<void> {
    this.error.set(null);
    this.success.set(null);

    if (!this.firstName.trim() || !this.lastName.trim()) {
      this.error.set('Le prénom et le nom sont obligatoires.');
      return;
    }
    const cleanUser = this.username.trim();
    if (!/^[a-zA-Z0-9._-]{3,50}$/.test(cleanUser)) {
      this.error.set("Le nom d'utilisateur doit contenir entre 3 et 50 caractères sans espaces (lettres, chiffres, '.', '_' ou '-').");
      return;
    }
    if (!this.email.trim() || !this.email.includes('@')) {
      this.error.set("Veuillez saisir une adresse email valide.");
      return;
    }
    if (this.password.length < 6) {
      this.error.set('Le mot de passe doit contenir au moins 6 caractères.');
      return;
    }
    if (this.password !== this.confirmPassword) {
      this.error.set('Les deux mots de passe ne correspondent pas.');
      return;
    }

    this.loading.set(true);
    try {
      await firstValueFrom(this.api.register({
        username: this.username.trim(),
        firstName: this.firstName.trim(),
        lastName: this.lastName.trim(),
        email: this.email.trim(),
        phone: this.phone.trim() || undefined,
        password: this.password,
      }));
      this.success.set('✅ Compte créé avec succès ! Connexion automatique en cours...');
      await this.auth.loginWithPassword(this.username.trim(), this.password);
      await this.router.navigateByUrl('/');
    } catch (err: unknown) {
      const httpErr = err as { error?: { detail?: string; message?: string }; message?: string };
      this.error.set(
        httpErr?.error?.detail
          ?? httpErr?.error?.message
          ?? httpErr?.message
          ?? "Impossible de créer le compte. Vérifiez vos informations."
      );
    } finally {
      this.loading.set(false);
    }
  }
}
