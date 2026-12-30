// Offline routing checks. No API, Vercel project or real environment is needed.
import { strict as assert } from 'node:assert';
import { readFileSync } from 'node:fs';

const routes = readFileSync(new URL('./src/app/app-routing.module.ts', import.meta.url), 'utf8');
const paths = [...routes.matchAll(/path:\s*'([a-z-]+)'/g)].map(match => '/' + match[1]);
const origin = 'https://api.example.org';
for (const [index, value] of ['', 'http://localhost:8080', 'https://api.example.invalid', origin + '/api'].entries()) {
  process.env.JOBHUB_API_ORIGIN = value;
  await assert.rejects(import('./vercel.ts?invalid=' + index), /HTTPS/);
}
process.env.JOBHUB_API_ORIGIN = origin;
const {config} = await import('./vercel.ts?valid');
const [api, ...pages] = config.rewrites;
assert.deepEqual(api, {source: '/api/:path*', destination: origin + '/api/:path*'});
assert.deepEqual(pages.map(p => p.source).sort(), paths.sort());
assert(pages.every(p => p.destination === '/index.html'));
assert.equal(config.outputDirectory, 'dist/jobhub-frontend/browser');
console.log('Verified HTTPS proxy, config guard and ' + pages.length + ' Angular paths.');
