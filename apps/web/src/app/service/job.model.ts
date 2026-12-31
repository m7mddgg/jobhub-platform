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
}

export interface RemoteFeed {
  jobs: RemoteJob[];
  fetchedAt: string;
  stale: boolean;
  unavailable: ExternalSource[];
}

export type Listing = (Job & {source: 'JobHub'}) | RemoteJob;
