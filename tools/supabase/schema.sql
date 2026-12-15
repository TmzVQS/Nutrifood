-- Nutrifood : recettes partagées par les utilisateurs.
-- À coller une fois dans Supabase › SQL Editor › New query › Run.
-- Comptes : Authentication › Providers › Email (activé par défaut). Le pseudo est gardé dans « profiles ».

create table if not exists public.profiles (
  id uuid primary key references auth.users on delete cascade,
  pseudo text not null unique check (char_length(pseudo) between 3 and 24),
  created_at timestamptz not null default now()
);

create table if not exists public.recipes (
  id uuid primary key default gen_random_uuid(),
  author uuid not null default auth.uid() references public.profiles on delete cascade,
  pseudo text not null,
  title text not null check (char_length(title) between 2 and 120),
  data jsonb not null check (octet_length(data::text) < 40000),   -- la recette (même format que l'appli)
  photo text,                                                       -- adresse publique de la photo
  reports int not null default 0,
  hidden boolean not null default false,                            -- masquée après 3 signalements
  created_at timestamptz not null default now()
);
create index if not exists recipes_recent on public.recipes (created_at desc) where not hidden;

create table if not exists public.reports (
  recipe uuid references public.recipes on delete cascade,
  reporter uuid not null default auth.uid() references auth.users on delete cascade,
  reason text check (char_length(reason) <= 300),
  created_at timestamptz not null default now(),
  primary key (recipe, reporter)
);

alter table public.profiles enable row level security;
alter table public.recipes enable row level security;
alter table public.reports enable row level security;

-- Profils : lisibles par tous, chacun crée le sien
drop policy if exists "profils lisibles" on public.profiles;
create policy "profils lisibles" on public.profiles for select using (true);
drop policy if exists "mon profil" on public.profiles;
create policy "mon profil" on public.profiles for insert with check (id = auth.uid());

-- Recettes : visibles si non masquées (ou à soi), écrites et supprimées par leur auteur
drop policy if exists "recettes visibles" on public.recipes;
create policy "recettes visibles" on public.recipes for select using (not hidden or author = auth.uid());
drop policy if exists "publier" on public.recipes;
create policy "publier" on public.recipes for insert with check (
  author = auth.uid() and pseudo = (select p.pseudo from public.profiles p where p.id = auth.uid()) and reports = 0 and not hidden);
drop policy if exists "modifier la mienne" on public.recipes;
create policy "modifier la mienne" on public.recipes for update using (author = auth.uid()) with check (author = auth.uid());
drop policy if exists "supprimer la mienne" on public.recipes;
create policy "supprimer la mienne" on public.recipes for delete using (author = auth.uid());

-- Signalements : un par personne et par recette ; à 3, la recette est masquée
drop policy if exists "signaler" on public.reports;
create policy "signaler" on public.reports for insert with check (reporter = auth.uid());

create or replace function public.count_report() returns trigger language plpgsql security definer set search_path = public as $$
begin
  update public.recipes set reports = reports + 1, hidden = (reports + 1 >= 3) where id = new.recipe;
  return new;
end $$;
drop trigger if exists on_report on public.reports;
create trigger on_report after insert on public.reports for each row execute function public.count_report();

-- L'auteur ne peut pas remettre à zéro ses signalements
create or replace function public.keep_reports() returns trigger language plpgsql as $$
begin
  -- Seul le déclencheur des signalements (appel imbriqué) peut les changer
  if pg_trigger_depth() < 2 then new.reports := old.reports; new.hidden := old.hidden; end if;
  return new;
end $$;
drop trigger if exists keep_reports on public.recipes;
create trigger keep_reports before update on public.recipes for each row execute function public.keep_reports();

-- Photos : dossier « photos », lisible par tous ; chacun écrit dans son propre sous-dossier (son id), 300 Ko au plus
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('photos', 'photos', true, 300000, array['image/jpeg'])
on conflict (id) do update set public = true, file_size_limit = 300000, allowed_mime_types = array['image/jpeg'];
drop policy if exists "photo à soi" on storage.objects;
create policy "photo à soi" on storage.objects for insert to authenticated
  with check (bucket_id = 'photos' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists "supprimer ma photo" on storage.objects;
create policy "supprimer ma photo" on storage.objects for delete to authenticated
  using (bucket_id = 'photos' and (storage.foldername(name))[1] = auth.uid()::text);

-- ---------------------------------------------------------------------------------------------------------------
-- Mes données sur le serveur (facultatif, choisi par chaque utilisateur) : placard, journal, courses, semaine,
-- poids, profil, mes recettes… Une ligne par compte, au format du fichier de sauvegarde de l'appli.
-- Lisible et modifiable par son seul propriétaire ; supprimée avec le compte.
create table if not exists public.user_data (
  id uuid primary key default auth.uid() references auth.users on delete cascade,
  data jsonb not null check (octet_length(data::text) < 8000000),
  device text check (char_length(device) <= 60),
  updated_at timestamptz not null default now()
);
alter table public.user_data enable row level security;
drop policy if exists "mes données : lire" on public.user_data;
create policy "mes données : lire" on public.user_data for select using (id = auth.uid());
drop policy if exists "mes données : créer" on public.user_data;
create policy "mes données : créer" on public.user_data for insert with check (id = auth.uid());
drop policy if exists "mes données : modifier" on public.user_data;
create policy "mes données : modifier" on public.user_data for update using (id = auth.uid()) with check (id = auth.uid());
drop policy if exists "mes données : supprimer" on public.user_data;
create policy "mes données : supprimer" on public.user_data for delete using (id = auth.uid());

-- Supprimer son compte : profil, recettes publiées, signalements et données partent avec lui
-- (le site efface d'abord ses photos par l'API de stockage : Supabase interdit de les effacer en SQL)
create or replace function public.delete_my_account() returns void language plpgsql security definer set search_path = public, auth as $$
begin
  if auth.uid() is null then raise exception 'non connecté'; end if;
  delete from auth.users where id = auth.uid();
end $$;
revoke all on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;
