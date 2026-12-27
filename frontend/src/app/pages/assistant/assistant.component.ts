import { CommonModule } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { TicketFlowApiService } from '../../services/api.service';

interface ChatTurn {
  role: 'user' | 'assistant';
  text: string;
  toolUsed?: string | null;
  blocked?: boolean;
}

@Component({
  selector: 'tf-assistant',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section aria-labelledby="assistant-title" class="assistant-wrap">
      <div class="head-row">
        <div>
          <h1 id="assistant-title">Assistant IA TicketFlow</h1>
          <p class="muted">Posez vos questions sur les événements publics ou vos réservations (mode lecture seule FR-018).</p>
        </div>
        <button type="button" class="btn btn-secondary" (click)="reset()">Réinitialiser le contexte</button>
      </div>

      @if (error()) {
        <div class="alert-error" role="alert">{{ error() }}</div>
      }

      <div class="card chat-log" aria-live="polite">
        @if (turns().length === 0) {
          <p class="muted">Essayez : « Quels événements sont disponibles ? », « Détails de l'événement #1 » ou « Mes réservations ».</p>
        }
        @for (t of turns(); track $index) {
          <div class="turn" [class.user]="t.role === 'user'">
            <div class="bubble">
              <strong>{{ t.role === 'user' ? 'Vous' : 'Assistant' }}</strong>
              <p class="text">{{ t.text }}</p>
              @if (t.toolUsed) {
                <span class="badge">MCP: {{ t.toolUsed }}</span>
              }
              @if (t.blocked) {
                <span class="badge badge-warn">Action bloquée (FR-018)</span>
              }
            </div>
          </div>
        }
      </div>

      <form class="chat-form" (ngSubmit)="send()">
        <input type="text" [(ngModel)]="input" name="message" placeholder="Écrivez votre question..." required [disabled]="sending()" />
        <button type="submit" class="btn" [disabled]="sending()">{{ sending() ? 'Envoi...' : 'Envoyer' }}</button>
      </form>
    </section>
  `,
  styles: [`
    .assistant-wrap { max-width: 760px; margin: 0 auto; }
    .head-row { display: flex; justify-content: space-between; align-items: start; gap: 1rem; flex-wrap: wrap; }
    .chat-log { min-height: 260px; max-height: 440px; overflow-y: auto; display: flex; flex-direction: column; gap: 0.75rem; margin: 1rem 0; }
    .turn { display: flex; }
    .turn.user { justify-content: flex-end; }
    .bubble { max-width: 82%; padding: 0.75rem 1rem; border-radius: 10px; background: var(--bg); }
    .turn.user .bubble { background: #e0ebff; }
    .text { margin: 0.3rem 0; white-space: pre-wrap; }
    .chat-form { display: flex; gap: 0.5rem; }
    .chat-form input { flex: 1; padding: 0.6rem 0.75rem; border: 1px solid var(--border); border-radius: 8px; font: inherit; }
  `],
})
export class AssistantComponent {
  private readonly api = inject(TicketFlowApiService);
  private readonly sessionId = `web-${Date.now()}`;

  input = '';
  readonly turns = signal<ChatTurn[]>([]);
  readonly sending = signal(false);
  readonly error = signal<string | null>(null);

  send(): void {
    const msg = this.input.trim();
    if (!msg) return;
    this.input = '';
    this.error.set(null);
    this.turns.update((list) => [...list, { role: 'user', text: msg }]);
    this.sending.set(true);

    this.api.chatAssistant(this.sessionId, msg).subscribe({
      next: (res) => {
        this.turns.update((list) => [
          ...list,
          { role: 'assistant', text: res.reply, toolUsed: res.toolUsed, blocked: res.blockedAction },
        ]);
        this.sending.set(false);
      },
      error: () => {
        this.error.set("L'assistant est momentanément indisponible.");
        this.sending.set(false);
      },
    });
  }

  reset(): void {
    this.api.resetAssistantContext(this.sessionId).subscribe({
      next: () => this.turns.set([]),
      error: () => this.turns.set([]),
    });
  }
}
