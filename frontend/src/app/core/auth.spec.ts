import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { authInterceptor } from './auth';
import { SessionStore } from './session';
import { signInForTest } from './testing';

describe('authInterceptor', () => {
  let http: HttpTestingController;

  function setUp(): HttpClient {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    return TestBed.inject(HttpClient);
  }

  beforeEach(() => sessionStorage.clear());
  afterEach(() => http.verify());

  it('sends the token to the API and to nothing else', () => {
    signInForTest();
    const client = setUp();

    client.get('/api/me').subscribe();
    client.get('https://elsewhere.example/api/me').subscribe();

    expect(http.expectOne('/api/me').request.headers.get('Authorization')).toBe(
      'Bearer test-token',
    );
    expect(
      http.expectOne('https://elsewhere.example/api/me').request.headers.has('Authorization'),
    ).toBe(false);
  });

  it('signs out and asks to sign in again when the API rejects the token', () => {
    signInForTest();
    sessionStorage.setItem('abacus.transfer-draft', '{}');
    const client = setUp();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    client.get('/api/me').subscribe({ error: () => undefined });
    http
      .expectOne('/api/me')
      .flush({ code: 'unauthenticated' }, { status: 401, statusText: 'Unauthorized' });

    expect(TestBed.inject(SessionStore).signedIn()).toBe(false);
    expect(sessionStorage.length).toBe(0);
    expect(navigate).toHaveBeenCalledWith(['/sign-in'], { queryParams: { expired: 1 } });
  });

  it('treats an expired token as signed out and does not send it', () => {
    signInForTest({ expiresAt: new Date(Date.now() - 1000).toISOString() });
    const client = setUp();

    client.get('/api/me').subscribe({ error: () => undefined });

    expect(http.expectOne('/api/me').request.headers.has('Authorization')).toBe(false);
    expect(TestBed.inject(SessionStore).signedIn()).toBe(false);
  });

  it('leaves a wrong password on the sign-in form alone', () => {
    const client = setUp();
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate');

    client.post('/api/auth/sign-in', {}).subscribe({ error: () => undefined });
    http
      .expectOne('/api/auth/sign-in')
      .flush({ code: 'invalid-credentials' }, { status: 401, statusText: 'Unauthorized' });

    expect(navigate).not.toHaveBeenCalled();
  });
});
