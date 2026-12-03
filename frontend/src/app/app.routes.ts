import { Routes } from '@angular/router';
import { signedIn, signedOut } from './core/auth';
import { Shell } from './shared/shell';

export const routes: Routes = [
  {
    path: 'sign-in',
    canActivate: [signedOut],
    title: 'Sign in · Abacus',
    loadComponent: () => import('./pages/sign-in/sign-in').then((m) => m.SignIn),
  },
  {
    path: 'sign-up',
    canActivate: [signedOut],
    title: 'Create your wallet · Abacus',
    loadComponent: () => import('./pages/sign-up/sign-up').then((m) => m.SignUp),
  },
  {
    path: '',
    canActivate: [signedIn],
    component: Shell,
    children: [
      {
        path: '',
        title: 'Abacus',
        loadComponent: () => import('./pages/home/home').then((m) => m.Home),
      },
      {
        path: 'send',
        title: 'Send money · Abacus',
        loadComponent: () => import('./pages/send/send').then((m) => m.Send),
      },
      {
        path: 'history',
        title: 'History · Abacus',
        loadComponent: () => import('./pages/history/history').then((m) => m.History),
      },
      {
        path: 'settings',
        title: 'Settings · Abacus',
        loadComponent: () => import('./pages/settings/settings').then((m) => m.Settings),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
