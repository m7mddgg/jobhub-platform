// Offline routing checks. No API, Vercel project or real environment is needed.
import { strict as assert } from 'node:assert';
import { readFileSync } from 'node:fs';

const read = file => readFileSync(new URL(file, import.meta.url), 'utf8');
const paths = [...read('./src/app/app-routing.module.ts').matchAll(/path:\s*'([a-z-]+)'/g)].map(match => match[1]);
const config = JSON.parse(read('./vercel.json'));
const api = config.routes.findIndex(route => route.src === '/api/(.*)');
const files = config.routes.findIndex(route => route.handle === 'filesystem');
const pages = config.routes.at(-2);
const missing = config.routes.at(-1);

assert.equal(config.routes[api].dest, '${JOBHUB_API_ORIGIN}/api/$1');
assert.deepEqual(config.routes[api].env, ['JOBHUB_API_ORIGIN']);
assert(api >= 0 && api < files, 'API requests must never reach the Angular page');
assert.equal(pages.dest, '/index.html');
assert.deepEqual(missing, { src: '/(.*)', status: 404, dest: '/index.html' });
assert.deepEqual(pages.src.slice(2, -1).split('|').sort(), paths.sort());
assert.equal(config.outputDirectory, 'dist/jobhub-frontend/browser');
console.log('Verified API proxy and ' + paths.length + ' Angular paths.');
