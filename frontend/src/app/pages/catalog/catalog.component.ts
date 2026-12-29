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
    <section class="hero" aria-labelledby="catalog-title">
      <div class="hero-content">
        <span class="hero-pill">✨ Billetterie sécurisée & temps réel</span>
        <h1 id="catalog-title">Vivez vos meilleurs événements en un clic</h1>
        <p class="hero-sub">
          Concerts, spectacles, sport et conférences. Réservation atomique anti-survente, billets numériques uniques et assistant IA intégré.
        </p>
        <div class="hero-actions">
          <a href="#catalog-list" class="btn btn-hero">Explorer le catalogue</a>
          <a routerLink="/assistant" class="btn btn-glass">Essayer l'Assistant IA</a>
        </div>
      </div>
    </section>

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
          <option value="">Toutes les catégories</option>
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
        <button type="button" class="btn btn-secondary" (click)="resetFilters()">Effacer</button>
      </div>
    </form>

    <section id="catalog-list" aria-label="Liste des événements">
      @if (loading()) {
        <div class="grid" role="status" aria-live="polite">
          @for (i of [1, 2, 3]; track i) {
            <div class="card skeleton-card">
              <div class="sk-banner"></div>
              <div class="sk-line wide"></div>
              <div class="sk-line"></div>
            </div>
          }
        </div>
      } @else if (error()) {
        <div class="alert-error" role="alert">{{ error() }}</div>
      } @else if (events().length === 0) {
        <div class="card empty-state">
          <h3>Aucun événement publié trouvé</h3>
          <p class="muted">Essayez d'élargir vos filtres ou publiez un événement depuis la Console Gestion.</p>
          <button type="button" class="btn btn-secondary" (click)="resetFilters()">Afficher tout</button>
        </div>
      } @else {
        <div class="section-head">
          <h2>Événements à la une</h2>
          <span class="muted">{{ totalElements() }} résultat(s)</span>
        </div>

        <div class="grid">
          @for (ev of events(); track ev.id) {
            <article class="card event-card">
              <div class="cover" [attr.data-cat]="ev.category">
                <span class="cover-cat">{{ ev.category }}</span>
                <span class="cover-price">{{ ev.price | number:'1.2-2' }} MAD</span>
              </div>
              <div class="event-body">
                <h3>{{ ev.title }}</h3>
                <p class="muted summary">{{ ev.summary || ev.description }}</p>
                <div class="meta-list">
                  <span>📍 {{ ev.venue }}</span>
                  <span>🗓 {{ ev.startsAt | date:'dd MMM yyyy · HH:mm' }}</span>
                  <span>🎟 {{ ev.capacity }} places</span>
                </div>
                <a class="btn full-btn" [routerLink]="['/events', ev.id]">Voir la fiche & réserver →</a>
              </div>
            </article>
          }
        </div>

        @if (totalPages() > 1) {
          <nav class="pagination" aria-label="Pagination du catalogue">
            <button class="btn btn-secondary" [disabled]="page() === 0" (click)="search(page() - 1)">← Précédent</button>
            <span class="page-pill">Page {{ page() + 1 }} / {{ totalPages() }}</span>
            <button class="btn btn-secondary" [disabled]="page() + 1 >= totalPages()" (click)="search(page() + 1)">Suivant →</button>
          </nav>
        }
      }
    </section>
  `,
  styles: [`
    .hero {
      position: relative; overflow: hidden;
      border-radius: 20px; padding: 2.75rem 2.25rem; margin-bottom: 1.5rem;
      background: radial-gradient(circle at 85% 20%, rgba(167, 139, 250, 0.35), transparent 45%),
                  linear-gradient(135deg, #1e1b4b 0%, #3730a3 55%, #6d28d9 100%);
      color: #fff; box-shadow: var(--shadow-lg);
    }
    .hero-content { max-width: 680px; }
    .hero-pill { display: inline-block; padding: 0.3rem 0.75rem; border-radius: 999px; background: rgba(255,255,255,0.14); font-size: 0.82rem; font-weight: 600; margin-bottom: 0.85rem; }
    .hero h1 { color: #fff; font-size: clamp(1.75rem, 3.2vw, 2.5rem); margin: 0 0 0.75rem; line-height: 1.18; }
    .hero-sub { color: rgba(255,255,255,0.86); font-size: 1.02rem; margin: 0 0 1.4rem; }
    .hero-actions { display: flex; gap: 0.75rem; flex-wrap: wrap; }
    .btn-hero { background: #fff; color: #312e81; box-shadow: 0 8px 20px rgba(0,0,0,0.2); }
    .btn-hero:hover { background: #f8fafc; color: #1e1b4b; }
    .btn-glass { background: rgba(255,255,255,0.14); color: #fff; border: 1px solid rgba(255,255,255,0.28); box-shadow: none; }
    .btn-glass:hover { background: rgba(255,255,255,0.22); }

    .filters {
      display: grid; gap: 0.85rem; grid-template-columns: repeat(auto-fit, minmax(175px, 1fr));
      margin-bottom: 1.75rem; align-items: end; box-shadow: var(--shadow-md);
    }
    .filter-actions { display: flex; gap: 0.5rem; }
    .section-head { display: flex; justify-content: space-between; align-items: baseline; margin-bottom: 1rem; }
    .section-head h2 { margin: 0; font-size: 1.35rem; }

    .event-card { padding: 0; overflow: hidden; display: flex; flex-direction: column; transition: transform 0.2s ease, box-shadow 0.2s ease; }
    .event-card:hover { transform: translateY(-4px); box-shadow: var(--shadow-md); }
    .cover {
      height: 120px; padding: 0.9rem 1rem; display: flex; justify-content: space-between; align-items: flex-start;
      background: linear-gradient(135deg, #4f46e5, #7c3aed);
    }
    .cover[data-cat="SPORT"] { background: linear-gradient(135deg, #0284c7, #059669); }
    .cover[data-cat="THEATER"] { background: linear-gradient(135deg, #be185d, #7c3aed); }
    .cover[data-cat="CONFERENCE"] { background: linear-gradient(135deg, #0f172a, #334155); }
    .cover-cat { background: rgba(255,255,255,0.2); backdrop-filter: blur(6px); color: #fff; font-size: 0.74rem; font-weight: 700; padding: 0.25rem 0.65rem; border-radius: 999px; }
    .cover-price { background: #fff; color: var(--text); font-weight: 800; font-size: 0.86rem; padding: 0.28rem 0.7rem; border-radius: 999px; box-shadow: 0 2px 8px rgba(0,0,0,0.15); }

    .event-body { padding: 1.15rem 1.25rem 1.25rem; display: flex; flex-direction: column; gap: 0.55rem; flex: 1; }
    .event-body h3 { margin: 0; font-size: 1.15rem; }
    .summary { margin: 0; font-size: 0.9rem; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
    .meta-list { display: flex; flex-direction: column; gap: 0.25rem; font-size: 0.85rem; color: #334155; margin: 0.35rem 0 0.6rem; }
    .full-btn { width: 100%; margin-top: auto; }

    .empty-state { text-align: center; padding: 2.5rem 1.5rem; }
    .skeleton-card { padding: 1rem; display: flex; flex-direction: column; gap: 0.75rem; }
    .sk-banner { height: 110px; border-radius: 10px; background: #e2e8f0; }
    .sk-line { height: 14px; border-radius: 6px; background: #e2e8f0; width: 65%; }
    .sk-line.wide { width: 90%; height: 18px; }
    .pagination { display: flex; align-items: center; justify-content: center; gap: 1rem; margin-top: 2rem; }
    .page-pill { font-size: 0.9rem; font-weight: 600; color: var(--muted); }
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
  readonly totalElements = signal(0);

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
          this.totalElements.set(res.totalElements);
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
