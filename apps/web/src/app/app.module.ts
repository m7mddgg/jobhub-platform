import { NgModule, provideZoneChangeDetection } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';

import { AppRoutingModule } from './app-routing.module';
import { AppComponent } from './app.component';
import { LoginComponent } from './login/login.component';
import { RegisterComponent } from './register/register.component';
import { provideHttpClient, withInterceptorsFromDi, HTTP_INTERCEPTORS } from '@angular/common/http';
import { AuthInterceptor } from './interceptors/auth.interceptor';
import { FormsModule } from '@angular/forms';
import { AssistantComponent } from './assistant/assistant.component';
import { TitleStrategy } from '@angular/router';
import { LanguageButtonComponent } from './language/language-button.component';
import { PageTitle, TranslatePipe } from './language/language';
import { PasswordEyeComponent } from './password-eye/password-eye.component';
import { RequiredComponent } from './required/required.component';
import { SocialLoginComponent } from './social/social-login.component';

@NgModule({
  declarations: [
    AppComponent,
    LoginComponent,
    RegisterComponent
  ],
  imports: [
    BrowserModule,
    AppRoutingModule,
    FormsModule,
    AssistantComponent,
    SocialLoginComponent,
    LanguageButtonComponent,
    PasswordEyeComponent,
    RequiredComponent,
    TranslatePipe
  ],
  providers: [
    { provide: TitleStrategy, useClass: PageTitle },
    provideZoneChangeDetection(),
    provideHttpClient(withInterceptorsFromDi()),
    {
      provide: HTTP_INTERCEPTORS,
      useClass: AuthInterceptor,
      multi: true
    }
  ],
  bootstrap: [AppComponent]
})
export class AppModule { }

