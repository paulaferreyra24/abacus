import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { SessionResponse } from '../../core/api';
import { SessionStore } from '../../core/session';
import { SignIn } from './sign-in';

const DEMO: SessionResponse = {
  accessToken: 'demo-token',
  tokenType: 'Bearer',
  expiresAt: new Date(Date.now() + 60 * 60 * 1000).toISOString(),
  user: { id: 'u9', name: 'Demo visitor', email: 'visitor-1a2b@demo.abacus.invalid' },
  wallet: { id: 'w9', alias: 'mint.flint.garnet', balance: '5985.60', currency: 'ARS' },
};

/** US-12: the demo from the sign-in page. */
describe('SignIn demo', () => {
  let http: HttpTestingController;
  let fixture: ComponentFixture<SignIn>;

  beforeEach(async () => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(SignIn);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  function demoButton(): HTMLButtonElement {
    const buttons = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')];
    return buttons.find((b) => b.textContent?.includes('Try the demo')) as HTMLButtonElement;
  }

  it('opens a demo wallet and goes home', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    demoButton().click();
    http.expectOne({ method: 'POST', url: '/api/demo' }).flush(DEMO);
    await fixture.whenStable();

    const session = TestBed.inject(SessionStore);
    expect(session.walletId()).toBe('w9');
    expect(session.demo()).toBe(true);
    expect(navigate).toHaveBeenCalledWith(['/']);
  });

  it('says so when the server has no demo', async () => {
    demoButton().click();
    http
      .expectOne('/api/demo')
      .flush({ code: 'not-found', detail: 'No static resource' }, { status: 404, statusText: '' });
    await fixture.whenStable();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'The demo is not available on this server.',
    );
    expect(TestBed.inject(SessionStore).signedIn()).toBe(false);
  });
});
