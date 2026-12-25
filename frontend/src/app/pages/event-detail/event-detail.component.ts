import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EventSummary, TicketTier } from '../../models/ticketflow.models';
import { TicketFlowApiService } from '../../services/api.service';

@Component({
  selector: 'tf-event-detail',
  standalone: true,
  imports: [CommonModule, RouterLink],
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
  `],
})
export class EventDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly api = inject(TicketFlowApiService);

  readonly event = signal<EventSummary | null>(null);
  readonly tiers = signal<TicketTier[]>([]);
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    if (!Number.isFinite(id) || id <= 0) {
      this.error.set('Identifiant événement invalide.');
      this.loading.set(false);
      return;
    }
    this.api.getPublicEvent(id).subscribe({
      next: (ev) => {
        this.event.set(ev);
        this.loading.set(false);
        this.api.getPublicEventTiers(id).subscribe({
          next: (list) => this.tiers.set(list),
          error: () => this.tiers.set([]),
        });
      },
      error: () => {
        this.error.set('Événement introuvable ou non publié.');
        this.loading.set(false);
      },
    });
  }
}
