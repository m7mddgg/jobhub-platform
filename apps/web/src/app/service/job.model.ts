export interface Job {
  id: number;
  title: string;
  company: string;
  jobType: string | null;
  location: string | null;
  salary: number | null;
  description: string;
  requiredSkills: string | null;
}

// Websites that publish an open feed. The keys match the API names.
export const SOURCES = {
  Freelancer: 'Freelancer.com',
  Jobicy: 'Jobicy',
  WeWorkRemotely: 'We Work Remotely',
  Remotive: 'Remotive',
  AiTrainer: 'aitrainer.work'
} as const;

export type ExternalSource = keyof typeof SOURCES;

// What the full text of a listing states. A "...Note" is a sentence of the listing itself.
export interface Facts {
  payMin?: number;
  payMax?: number;
  currency?: string;
  payUnit?: string;
  paidPerTask?: boolean;
  payNote?: string;
  payByPlace?: boolean;
  placeNote?: string;
  years?: number;
  beginner?: boolean;
  experienceNote?: string;
  notForNote?: string;
  degree?: string;
  language?: string;
  languageNote?: string;
  weeklyHours?: string;
  once?: boolean;
  signUp?: boolean;
}

export interface RemoteJob extends Pick<Job, 'id' | 'title' | 'company' | 'jobType' | 'location'> {
  source: ExternalSource;
  url: string;
  // Opens the platform itself when url is a page on the website that lists it.
  applyUrl?: string | null;
  category: string | null;
  tags: string[];
  salary: string | null;
  description?: string | null;
  postedAt?: string | null;
  facts?: Facts;
  // The last time its website still listed it, and when JobHub first saw it.
  checkedAt?: string;
  firstSeen?: string;
  // An equal listing appeared at this time already.
  postedBefore?: string;
}

export interface RemoteFeed {
  jobs: RemoteJob[];
  fetchedAt: string;
  stale: boolean;
  unavailable: ExternalSource[];
  // Listings that several visitors reported as closed, by key.
  reportedClosed?: Record<string, number>;
}

export type Listing = (Job & {source: 'JobHub'}) | RemoteJob;
