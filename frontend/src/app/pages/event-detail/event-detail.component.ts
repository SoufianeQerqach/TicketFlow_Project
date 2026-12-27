import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { EventSummary, TicketTier } from '../../models/ticketflow.models';
import { TicketFlowApiService } from '../../services/api.service';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'tf-event-detail',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <p><a routerLink="/">← Retour au catalogue</a></p>

    @if (loading()) {
      <p class="muted" role="status">Chargement de la fiche événement...</p>
    } @else if (error()) {
      <div class="alert-error" role="alert">{{ error() }}</div>
    } @else {
      @if (event(); as ev) {
      <article class="card detail">
        <div class="header">
          <span class="badge">{{ ev.category }}</span>
          <span class="badge badge-success">{{ ev.status }}</span>
        </div>
        <h1>{{ ev.title }}</h1>
        <p class="lead">{{ ev.summary }}</p>
        <p>{{ ev.description }}</p>

        <dl class="info-grid">
          <div><dt>Organisateur</dt><dd>{{ ev.organizerName }}</dd></div>
          <div><dt>Lieu</dt><dd>{{ ev.venue }}</dd></div>
          <div><dt>Date et heure</dt><dd>{{ ev.startsAt | date:'dd/MM/yyyy HH:mm' }}</dd></div>
          <div><dt>Tarif de base</dt><dd>{{ ev.price | number:'1.2-2' }} MAD</dd></div>
          <div><dt>Capacité totale</dt><dd>{{ ev.capacity }} places</dd></div>
        </dl>

        @if (tiers().length > 0) {
          <section aria-labelledby="tiers-heading">
            <h2 id="tiers-heading">Catégories de billets</h2>
            <div class="grid">
              @for (t of tiers(); track t.id) {
                <div class="card">
                  <strong>{{ t.name }}</strong>
                  <p>{{ t.price | number:'1.2-2' }} MAD · {{ t.capacity }} places</p>
                </div>
              }
            </div>
          </section>
        }

        <section class="card booking-box" aria-labelledby="book-heading">
          <h2 id="book-heading">Réserver des places</h2>
          @if (!auth.isAuthenticated()) {
            <p><a routerLink="/login">Connectez-vous</a> pour réserver cet événement.</p>
          } @else {
            @if (bookingError()) {
              <div class="alert-error" role="alert">{{ bookingError() }}</div>
            }
            <form (ngSubmit)="book(ev.id)" class="booking-row">
              <label class="field">
                <span>Catégorie</span>
                @if (tiers().length > 0) {
                  <select [(ngModel)]="ticketCategory" name="ticketCategory" required>
                    @for (t of tiers(); track t.id) {
                      <option [value]="t.name">{{ t.name }} ({{ t.price | number:'1.2-2' }} MAD)</option>
                    }
                  </select>
                } @else {
                  <input type="text" [(ngModel)]="ticketCategory" name="ticketCategory" required />
                }
              </label>
              <label class="field">
                <span>Quantité</span>
                <input type="number" [(ngModel)]="quantity" name="quantity" min="1" max="10" required />
              </label>
              <button type="submit" class="btn" [disabled]="submitting()">
                {{ submitting() ? 'Réservation...' : 'Réserver maintenant' }}
              </button>
            </form>
          }
        </section>
      </article>
      }
    }
  `,
  styles: [`
    .detail { display: flex; flex-direction: column; gap: 0.75rem; }
    .header { display: flex; gap: 0.5rem; }
    .lead { font-size: 1.05rem; color: var(--muted); }
    .info-grid { display: grid; gap: 0.75rem; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); background: var(--bg); padding: 1rem; border-radius: 8px; }
    .info-grid dt { font-size: 0.85rem; color: var(--muted); }
    .info-grid dd { margin: 0; font-weight: 600; }
    .booking-box { background: var(--bg); }
    .booking-row { display: flex; gap: 0.75rem; flex-wrap: wrap; align-items: end; }
  `],
})
export class EventDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly api = inject(TicketFlowApiService);
  readonly auth = inject(AuthService);

  readonly event = signal<EventSummary | null>(null);
  readonly tiers = signal<TicketTier[]>([]);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);
  readonly bookingError = signal<string | null>(null);
  readonly submitting = signal(false);

  ticketCategory = 'STANDARD';
  quantity = 1;
  private customerId = 1;

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isFinite(id) || id <= 0) {
      this.error.set('Identifiant événement invalide.');
      this.loading.set(false);
      return;
    }
    if (this.auth.isAuthenticated()) {
      this.api.getMyProfile().subscribe({
        next: (p) => { this.customerId = p.id; },
        error: () => {},
      });
    }
    this.api.getPublicEvent(id).subscribe({
      next: (ev) => {
        this.event.set(ev);
        this.loading.set(false);
        this.api.getPublicEventTiers(id).subscribe({
          next: (list) => {
            this.tiers.set(list);
            if (list.length > 0) {
              this.ticketCategory = list[0].name;
            }
          },
          error: () => this.tiers.set([]),
        });
      },
      error: () => {
        this.error.set('Événement introuvable ou non publié.');
        this.loading.set(false);
      },
    });
  }

  book(eventId: number): void {
    this.submitting.set(true);
    this.bookingError.set(null);
    const idempotencyKey = `web-${eventId}-${Date.now()}`;
    this.api
      .createBooking(
        { eventId, customerId: this.customerId, ticketCategory: this.ticketCategory, quantity: this.quantity },
        idempotencyKey
      )
      .subscribe({
        next: () => {
          this.submitting.set(false);
          this.router.navigateByUrl('/me/bookings');
        },
        error: () => {
          this.bookingError.set('Réservation impossible (capacité insuffisante ou session expirée).');
          this.submitting.set(false);
        },
      });
  }
}
