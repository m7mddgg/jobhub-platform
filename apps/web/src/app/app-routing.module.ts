import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { LoginComponent } from './login/login.component';
import { RegisterComponent } from './register/register.component';
import { AuthGuard, openPage, publicPage } from './guards/auth.guard';

const jobsPage = () => import('./jobs/jobs.component').then(module => module.JobsComponent);

const passwordPage = () => import('./password/password.component').then(module => module.PasswordComponent);

const routes: Routes = [

  { path: '', redirectTo: 'login', pathMatch: 'full' },

  { path: 'login', title: 'Sign In', component: LoginComponent, canActivate: [publicPage] },

  { path: 'register', title: 'Create Account', component: RegisterComponent, canActivate: [publicPage] },

  {
    path: 'confirm-email',
    title: 'Confirm Email',
    loadComponent: () => import('./confirm/confirm.component').then(module => module.ConfirmComponent),
    canActivate: [openPage]
  },

  {
    path: 'forgot-password',
    title: 'Forgot Password',
    loadComponent: passwordPage, canActivate: [openPage]
  },

  {
    path: 'reset-password',
    title: 'New Password',
    loadComponent: passwordPage, canActivate: [openPage],
    data: { choosing: true }
  },

  {
    path: 'jobs',
    title: 'Freelance Projects',
    loadComponent: jobsPage, canActivate: [publicPage]
  },

  {
    path: 'saved-jobs',
    title: 'Saved Projects',
    loadComponent: jobsPage,
    canActivate: [AuthGuard],
    data: { savedOnly: true }
  },

  {
    path: 'profile',
    title: 'My Profile',
    loadComponent: () => import('./profile/profile.component').then(m => m.ProfileComponent),
    canActivate: [AuthGuard]
  },

  {
    path: 'applications',
    title: 'My Applications',
    loadComponent: () => import('./applications/applications.component').then(m => m.ApplicationsComponent),
    canActivate: [AuthGuard]
  },

  {
    path: 'admin',
    title: 'Admin Dashboard',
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


