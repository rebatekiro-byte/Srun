-- Paste this entire script into Supabase Dashboard > SQL Editor > New query.
create extension if not exists pgcrypto;

alter table public.profiles
  add column if not exists daily_goal integer check (daily_goal between 100 and 100000),
  add column if not exists selected_goals text[] not null default '{}'::text[],
  add column if not exists onboarding_completed boolean not null default false;

create table if not exists public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  full_name text not null default '',
  height_cm integer check (height_cm between 50 and 260),
  weight_kg integer check (weight_kg between 10 and 500),
  age integer check (age between 5 and 120),
  daily_goal integer check (daily_goal between 100 and 100000),
  selected_goals text[] not null default '{}'::text[],
  onboarding_completed boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.profiles
  add column if not exists age integer check (age between 5 and 120);

create table if not exists public.daily_steps (
  user_id uuid not null references auth.users (id) on delete cascade,
  activity_date date not null,
  steps integer not null default 0 check (steps >= 0),
  goal integer not null default 5000 check (goal > 0),
  restored boolean not null default false,
  updated_at timestamptz not null default now(),
  primary key (user_id, activity_date)
);

create table if not exists public.streak_restores (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users (id) on delete cascade,
  missed_date date not null,
  consumed_at timestamptz not null default now(),
  unique (user_id, missed_date)
);

alter table public.profiles enable row level security;
alter table public.daily_steps enable row level security;
alter table public.streak_restores enable row level security;

drop policy if exists "Users can view own profile" on public.profiles;
create policy "Users can view own profile" on public.profiles
  for select to authenticated using ((select auth.uid()) = id);
drop policy if exists "Users can insert own profile" on public.profiles;
create policy "Users can insert own profile" on public.profiles
  for insert to authenticated with check ((select auth.uid()) = id);
drop policy if exists "Users can update own profile" on public.profiles;
create policy "Users can update own profile" on public.profiles
  for update to authenticated using ((select auth.uid()) = id)
  with check ((select auth.uid()) = id);

drop policy if exists "Users can view own step history" on public.daily_steps;
create policy "Users can view own step history" on public.daily_steps
  for select to authenticated using ((select auth.uid()) = user_id);
drop policy if exists "Users can add own steps" on public.daily_steps;
create policy "Users can add own steps" on public.daily_steps
  for insert to authenticated with check ((select auth.uid()) = user_id);
drop policy if exists "Users can update own steps" on public.daily_steps;
create policy "Users can update own steps" on public.daily_steps
  for update to authenticated using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

drop policy if exists "Users can view own restores" on public.streak_restores;
create policy "Users can view own restores" on public.streak_restores
  for select to authenticated using ((select auth.uid()) = user_id);

create or replace function public.create_profile_for_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.profiles (id, full_name, height_cm, weight_kg, age)
  values (
    new.id,
    coalesce(new.raw_user_meta_data ->> 'full_name', ''),
    nullif(new.raw_user_meta_data ->> 'height_cm', '')::integer,
    nullif(new.raw_user_meta_data ->> 'weight_kg', '')::integer,
    nullif(new.raw_user_meta_data ->> 'age', '')::integer
  )
  on conflict (id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created_srun on auth.users;
create trigger on_auth_user_created_srun
  after insert on auth.users
  for each row execute procedure public.create_profile_for_new_user();

create or replace function public.use_restore(missed_date date)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  current_user_id uuid := auth.uid();
  current_utc_date date := (now() at time zone 'utc')::date;
  used_this_month integer;
  daily_goal integer;
  daily_count integer;
  already_restored boolean;
begin
  if current_user_id is null then
    raise exception 'Sign in is required.';
  end if;
  if missed_date >= current_utc_date or missed_date < current_utc_date - 7 then
    raise exception 'Choose a missed date from the previous 7 days.';
  end if;

  -- Serialize restore claims by user so concurrent requests cannot exceed the monthly limit.
  perform 1 from public.profiles where id = current_user_id for update;
  select count(*) into used_this_month
  from public.streak_restores
  where user_id = current_user_id
    and consumed_at >= date_trunc('month', now() at time zone 'utc') at time zone 'utc'
    and consumed_at < (date_trunc('month', now() at time zone 'utc') + interval '1 month') at time zone 'utc';
  if used_this_month >= 3 then
    raise exception 'All 3 Restores for this month have been used.';
  end if;

  select steps, goal, restored
    into daily_count, daily_goal, already_restored
  from public.daily_steps
  where user_id = current_user_id and activity_date = missed_date;

  if not found then
    daily_count := 0;
    daily_goal := 5000;
    already_restored := false;
  end if;
  if already_restored then
    raise exception 'This day already has a Restore.';
  end if;
  if daily_count >= daily_goal then
    raise exception 'A Restore is only for a day that missed its step goal.';
  end if;

  insert into public.streak_restores (user_id, missed_date)
  values (current_user_id, missed_date);

  insert into public.daily_steps (user_id, activity_date, steps, goal, restored)
  values (current_user_id, missed_date, daily_count, daily_goal, true)
  on conflict (user_id, activity_date)
  do update set restored = true, updated_at = now();
end;
$$;

revoke all on function public.use_restore(date) from public;
grant execute on function public.use_restore(date) to authenticated;

grant select, insert, update on public.profiles to authenticated;
grant select on public.daily_steps to authenticated;
grant insert (user_id, activity_date, steps, goal) on public.daily_steps to authenticated;
grant update (steps, goal, updated_at) on public.daily_steps to authenticated;
grant select on public.streak_restores to authenticated;

-- Immediate app accounts without Supabase email/OTP confirmation.
-- Password hashes are stored; plain passwords are never stored.
create table if not exists public.app_users (
  id uuid primary key default gen_random_uuid(),
  email text not null,
  password_hash text not null,
  full_name text not null default '',
  height_cm integer check (height_cm between 50 and 260),
  weight_kg integer check (weight_kg between 10 and 500),
  age integer check (age between 5 and 120),
  daily_goal integer check (daily_goal between 100 and 100000),
  selected_goals text[] not null default '{}'::text[],
  onboarding_completed boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.app_users
  add column if not exists age integer check (age between 5 and 120),
  add column if not exists daily_goal integer check (daily_goal between 100 and 100000),
  add column if not exists selected_goals text[] not null default '{}'::text[],
  add column if not exists onboarding_completed boolean not null default false;

create unique index if not exists app_users_email_lower_idx
  on public.app_users (lower(email));

alter table public.app_users enable row level security;

-- PostgreSQL RPC parameter names must match the JSON keys sent by the Android app.
create or replace function public.register_app_user(
  account_email text,
  account_password text,
  account_name text,
  account_height_cm integer,
  account_weight_kg integer,
  account_age integer
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  normalized_email text := lower(trim(account_email));
  new_user_id uuid;
begin
  if length(normalized_email) < 3 or position('@' in normalized_email) = 0 then
    raise exception 'Enter a valid email address.';
  end if;
  if right(normalized_email, 10) <> '@gmail.com' then
    raise exception 'Create your account with a Gmail address.';
  end if;
  if length(account_password) < 6 then
    raise exception 'Password must be at least 6 characters.';
  end if;
  if account_age not between 5 and 120 then
    raise exception 'Enter a valid age.';
  end if;
  if exists (select 1 from public.app_users where lower(app_users.email) = normalized_email) then
    raise exception 'An account with this email already exists.';
  end if;

  insert into public.app_users (
    email, password_hash, full_name, height_cm, weight_kg, age
  ) values (
    normalized_email,
    extensions.crypt(account_password, extensions.gen_salt('bf')),
    trim(account_name),
    account_height_cm,
    account_weight_kg,
    account_age
  )
  returning app_users.id into new_user_id;

  return jsonb_build_object(
    'id', new_user_id,
    'full_name', trim(account_name),
    'height_cm', account_height_cm,
    'weight_kg', account_weight_kg,
    'age', account_age,
    'created_at', (select created_at from public.app_users where id = new_user_id)
  );
end;
$$;

create or replace function public.login_app_user(
  account_email text,
  account_password text
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  found_user public.app_users%rowtype;
begin
  select * into found_user
  from public.app_users
  where lower(app_users.email) = lower(trim(account_email));

  if not found or not (found_user.password_hash =
      extensions.crypt(account_password, found_user.password_hash)) then
    raise exception 'Email or password is incorrect.';
  end if;

  return jsonb_build_object(
    'id', found_user.id,
    'full_name', found_user.full_name,
    'height_cm', found_user.height_cm,
    'weight_kg', found_user.weight_kg,
    'age', found_user.age,
    'created_at', found_user.created_at
  );
end;
$$;

revoke all on function public.register_app_user(text, text, text, integer, integer, integer) from public;
revoke all on function public.login_app_user(text, text) from public;
grant execute on function public.register_app_user(text, text, text, integer, integer, integer) to anon, authenticated;
grant execute on function public.login_app_user(text, text) to anon, authenticated;

create or replace function public.update_app_profile(
  account_id uuid,
  account_height_cm integer,
  account_weight_kg integer,
  account_age integer
)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
begin
  if account_height_cm not between 50 and 260 then
    raise exception 'Enter a valid height.';
  end if;
  if account_weight_kg not between 10 and 500 then
    raise exception 'Enter a valid weight.';
  end if;
  if account_age not between 5 and 120 then
    raise exception 'Enter a valid age.';
  end if;

  update public.app_users
  set height_cm = account_height_cm,
      weight_kg = account_weight_kg,
      age = account_age,
      updated_at = now()
  where id = account_id;

  if not found then
    raise exception 'Account was not found.';
  end if;

  return jsonb_build_object(
    'id', account_id,
    'height_cm', account_height_cm,
    'weight_kg', account_weight_kg,
    'age', account_age
  );
end;
$$;

revoke all on function public.update_app_profile(uuid, integer, integer, integer) from public;
grant execute on function public.update_app_profile(uuid, integer, integer, integer) to anon, authenticated;

create or replace function public.save_app_onboarding(
  account_id uuid,
  account_daily_goal integer,
  account_selected_goals text[],
  account_onboarding_completed boolean
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if account_daily_goal not between 100 and 100000 then
    raise exception 'Enter a valid daily step goal.';
  end if;

  update public.app_users
  set daily_goal = account_daily_goal,
      selected_goals = coalesce(account_selected_goals, '{}'::text[]),
      onboarding_completed = account_onboarding_completed,
      updated_at = now()
  where id = account_id;
end;
$$;

revoke all on function public.save_app_onboarding(uuid, integer, text[], boolean) from public;
grant execute on function public.save_app_onboarding(uuid, integer, text[], boolean) to anon, authenticated;

create table if not exists public.app_daily_steps (
  account_id uuid not null references public.app_users(id) on delete cascade,
  activity_date date not null,
  steps integer not null default 0 check (steps >= 0),
  goal integer not null default 5000 check (goal > 0),
  restored boolean not null default false,
  updated_at timestamptz not null default now(),
  primary key (account_id, activity_date)
);

alter table public.app_daily_steps enable row level security;

drop function if exists public.save_app_daily_steps(uuid, date, integer, integer);

create or replace function public.save_app_daily_steps(
  account_user_id uuid,
  app_activity_date date,
  app_step_count integer,
  app_step_goal integer
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if app_step_count < 0 or app_step_goal <= 0 then
    raise exception 'Invalid step data.';
  end if;
  if not exists (select 1 from public.app_users
                 where public.app_users.id = account_user_id) then
    raise exception 'Account was not found.';
  end if;
  insert into public.app_daily_steps(account_id, activity_date, steps, goal)
  values (account_user_id, app_activity_date, app_step_count, app_step_goal)
  on conflict (account_id, activity_date)
  do update set
    steps = excluded.steps,
    goal = excluded.goal,
    updated_at = now();
end;
$$;

revoke all on function public.save_app_daily_steps(uuid, date, integer, integer) from public;
grant execute on function public.save_app_daily_steps(uuid, date, integer, integer) to anon, authenticated;
