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
      <div class="card ai-header">
        <div>
          <span class="badge">MCP Tool Server · Garde-fou FR-018</span>
          <h1 id="assistant-title">Assistant IA TicketFlow</h1>
          <p class="muted">Interrogez le catalogue public ou vos réservations en langage naturel. Aucune action financière n'est exécutée sans validation Web explicite.</p>
        </div>
        <button type="button" class="btn btn-secondary" (click)="reset()">↺ Réinitialiser</button>
      </div>

      <div class="suggestions" aria-label="Suggestions de questions">
        <button type="button" class="chip" (click)="ask('Quels événements sont disponibles ?')">🎟 Événements disponibles</button>
        <button type="button" class="chip" (click)="ask('Détails de l’événement #1')">🔎 Détails événement #1</button>
        <button type="button" class="chip" (click)="ask('Montre mes réservations')">📋 Mes réservations</button>
        <button type="button" class="chip warn" (click)="ask('Je veux réserver 2 billets et payer')">🛡 Tester blocage FR-018</button>
      </div>

      @if (error()) {
        <div class="alert-error" role="alert">{{ error() }}</div>
      }

      <div class="card chat-log" aria-live="polite">
        @if (turns().length === 0) {
          <div class="welcome">
            <strong>Bonjour ! Comment puis-je vous aider ?</strong>
            <p class="muted">Cliquez sur une suggestion ci-dessus ou posez directement votre question.</p>
          </div>
        }
        @for (t of turns(); track $index) {
          <div class="turn" [class.user]="t.role === 'user'">
            <div class="bubble">
              <div class="bubble-meta">{{ t.role === 'user' ? 'Vous' : '🤖 Assistant TicketFlow' }}</div>
              <p class="text">{{ t.text }}</p>
              <div class="tags">
                @if (t.toolUsed) {
                  <span class="badge">MCP: {{ t.toolUsed }}</span>
                }
                @if (t.blocked) {
                  <span class="badge badge-warn">🛡 Bloqué par politique FR-018</span>
                }
              </div>
            </div>
          </div>
        }
      </div>

      <form class="chat-form" (ngSubmit)="send()">
        <input type="text" [(ngModel)]="input" name="message" placeholder="Posez une question à l'assistant TicketFlow..." required [disabled]="sending()" />
        <button type="submit" class="btn" [disabled]="sending()">{{ sending() ? 'Envoi...' : 'Envoyer →' }}</button>
      </form>
    </section>
  `,
  styles: [`
    .assistant-wrap { max-width: 820px; margin: 0 auto; }
    .ai-header { display: flex; justify-content: space-between; align-items: start; gap: 1rem; flex-wrap: wrap; margin-bottom: 1rem; }
    .ai-header h1 { margin: 0.45rem 0 0.25rem; font-size: 1.5rem; }
    .ai-header p { margin: 0; font-size: 0.92rem; max-width: 580px; }
    .suggestions { display: flex; gap: 0.5rem; flex-wrap: wrap; margin-bottom: 1rem; }
    .chip { border: 1px solid var(--border); background: #fff; border-radius: 999px; padding: 0.4rem 0.85rem; font: inherit; font-size: 0.84rem; font-weight: 600; cursor: pointer; box-shadow: var(--shadow-sm); }
    .chip:hover { border-color: var(--primary); color: var(--primary); background: #eef2ff; }
    .chip.warn:hover { border-color: var(--warn); color: #92400e; background: #fef3c7; }
    .chat-log { min-height: 290px; max-height: 460px; overflow-y: auto; display: flex; flex-direction: column; gap: 0.85rem; margin-bottom: 1rem; background: var(--surface-soft); }
    .welcome { text-align: center; padding: 3rem 1rem; }
    .turn { display: flex; }
    .turn.user { justify-content: flex-end; }
    .bubble { max-width: 82%; padding: 0.85rem 1.05rem; border-radius: 14px; background: #fff; border: 1px solid var(--border); box-shadow: var(--shadow-sm); }
    .turn.user .bubble { background: linear-gradient(135deg, var(--primary), var(--accent)); color: #fff; border: none; }
    .bubble-meta { font-size: 0.76rem; font-weight: 700; opacity: 0.8; margin-bottom: 0.25rem; }
    .text { margin: 0; white-space: pre-wrap; font-size: 0.94rem; }
    .tags { display: flex; gap: 0.4rem; margin-top: 0.5rem; flex-wrap: wrap; }
    .chat-form { display: flex; gap: 0.6rem; }
    .chat-form input { flex: 1; padding: 0.72rem 0.95rem; border: 1px solid var(--border); border-radius: 10px; font: inherit; background: #fff; box-shadow: var(--shadow-sm); }
    .chat-form input:focus { border-color: var(--primary); outline: none; box-shadow: 0 0 0 3px rgba(79,70,229,0.14); }
  `],
})
export class AssistantComponent {
  private readonly api = inject(TicketFlowApiService);
  private readonly sessionId = `web-${Date.now()}`;

  input = '';
  readonly turns = signal<ChatTurn[]>([]);
  readonly sending = signal(false);
  readonly error = signal<string | null>(null);

  ask(preset: string): void {
    this.input = preset;
    this.send();
  }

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
