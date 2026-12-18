-- Run this in your Supabase Dashboard -> SQL Editor
-- Creates the waitlist_signups table for the Tokito landing page.

create table if not exists public.waitlist_signups (
  id uuid primary key default gen_random_uuid(),
  email text not null,
  device_note text,
  source text not null default 'website',
  created_at timestamptz not null default now(),
  constraint waitlist_email_format check (email ~* '^[^@\s]+@[^@\s]+\.[^@\s]+$'),
  constraint waitlist_device_note_len check (device_note is null or char_length(device_note) <= 200)
);

-- Prevent duplicate signups regardless of email casing
create unique index if not exists waitlist_signups_email_lower_idx
  on public.waitlist_signups (lower(email));

-- Enable Row Level Security
alter table public.waitlist_signups enable row level security;

-- Allow public visitors (anon) and signed-in users to insert their own signup,
-- while keeping all rows private (no SELECT/UPDATE/DELETE policies for anon).
grant usage on schema public to anon, authenticated;
grant insert on table public.waitlist_signups to anon, authenticated;

drop policy if exists "Allow public waitlist insert" on public.waitlist_signups;
create policy "Allow public waitlist insert"
  on public.waitlist_signups
  for insert
  to anon, authenticated
  with check (true);
