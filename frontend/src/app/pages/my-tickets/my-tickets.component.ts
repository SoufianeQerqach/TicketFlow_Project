import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TelegramLinkCode, TelegramLinkStatus, TicketItem } from '../../models/ticketflow.models';
import { TicketFlowApiService } from '../../services/api.service';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'tf-my-tickets',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <section aria-labelledby="tickets-title">
      <h1 id="tickets-title">Mes billets, préférences & Telegram</h1>

      @if (!auth.isAuthenticated()) {
        <div class="card">
          <p>Veuillez vous <a routerLink="/login">connecter</a> pour consulter vos billets.</p>
        </div>
      } @else {
        @if (message()) {
          <div class="alert-success" role="status">{{ message() }}</div>
        }
        @if (error()) {
          <div class="alert-error" role="alert">{{ error() }}</div>
        }

        <div class="card prefs-box">
          <h2>Préférences de notification</h2>
          <form (ngSubmit)="savePrefs()" class="prefs-row">
            <label><input type="checkbox" [(ngModel)]="emailNotif" name="emailNotif" /> Notifications par e-mail</label>
            <label><input type="checkbox" [(ngModel)]="telegramNotif" name="telegramNotif" /> Notifications Telegram</label>
            <button type="submit" class="btn btn-secondary">Enregistrer</button>
          </form>
        </div>

        <div class="card prefs-box">
          <h2>Liaison compte Telegram (FR-017)</h2>
          @if (telegramStatus()?.linked) {
            <p class="muted">Compte lié au chat Telegram <code>{{ telegramStatus()?.telegramChatId }}</code>.</p>
            <button type="button" class="btn btn-danger" (click)="revokeTelegram()">Révoquer la liaison</button>
          } @else {
            <p class="muted">Générez un code à usage unique valable 10 minutes, puis envoyez <code>/link &lt;CODE&gt;</code> au bot Telegram.</p>
            <button type="button" class="btn" (click)="generateTelegramCode()">Générer un code de liaison</button>
            @if (generatedCode(); as gc) {
              <div class="alert-success">
                Code unique : <strong><code>{{ gc.code }}</code></strong> (expire le {{ gc.expiresAt | date:'dd/MM/yyyy HH:mm' }})
              </div>
            }
          }
        </div>

        @if (loading()) {
          <p class="muted" role="status">Chargement de vos billets...</p>
        } @else if (tickets().length === 0) {
          <div class="card"><p class="muted">Aucun billet émis pour le moment.</p></div>
        } @else {
          <div class="grid">
            @for (t of tickets(); track t.id) {
              <article class="card ticket-pass">
                <div class="row">
                  <span class="ticket-id">🎟 Billet #{{ t.id }}</span>
                  <span class="badge" [class.badge-success]="t.status === 'ISSUED'"
                        [class.badge-warn]="t.status === 'USED'"
                        [class.badge-danger]="t.status === 'VOID'">
                    {{ t.status }}
                  </span>
                </div>
                <h3 class="ticket-title">{{ t.eventTitle }}</h3>
                <p class="muted">{{ t.ticketCategory }} · Commande #{{ t.bookingId }}</p>
                <div class="code-box">
                  <span class="code-label">CODE DE CONTRÔLE</span>
                  <code>{{ t.code }}</code>
                </div>
                <p class="muted issued-at">Émis le {{ t.issuedAt | date:'dd MMM yyyy à HH:mm' }}</p>
              </article>
            }
          </div>
        }
      }
    </section>
  `,
  styles: [`
    .prefs-box { margin-bottom: 1.25rem; }
    .prefs-row { display: flex; gap: 1.25rem; align-items: center; flex-wrap: wrap; }
    .row { display: flex; justify-content: space-between; align-items: center; margin-bottom: 0.5rem; }
    .ticket-pass { border-top: 4px solid var(--primary); display: flex; flex-direction: column; gap: 0.35rem; }
    .ticket-id { font-weight: 700; font-size: 0.9rem; color: var(--primary); }
    .ticket-title { margin: 0.15rem 0 0; font-size: 1.1rem; }
    .code-box { margin: 0.5rem 0; padding: 0.7rem; border: 1.5px dashed var(--border); border-radius: 10px; background: var(--surface-soft); display: flex; flex-direction: column; gap: 0.25rem; align-items: center; }
    .code-label { font-size: 0.7rem; font-weight: 700; letter-spacing: 0.08em; color: var(--muted); }
    .code-box code { font-size: 0.98rem; font-weight: 700; background: transparent; color: var(--text); }
    .issued-at { font-size: 0.8rem; margin: 0; }
  `],
})
export class MyTicketsComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(TicketFlowApiService);

  readonly tickets = signal<TicketItem[]>([]);
  readonly telegramStatus = signal<TelegramLinkStatus | null>(null);
  readonly generatedCode = signal<TelegramLinkCode | null>(null);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);

  emailNotif = true;
  telegramNotif = false;

  ngOnInit(): void {
    if (!this.auth.isAuthenticated()) return;
    this.loading.set(true);
    this.api.getMyTickets().subscribe({
      next: (res) => {
        this.tickets.set(res.content);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Impossible de charger vos billets.');
        this.loading.set(false);
      },
    });
    this.api.getMyProfile().subscribe({
      next: (p) => {
        this.emailNotif = p.emailNotificationsEnabled;
        this.telegramNotif = p.telegramNotificationsEnabled;
      },
      error: () => {},
    });
    this.loadTelegramStatus();
  }

  loadTelegramStatus(): void {
    this.api.getTelegramLinkStatus().subscribe({
      next: (s) => this.telegramStatus.set(s),
      error: () => {},
    });
  }

  generateTelegramCode(): void {
    this.error.set(null);
    this.api.generateTelegramLinkCode().subscribe({
      next: (code) => this.generatedCode.set(code),
      error: () => this.error.set('Impossible de générer le code Telegram.'),
    });
  }

  revokeTelegram(): void {
    this.api.revokeTelegramLink().subscribe({
      next: () => {
        this.generatedCode.set(null);
        this.message.set('Liaison Telegram révoquée.');
        this.loadTelegramStatus();
      },
      error: () => this.error.set('Impossible de révoquer la liaison Telegram.'),
    });
  }

  savePrefs(): void {
    this.message.set(null);
    this.error.set(null);
    this.api.updateMyPreferences(this.emailNotif, this.telegramNotif).subscribe({
      next: () => this.message.set('Préférences enregistrées.'),
      error: () => this.error.set('Impossible de mettre à jour les préférences.'),
    });
  }
}
