import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { ApplicationService, HistoryItem } from '../service/application.service';

@Component({
  imports: [CommonModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'app-applications',
  templateUrl: './applications.component.html',
  styleUrls: ['./applications.component.css']
})
export class ApplicationsComponent implements OnInit {
  private readonly service = inject(ApplicationService);
  private readonly destroyRef = inject(DestroyRef);
  applications: HistoryItem[] = [];
  loading = false;
  failed = false;

  ngOnInit(): void {
    this.getApplications();
  }

  getApplications(): void {
    this.loading = true;
    this.failed = false;
    this.service.getMyApplications().pipe(
      takeUntilDestroyed(this.destroyRef),
      finalize(() => this.loading = false)
    ).subscribe({
      next: rows => this.applications = rows,
      error: () => this.failed = true
    });
  }

  getApplicationsCount(status: HistoryItem['status']): number {
    return this.applications.filter(application => application.status === status).length;
  }
}
