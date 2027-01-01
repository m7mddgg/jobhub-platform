// Offline routing checks. No API, Vercel project or real environment is needed.
import { strict as assert } from 'node:assert';
import { readFileSync } from 'node:fs';

const read = file => readFileSync(new URL(file, import.meta.url), 'utf8');
const paths = [...read('./src/app/app-routing.module.ts').matchAll(/path:\s*'([a-z-]+)'/g)].map(match => match[1]);
const config = JSON.parse(read('./vercel.json'));
const api = config.routes.findIndex(route => route.src === '/api/(.*)' && route.dest);
const files = config.routes.findIndex(route => route.handle === 'filesystem');
const pages = config.routes.at(-2);
const missing = config.routes.at(-1);

assert.equal(config.routes[api].dest, '${JOBHUB_API_ORIGIN}/api/$1');
assert.deepEqual(config.routes[api].env, ['JOBHUB_API_ORIGIN']);
const [key] = config.routes[api].transforms;
assert.deepEqual([key.type, key.op, key.target.key, key.args, key.env[0]],
  ['request.headers', 'set', 'x-jobhub-proxy-key', '$JOBHUB_PROXY_KEY', 'JOBHUB_PROXY_KEY'], 'The API refuses requests without the key');
assert(api >= 0 && api < files, 'API requests must never reach the Angular page');
assert.equal(pages.dest, '/index.html');
assert.deepEqual(missing, { src: '/(.*)', status: 404, dest: '/index.html' });
assert.deepEqual(pages.src.slice(2, -1).split('|').sort(), paths.sort());
assert.equal(config.outputDirectory, 'dist/jobhub-frontend/browser');
const searchPages = config.routes.find(route => route.dest?.startsWith('/api/page'));
assert(config.routes.indexOf(searchPages) < files, 'Pages for search engines come before the app');
for (const path of ['/sitemap.xml', '/privacy', '/ar/privacy', '/freelance-jobs', '/ar/freelance-jobs/writing', '/ai-training-jobs/micro1']) {
  assert(new RegExp('^' + searchPages.src + '$').test(path), path);
}
for (const path of paths) assert(!new RegExp('^' + searchPages.src + '$').test('/' + path), path);
const logos = config.routes.findIndex(route => route.dest === '/api/logo?site=$1');
assert(logos > api && logos < files, 'Logos come before the app');
// Programs that are not browsers never reach the API, and known attack tools never reach anything.
const blocked = config.routes.slice(0, api).filter(route => route.mitigate?.action === 'deny');
const refused = (path, agent) => blocked.some(route => new RegExp('^' + route.src + '$').test(path)
  && (route.has ?? []).every(rule => new RegExp('^' + rule.value + '$').test(agent))
  && (route.missing ?? []).every(rule => !new RegExp('^' + rule.value + '$').test(agent)));
const phone = 'Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Mobile Safari/537.36';
for (const agent of ['curl/7.81.0', 'owner-loadtest/1.0', 'python-requests/2.32']) assert(refused('/jobs', agent) && refused('/api/jobs/external', agent), agent);
for (const agent of ["' OR 1=1--", '']) assert(refused('/api/auth/login', agent), 'Only browsers use the API');
for (const path of ['/', '/jobs', '/api/jobs/external', '/api/auth/login']) assert(!refused(path, phone), path);
for (const agent of ['facebookexternalhit/1.1', 'WhatsApp/2.23.20.0', 'Mozilla/5.0 (compatible; Googlebot/2.1)']) assert(!refused('/jobs', agent), agent);
console.log('Verified API proxy and ' + paths.length + ' Angular paths.');
