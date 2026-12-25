import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { EventSummary } from '../../models/ticketflow.models';
import { TicketFlowApiService } from '../../services/api.service';

@Component({
  selector: 'tf-catalog',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <section aria-labelledby="catalog-title">
      <h1 id="catalog-title">Catalogue des événements</h1>
      <p class="muted">Découvrez les événements publiés et filtrez par mots-clés, lieu, catégorie ou budget.</p>

      <form class="card filters" (ngSubmit)="search(0)" aria-label="Filtres du catalogue">
        <label class="field">
          <span>Recherche</span>
          <input type="text" [(ngModel)]="query" name="q" placeholder="Titre, artiste, mot-clé..." />
        </label>
        <label class="field">
          <span>Lieu / Ville</span>
          <input type="text" [(ngModel)]="venue" name="venue" placeholder="Casablanca, Rabat..." />
        </label>
        <label class="field">
          <span>Catégorie</span>
          <select [(ngModel)]="category" name="category">
            <option value="">Toutes</option>
            <option value="MUSIC">Musique</option>
            <option value="SPORT">Sport</option>
            <option value="THEATER">Théâtre</option>
            <option value="CONFERENCE">Conférence</option>
          </select>
        </label>
        <label class="field">
          <span>Prix max (MAD)</span>
          <input type="number" [(ngModel)]="maxPrice" name="maxPrice" min="0" placeholder="ex. 300" />
        </label>
        <div class="filter-actions">
          <button type="submit" class="btn">Rechercher</button>
          <button type="button" class="btn btn-secondary" (click)="resetFilters()">Réinitialiser</button>
        </div>
      </form>

      @if (loading()) {
        <p class="muted" role="status" aria-live="polite">Chargement du catalogue...</p>
      } @else if (error()) {
        <div class="alert-error" role="alert">{{ error() }}</div>
      } @else if (events().length === 0) {
        <div class="card">
          <p class="muted">Aucun événement publié ne correspond à vos critères.</p>
        </div>
      } @else {
        <div class="grid">
          @for (ev of events(); track ev.id) {
            <article class="card event-card">
              <div class="card-head">
                <span class="badge">{{ ev.category }}</span>
                <span class="price">{{ ev.price | number:'1.2-2' }} MAD</span>
              </div>
              <h2>{{ ev.title }}</h2>
              <p class="muted">{{ ev.summary || ev.description }}</p>
              <dl class="meta">
                <div><dt>Lieu</dt><dd>{{ ev.venue }}</dd></div>
                <div><dt>Date</dt><dd>{{ ev.startsAt | date:'dd/MM/yyyy HH:mm' }}</dd></div>
                <div><dt>Capacité</dt><dd>{{ ev.capacity }} places</dd></div>
              </dl>
              <a class="btn" [routerLink]="['/events', ev.id]">Voir la fiche</a>
            </article>
          }
        </div>

        @if (totalPages() > 1) {
          <nav class="pagination" aria-label="Pagination du catalogue">
            <button class="btn btn-secondary" [disabled]="page() === 0" (click)="search(page() - 1)">Précédent</button>
            <span>Page {{ page() + 1 }} / {{ totalPages() }}</span>
            <button class="btn btn-secondary" [disabled]="page() + 1 >= totalPages()" (click)="search(page() + 1)">Suivant</button>
          </nav>
        }
      }
    </section>
  `,
  styles: [`
    .filters { display: grid; gap: 0.75rem; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); margin-bottom: 1.25rem; align-items: end; }
    .filter-actions { display: flex; gap: 0.5rem; }
    .event-card { display: flex; flex-direction: column; gap: 0.5rem; }
    .event-card h2 { margin: 0.25rem 0; font-size: 1.15rem; }
    .card-head { display: flex; justify-content: space-between; align-items: center; }
    .price { font-weight: 700; color: var(--primary); }
    .meta { display: grid; grid-template-columns: repeat(3, 1fr); gap: 0.4rem; margin: 0.5rem 0; font-size: 0.85rem; }
    .meta dt { color: var(--muted); }
    .meta dd { margin: 0; font-weight: 600; }
    .pagination { display: flex; align-items: center; justify-content: center; gap: 1rem; margin-top: 1.5rem; }
  `],
})
export class CatalogComponent implements OnInit {
  private readonly api = inject(TicketFlowApiService);

  query = '';
  venue = '';
  category = '';
  maxPrice: number | null = null;

  readonly events = signal<EventSummary[]>([]);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly page = signal(0);
  readonly totalPages = signal(0);

  ngOnInit(): void {
    this.search(0);
  }

  search(pageIndex: number): void {
    this.loading.set(true);
    this.error.set(null);
    this.api
      .searchPublicEvents({
        q: this.query,
        venue: this.venue,
        category: this.category,
        maxPrice: this.maxPrice,
        page: pageIndex,
        size: 12,
      })
      .subscribe({
        next: (res) => {
          this.events.set(res.content);
          this.page.set(res.page);
          this.totalPages.set(res.totalPages);
          this.loading.set(false);
        },
        error: () => {
          this.error.set('Impossible de charger le catalogue. Vérifiez que le Gateway (port 8080) est démarré.');
          this.loading.set(false);
        },
      });
  }

  resetFilters(): void {
    this.query = '';
    this.venue = '';
    this.category = '';
    this.maxPrice = null;
    this.search(0);
  }
}
