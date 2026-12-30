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

export interface RemoteJob extends Pick<Job, 'id' | 'title' | 'company' | 'jobType' | 'location'> {
  url: string;
  category: string | null;
  tags: string[];
  salary: string | null;
}

export interface RemoteFeed {
  jobs: RemoteJob[];
  fetchedAt: string;
  stale: boolean;
}

export type Listing = (Job & {source: 'JobHub'}) | (RemoteJob & {source: 'Remotive'});
