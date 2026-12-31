import { Component, computed, input } from '@angular/core';
import { siteOf } from '../../../seo/site.js';
import { Listing } from '../service/job.model';

// The logo of the website that the Apply button opens. See api/logo.js.
@Component({
  selector: 'app-site-logo',
  host: {class: 'site-logo'},
  template: `<img #image [src]="address()" (load)="fit(image)" width="40" height="40" loading="lazy" alt="">`,
  styles: `
    :host {
      display: block;
      flex: none;
      width: 42px;
      height: 42px;
      overflow: hidden;
      background: #ffffff;
      border: 1px solid #dbe2ea;
      border-radius: 11px;
    }
    img { display: block; object-fit: contain; }
    .clear { padding: 4px; }
    .white { background: #0f172a; }
  `
})
export class SiteLogoComponent {
  readonly job = input.required<Listing>();
  readonly address = computed(() => {
    const job = this.job();
    const site = job.source === 'JobHub' ? '' : siteOf(job);
    return site ? '/site-logo/' + site : '/assets/jobhub.svg';
  });

  // A full picture fills its frame. A drawing without a background gets some space, and a white one a dark background.
  fit(image: HTMLImageElement): void {
    const canvas = document.createElement('canvas').getContext('2d');
    if (!canvas) return;
    canvas.drawImage(image, 0, 0, 16, 16);
    const pixels = canvas.getImageData(0, 0, 16, 16).data;
    let drawn = 0;
    let white = 0;
    for (let i = 0; i < pixels.length; i += 4) {
      if (pixels[i + 3] < 128) continue;
      drawn++;
      if (Math.min(pixels[i], pixels[i + 1], pixels[i + 2]) > 225) white++;
    }
    const clear = drawn < pixels.length / 4 * 0.75;
    image.classList.toggle('clear', clear);
    image.classList.toggle('white', clear && white > drawn * 0.9);
  }
}
