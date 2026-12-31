import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { LoginComponent } from './login/login.component';
import { RegisterComponent } from './register/register.component';
import { ProfileComponent } from './profile/profile.component';
import { ApplicationsComponent } from './applications/applications.component';
import { AuthGuard, openPage, publicPage } from './guards/auth.guard';

const jobsPage = () => import('./jobs/jobs.component').then(module => module.JobsComponent);

const passwordPage = () => import('./password/password.component').then(module => module.PasswordComponent);

const routes: Routes = [

  { path: '', redirectTo: 'login', pathMatch: 'full' },

  { path: 'login', title: 'Sign In | JobHub', component: LoginComponent, canActivate: [publicPage] },

  { path: 'register', title: 'Create Account | JobHub', component: RegisterComponent, canActivate: [publicPage] },

  {
    path: 'confirm-email',
    title: 'Confirm Email | JobHub',
    loadComponent: () => import('./confirm/confirm.component').then(module => module.ConfirmComponent),
    canActivate: [openPage]
  },

  {
    path: 'forgot-password',
    title: 'Forgot Password | JobHub',
    loadComponent: passwordPage, canActivate: [openPage]
  },

  {
    path: 'reset-password',
    title: 'New Password | JobHub',
    loadComponent: passwordPage, canActivate: [openPage],
    data: { choosing: true }
  },

  {
    path: 'jobs',
    title: 'Freelance Projects | JobHub',
    loadComponent: jobsPage, canActivate: [publicPage]
  },

  {
    path: 'saved-jobs',
    title: 'Saved Projects | JobHub',
    loadComponent: jobsPage,
    canActivate: [AuthGuard],
    data: { savedOnly: true }
  },

  {
    path: 'profile',
    title: 'My Profile | JobHub',
    component: ProfileComponent,
    canActivate: [AuthGuard]
  },

  {
    path: 'applications',
    title: 'My Applications | JobHub',
    component: ApplicationsComponent,
    canActivate: [AuthGuard]
  },

  {
    path: 'admin',
    title: 'Admin Dashboard | JobHub',
    loadComponent: () => import('./admin/admin.component').then(m => m.AdminComponent),
    canActivate: [AuthGuard],
    data: { role: 'ADMIN' }
  },

  { path: '**', redirectTo: 'login' }

];

@NgModule({
  imports: [RouterModule.forRoot(routes, { scrollPositionRestoration: 'enabled' })],
  exports: [RouterModule]
})
export class AppRoutingModule { }


