// Builds plain HTML pages that search engines can read without running the app. Nothing here needs an account.
import { siteOf } from './site.js';
import { TOPICS, slugOf } from './topics.js';

export const SITE = 'https://jobhub-platform-liart.vercel.app';
// A page with fewer projects is still readable, but search engines are asked to skip it.
const ENOUGH = 3;
const MAX_CARDS = 60;

const SOURCES = {Freelancer: 'Freelancer.com', Jobicy: 'Jobicy', WeWorkRemotely: 'We Work Remotely', Remotive: 'Remotive', AiTrainer: 'aitrainer.work'};

const TEXT = {
  en: {
    // The Arabic pages open the app in Arabic.
    dir: 'ltr', app: '', other: 'العربية', search: 'Search all projects', join: 'Create a free account', signIn: 'Sign In',
    count: 'Open now', sites: 'Websites', paid: 'With a stated budget', newest: 'Newest', apply: 'Apply on', register: 'Register at', noBudget: 'Budget not stated',
    openTo: 'Open to', none: 'No open projects here right now. New ones arrive every day.', more: 'More fields', platforms: 'AI training platforms',
    how: 'How it works', steps: 'JobHub collects new projects from several websites and removes them when they close. You apply on the original website, and JobHub takes no fee.',
    privacy: 'Privacy', freelance: 'Freelance jobs', ai: 'AI training jobs',
    independent: name => `JobHub is independent and is not part of ${name}.`,
    titles: {
      hub: ['Freelance jobs from several websites', 'New freelance projects and contracts from Freelancer.com, Jobicy, We Work Remotely, Remotive and AI training platforms on one page.'],
      topic: name => [`Freelance ${name} jobs`, `New freelance ${name} projects and contracts from several websites on one page. See the budget and apply on the original website.`],
      ai: ['AI training jobs open to Egypt', 'Remote AI training work that accepts people in Egypt, from micro1, Mercor, Turing, DataAnnotation and other platforms on one page.'],
      platform: name => [`${name} AI training jobs open to Egypt`, `Remote AI training roles on ${name} that accept people in Egypt, with the hourly pay when it is stated and a direct link to apply.`]
    }
  },
  ar: {
    dir: 'rtl', app: '?lang=ar', other: 'English', search: 'ابحث في كل المشاريع', join: 'اعمل حساب مجاني', signIn: 'دخول',
    count: 'متاح دلوقتي', sites: 'المواقع', paid: 'مكتوب ميزانيتها', newest: 'الأحدث', apply: 'قدّم على', register: 'سجّل في', noBudget: 'الميزانية مش مكتوبة',
    openTo: 'متاحة لـ', none: 'مفيش مشاريع مفتوحة هنا دلوقتي. فيه جديد كل يوم.', more: 'مجالات تانية', platforms: 'منصات تدريب الذكاء الاصطناعي',
    how: 'إزاي بتشتغل', steps: 'JobHub بيجمع المشاريع الجديدة من كذا موقع ويشيلها لما تقفل. التقديم بيكون على الموقع الأصلي، وJobHub مش بياخد أي عمولة.',
    privacy: 'الخصوصية', freelance: 'وظائف فريلانس', ai: 'وظائف تدريب الذكاء الاصطناعي',
    independent: name => `JobHub موقع مستقل ومش تابع لـ ${name}.`,
    titles: {
      hub: ['وظائف فريلانس وعمل حر من كذا موقع', 'مشاريع ووظائف فريلانس جديدة من Freelancer.com وJobicy وWe Work Remotely وRemotive ومنصات تدريب الذكاء الاصطناعي في صفحة واحدة.'],
      topic: name => [`وظائف فريلانس ${name}`, `مشاريع ووظائف فريلانس ${name} من كذا موقع في صفحة واحدة. شوف الميزانية وقدّم على الموقع الأصلي.`],
      ai: ['وظائف تدريب الذكاء الاصطناعي المتاحة لمصر', 'شغل عن بعد في تدريب الذكاء الاصطناعي بيقبل ناس من مصر، من micro1 وMercor وTuring وDataAnnotation ومنصات تانية في صفحة واحدة.'],
      platform: name => [`وظائف ${name} لتدريب الذكاء الاصطناعي المتاحة لمصر`, `وظائف عن بعد على ${name} بتقبل ناس من مصر، بسعر الساعة لو مكتوب ولينك مباشر للتقديم.`]
    }
  }
};

const esc = value => String(value ?? '').replace(/[&<>"']/g, char => `&#${char.charCodeAt(0)};`);
const safeUrl = url => /^https:\/\/[^\s"'<>]+$/.test(url ?? '') ? url : null;
// Remotive adds many loosely related tags, so only its titles and categories count.
const text = job => [job.title, job.category, ...(job.source === 'Remotive' ? [] : job.tags ?? [])].join(' | ');
// Projects that name the field in their title come first.
const about = (jobs, match) => {
  const found = jobs.filter(job => match.test(text(job)));
  return [...found.filter(job => match.test(job.title)), ...found.filter(job => !match.test(job.title))];
};
const day = (date, lang) => new Intl.DateTimeFormat(lang === 'ar' ? 'ar-EG' : 'en-GB', {day: 'numeric', month: 'long'}).format(new Date(date));
const newestOf = jobs => jobs.map(job => job.postedAt).filter(Boolean).sort().at(-1);
const shorten = (value, max) => value.length <= max ? value : value.slice(0, max).replace(/\s+\S*$/, '') + '…';

function platformsOf(jobs) {
  const names = new Map();
  for (const job of jobs) if (job.source === 'AiTrainer') names.set(slugOf(job.company), job.company);
  return [...names].sort((a, b) => a[1].localeCompare(b[1]));
}

// Every page, as {path, jobs, titles}. The Arabic copy has the same path under /ar.
function catalogue(jobs, lang) {
  const say = TEXT[lang].titles;
  return [
    {path: '/freelance-jobs', jobs, titles: say.hub, find: ''},
    ...TOPICS.map(topic => ({path: '/freelance-jobs/' + topic.slug, name: topic[lang], find: topic.find,
      titles: say.topic(topic[lang]), jobs: about(jobs, topic.match)})),
    {path: '/ai-training-jobs', jobs: jobs.filter(job => job.source === 'AiTrainer'), titles: say.ai, find: '', ai: true},
    ...platformsOf(jobs).map(([slug, name]) => ({path: '/ai-training-jobs/' + slug, name, find: name, ai: true, platform: name,
      titles: say.platform(name), jobs: jobs.filter(job => job.source === 'AiTrainer' && slugOf(job.company) === slug)}))
  ];
}

function card(job, say, lang) {
  const listing = safeUrl(job.url);
  const apply = safeUrl(job.applyUrl) ?? listing;
  if (!listing) return '';
  const site = job.source === 'AiTrainer' ? job.company : SOURCES[job.source] ?? job.source;
  const details = [job.salary ? `<strong dir="ltr">${esc(job.salary)}</strong>` : `<span>${say.noBudget}</span>`,
    job.postedAt ? `<time datetime="${esc(job.postedAt)}">${day(job.postedAt, lang)}</time>` : ''].filter(Boolean).join(' · ');
  const skills = (job.tags ?? []).filter(tag => tag.length <= 40).slice(0, 5);
  return `<li class="card">
<h2 lang="en" dir="auto"><a href="${esc(listing)}" target="_blank" rel="noopener">${esc(job.title)}</a></h2>
<p class="company" lang="en" dir="auto"><img src="/site-logo/${esc(siteOf(job))}" width="24" height="24" loading="lazy" alt=""> ${esc(job.company)} · ${esc(SOURCES[job.source] ?? job.source)}</p>
<p class="details">${details}</p>
${job.description ? `<p lang="en" dir="auto">${esc(shorten(job.description, 220))}</p>` : ''}
${job.location ? `<p class="open">${say.openTo}: <bdi>${esc(shorten(job.location, 90))}</bdi></p>` : ''}
${skills.length ? `<p class="skills" lang="en" dir="ltr">${skills.map(skill => `<span>${esc(skill)}</span>`).join('')}</p>` : ''}
<a class="apply" href="${esc(apply)}" target="_blank" rel="noopener">${job.facts?.signUp ? say.register : say.apply} <bdi>${esc(site)}</bdi></a>
</li>`;
}

function shell({lang, path, title, description, index = true, body, trail = []}) {
  const say = TEXT[lang];
  const here = SITE + (lang === 'ar' ? '/ar' : '') + path;
  const crumbs = {'@context': 'https://schema.org', '@type': 'BreadcrumbList', itemListElement: trail.map(([name, item], i) =>
    ({'@type': 'ListItem', position: i + 1, name, item: SITE + item}))};
  const site = {'@context': 'https://schema.org', '@type': 'WebSite', name: 'JobHub', url: SITE + '/'};
  const json = value => JSON.stringify(value).replace(/</g, '\\u003c');
  return `<!doctype html>
<html lang="${lang}" dir="${say.dir}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(title)} | JobHub</title>
<meta name="description" content="${esc(description)}">
${index ? '' : '<meta name="robots" content="noindex">\n'}<link rel="canonical" href="${here}">
<link rel="alternate" hreflang="en" href="${SITE + path}">
<link rel="alternate" hreflang="ar" href="${SITE}/ar${path}">
<link rel="alternate" hreflang="x-default" href="${SITE + path}">
<meta property="og:site_name" content="JobHub">
<meta property="og:type" content="website">
<meta property="og:title" content="${esc(title)}">
<meta property="og:description" content="${esc(description)}">
<meta property="og:url" content="${here}">
<meta property="og:image" content="${SITE}/assets/share.jpg">
<meta name="twitter:card" content="summary_large_image">
<link rel="icon" type="image/svg+xml" href="/assets/jobhub.svg">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Inter:wght@400;600;700;800&amp;family=Cairo:wght@400;600;700;800&amp;display=swap">
<link rel="stylesheet" href="/assets/pages.css">
<script type="application/ld+json">${json(site)}</script>
${trail.length ? `<script type="application/ld+json">${json(crumbs)}</script>\n` : ''}</head>
<body>
<header>
<a class="brand" href="/jobs${say.app}"><img src="/assets/jobhub.svg" width="34" height="34" alt="">JobHub</a>
<nav><a href="${lang === 'ar' ? path : '/ar' + path}" lang="${lang === 'ar' ? 'en' : 'ar'}">${say.other}</a><a href="/login${say.app}">${say.signIn}</a></nav>
</header>
<main>
${body}
</main>
<footer>
<a href="${lang === 'ar' ? '/ar' : ''}/freelance-jobs">${say.freelance}</a>
<a href="${lang === 'ar' ? '/ar' : ''}/ai-training-jobs">${say.ai}</a>
<a href="${lang === 'ar' ? '/ar' : ''}/privacy">${say.privacy}</a>
<span>JobHub © ${new Date().getFullYear()}</span>
</footer>
</body>
</html>
`;
}

function listPage(page, pages, lang) {
  const say = TEXT[lang];
  const prefix = lang === 'ar' ? '/ar' : '';
  const [title, description] = page.titles;
  const parent = page.ai ? ['/ai-training-jobs', say.ai] : ['/freelance-jobs', say.freelance];
  const trail = [['JobHub', '/'], [parent[1], prefix + parent[0]]];
  if (page.name) trail.push([page.name, prefix + page.path]);
  const sites = [...new Set(page.jobs.map(job => SOURCES[job.source] ?? job.source))];
  const newest = newestOf(page.jobs);
  const facts = [[say.count, page.jobs.length], [say.sites, sites.join(lang === 'ar' ? '، ' : ', ')],
    [say.paid, page.jobs.filter(job => job.salary).length], [say.newest, newest && day(newest, lang)]].filter(fact => fact[1]);
  const links = list => list.filter(other => other.path !== page.path && other.jobs.length)
    .map(other => `<a href="${prefix + other.path}">${esc(other.name)} <small>${other.jobs.length}</small></a>`).join('');
  const body = `<h1>${esc(title)}</h1>
<p class="lead">${esc(description)}</p>
<dl>${facts.map(([name, value]) => `<div><dt>${name}</dt><dd><bdi>${esc(value)}</bdi></dd></div>`).join('')}</dl>
<p class="actions"><a class="primary" href="/jobs${say.app}${page.find ? (say.app ? '&amp;' : '?') + 'q=' + encodeURIComponent(page.find) : ''}">${say.search}</a><a href="/register${say.app}">${say.join}</a></p>
${page.jobs.length ? `<ul class="cards">${page.jobs.slice(0, MAX_CARDS).map(job => card(job, say, lang)).join('\n')}</ul>` : `<p>${say.none}</p>`}
<section><h2>${say.more}</h2><p class="topics">${links(pages.filter(other => other.name && !other.ai))}</p></section>
<section><h2>${say.platforms}</h2><p class="topics">${links(pages.filter(other => other.platform))}</p></section>
<section><h2>${say.how}</h2><p>${say.steps}${page.platform ? ' ' + esc(say.independent(page.platform)) : ''}</p></section>
${page.jobs.some(job => job.source === 'AiTrainer') ? `<p class="credit" lang="en" dir="ltr">AI training roles: <a href="https://aitrainer.work" rel="noopener">aitrainer.work</a> (<a href="https://creativecommons.org/licenses/by/4.0/" rel="noopener">CC BY 4.0</a>)</p>` : ''}`;
  return shell({lang, path: page.path, title, description, index: page.jobs.length >= ENOUGH, body, trail});
}

// The AI training pages promise work that is open to Egypt, but some of it names other countries in its text.
const open = jobs => jobs.filter(job => job.source !== 'AiTrainer' || !job.facts?.placeNote);

export function sitemap(all) {
  const jobs = open(all);
  const pages = catalogue(jobs, 'en').filter(page => page.jobs.length >= ENOUGH);
  const entry = (path, page) => `<url><loc>${SITE + path}</loc>${newestOf(page.jobs) ? `<lastmod>${newestOf(page.jobs)}</lastmod>` : ''}`
    + `<xhtml:link rel="alternate" hreflang="en" href="${SITE + page.path}"/><xhtml:link rel="alternate" hreflang="ar" href="${SITE}/ar${page.path}"/></url>`;
  return `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">
<url><loc>${SITE}/</loc></url>
<url><loc>${SITE}/jobs</loc></url>
<url><loc>${SITE}/privacy</loc></url>
<url><loc>${SITE}/ar/privacy</loc></url>
${pages.flatMap(page => [entry(page.path, page), entry('/ar' + page.path, page)]).join('\n')}
</urlset>
`;
}

export function listing(path, all) {
  const jobs = open(all);
  const lang = path.startsWith('/ar/') ? 'ar' : 'en';
  const pages = catalogue(jobs, lang);
  const page = pages.find(entry => entry.path === (lang === 'ar' ? path.slice(3) : path));
  return page ? listPage(page, pages, lang) : null;
}

const PRIVACY = {
  en: ['Privacy', 'What JobHub keeps about you, why, and how to have it deleted.', `<article>
<h1>Privacy</h1>
<p class="lead">You can browse every project without an account. This page explains what JobHub keeps if you create one.</p>
<h2>What JobHub keeps</h2>
<ul>
<li>Your name, your phone number, your email address and the day you joined. Your password is kept in a form that nobody can read.</li>
<li>What you choose to add: specialization, skills, experience, a CV, and the projects and searches you save.</li>
<li>If you sign in with Google: your name and email address from your Google account. JobHub never sees your Google password and cannot read or post anything there.</li>
</ul>
<h2>What it is used for</h2>
<p>Only to run your account: to sign you in, show your profile and what you saved, and send the emails you ask for. JobHub shows no ads, does not track you, and does not sell your data. Outside services that the website needs, such as sending emails, only handle your data for that purpose.</p>
<h2>The job assistant</h2>
<p>Your messages to the assistant go to an outside artificial intelligence service that writes the answer, without your name or email address. JobHub does not keep them. Please do not write private details there.</p>
<h2>Cookies</h2>
<p>JobHub uses only the cookies that keep you signed in, protect your account, and remember that you used your free message to the assistant.</p>
<h2>Who can see it</h2>
<p>Other members cannot see your profile, your CV or what you saved. The administrator of JobHub can see your name, email address and joining date, to help you when you ask. When you apply for a project, you leave JobHub, and the other website's own rules apply.</p>
<h2>Deleting your data</h2>
<p>Reply to any email that JobHub sent you and ask for your account to be deleted.</p>
<p class="credit">Last changed on 2 January 2027.</p>
</article>`],
  ar: ['الخصوصية', 'JobHub بيحفظ إيه عنك، وليه، وإزاي تطلب مسحه.', `<article>
<h1>الخصوصية</h1>
<p class="lead">تقدر تشوف كل المشاريع من غير حساب. الصفحة دي بتوضّح JobHub بيحفظ إيه لو عملت حساب.</p>
<h2>JobHub بيحفظ إيه</h2>
<ul>
<li>اسمك ورقم موبايلك وإيميلك ويوم ما سجّلت. كلمة السر بتتحفظ بشكل محدش يقدر يقراه.</li>
<li>اللي تختار تضيفه: التخصص والمهارات والخبرة والـCV، والمشاريع والبحوث اللي تحفظها.</li>
<li>لو دخلت بحساب Google: اسمك وإيميلك من حسابك. JobHub مش بيشوف كلمة سر Google، ومش بيقدر يقرا أو ينشر أي حاجة هناك.</li>
</ul>
<h2>بيستخدمها في إيه</h2>
<p>عشان حسابك يشتغل بس: يدخّلك، ويعرض ملفك الشخصي واللي حفظته، ويبعتلك الإيميلات اللي تطلبها. مفيش إعلانات، ومفيش تتبّع، وJobHub مش بيبيع بياناتك. الخدمات الخارجية اللي الموقع محتاجها، زي إرسال الإيميلات، بتتعامل مع بياناتك للغرض ده بس.</p>
<h2>مساعد الشغل</h2>
<p>رسايلك للمساعد بتروح لخدمة ذكاء اصطناعي خارجية بتكتب الرد، من غير اسمك ولا إيميلك. JobHub مش بيحفظها. من فضلك ماتكتبش فيها بيانات خاصة.</p>
<h2>الكوكيز</h2>
<p>JobHub بيستخدم بس الكوكيز اللي بتخلّيك داخل على حسابك وبتحميه، وكوكي بتفتكر إنك استخدمت رسالتك المجانية مع المساعد.</p>
<h2>مين بيشوفها</h2>
<p>الأعضاء التانيين مش بيشوفوا ملفك الشخصي ولا الـCV ولا اللي حفظته. مدير JobHub بيقدر يشوف اسمك وإيميلك ويوم تسجيلك عشان يساعدك لما تطلب. لما تقدّم على مشروع بتخرج من JobHub، وساعتها بتطبّق قواعد الموقع التاني.</p>
<h2>مسح بياناتك</h2>
<p>رد على أي إيميل وصلك من JobHub واطلب مسح حسابك.</p>
<p class="credit">آخر تعديل 2 يناير 2027.</p>
</article>`]
};

export function privacy(lang) {
  const [title, description, body] = PRIVACY[lang];
  return shell({lang, path: '/privacy', title, description, body});
}
