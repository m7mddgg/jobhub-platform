import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { TranslatePipe } from '../language/language';
import { RequiredComponent, showMissing } from '../required/required.component';
import { PHONE, UserProfile, UserService } from '../service/user.service';

@Component({
  imports: [FormsModule, RequiredComponent, TranslatePipe],
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'app-profile',
  templateUrl: './profile.component.html',
  styleUrls: ['./profile.component.css']
})
export class ProfileComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  // Set after the first sign-in with Google or LinkedIn.
  readonly welcome = {google: 'Google', linkedin: 'LinkedIn'}[
    inject(ActivatedRoute).snapshot.queryParamMap.get('welcome') ?? ''];
  readonly phonePattern = PHONE;
  readonly showMissing = showMissing;
  profile: UserProfile | null = null;
  profileError = '';
  profileSaved = false;
  cvAction: 'upload' | 'download' | null = null;
  cvUploaded = false;
  errorMessage = '';
  loading = false;
  saving = false;
  cvBusy = false;
  selectedFile: File | null = null;

  constructor(private users: UserService) {}

  ngOnInit(): void {
    this.loadProfile();
  }

  loadProfile(): void {
    this.loading = true;
    this.profileError = '';
    this.users.getProfile().pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading = false)
    ).subscribe({
      next: profile => this.profile = profile,
      error: () => this.profileError = 'Unable to load your profile.'
    });
  }

  updateProfile(): void {
    if (this.saving || !this.profile) return;
    this.profileSaved = false;
    if (!this.profile.firstName.trim() || !this.profile.lastName.trim()) {
      this.profileError = 'Please enter your first and last names.';
      return;
    }
    this.profileError = '';
    this.saving = true;
    this.users.updateProfile(this.profile).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.saving = false)
    ).subscribe({
      next: profile => {
        this.profile = profile;
        this.profileSaved = true;
      },
      error: () => this.profileError = 'Unable to save your profile. Check your details and try again.'
    });
  }

  onFileSelected(input: HTMLInputElement): void {
    this.selectedFile = input.files?.item(0) ?? null;
    this.cvUploaded = false;
    this.errorMessage = '';
  }

  uploadCv(input: HTMLInputElement): void {
    if (this.cvBusy) return;
    this.cvAction = 'upload';
    this.cvUploaded = false;
    const file = this.selectedFile;
    if (!file || file.type !== 'application/pdf' || !file.size || file.size > 2 * 1024 * 1024) {
      this.errorMessage = 'Please choose a PDF file up to 2 MB.';
      return;
    }

    this.errorMessage = '';
    this.cvBusy = true;
    this.users.uploadCv(file).pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.cvBusy = false)
    ).subscribe({
      next: () => {
        this.cvUploaded = true;
        this.selectedFile = null;
        input.value = '';
      },
      error: () => this.errorMessage = 'Unable to upload your CV. Check the PDF and try again.'
    });
  }

  downloadCv(): void {
    if (this.cvBusy) return;
    this.errorMessage = '';
    this.cvAction = 'download';
    this.cvUploaded = false;
    this.cvBusy = true;
    this.users.downloadCv().pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.cvBusy = false)
    ).subscribe({
      next: pdf => {
        const url = URL.createObjectURL(pdf);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'my-cv.pdf';
        link.click();
        setTimeout(() => URL.revokeObjectURL(url), 1000);
      },
      error: error => {
        this.errorMessage = error.status === 404
          ? 'You have not uploaded a CV to this account yet.'
          : 'Unable to download your CV. Please try again.';
      }
    });
  }
}
