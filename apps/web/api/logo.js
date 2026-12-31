// Vercel function behind /site-logo/<website>. See vercel.json. A website that is new in the feed gets its logo by itself.
// Google keeps the icons of all websites. Reading them here means Google never sees the visitor.
const ICONS = 'https://t3.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&size=128&url=https://';
const SITE = /^(?=.{4,100}$)([a-z0-9]([a-z0-9-]*[a-z0-9])?\.)+[a-z]{2,}$/;
const IMAGE = /^image\/(png|jpeg|webp|gif|x-icon|vnd\.microsoft\.icon)$/;
const SHARP = 64;
const HOUR = 3600;

async function read(site) {
  const answer = await fetch(ICONS + site, {signal: AbortSignal.timeout(6_000)});
  if (answer.status === 404) return null;
  if (!answer.ok) throw new Error('Status ' + answer.status);
  const type = answer.headers.get('content-type') ?? '';
  const body = Buffer.from(await answer.arrayBuffer());
  if (!IMAGE.test(type) || body.length > 200_000) return null;
  // A PNG file has its width in bytes 16 to 19.
  return {type, body, width: type === 'image/png' && body.length > 24 ? body.readUInt32BE(16) : 1};
}

const letter = name => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 36 36"><rect width="36" height="36" fill="#eff6ff"/>`
  + `<text x="18" y="24" text-anchor="middle" font-family="Arial, sans-serif" font-size="17" font-weight="700" fill="#2563eb">${name[0].toUpperCase()}</text></svg>`;

const send = (body, type, seconds) => new Response(body, {headers: {
  'Content-Type': type, 'Cache-Control': `public, max-age=${Math.min(seconds, 24 * HOUR)}, s-maxage=${seconds}`
}});

export async function GET(request) {
  const url = new URL(request.url);
  const site = (url.searchParams.get('site') ?? '').toLowerCase();
  if (!SITE.test(site)) return new Response('Not a website', {status: 404, headers: {'Content-Type': 'text/plain'}});
  const main = site.split('.').slice(-2).join('.');
  let logo = null;
  let failed = false;
  // work.mercor.com has a small logo and mercor.com a sharp one.
  for (const name of new Set([site, main])) {
    if (logo?.width >= SHARP) break;
    try {
      const found = await read(name);
      if (found && found.width > (logo?.width ?? 0)) logo = found;
    } catch {
      failed = true;
    }
  }
  if (logo) return send(logo.body, logo.type, failed ? HOUR : 30 * 24 * HOUR);
  return send(letter(main), 'image/svg+xml', failed ? HOUR / 12 : 24 * HOUR);
}
