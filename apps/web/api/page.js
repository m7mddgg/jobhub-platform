// Vercel function behind /sitemap.xml, /privacy, /freelance-jobs and /ai-training-jobs. See vercel.json.
import { listing, privacy, sitemap } from '../seo/render.js';

let feed = null;
let readAt = 0;

async function jobs() {
  if (feed && Date.now() - readAt < 10 * 60_000) return feed;
  try {
    // The API can take half a minute to wake up.
    const answer = await fetch(process.env.JOBHUB_API_ORIGIN + '/api/jobs/external', {
      headers: {'X-JobHub-Proxy-Key': process.env.JOBHUB_PROXY_KEY ?? ''}, signal: AbortSignal.timeout(50_000)});
    const list = answer.ok ? (await answer.json()).jobs : [];
    if (list.length) [feed, readAt] = [list, Date.now()];
  } catch {
    // Keep the last good answer.
  }
  return feed;
}

const send = (body, type, status = 200) => new Response(body, {status, headers: {
  'Content-Type': type + '; charset=utf-8',
  // Visitors and search engines get a ready copy at once, while a new one is built in the background.
  'Cache-Control': status === 200 ? 'public, max-age=0, s-maxage=3600, stale-while-revalidate=604800' : 'no-store',
  ...(status === 503 ? {'Retry-After': '120'} : {})
}});

export async function GET(request) {
  const url = new URL(request.url);
  const path = '/' + (url.searchParams.get('path') ?? url.pathname).replace(/^\//, '');
  if (/^(\/ar)?\/privacy$/.test(path)) return send(privacy(path === '/privacy' ? 'en' : 'ar'), 'text/html');
  const list = await jobs();
  if (!list) return send('JobHub is waking up. Please try again in a minute.', 'text/plain', 503);
  if (path === '/sitemap.xml') return send(sitemap(list), 'application/xml');
  const page = listing(path, list);
  return page ? send(page, 'text/html') : send('Page not found', 'text/plain', 404);
}
