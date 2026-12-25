import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Booking } from '../../models/ticketflow.models';
import { TicketFlowApiService } from '../../services/api.service';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'tf-my-bookings',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <section aria-labelledby="bookings-title">
      <h1 id="bookings-title">Mes réservations</h1>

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

        <div class="card sim-box">
          <h2>Simulation de paiement (mode démo)</h2>
          <form class="sim-row" (ngSubmit)="simulate()">
            <label class="field">
              <span>ID Paiement</span>
              <input type="number" [(ngModel)]="paymentId" name="paymentId" min="1" required />
            </label>
            <label class="field">
              <span>Scénario</span>
              <select [(ngModel)]="scenario" name="scenario">
                <option value="SUCCESS">SUCCESS (Validé)</option>
                <option value="FAILURE">FAILURE (Refusé)</option>
                <option value="CANCEL">CANCEL (Annulé)</option>
              </select>
            </label>
            <button type="submit" class="btn">Simuler le paiement</button>
          </form>
        </div>

        @if (loading()) {
          <p class="muted" role="status">Chargement de vos réservations...</p>
        } @else if (bookings().length === 0) {
          <div class="card"><p class="muted">Aucune réservation pour le moment.</p></div>
        } @else {
          <div class="grid">
            @for (b of bookings(); track b.id) {
              <article class="card">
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
                @if (b.status === 'PENDING' || b.status === 'CONFIRMED') {
                  <button type="button" class="btn btn-danger" (click)="cancel(b.id)">Annuler</button>
                }
              </article>
            }
          </div>
        }
      }
    </section>
  `,
  styles: [`
    .sim-box { margin-bottom: 1.25rem; }
    .sim-row { display: flex; gap: 0.75rem; flex-wrap: wrap; align-items: end; }
    .row { display: flex; justify-content: space-between; align-items: center; margin-bottom: 0.5rem; }
  `],
})
export class MyBookingsComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(TicketFlowApiService);

  readonly bookings = signal<Booking[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);

  paymentId: number | null = null;
  scenario: 'SUCCESS' | 'FAILURE' | 'CANCEL' = 'SUCCESS';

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
      },
      error: () => {
        this.error.set('Impossible de charger vos réservations.');
        this.loading.set(false);
      },
    });
  }

  simulate(): void {
    if (!this.paymentId) return;
    this.message.set(null);
    this.error.set(null);
    this.api.simulatePayment(this.paymentId, this.scenario).subscribe({
      next: (res) => {
        this.message.set(`Paiement #${res.id} passé au statut ${res.status}.`);
        setTimeout(() => this.load(), 1000);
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
