import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { SessionStore } from '../core/session';

/** The frame around every signed-in page: navigation and sign out. */
@Component({
  selector: 'app-shell',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header class="bar">
      <a class="brand" routerLink="/">Abacus</a>
      <nav aria-label="Main">
        <a routerLink="/" routerLinkActive="active" [routerLinkActiveOptions]="{ exact: true }"
          >Home</a
        >
        <a routerLink="/send" routerLinkActive="active">Send</a>
        <a routerLink="/history" routerLinkActive="active">History</a>
        <a routerLink="/settings" routerLinkActive="active">Settings</a>
      </nav>
      <button type="button" class="link" (click)="signOut()">Sign out</button>
    </header>
    <main class="page">
      @if (session.demo()) {
        <p class="notice demo" role="note">
          You are trying a demo wallet: the money is not real, and the wallet lasts until you sign
          out or close this tab.
        </p>
      }
      <router-outlet />
    </main>
  `,
})
export class Shell {
  readonly session = inject(SessionStore);
  private readonly router = inject(Router);

  signOut(): void {
    this.session.end();
    void this.router.navigate(['/sign-in']);
  }
}
