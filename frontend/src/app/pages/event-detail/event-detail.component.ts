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
    <p class="back-link"><a routerLink="/">← Retour au catalogue</a></p>

    @if (loading()) {
      <div class="card"><p class="muted" role="status">Chargement de la fiche événement...</p></div>
    } @else if (error()) {
      <div class="alert-error" role="alert">{{ error() }}</div>
    } @else {
      @if (event(); as ev) {
        <div class="event-hero">
          <div class="badges">
            <span class="pill">{{ ev.category }}</span>
            <span class="pill pill-live">● {{ ev.status }}</span>
          </div>
          <h1>{{ ev.title }}</h1>
          <p class="hero-lead">{{ ev.summary }}</p>
          <div class="hero-meta">
            <span>📍 {{ ev.venue }}</span>
            <span>🗓 {{ ev.startsAt | date:'dd MMM yyyy à HH:mm' }}</span>
            <span>👤 {{ ev.organizerName }}</span>
            <span>🎟 {{ ev.capacity }} places</span>
          </div>
        </div>

        <div class="detail-layout">
          <div class="detail-main">
            <section class="card">
              <h2>À propos de cet événement</h2>
              <p class="desc">{{ ev.description || ev.summary }}</p>
            </section>

            @if (tiers().length > 0) {
              <section class="card" aria-labelledby="tiers-heading">
                <h2 id="tiers-heading">Catégories de billets disponibles</h2>
                <div class="tier-list">
                  @for (t of tiers(); track t.id) {
                    <button type="button" class="tier-card" [class.selected]="ticketCategory === t.name"
                            (click)="ticketCategory = t.name">
                      <div>
                        <strong>{{ t.name }}</strong>
                        <p class="muted">{{ t.capacity }} places dans cette catégorie</p>
                      </div>
                      <span class="tier-price">{{ t.price | number:'1.2-2' }} MAD</span>
                    </button>
                  }
                </div>
              </section>
            }
          </div>

          <aside class="card checkout-card" aria-labelledby="book-heading">
            <h2 id="book-heading">Réserver vos places</h2>
            <div class="price-box">
              <span class="muted">Tarif unitaire</span>
              <strong>{{ selectedUnitPrice(ev) | number:'1.2-2' }} MAD</strong>
            </div>

            @if (!auth.isAuthenticated()) {
              <p class="muted">Connectez-vous pour réserver vos places avec garantie anti-survente.</p>
              <a routerLink="/login" class="btn full">Se connecter pour réserver</a>
            } @else {
              @if (bookingError()) {
                <div class="alert-error" role="alert">{{ bookingError() }}</div>
              }
              <form (ngSubmit)="book(ev.id)" class="checkout-form">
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
                  <span>Quantité (max 10)</span>
                  <input type="number" [(ngModel)]="quantity" name="quantity" min="1" max="10" required />
                </label>
                <div class="total-row">
                  <span>Total estimé</span>
                  <strong>{{ selectedUnitPrice(ev) * quantity | number:'1.2-2' }} MAD</strong>
                </div>
                <button type="submit" class="btn full" [disabled]="submitting()">
                  {{ submitting() ? 'Réservation en cours...' : 'Confirmer la réservation →' }}
                </button>
                <p class="hint muted">Maintien temporaire 15 min · Clé d'idempotence automatique</p>
              </form>
            }
          </aside>
        </div>
      }
    }
  `,
  styles: [`
    .back-link { margin: 0 0 1rem; font-weight: 600; }
    .event-hero {
      border-radius: 18px; padding: 2rem 2rem 1.75rem; margin-bottom: 1.5rem;
      background: linear-gradient(135deg, #1e1b4b 0%, #4338ca 60%, #7c3aed 100%);
      color: #fff; box-shadow: var(--shadow-lg);
    }
    .event-hero h1 { color: #fff; margin: 0.6rem 0 0.45rem; font-size: clamp(1.5rem, 2.8vw, 2.2rem); }
    .hero-lead { color: rgba(255,255,255,0.88); margin: 0 0 1.15rem; font-size: 1.02rem; }
    .badges { display: flex; gap: 0.5rem; flex-wrap: wrap; }
    .pill { background: rgba(255,255,255,0.18); color: #fff; padding: 0.25rem 0.7rem; border-radius: 999px; font-size: 0.76rem; font-weight: 700; }
    .pill-live { background: rgba(16, 185, 129, 0.25); color: #d1fae5; }
    .hero-meta { display: flex; gap: 1.25rem; flex-wrap: wrap; font-size: 0.92rem; color: rgba(255,255,255,0.92); }

    .detail-layout { display: grid; gap: 1.5rem; grid-template-columns: 1fr 350px; align-items: start; }
    @media (max-width: 860px) { .detail-layout { grid-template-columns: 1fr; } }
    .detail-main { display: flex; flex-direction: column; gap: 1.25rem; }
    .detail-main h2 { margin-top: 0; font-size: 1.15rem; }
    .desc { white-space: pre-line; margin: 0; color: #334155; }

    .tier-list { display: flex; flex-direction: column; gap: 0.65rem; }
    .tier-card {
      display: flex; justify-content: space-between; align-items: center; text-align: left;
      padding: 0.9rem 1rem; border-radius: 10px; border: 1.5px solid var(--border);
      background: var(--surface-soft); cursor: pointer; font: inherit; transition: border-color 0.15s ease, background 0.15s ease;
    }
    .tier-card p { margin: 0.15rem 0 0; font-size: 0.84rem; }
    .tier-card.selected { border-color: var(--primary); background: #eef2ff; }
    .tier-price { font-weight: 800; color: var(--primary); font-size: 1rem; }

    .checkout-card { position: sticky; top: 84px; box-shadow: var(--shadow-md); }
    .checkout-card h2 { margin-top: 0; font-size: 1.15rem; }
    .price-box { display: flex; justify-content: space-between; align-items: baseline; padding-bottom: 0.85rem; margin-bottom: 0.95rem; border-bottom: 1px solid var(--border); }
    .price-box strong { font-size: 1.35rem; color: var(--primary); }
    .checkout-form { display: flex; flex-direction: column; gap: 0.85rem; }
    .total-row { display: flex; justify-content: space-between; align-items: center; background: var(--surface-soft); padding: 0.75rem 0.9rem; border-radius: 10px; font-size: 0.98rem; }
    .total-row strong { font-size: 1.15rem; color: var(--text); }
    .full { width: 100%; }
    .hint { font-size: 0.78rem; text-align: center; margin: 0; }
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

  selectedUnitPrice(ev: EventSummary): number {
    const match = this.tiers().find((t) => t.name === this.ticketCategory);
    return match ? match.price : ev.price;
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
        next: (created) => {
          this.submitting.set(false);
          this.router.navigate(['/me/pay', created.id]);
        },
        error: () => {
          this.bookingError.set('Réservation impossible (capacité insuffisante ou session expirée).');
          this.submitting.set(false);
        },
      });
  }
}
