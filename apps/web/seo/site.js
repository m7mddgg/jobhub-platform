// The website that the Apply button opens, for example work.mercor.com. Its logo is on the project's card.
export function siteOf(job) {
  try {
    const link = new URL(job.applyUrl || job.url);
    // Links such as aitrainer.work/go/...?to=https://... only pass the visitor on.
    const to = link.searchParams.get('to');
    return new URL(URL.canParse(to) ? to : link).hostname;
  } catch {
    return '';
  }
}
