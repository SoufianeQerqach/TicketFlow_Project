import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { EventCreatePayload, EventSummary, PaymentAttempt, SalesSummaryReport } from '../../models/ticketflow.models';
import { TicketFlowApiService } from '../../services/api.service';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'tf-admin-console',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
    <section aria-labelledby="admin-title">
      <h1 id="admin-title">Console Organisateur & Administration</h1>

      @if (!auth.isAuthenticated() || (!auth.hasRole('ORGANIZER') && !auth.hasRole('ADMIN'))) {
        <div class="card">
          <p>Accès réservé aux rôles <code>ORGANIZER</code> et <code>ADMIN</code>.
             <a routerLink="/login">Se connecter</a>.</p>
        </div>
      } @else {
        @if (message()) {
          <div class="alert-success" role="status">{{ message() }}</div>
        }
        @if (error()) {
          <div class="alert-error" role="alert">{{ error() }}</div>
        }

        @if (summary(); as rep) {
          <section class="card kpi-section" aria-labelledby="kpi-title">
            <h2 id="kpi-title">Synthèse métier (horodatée : {{ rep.generatedAt | date:'dd/MM/yyyy HH:mm' }})</h2>
            <div class="kpi-grid">
              <div class="kpi"><span>Total réservations</span><strong>{{ rep.totalBookings }}</strong></div>
              <div class="kpi"><span>Confirmées</span><strong>{{ rep.confirmedBookings }}</strong></div>
              <div class="kpi"><span>Places confirmées</span><strong>{{ rep.confirmedSeats }}</strong></div>
              <div class="kpi"><span>Chiffre d'affaires</span><strong>{{ rep.confirmedRevenue | number:'1.2-2' }} MAD</strong></div>
            </div>
          </section>
        }

        <section class="card create-box" aria-labelledby="create-title">
          <h2 id="create-title">Créer un événement (brouillon)</h2>
          <form (ngSubmit)="createEvent()" class="create-grid">
            <label class="field"><span>Titre</span><input [(ngModel)]="form.title" name="title" required /></label>
            <label class="field"><span>Résumé</span><input [(ngModel)]="form.summary" name="summary" required /></label>
            <label class="field"><span>Catégorie</span>
              <select [(ngModel)]="form.category" name="category">
                <option value="MUSIC">MUSIC</option>
                <option value="SPORT">SPORT</option>
                <option value="THEATER">THEATER</option>
                <option value="CONFERENCE">CONFERENCE</option>
              </select>
            </label>
            <label class="field"><span>Lieu</span><input [(ngModel)]="form.venue" name="venue" required /></label>
            <label class="field"><span>Organisateur</span><input [(ngModel)]="form.organizerName" name="organizerName" required /></label>
            <label class="field"><span>Date (ISO UTC)</span><input [(ngModel)]="form.startsAt" name="startsAt" required /></label>
            <label class="field"><span>Prix (MAD)</span><input type="number" [(ngModel)]="form.price" name="price" min="0" required /></label>
            <label class="field"><span>Capacité</span><input type="number" [(ngModel)]="form.capacity" name="capacity" min="1" required /></label>
            <label class="field full"><span>Description</span><textarea [(ngModel)]="form.description" name="description" rows="2"></textarea></label>
            <div class="full"><button type="submit" class="btn">Créer le brouillon</button></div>
          </form>
        </section>

        @if (auth.hasRole('ADMIN') && payments().length > 0) {
          <section class="card kpi-section" aria-labelledby="pay-admin-title">
            <h2 id="pay-admin-title">Suivi des paiements & remboursements (FR-009, FR-012)</h2>
            <div class="table-wrap">
              <table>
                <thead>
                  <tr><th>ID</th><th>Réservation</th><th>Montant</th><th>Statut</th><th>Action</th></tr>
                </thead>
                <tbody>
                  @for (p of payments(); track p.id) {
                    <tr>
                      <td>#{{ p.id }}</td>
                      <td>#{{ p.bookingId }}</td>
                      <td>{{ p.amount | number:'1.2-2' }} {{ p.currency }}</td>
                      <td><span class="badge" [class.badge-success]="p.status === 'SUCCEEDED'" [class.badge-warn]="p.status === 'PENDING'" [class.badge-danger]="p.status === 'FAILED' || p.status === 'REFUNDED'">{{ p.status }}</span></td>
                      <td>
                        @if (p.status === 'SUCCEEDED') {
                          <button type="button" class="btn btn-danger" (click)="refund(p.id)">Rembourser</button>
                        } @else {
                          <span class="muted">—</span>
                        }
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          </section>
        }

        <section class="card" aria-labelledby="list-title">
          <h2 id="list-title">Gestion du cycle de vie des événements</h2>
          @if (loading()) {
            <p class="muted" role="status">Chargement...</p>
          } @else {
            <div class="table-wrap">
              <table>
                <thead>
                  <tr><th>ID</th><th>Titre</th><th>Lieu</th><th>Statut</th><th>Actions</th></tr>
                </thead>
                <tbody>
                  @for (ev of events(); track ev.id) {
                    <tr>
                      <td>#{{ ev.id }}</td>
                      <td>{{ ev.title }}</td>
                      <td>{{ ev.venue }}</td>
                      <td><span class="badge">{{ ev.status }}</span></td>
                      <td class="actions">
                        @if (ev.status === 'DRAFT') {
                          <button type="button" class="btn" (click)="publish(ev.id)">Publier</button>
                        }
                        @if (ev.status === 'PUBLISHED') {
                          <button type="button" class="btn btn-secondary" (click)="close(ev.id)">Fermer</button>
                        }
                        @if (ev.status === 'CLOSED') {
                          <button type="button" class="btn btn-danger" (click)="archive(ev.id)">Archiver</button>
                        }
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </section>
      }
    </section>
  `,
  styles: [`
    .kpi-section, .create-box { margin-bottom: 1.35rem; }
    .kpi-grid { display: grid; gap: 0.9rem; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); }
    .kpi { background: var(--surface-soft); padding: 1rem 1.1rem; border-radius: 12px; border: 1px solid var(--border); border-left: 4px solid var(--primary); display: flex; flex-direction: column; gap: 0.25rem; }
    .kpi span { font-size: 0.82rem; font-weight: 600; color: var(--muted); }
    .kpi strong { font-size: 1.45rem; color: var(--text); }
    .create-grid { display: grid; gap: 0.85rem; grid-template-columns: repeat(auto-fit, minmax(210px, 1fr)); }
    .full { grid-column: 1 / -1; }
    .table-wrap { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; }
    th { font-size: 0.82rem; text-transform: uppercase; letter-spacing: 0.04em; color: var(--muted); background: var(--surface-soft); }
    th, td { text-align: left; padding: 0.75rem 0.65rem; border-bottom: 1px solid var(--border); }
    .actions { display: flex; gap: 0.45rem; flex-wrap: wrap; }
  `],
})
export class AdminConsoleComponent implements OnInit {
  readonly auth = inject(AuthService);
  private readonly api = inject(TicketFlowApiService);

  readonly events = signal<EventSummary[]>([]);
  readonly payments = signal<PaymentAttempt[]>([]);
  readonly summary = signal<SalesSummaryReport | null>(null);
  readonly loading = signal(false);
  readonly message = signal<string | null>(null);
  readonly error = signal<string | null>(null);

  form: EventCreatePayload = {
    title: '',
    summary: '',
    description: '',
    category: 'MUSIC',
    venue: 'Casablanca',
    organizerName: 'TicketFlow Live',
    startsAt: new Date(Date.now() + 30 * 86400_000).toISOString(),
    price: 150,
    capacity: 100,
  };

  ngOnInit(): void {
    if (!this.auth.isAuthenticated()) return;
    if (this.auth.hasRole('ORGANIZER') || this.auth.hasRole('ADMIN')) {
      this.loadEvents();
    }
    if (this.auth.hasRole('ADMIN')) {
      this.api.getSalesSummary().subscribe({
        next: (rep) => this.summary.set(rep),
        error: () => {},
      });
      this.loadPayments();
    }
  }

  loadPayments(): void {
    this.api.listAllPayments().subscribe({
      next: (res) => this.payments.set(res.content),
      error: () => {},
    });
  }

  refund(paymentId: number): void {
    this.api.refundPayment(paymentId).subscribe({
      next: () => {
        this.message.set(`Paiement #${paymentId} remboursé (FR-012).`);
        this.loadPayments();
      },
      error: () => this.error.set(`Impossible de rembourser le paiement #${paymentId}.`),
    });
  }

  loadEvents(): void {
    this.loading.set(true);
    this.api.listAdminEvents().subscribe({
      next: (res) => {
        this.events.set(res.content);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Impossible de charger les événements.');
        this.loading.set(false);
      },
    });
  }

  createEvent(): void {
    this.message.set(null);
    this.error.set(null);
    this.api.createEvent(this.form).subscribe({
      next: (ev) => {
        this.message.set(`Événement brouillon #${ev.id} créé.`);
        this.form.title = '';
        this.form.summary = '';
        this.loadEvents();
      },
      error: () => this.error.set('Échec de la création (vérifiez les champs et vos permissions).'),
    });
  }

  publish(id: number): void {
    this.api.publishEvent(id).subscribe({
      next: () => {
        this.message.set(`Événement #${id} publié.`);
        this.loadEvents();
      },
      error: () => this.error.set(`Impossible de publier l'événement #${id}.`),
    });
  }

  close(id: number): void {
    this.api.closeEvent(id).subscribe({
      next: () => {
        this.message.set(`Événement #${id} fermé.`);
        this.loadEvents();
      },
      error: () => this.error.set(`Impossible de fermer l'événement #${id}.`),
    });
  }

  archive(id: number): void {
    this.api.archiveEvent(id).subscribe({
      next: () => {
        this.message.set(`Événement #${id} archivé.`);
        this.loadEvents();
      },
      error: () => this.error.set(`Impossible d'archiver l'événement #${id}.`),
    });
  }
}
