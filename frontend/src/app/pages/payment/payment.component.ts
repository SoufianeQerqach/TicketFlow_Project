import { CommonModule } from '@angular/common';
import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Booking, PaymentAttempt } from '../../models/ticketflow.models';
import { TicketFlowApiService } from '../../services/api.service';

@Component({
  selector: 'tf-payment',
  standalone: true,
  imports: [CommonModule, RouterLink],
  template: `
    <p class="back-link"><a routerLink="/me/bookings">← Retour à mes réservations</a></p>

    <section class="pay-wrap" aria-labelledby="pay-title">
      <div class="card pay-card">
        <div class="pay-head">
          <span class="badge">FR-009 · Adaptateur Paiement Simulé</span>
          <h1 id="pay-title">Paiement de la réservation #{{ bookingId }}</h1>
          <p class="muted">
            Mode démonstration sécurisé : aucune donnée de carte bancaire n'est stockée ni traitée par TicketFlow (§2.2).
          </p>
        </div>

        @if (booking(); as b) {
          <div class="order-summary">
            <div><span>Événement</span><strong>{{ b.eventTitle }}</strong></div>
            <div><span>Places</span><strong>{{ b.quantity }} × {{ b.ticketCategory }}</strong></div>
            <div><span>Statut commande</span><span class="badge">{{ b.status }}</span></div>
            <div class="amount-row"><span>Montant à régler</span><strong>{{ b.totalPrice | number:'1.2-2' }} MAD</strong></div>
          </div>
        }

        @if (error()) {
          <div class="alert-error" role="alert">{{ error() }}</div>
        }
        @if (successMessage()) {
          <div class="alert-success" role="status">
            <strong>{{ successMessage() }}</strong>
            <div class="post-pay-actions">
              <a routerLink="/me/tickets" class="btn">🎟 Voir mes billets →</a>
              <a routerLink="/me/bookings" class="btn btn-secondary">Mes réservations</a>
            </div>
          </div>
        }

        @if (polling()) {
          <div class="poll-box" role="status" aria-live="polite">
            <div class="spinner"></div>
            <div>
              <strong>Initialisation du paiement via Kafka...</strong>
              <p class="muted">Synchronisation asynchrone entre Booking Service et Payment Service en cours.</p>
            </div>
          </div>
        } @else {
          @if (payment(); as p) {
          <div class="payment-meta">
            <div><span>ID Paiement</span><strong>#{{ p.id }}</strong></div>
            <div><span>Statut paiement</span>
              <span class="badge"
                    [class.badge-success]="p.status === 'SUCCEEDED'"
                    [class.badge-warn]="p.status === 'PENDING'"
                    [class.badge-danger]="p.status === 'FAILED' || p.status === 'CANCELLED' || p.status === 'REFUNDED'">
                {{ p.status }}
              </span>
            </div>
            <div><span>Montant</span><strong>{{ p.amount | number:'1.2-2' }} {{ p.currency }}</strong></div>
            @if (p.failureReason) {
              <div><span>Motif</span><strong>{{ p.failureReason }}</strong></div>
            }
          </div>

          @if (p.status === 'PENDING' || p.status === 'FAILED') {
            <div class="scenarios">
              <h2>Choisissez un scénario de paiement (Mode Démo)</h2>
              <div class="scenario-btns">
                <button type="button" class="btn btn-pay" [disabled]="submitting()" (click)="simulate(p.id, 'SUCCESS')">
                  ✅ Payer maintenant (Simuler SUCCESS)
                </button>
                <button type="button" class="btn btn-secondary" [disabled]="submitting()" (click)="simulate(p.id, 'FAILURE')">
                  ❌ Simuler un échec (FAILURE)
                </button>
                <button type="button" class="btn btn-danger" [disabled]="submitting()" (click)="simulate(p.id, 'CANCEL')">
                  🚫 Annuler le paiement (CANCEL)
                </button>
              </div>
            </div>
          }
          }
        }
      </div>
    </section>
  `,
  styles: [`
    .back-link { margin: 0 0 1rem; font-weight: 600; }
    .pay-wrap { max-width: 680px; margin: 0 auto; }
    .pay-card { padding: 2rem; box-shadow: var(--shadow-md); display: flex; flex-direction: column; gap: 1.25rem; }
    .pay-head h1 { margin: 0.5rem 0 0.3rem; font-size: 1.55rem; }
    .pay-head p { margin: 0; font-size: 0.9rem; }
    .order-summary, .payment-meta {
      display: grid; gap: 0.65rem; background: var(--surface-soft);
      border: 1px solid var(--border); border-radius: 12px; padding: 1rem 1.15rem;
    }
    .order-summary > div, .payment-meta > div { display: flex; justify-content: space-between; align-items: center; gap: 1rem; }
    .order-summary span, .payment-meta span { color: var(--muted); font-size: 0.88rem; }
    .amount-row { border-top: 1px solid var(--border); padding-top: 0.65rem; margin-top: 0.25rem; }
    .amount-row strong { font-size: 1.25rem; color: var(--primary); }
    .poll-box { display: flex; align-items: center; gap: 1rem; padding: 1rem; border-radius: 12px; background: #eef2ff; color: #312e81; }
    .poll-box p { margin: 0.2rem 0 0; font-size: 0.86rem; }
    .spinner { width: 24px; height: 24px; border: 3px solid #c7d2fe; border-top-color: var(--primary); border-radius: 50%; animation: spin 0.8s linear infinite; flex-shrink: 0; }
    @keyframes spin { to { transform: rotate(360deg); } }
    .scenarios h2 { font-size: 1.02rem; margin: 0 0 0.75rem; }
    .scenario-btns { display: flex; flex-direction: column; gap: 0.6rem; }
    .btn-pay { padding: 0.82rem 1.2rem; font-size: 1rem; }
    .post-pay-actions { display: flex; gap: 0.6rem; margin-top: 0.85rem; flex-wrap: wrap; }
  `],
})
export class PaymentComponent implements OnInit, OnDestroy {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(TicketFlowApiService);

  bookingId = 0;
  readonly booking = signal<Booking | null>(null);
  readonly payment = signal<PaymentAttempt | null>(null);
  readonly polling = signal(true);
  readonly submitting = signal(false);
  readonly error = signal<string | null>(null);
  readonly successMessage = signal<string | null>(null);

  private pollTimer: ReturnType<typeof setInterval> | null = null;
  private attempts = 0;

  ngOnInit(): void {
    this.bookingId = Number(this.route.snapshot.paramMap.get('bookingId'));
    if (!Number.isFinite(this.bookingId) || this.bookingId <= 0) {
      this.error.set('Identifiant de réservation invalide.');
      this.polling.set(false);
      return;
    }
    this.loadBooking();
    this.fetchPayment();
    this.pollTimer = setInterval(() => {
      if (this.payment() || this.attempts >= 12) {
        this.stopPolling();
        if (!this.payment()) {
          this.polling.set(false);
          this.error.set('La tentative de paiement prend plus de temps que prévu. Cliquez sur Actualiser dans quelques secondes.');
        }
        return;
      }
      this.fetchPayment();
    }, 1500);
  }

  ngOnDestroy(): void {
    this.stopPolling();
  }

  private loadBooking(): void {
    this.api.getBooking(this.bookingId).subscribe({
      next: (b) => this.booking.set(b),
      error: () => {},
    });
  }

  private fetchPayment(): void {
    this.attempts++;
    this.api.getPaymentByBooking(this.bookingId).subscribe({
      next: (p) => {
        this.payment.set(p);
        this.polling.set(false);
        this.stopPolling();
      },
      error: () => {},
    });
  }

  simulate(paymentId: number, scenario: 'SUCCESS' | 'FAILURE' | 'CANCEL'): void {
    this.submitting.set(true);
    this.error.set(null);
    this.successMessage.set(null);
    this.api.simulatePayment(paymentId, scenario).subscribe({
      next: (res) => {
        this.payment.set(res);
        this.submitting.set(false);
        if (res.status === 'SUCCEEDED') {
          this.successMessage.set(
            'Paiement validé avec succès ! Votre réservation est confirmée et vos billets numériques sont en cours d’émission via Kafka.'
          );
          setTimeout(() => this.loadBooking(), 2000);
        } else if (res.status === 'FAILED') {
          this.error.set('Paiement refusé (scénario FAILURE). Vous pouvez réessayer.');
        } else if (res.status === 'CANCELLED') {
          this.error.set('Paiement annulé (scénario CANCEL).');
        }
      },
      error: () => {
        this.error.set('Erreur lors de la simulation du paiement.');
        this.submitting.set(false);
      },
    });
  }

  private stopPolling(): void {
    if (this.pollTimer) {
      clearInterval(this.pollTimer);
      this.pollTimer = null;
    }
  }
}
