import { Routes } from '@angular/router';

import { authGuard } from './auth/auth.guard';
import { Login } from './login/login';
import { History } from './reviews/history';
import { Queue } from './reviews/queue';
import { ReviewDetail } from './reviews/review-detail';

export const routes: Routes = [
  { path: 'login', component: Login, title: 'Sign in · Presettle' },
  {
    path: '',
    canActivateChild: [authGuard],
    children: [
      { path: 'queue', component: Queue, title: 'Review queue · Presettle' },
      { path: 'history', component: History, title: 'History · Presettle' },
      { path: 'reviews/:id', component: ReviewDetail, title: 'Review · Presettle' },
      { path: '', pathMatch: 'full', redirectTo: 'queue' },
    ],
  },
  { path: '**', redirectTo: 'queue' },
];
