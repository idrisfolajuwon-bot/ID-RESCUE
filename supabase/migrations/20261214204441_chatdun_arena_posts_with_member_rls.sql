create table public.chatdun_arena_posts (
  id uuid primary key default gen_random_uuid(),
  space_id uuid not null references public.chatdun_arena_spaces(id) on delete cascade,
  author_id uuid not null references auth.users(id) on delete cascade,
  body text not null check (char_length(btrim(body)) between 1 and 2000),
  created_at timestamptz not null default now()
);

create index chatdun_arena_posts_space_created_idx
  on public.chatdun_arena_posts (space_id, created_at desc);

create index chatdun_arena_posts_author_idx
  on public.chatdun_arena_posts (author_id);

alter table public.chatdun_arena_posts enable row level security;

grant select, insert on public.chatdun_arena_posts to authenticated;

create policy "CHATDUN circle members read posts"
  on public.chatdun_arena_posts
  for select
  to authenticated
  using (
    exists (
      select 1
      from public.chatdun_arena_members m
      where m.space_id = chatdun_arena_posts.space_id
        and m.user_id = (select auth.uid())
    )
  );

create policy "CHATDUN circle members create own posts"
  on public.chatdun_arena_posts
  for insert
  to authenticated
  with check (
    author_id = (select auth.uid())
    and exists (
      select 1
      from public.chatdun_arena_members m
      where m.space_id = chatdun_arena_posts.space_id
        and m.user_id = (select auth.uid())
    )
  );

do $$
begin
  if exists (select 1 from pg_publication where pubname = 'supabase_realtime')
     and not exists (
       select 1 from pg_publication_tables
       where pubname = 'supabase_realtime'
         and schemaname = 'public'
         and tablename = 'chatdun_arena_posts'
     ) then
    alter publication supabase_realtime add table public.chatdun_arena_posts;
  end if;
end
$$;
