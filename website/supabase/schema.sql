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

-- Keep junk out: bound the free-text columns that anyone with the public key can write.
alter table public.waitlist_signups drop constraint if exists waitlist_source_len;
alter table public.waitlist_signups add constraint waitlist_source_len check (char_length(source) <= 50);
alter table public.waitlist_signups drop constraint if exists waitlist_email_len;
alter table public.waitlist_signups add constraint waitlist_email_len check (char_length(email) <= 254);

-- Signup flood guard. The public key can insert, so cap the whole table at 20 new rows a minute.
-- This is a global cap (the database cannot see the visitor's IP); it stops a bot from filling the table.
create or replace function public.waitlist_throttle() returns trigger
language plpgsql as $$
begin
  if (select count(*) from public.waitlist_signups where created_at > now() - interval '1 minute') >= 20 then
    raise exception 'waitlist busy' using errcode = 'P0001';
  end if;
  return new;
end $$;

drop trigger if exists waitlist_throttle on public.waitlist_signups;
create trigger waitlist_throttle before insert on public.waitlist_signups
  for each row execute function public.waitlist_throttle();
