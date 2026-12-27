import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Booking, PaymentAttempt } from '../../models/ticketflow.models';
import { TicketFlowApiService } from '../../services/api.service';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'tf-my-bookings',
  standalone: true,
  imports: [CommonModule, RouterLink],
  template: `
    <section aria-labelledby="bookings-title">
      <div class="head-row">
        <h1 id="bookings-title">Mes réservations</h1>
        @if (auth.isAuthenticated()) {
          <button type="button" class="btn btn-secondary" (click)="load()">Actualiser</button>
        }
      </div>

      @if (!auth.isAuthenticated()) {
        <div class="card">
          <p>Veuillez vous <a routerLink="/login">connecter</a> pour consulter vos réservations.</p>
        </div>
      } @else {
        @if (message()) {
          <div class="alert-success" role="status">{{ message() }}</div>
        }
        @if (error()) {
          <div class="alert-error" role="alert">{{ error() }}</div>
        }

        @if (loading()) {
          <p class="muted" role="status">Chargement de vos réservations...</p>
        } @else if (bookings().length === 0) {
          <div class="card"><p class="muted">Aucune réservation pour le moment. <a routerLink="/">Parcourir le catalogue</a>.</p></div>
        } @else {
          <div class="grid">
            @for (b of bookings(); track b.id) {
              <article class="card booking-card">
                <div class="row">
                  <strong>Réservation #{{ b.id }}</strong>
                  <span class="badge" [class.badge-success]="b.status === 'CONFIRMED'"
                        [class.badge-warn]="b.status === 'PENDING'"
                        [class.badge-danger]="b.status === 'CANCELLED' || b.status === 'EXPIRED'">
                    {{ b.status }}
                  </span>
                </div>
                <p><strong>{{ b.eventTitle }}</strong></p>
                <p class="muted">{{ b.quantity }} × {{ b.ticketCategory }} — Total : {{ b.totalPrice | number:'1.2-2' }} MAD</p>

                <div class="actions">
                  @if (b.status === 'PENDING') {
                    @if (paymentsByBooking()[b.id]; as pay) {
                      <button type="button" class="btn" (click)="simulate(pay.id, 'SUCCESS')">Payer (Démo SUCCESS)</button>
                      <button type="button" class="btn btn-secondary" (click)="simulate(pay.id, 'FAILURE')">Simuler Échec</button>
                    } @else {
                      <span class="muted">Initialisation du paiement...</span>
                    }
                  }
                  @if (b.status === 'PENDING' || b.status === 'CONFIRMED') {
                    <button type="button" class="btn btn-danger" (click)="cancel(b.id)">Annuler</button>
                  }
                </div>
              </article>
            }
          </div>
        }
      }
    </section>
  `,
  styles: [`
    .head-row { display: flex; justify-content: space-between; align-items: center; margin-bottom: 1rem; }
    .booking-card { display: flex; flex-direction: column; gap: 0.45rem; }
    .row { display: flex; justify-content: space-between; align-items: center; }
    .actions { display: flex; gap: 0.5rem; flex-wrap: wrap; margin-top: 0.4rem; align-items: center; }
  `],
})
export class MyBookingsComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(TicketFlowApiService);

  readonly bookings = signal<Booking[]>([]);
  readonly paymentsByBooking = signal<Record<number, PaymentAttempt>>({});
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);

  ngOnInit(): void {
    if (this.auth.isAuthenticated()) {
      this.load();
    }
  }

  load(): void {
    this.loading.set(true);
    this.error.set(null);
    this.api.getMyBookings().subscribe({
      next: (res) => {
        this.bookings.set(res.content);
        this.loading.set(false);
        for (const b of res.content) {
          if (b.status === 'PENDING') {
            this.api.getPaymentByBooking(b.id).subscribe({
              next: (pay) => this.paymentsByBooking.update((map) => ({ ...map, [b.id]: pay })),
              error: () => {},
            });
          }
        }
      },
      error: () => {
        this.error.set('Impossible de charger vos réservations.');
        this.loading.set(false);
      },
    });
  }

  simulate(paymentId: number, scenario: 'SUCCESS' | 'FAILURE' | 'CANCEL'): void {
    this.message.set(null);
    this.error.set(null);
    this.api.simulatePayment(paymentId, scenario).subscribe({
      next: (res) => {
        this.message.set(`Paiement #${res.id} passé au statut ${res.status}. Actualisation en cours...`);
        setTimeout(() => this.load(), 1200);
      },
      error: () => this.error.set('Échec de la simulation de paiement.'),
    });
  }

  cancel(id: number): void {
    this.api.cancelBooking(id).subscribe({
      next: () => {
        this.message.set(`Réservation #${id} annulée.`);
        this.load();
      },
      error: () => this.error.set('Impossible d’annuler cette réservation.'),
    });
  }
}
