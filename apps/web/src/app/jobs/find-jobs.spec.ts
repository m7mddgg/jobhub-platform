import { Listing, RemoteJob } from '../service/job.model';
import { findJobs, openToEgypt } from './find-jobs';

const job = (title: string, location: string | null = null) => ({title, location}) as Listing;

describe('openToEgypt', () => {
  it('accepts projects without countries and regions that include Egypt', () => {
    for (const place of [null, '', 'Egypt', 'India, Egypt, Mexico', 'Worldwide', 'Anywhere in the World', 'EMEA', 'Europe, Middle East', 'Africa']) {
      expect(openToEgypt(job('Designer', place)), String(place)).toBe(true);
    }
  });

  it('leaves out projects for other countries', () => {
    for (const place of ['USA', 'USA Only', 'Canada, USA', 'Europe', 'South Africa', 'Armenia', 'Anywhere in the USA']) {
      expect(openToEgypt(job('Designer', place)), place).toBe(false);
    }
  });

  it('reads a place in the title', () => {
    for (const title of ['Data Collector (France-based)', 'Singer (Europe)', 'Collector (CA, U.S)', 'Support (US-REMOTE)', 'Band (South Africa)']) {
      expect(openToEgypt(job(title)), title).toBe(false);
    }
    for (const title of ['Photographer (Remote, Project-Based)', 'Egyptian Arabic Partner (AI Training)', 'USB Engineer (USB)', 'French Translator']) {
      expect(openToEgypt(job(title)), title).toBe(true);
    }
  });
});

it('believes the text of a project more than its list of countries', () => {
  const listed = {...job('Reviewer', 'Egypt'), source: 'AiTrainer'} as RemoteJob;
  expect(openToEgypt({...listed, facts: {placeNote: 'Available to US, UK and Canada-based applicants.'}})).toBe(false);
  expect(openToEgypt({...listed, facts: {placeNote: 'Open to people in Egypt and Morocco.'}})).toBe(true);
});

describe('findJobs', () => {
  const find = (query: string, ...jobs: string[]) =>
    findJobs(jobs, query, text => ({title: text.split('|')[0], text}));

  it('finds whole words and keeps every letter that matters', () => {
    expect(find('react', 'Reactor engineer', 'React site', 'ReactJS app', 'Shop|React.js')).toEqual(['React site', 'ReactJS app', 'Shop|React.js']);
    expect(find('java', 'JavaScript', 'Java')).toEqual(['Java']);
    expect(find('c++', 'C developer', 'C++ developer')).toEqual(['C++ developer']);
    expect(find('c', 'C++ developer', 'C# developer', 'C developer')).toEqual(['C developer']);
    expect(find('.net', 'Network', 'ASP.NET')).toEqual(['ASP.NET']);
    expect(find('design', 'Designer', 'Design', 'Redesigned')).toEqual(['Designer', 'Design']);
  });

  it('accepts the beginning of a word while someone is typing', () => {
    expect(find('transl', 'Arabic translator', 'Writer')).toEqual(['Arabic translator']);
    expect(find('ترجم', 'مطلوب مترجم', 'ترجمة مقال')).toEqual(['ترجمة مقال']);
    expect(find('nothing', 'Writer')).toEqual([]);
  });

  it('needs every word and puts matching titles first', () => {
    expect(find('php shop', 'Shop|PHP', 'PHP shop', 'PHP blog')).toEqual(['PHP shop', 'Shop|PHP']);
    expect(find('  ', 'B', 'A')).toEqual(['B', 'A']);
  });
});
