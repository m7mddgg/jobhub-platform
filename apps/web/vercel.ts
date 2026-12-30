import type { VercelConfig } from '@vercel/config/v1';

declare const process: { env: Record<string, string | undefined> };

function apiOrigin(value?: string): string {
  if (!value) throw new Error('Set JOBHUB_API_ORIGIN to the Spring HTTPS origin before deploying.');
  const url = new URL(value);
  if (url.protocol !== 'https:' || url.username || url.password || url.pathname !== '/' ||
      url.search || url.hash || !url.hostname.includes('.') || url.hostname.endsWith('.invalid') ||
      url.hostname.endsWith('.local') || /^\d+\.\d+\.\d+\.\d+$/.test(url.hostname)) {
    throw new Error('Use a public HTTPS API origin with no path, query, fragment or credentials.');
  }
  return url.origin;
}

const origin = apiOrigin(process.env['JOBHUB_API_ORIGIN']);
const pages = ['login', 'register', 'jobs', 'saved-jobs', 'applications', 'profile', 'admin'];

export const config: VercelConfig = {
  framework: 'angular',
  installCommand: 'npm ci --no-audit --no-fund',
  buildCommand: 'npm run build',
  outputDirectory: 'dist/jobhub-frontend/browser',
  rewrites: [
    { source: '/api/:path*', destination: origin + '/api/:path*' },
    ...pages.map(page => ({ source: '/' + page, destination: '/index.html' }))
  ],
  headers: [
    {
      source: '/api/:path*',
      headers: [{ key: 'Cache-Control', value: 'private, no-store' }]
    },
    {
      source: '/(.*)',
      headers: [
        { key: 'X-Content-Type-Options', value: 'nosniff' },
        { key: 'Referrer-Policy', value: 'strict-origin-when-cross-origin' },
        { key: 'Content-Security-Policy', value: "frame-ancestors 'none'; object-src 'none'; base-uri 'self'" }
      ]
    }
  ]
};
