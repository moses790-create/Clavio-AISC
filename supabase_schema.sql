-- =============================================================================
-- Clavio Academic Study Companion — Supabase Postgres Schema & RLS Policies
-- Paste this script into your Supabase Dashboard -> SQL Editor -> Run
-- =============================================================================

create extension if not exists pgcrypto;

-- 1. Student Profiles
create table if not exists public.profiles (
    user_id uuid primary key references auth.users(id) on delete cascade,
    student_name text not null default 'Engineering Scholar',
    college text not null default '',
    department text not null default 'Computer Science & Engineering',
    semester text not null default 'Sem 5',
    streak_days integer not null default 1 check (streak_days >= 0),
    daily_goal_target integer not null default 5 check (daily_goal_target between 1 and 50),
    created_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint,
    updated_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint
);

alter table public.profiles enable row level security;

drop policy if exists "Users can view own profile" on public.profiles;
create policy "Users can view own profile"
    on public.profiles for select
    using (auth.uid() = user_id);

drop policy if exists "Users can insert own profile" on public.profiles;
create policy "Users can insert own profile"
    on public.profiles for insert
    with check (auth.uid() = user_id);

drop policy if exists "Users can update own profile" on public.profiles;
create policy "Users can update own profile"
    on public.profiles for update
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 2. Study Notes Vault
create table if not exists public.study_notes (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    title text not null,
    subject text not null,
    semester text not null default 'Sem 5',
    content text not null default '',
    key_formulas text not null default '',
    pdf_uri text,
    pdf_display_name text,
    ai_summary text,
    created_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint,
    updated_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint
);

create index if not exists idx_study_notes_user_updated
    on public.study_notes (user_id, updated_at_millis desc);

alter table public.study_notes enable row level security;

drop policy if exists "Users manage own study notes" on public.study_notes;
create policy "Users manage own study notes"
    on public.study_notes for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 3. Exam Plans & 5-Unit Syllabus Tracker
create table if not exists public.exam_plans (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    subject text not null,
    exam_date_millis bigint not null,
    target_grade text not null default 'A+',
    semester text not null default 'Sem 5',
    unit1_done boolean not null default false,
    unit2_done boolean not null default false,
    unit3_done boolean not null default false,
    unit4_done boolean not null default false,
    unit5_done boolean not null default false,
    unit_names text[] not null default array[
        'Unit 1: Fundamentals',
        'Unit 2: Core Theory',
        'Unit 3: Design & Analysis',
        'Unit 4: Advanced Systems',
        'Unit 5: Applications & Case Studies'
    ],
    created_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint,
    updated_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint
);

create index if not exists idx_exam_plans_user_date
    on public.exam_plans (user_id, exam_date_millis asc);

alter table public.exam_plans enable row level security;

drop policy if exists "Users manage own exam plans" on public.exam_plans;
create policy "Users manage own exam plans"
    on public.exam_plans for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 4. Daily Revision Checklist Tasks
create table if not exists public.revision_tasks (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    title text not null,
    subject text not null default '',
    completed boolean not null default false,
    created_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint,
    updated_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint
);

create index if not exists idx_revision_tasks_user_created
    on public.revision_tasks (user_id, created_at_millis desc);

alter table public.revision_tasks enable row level security;

drop policy if exists "Users manage own revision tasks" on public.revision_tasks;
create policy "Users manage own revision tasks"
    on public.revision_tasks for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);

-- 5. Practice Quiz Analytics & Weak-Topic Radar
create table if not exists public.quiz_results (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    subject text not null,
    topic text not null,
    difficulty text not null default 'University Exam',
    correct_count integer not null default 0 check (correct_count >= 0),
    total_count integer not null default 5 check (total_count >= 1),
    weak_topics text[] not null default array[]::text[],
    created_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint,
    updated_at_millis bigint not null default (extract(epoch from now()) * 1000)::bigint
);

create index if not exists idx_quiz_results_user_created
    on public.quiz_results (user_id, created_at_millis desc);

alter table public.quiz_results enable row level security;

drop policy if exists "Users manage own quiz results" on public.quiz_results;
create policy "Users manage own quiz results"
    on public.quiz_results for all
    using (auth.uid() = user_id)
    with check (auth.uid() = user_id);
