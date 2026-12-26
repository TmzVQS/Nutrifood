-- =====================================================================================================================
-- Nutrifood : base de données des comptes et des recettes partagées (Supabase).
-- À coller dans Supabase › SQL Editor › New query › Run. Peut être relancé sans risque (ne recrée que ce qui manque,
-- met à jour fonctions, règles et vues).
--
--   Comptes         auth.users (Supabase : e-mail, mot de passe chiffré, validation, mot de passe perdu)
--                   + profiles (pseudo, rôle, conditions acceptées, bannissement, dernière visite)
--   Connexions      login_events (IP, navigateur, date ; effacées après 12 mois)
--   Recettes        recipes (+ recipe_photos, recipe_likes, recipe_ratings, recipe_comments)
--   Modération      reports (signalements), moderation_log (qui a fait quoi)
--   Mes données     user_data (copie facultative des données de l'appli) + user_data_history (5 dernières versions)
--   Vue de lecture  recipe_cards (une recette au format de l'appli, avec pseudo, photos, j'aime, notes)
-- =====================================================================================================================

create extension if not exists pgcrypto with schema extensions;
create extension if not exists unaccent with schema extensions;

-- Recherche en français sans tenir compte des accents (« creme » trouve « crème », « poulets » trouve « poulet »)
do $$ begin
  if not exists (select 1 from pg_ts_config where cfgname = 'fr' and cfgnamespace = 'public'::regnamespace) then
    create text search configuration public.fr (copy = pg_catalog.french);
    alter text search configuration public.fr alter mapping for hword, hword_part, word with extensions.unaccent, french_stem;
  end if;
end $$;

-- Version des conditions d'utilisation en vigueur (à augmenter quand le texte de web/confidentialite.html change)
create or replace function public.terms_version() returns int language sql immutable as $$ select 1 $$;

-- ---------------------------------------------------------------------------------------------------- comptes

create table if not exists public.profiles (
  id uuid primary key references auth.users on delete cascade,
  pseudo text not null check (char_length(pseudo) between 3 and 24),
  role text not null default 'user' check (role in ('user', 'moderator', 'admin')),
  bio text check (char_length(bio) <= 300),
  avatar text check (avatar like 'https://%'),
  terms_version int,
  terms_accepted_at timestamptz,
  banned_until timestamptz,
  ban_reason text check (char_length(ban_reason) <= 300),
  last_seen_at timestamptz,
  created_at timestamptz not null default now()
);
create unique index if not exists profiles_pseudo_ci on public.profiles (lower(pseudo));

create or replace function public.is_staff() returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from profiles where id = auth.uid() and role in ('moderator', 'admin'))
$$;
create or replace function public.is_admin() returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from profiles where id = auth.uid() and role = 'admin')
$$;
-- Peut publier, commenter, noter : un profil, des conditions acceptées, pas de bannissement en cours
create or replace function public.can_post() returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from profiles where id = auth.uid() and terms_version is not null and (banned_until is null or banned_until < now()))
$$;

-- Pseudo sans caractères invisibles ni balises (deux pseudos qui se ressemblent à l'œil : usurpation), espaces simples
create or replace function public.clean_pseudo(p text) returns text language sql immutable as $$
  select trim(regexp_replace(regexp_replace(coalesce(p, ''), U&'[<>"&\0001-\001F\007F-\009F\00AD\200B-\200F\2028-\202E\2060-\206F\FEFF]', '', 'g'), '\s+', ' ', 'g'))
$$;
-- Noms qui feraient croire à un message officiel : réservés aux administrateurs
create or replace function public.reserved_pseudo(p text) returns boolean language sql immutable as $$
  select lower(p) ~ '(admin|mod[eé]rat|nutrifood|support)'
$$;

-- Le profil est créé avec le compte, d'après le pseudo et l'acceptation des conditions envoyés à l'inscription
create or replace function public.handle_new_user() returns trigger language plpgsql security definer set search_path = public as $$
declare
  p text := trim(left(public.clean_pseudo(new.raw_user_meta_data ->> 'pseudo'), 24));
  t int := nullif(new.raw_user_meta_data ->> 'terms', '')::int;
begin
  if char_length(p) < 3 or public.reserved_pseudo(p) then p := 'cuisinier-' || left(new.id::text, 6); end if;
  if exists (select 1 from profiles where lower(pseudo) = lower(p)) then p := left(p, 19) || '-' || left(new.id::text, 4); end if;
  insert into profiles (id, pseudo, terms_version, terms_accepted_at) values (new.id, p, t, case when t is not null then now() end)
  on conflict (id) do nothing;
  return new;
end $$;
drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created after insert on auth.users for each row execute function public.handle_new_user();

-- Chacun modifie son profil, sauf son rôle et son bannissement (réservés à la modération)
create or replace function public.protect_profile() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if tg_op = 'INSERT' then
    -- Profil créé par l'appli elle-même (compte sans profil) : toujours simple membre, jamais un rôle choisi par l'appelant
    if auth.uid() is not null then
      new.role := 'user'; new.banned_until := null; new.ban_reason := null; new.terms_version := null; new.terms_accepted_at := null; new.created_at := now();
      new.pseudo := public.clean_pseudo(new.pseudo);
    end if;
    return new;
  end if;
  if auth.uid() is not null and new.pseudo is distinct from old.pseudo then
    new.pseudo := public.clean_pseudo(new.pseudo);
    if public.reserved_pseudo(new.pseudo) and not public.is_admin() then raise exception 'Réservé : choisis un autre pseudo'; end if;
  end if;
  -- auth.uid() vide = modification depuis le tableau de bord Supabase (propriétaire du projet) : autorisée
  if auth.uid() is not null and not public.is_admin() then new.role := old.role; end if;
  if auth.uid() is not null and not public.is_staff() then new.banned_until := old.banned_until; new.ban_reason := old.ban_reason; end if;
  new.created_at := old.created_at;
  return new;
end $$;
drop trigger if exists protect_profile on public.profiles;
create trigger protect_profile before insert or update on public.profiles for each row execute function public.protect_profile();

alter table public.profiles enable row level security;
drop policy if exists "profils lisibles" on public.profiles;
create policy "profils lisibles" on public.profiles for select using (true);
drop policy if exists "mon profil" on public.profiles;
create policy "mon profil" on public.profiles for insert with check (id = auth.uid());
drop policy if exists "modifier mon profil" on public.profiles;
create policy "modifier mon profil" on public.profiles for update using (id = auth.uid()) with check (id = auth.uid());
-- Rôles, bannissements, conditions et dernière visite ne sont pas publics : colonnes cachées aux autres
revoke select on public.profiles from anon, authenticated;
grant select (id, pseudo, bio, avatar) on public.profiles to anon, authenticated;
-- La suspension passe seulement par ban_user (vérifiée et notée dans le journal), jamais par une écriture directe
revoke insert, update on public.profiles from anon, authenticated;
grant insert (id, pseudo) on public.profiles to authenticated;
grant update (pseudo, bio, avatar, terms_version, terms_accepted_at) on public.profiles to authenticated;

-- Mon profil complet (avec mes propres réglages)
create or replace function public.my_profile() returns setof public.profiles language sql stable security definer set search_path = public as $$
  select * from profiles where id = auth.uid()
$$;

-- Accepter une nouvelle version des conditions
create or replace function public.accept_terms() returns void language sql security definer set search_path = public as $$
  update profiles set terms_version = public.terms_version(), terms_accepted_at = now() where id = auth.uid()
$$;

-- ---------------------------------------------------------------------------------------------------- connexions

create table if not exists public.login_events (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users on delete cascade,
  kind text not null check (kind in ('signup', 'login', 'open')),
  ip inet,
  user_agent text check (char_length(user_agent) <= 300),
  client text check (char_length(client) <= 40),
  created_at timestamptz not null default now()
);
create index if not exists login_events_user on public.login_events (user_id, created_at desc);
alter table public.login_events enable row level security;
drop policy if exists "mes connexions" on public.login_events;
create policy "mes connexions" on public.login_events for select using (user_id = auth.uid() or public.is_admin());

-- Appelé par l'appli et le site après une connexion (et à l'ouverture, au plus une fois par heure).
-- L'IP est lue côté serveur dans la requête (jamais envoyée par l'appli). La première fois = inscription.
create or replace function public.note_connexion(kind text, client text default null) returns void
language plpgsql security definer set search_path = public as $$
declare
  h json := coalesce(nullif(current_setting('request.headers', true), ''), '{}')::json;
  raw_ip text := coalesce(h ->> 'cf-connecting-ip', split_part(h ->> 'x-forwarded-for', ',', 1), h ->> 'x-real-ip');
  ip_addr inet;
  k text := kind;
begin
  if auth.uid() is null then return; end if;
  begin ip_addr := nullif(trim(raw_ip), '')::inet; exception when others then ip_addr := null; end;
  if not exists (select 1 from login_events where user_id = auth.uid()) then k := 'signup';
  elsif k = 'open' and exists (select 1 from login_events where user_id = auth.uid() and created_at > now() - interval '1 hour') then
    update profiles set last_seen_at = now() where id = auth.uid();
    return;
  end if;
  if k not in ('signup', 'login', 'open') then k := 'login'; end if;
  -- 20 lignes par heure et par compte au plus : personne ne remplit la base en appelant en boucle
  if (select count(*) from login_events where user_id = auth.uid() and created_at > now() - interval '1 hour') >= 20 then return; end if;
  insert into login_events (user_id, kind, ip, user_agent, client) values (auth.uid(), k, ip_addr, left(h ->> 'user-agent', 300), left(client, 40));
  update profiles set last_seen_at = now() where id = auth.uid();
end $$;
revoke all on function public.note_connexion(text, text) from public, anon;
grant execute on function public.note_connexion(text, text) to authenticated;

drop view if exists public.admin_accounts;   -- ancienne version ; la liste des comptes est la fonction admin_accounts(), plus bas

-- ---------------------------------------------------------------------------------------------------- recettes

-- Texte cherchable d'une recette : titre (poids fort), cuisine et étiquettes, ingrédients, description
create or replace function public.recipe_tsv(title text, kind text, cuisine text, tags text[], ingredients jsonb, description text) returns tsvector
language sql immutable as $$
  select setweight(to_tsvector('public.fr'::regconfig, coalesce(title, '')), 'A') ||
    setweight(to_tsvector('public.fr'::regconfig, coalesce(cuisine, '') || ' ' || coalesce(kind, '') || ' ' || coalesce(array_to_string(tags, ' '), '')), 'B') ||
    setweight(to_tsvector('public.fr'::regconfig, coalesce(jsonb_path_query_array(ingredients, '$[*].x')::text, '')), 'C') ||
    setweight(to_tsvector('public.fr'::regconfig, coalesce(description, '')), 'D')
$$;

create table if not exists public.recipes (
  id uuid primary key default gen_random_uuid(),
  author uuid not null default auth.uid() references public.profiles on delete cascade,
  title text not null check (char_length(title) between 2 and 120),
  description text check (char_length(description) <= 2000),
  servings int check (servings between 1 and 100),
  minutes int check (minutes between 1 and 2880),
  kind text check (char_length(kind) <= 40),
  cuisine text check (char_length(cuisine) <= 40),
  tags text[] not null default '{}' check (cardinality(tags) <= 12),
  lang text not null default 'fr' check (char_length(lang) between 2 and 5),
  -- Ingrédients et étapes au format de l'appli : [{"x": "200 g de farine", "k": […]} | {"h": "Pâte"}], ["Étape…" | {"h": "…"}]
  ingredients jsonb not null default '[]' check (jsonb_typeof(ingredients) = 'array' and octet_length(ingredients::text) < 30000),
  steps jsonb not null default '[]' check (jsonb_typeof(steps) = 'array' and octet_length(steps::text) < 40000),
  tips text[] not null default '{}' check (cardinality(tips) <= 20),
  source text check (char_length(source) <= 300),
  status text not null default 'published' check (status in ('draft', 'published', 'hidden', 'removed')),
  reports int not null default 0,
  edits int not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  search tsvector generated always as (public.recipe_tsv(title, kind, cuisine, tags, ingredients, description)) stored
);
create index if not exists recipes_recent on public.recipes (created_at desc) where status = 'published';
create index if not exists recipes_author on public.recipes (author, created_at desc);
create index if not exists recipes_search on public.recipes using gin (search);

create table if not exists public.recipe_photos (
  id uuid primary key default gen_random_uuid(),
  recipe uuid not null references public.recipes on delete cascade,
  author uuid not null default auth.uid() references public.profiles on delete cascade,
  path text not null unique check (path ~ '^[0-9a-f-]{36}/[0-9a-zA-Z._-]+\.jpg$'),   -- « <id du compte>/<nom>.jpg » dans le stockage « photos »
  position int not null default 0,
  width int, height int,
  created_at timestamptz not null default now()
);
create index if not exists recipe_photos_recipe on public.recipe_photos (recipe, position);

create table if not exists public.recipe_likes (
  recipe uuid not null references public.recipes on delete cascade,
  user_id uuid not null default auth.uid() references public.profiles on delete cascade,
  created_at timestamptz not null default now(),
  primary key (recipe, user_id)
);
create index if not exists recipe_likes_user on public.recipe_likes (user_id, created_at desc);

create table if not exists public.recipe_ratings (
  recipe uuid not null references public.recipes on delete cascade,
  user_id uuid not null default auth.uid() references public.profiles on delete cascade,
  stars int not null check (stars between 1 and 5),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  primary key (recipe, user_id)
);

create table if not exists public.recipe_comments (
  id uuid primary key default gen_random_uuid(),
  recipe uuid not null references public.recipes on delete cascade,
  author uuid not null default auth.uid() references public.profiles on delete cascade,
  body text not null check (char_length(trim(body)) between 1 and 1000),
  status text not null default 'visible' check (status in ('visible', 'hidden', 'removed')),
  reports int not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists recipe_comments_recipe on public.recipe_comments (recipe, created_at);

-- Une recette est visible si publiée (ou si c'est la mienne, ou pour la modération)
create or replace function public.recipe_visible(r uuid) returns boolean language sql stable security definer set search_path = public as $$
  select exists (select 1 from recipes where id = r and (status = 'published' or author = auth.uid() or public.is_staff()))
$$;

-- Garde-fous : l'auteur ne remet pas à zéro les signalements et ne republie pas ce que la modération a masqué
create or replace function public.protect_recipe() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if tg_op = 'INSERT' then
    if auth.uid() is not null and (select count(*) from recipes where author = auth.uid() and created_at > now() - interval '1 day') >= 50 then
      raise exception 'Trop de recettes publiées aujourd''hui : réessaie demain';
    end if;
    new.reports := 0; new.edits := 0; new.created_at := now(); new.updated_at := now();
    if new.status not in ('draft', 'published') then new.status := 'published'; end if;
    return new;
  end if;
  if pg_trigger_depth() < 2 and auth.uid() is not null and not public.is_staff() then
    new.reports := old.reports;
    if old.status in ('hidden', 'removed') or new.status not in ('draft', 'published') then new.status := old.status; end if;
  end if;
  new.author := old.author; new.created_at := old.created_at;
  if (new.title, new.description, new.ingredients, new.steps) is distinct from (old.title, old.description, old.ingredients, old.steps) then
    new.edits := old.edits + 1; new.updated_at := now();
  end if;
  return new;
end $$;
drop trigger if exists protect_recipe on public.recipes;
create trigger protect_recipe before insert or update on public.recipes for each row execute function public.protect_recipe();

create or replace function public.protect_comment() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if tg_op = 'INSERT' then
    if auth.uid() is not null and (select count(*) from recipe_comments where author = auth.uid() and created_at > now() - interval '1 hour') >= 40 then
      raise exception 'Trop de commentaires en peu de temps : réessaie plus tard';
    end if;
    new.reports := 0; new.status := 'visible'; new.created_at := now(); new.updated_at := now(); return new; end if;
  if pg_trigger_depth() < 2 and auth.uid() is not null and not public.is_staff() then
    new.reports := old.reports; new.status := case when old.status = 'visible' and new.status = 'removed' then 'removed' else old.status end;
  end if;
  new.author := old.author; new.recipe := old.recipe; new.created_at := old.created_at;
  -- La modération masque un commentaire, elle ne réécrit pas ce que quelqu'un a dit
  if auth.uid() is not null and auth.uid() is distinct from old.author then new.body := old.body; end if;
  if new.body is distinct from old.body then new.updated_at := now(); end if;
  return new;
end $$;
drop trigger if exists protect_comment on public.recipe_comments;
create trigger protect_comment before insert or update on public.recipe_comments for each row execute function public.protect_comment();

create or replace function public.touch_rating() returns trigger language plpgsql as $$
begin new.recipe := old.recipe; new.user_id := old.user_id; new.updated_at := now(); return new; end $$;   -- une note ne change pas de recette
drop trigger if exists touch_rating on public.recipe_ratings;
create trigger touch_rating before update on public.recipe_ratings for each row execute function public.touch_rating();

alter table public.recipes enable row level security;
alter table public.recipe_photos enable row level security;
alter table public.recipe_likes enable row level security;
alter table public.recipe_ratings enable row level security;
alter table public.recipe_comments enable row level security;

drop policy if exists "recettes visibles" on public.recipes;
create policy "recettes visibles" on public.recipes for select using (status = 'published' or author = auth.uid() or public.is_staff());
drop policy if exists "publier" on public.recipes;
create policy "publier" on public.recipes for insert with check (author = auth.uid() and public.can_post());
drop policy if exists "modifier la mienne" on public.recipes;
create policy "modifier la mienne" on public.recipes for update using ((author = auth.uid() and public.can_post()) or public.is_staff());
drop policy if exists "supprimer la mienne" on public.recipes;
create policy "supprimer la mienne" on public.recipes for delete using (author = auth.uid() or public.is_admin());

drop policy if exists "photos visibles" on public.recipe_photos;
create policy "photos visibles" on public.recipe_photos for select using (public.recipe_visible(recipe));
drop policy if exists "ajouter une photo" on public.recipe_photos;
create policy "ajouter une photo" on public.recipe_photos for insert with check (
  author = auth.uid() and public.can_post() and split_part(path, '/', 1) = auth.uid()::text
  and exists (select 1 from public.recipes r where r.id = recipe and r.author = auth.uid())
  and (select count(*) from public.recipe_photos p where p.recipe = recipe_photos.recipe) < 6);
drop policy if exists "ranger mes photos" on public.recipe_photos;
create policy "ranger mes photos" on public.recipe_photos for update using (author = auth.uid()) with check (author = auth.uid());
drop policy if exists "retirer une photo" on public.recipe_photos;
create policy "retirer une photo" on public.recipe_photos for delete using (author = auth.uid() or public.is_staff());

drop policy if exists "j'aime visibles" on public.recipe_likes;
create policy "j'aime visibles" on public.recipe_likes for select using (user_id = auth.uid());   -- les totaux passent par recipe_likes_count
drop policy if exists "aimer" on public.recipe_likes;
create policy "aimer" on public.recipe_likes for insert with check (user_id = auth.uid() and public.recipe_visible(recipe));
drop policy if exists "ne plus aimer" on public.recipe_likes;
create policy "ne plus aimer" on public.recipe_likes for delete using (user_id = auth.uid());

drop policy if exists "notes visibles" on public.recipe_ratings;
create policy "notes visibles" on public.recipe_ratings for select using (user_id = auth.uid());
drop policy if exists "noter" on public.recipe_ratings;
create policy "noter" on public.recipe_ratings for insert with check (
  user_id = auth.uid() and public.can_post() and public.recipe_visible(recipe)
  and not exists (select 1 from public.recipes r where r.id = recipe and r.author = auth.uid()));
drop policy if exists "changer ma note" on public.recipe_ratings;
create policy "changer ma note" on public.recipe_ratings for update using (user_id = auth.uid() and public.can_post()) with check (user_id = auth.uid() and public.can_post());
drop policy if exists "retirer ma note" on public.recipe_ratings;
create policy "retirer ma note" on public.recipe_ratings for delete using (user_id = auth.uid());

drop policy if exists "commentaires visibles" on public.recipe_comments;
create policy "commentaires visibles" on public.recipe_comments for select using (
  (status = 'visible' and public.recipe_visible(recipe)) or author = auth.uid() or public.is_staff());
drop policy if exists "commenter" on public.recipe_comments;
create policy "commenter" on public.recipe_comments for insert with check (author = auth.uid() and public.can_post() and public.recipe_visible(recipe));
drop policy if exists "modifier mon commentaire" on public.recipe_comments;
create policy "modifier mon commentaire" on public.recipe_comments for update using ((author = auth.uid() and public.can_post()) or public.is_staff());
drop policy if exists "supprimer mon commentaire" on public.recipe_comments;
create policy "supprimer mon commentaire" on public.recipe_comments for delete using (author = auth.uid() or public.is_staff());

-- Publier ou modifier depuis l'appli : la recette au format de l'appli (« t », « i », « s »…), découpée ici en colonnes
create or replace function public.recipe_columns(d jsonb) returns table (
  title text, description text, servings int, minutes int, kind text, cuisine text, tags text[], lang text,
  ingredients jsonb, steps jsonb, tips text[], source text)
language sql immutable as $$
  select left(trim(d ->> 't'), 120), nullif(left(d ->> 'd', 2000), ''),
    case when (d ->> 'n') ~ '^\d{1,3}$' and (d ->> 'n')::int between 1 and 100 then (d ->> 'n')::int end,
    case when (d ->> 'min') ~ '^\d{1,4}$' and (d ->> 'min')::int between 1 and 2880 then (d ->> 'min')::int end,
    left(d -> 'k' ->> 0, 40), left(d -> 'o' ->> 0, 40),
    coalesce((select array_agg(left(v, 40)) from (select jsonb_array_elements_text(case when jsonb_typeof(d -> 'tg') = 'array' then d -> 'tg' else '[]' end) v limit 12) x), '{}'),
    coalesce(nullif(left(d ->> 'lang', 5), ''), 'fr'),
    case when jsonb_typeof(d -> 'i') = 'array' then d -> 'i' else '[]' end,
    case when jsonb_typeof(d -> 's') = 'array' then d -> 's' else '[]' end,
    coalesce((select array_agg(left(v, 500)) from (select jsonb_array_elements_text(case when jsonb_typeof(d -> 'tip') = 'array' then d -> 'tip' else '[]' end) v limit 20) x), '{}'),
    nullif(left(d ->> 'src', 300), '')
$$;

create or replace function public.publish_recipe(data jsonb, draft boolean default false) returns uuid
language plpgsql security invoker set search_path = public as $$
declare new_id uuid;
begin
  insert into recipes (title, description, servings, minutes, kind, cuisine, tags, lang, ingredients, steps, tips, source, status)
  select c.*, case when draft then 'draft' else 'published' end from public.recipe_columns(data) c
  returning id into new_id;
  return new_id;
end $$;

create or replace function public.update_recipe(recipe_id uuid, data jsonb, draft boolean default null) returns void
language plpgsql security invoker set search_path = public as $$
begin
  update recipes r set (title, description, servings, minutes, kind, cuisine, tags, lang, ingredients, steps, tips, source) =
    (select c.title, c.description, c.servings, c.minutes, c.kind, c.cuisine, c.tags, c.lang, c.ingredients, c.steps, c.tips, c.source from public.recipe_columns(data) c),
    status = case when draft is null then r.status when draft then 'draft' else 'published' end
  where r.id = recipe_id;
  if not found then raise exception 'Recette introuvable ou pas à toi'; end if;
end $$;
grant execute on function public.publish_recipe(jsonb, boolean), public.update_recipe(uuid, jsonb, boolean) to authenticated;

-- Totaux publics d'une recette, sans dire qui a aimé ou noté (ces tables ne sont lisibles que par leur auteur)
create or replace function public.recipe_likes_count(r uuid) returns int language sql stable security definer set search_path = public as $$
  select count(*)::int from recipe_likes where recipe = r
$$;
create or replace function public.recipe_ratings_count(r uuid) returns int language sql stable security definer set search_path = public as $$
  select count(*)::int from recipe_ratings where recipe = r
$$;
create or replace function public.recipe_ratings_mean(r uuid) returns numeric language sql stable security definer set search_path = public as $$
  select round(avg(stars)::numeric, 1) from recipe_ratings where recipe = r
$$;
grant execute on function public.recipe_likes_count(uuid), public.recipe_ratings_count(uuid), public.recipe_ratings_mean(uuid) to anon, authenticated;

-- Lecture : une recette prête pour l'appli (même format que ses recettes), avec auteur, photos, j'aime, notes
create or replace view public.recipe_cards with (security_invoker = true) as
  select r.id, r.author, p.pseudo, r.status, r.created_at, r.updated_at, r.search, r.kind, r.cuisine, r.lang,
    jsonb_strip_nulls(jsonb_build_object(
      't', r.title, 'd', r.description, 'n', r.servings, 'min', r.minutes,
      'k', case when r.kind is not null then jsonb_build_array(r.kind) end,
      'o', case when r.cuisine is not null then jsonb_build_array(r.cuisine) end,
      'tg', case when cardinality(r.tags) > 0 then to_jsonb(r.tags) end,
      'tip', case when cardinality(r.tips) > 0 then to_jsonb(r.tips) end,
      'src', r.source, 'i', r.ingredients, 's', r.steps)) as data,
    coalesce((select array_agg(ph.path order by ph.position, ph.created_at) from public.recipe_photos ph where ph.recipe = r.id), '{}') as photos,
    public.recipe_likes_count(r.id) as likes,
    public.recipe_ratings_mean(r.id) as rating,
    public.recipe_ratings_count(r.id) as ratings,
    (select count(*) from public.recipe_comments c where c.recipe = r.id and c.status = 'visible')::int as comments,
    exists (select 1 from public.recipe_likes l where l.recipe = r.id and l.user_id = auth.uid()) as liked,
    (select stars from public.recipe_ratings t where t.recipe = r.id and t.user_id = auth.uid()) as my_stars
  from public.recipes r join public.profiles p on p.id = r.author;
grant select on public.recipe_cards to anon, authenticated;

create or replace view public.comment_cards with (security_invoker = true) as
  select c.id, c.recipe, c.author, p.pseudo, c.body, c.status, c.created_at, c.updated_at
  from public.recipe_comments c join public.profiles p on p.id = c.author;
grant select on public.comment_cards to anon, authenticated;

-- ---------------------------------------------------------------------------------------------------- modération

create table if not exists public.reports (
  id uuid primary key default gen_random_uuid(),
  recipe uuid references public.recipes on delete cascade,
  comment uuid references public.recipe_comments on delete cascade,
  reporter uuid not null default auth.uid() references auth.users on delete cascade,
  reason text check (char_length(reason) <= 300),
  created_at timestamptz not null default now(),
  handled_at timestamptz,
  handled_by uuid references auth.users on delete set null,
  check ((recipe is null) <> (comment is null))
);
create unique index if not exists reports_once_recipe on public.reports (recipe, reporter) where recipe is not null;
create unique index if not exists reports_once_comment on public.reports (comment, reporter) where comment is not null;

create table if not exists public.moderation_log (
  id bigint generated always as identity primary key,
  at timestamptz not null default now(),
  moderator uuid references auth.users on delete set null,   -- vide = automatique (3 signalements)
  action text not null check (action in ('hide', 'restore', 'remove', 'ban', 'unban', 'role')),
  target_type text not null check (target_type in ('recipe', 'comment', 'user')),
  target_id uuid not null,
  reason text check (char_length(reason) <= 300)
);

alter table public.reports enable row level security;
alter table public.moderation_log enable row level security;
drop policy if exists "signaler" on public.reports;
create policy "signaler" on public.reports for insert with check (
  reporter = auth.uid() and handled_at is null and handled_by is null and public.can_post()
  and (recipe is null or public.recipe_visible(recipe))
  and (select count(*) from public.reports x where x.reporter = auth.uid() and x.created_at > now() - interval '1 day') < 30);
drop policy if exists "signalements : modération" on public.reports;
create policy "signalements : modération" on public.reports for select using (public.is_staff() or reporter = auth.uid());
drop policy if exists "signalements : traiter" on public.reports;
create policy "signalements : traiter" on public.reports for update using (public.is_staff());
drop policy if exists "journal de modération" on public.moderation_log;
create policy "journal de modération" on public.moderation_log for select using (public.is_staff());

-- 3 signalements : la recette ou le commentaire est masqué en attendant la modération
create or replace function public.count_report() returns trigger language plpgsql security definer set search_path = public as $$
declare n int;
begin
  if new.recipe is not null then
    update recipes set reports = reports + 1, status = case when reports + 1 >= 3 and status = 'published' then 'hidden' else status end
      where id = new.recipe returning reports into n;
    if n = 3 then insert into moderation_log (action, target_type, target_id, reason) values ('hide', 'recipe', new.recipe, '3 signalements'); end if;
  else
    update recipe_comments set reports = reports + 1, status = case when reports + 1 >= 3 and status = 'visible' then 'hidden' else status end
      where id = new.comment returning reports into n;
    if n = 3 then insert into moderation_log (action, target_type, target_id, reason) values ('hide', 'comment', new.comment, '3 signalements'); end if;
  end if;
  return new;
end $$;
drop trigger if exists on_report on public.reports;
create trigger on_report after insert on public.reports for each row execute function public.count_report();

-- Pour la modération : masquer, rétablir ou retirer une recette ou un commentaire (noté dans le journal)
create or replace function public.moderate(target_type text, target_id uuid, action text, reason text default null) returns void
language plpgsql security definer set search_path = public as $$
declare s text := case action when 'hide' then 'hidden' when 'remove' then 'removed' when 'restore' then null end;
begin
  if not public.is_staff() then raise exception 'Réservé à la modération'; end if;
  if action not in ('hide', 'restore', 'remove') then raise exception 'Action inconnue'; end if;
  if target_type = 'recipe' then
    update recipes set status = coalesce(s, 'published'), reports = case when action = 'restore' then 0 else reports end where id = target_id;
  elsif target_type = 'comment' then
    update recipe_comments set status = coalesce(s, 'visible'), reports = case when action = 'restore' then 0 else reports end where id = target_id;
  else raise exception 'Cible inconnue'; end if;
  update reports set handled_at = now(), handled_by = auth.uid() where handled_at is null and (recipe = target_id or comment = target_id);
  insert into moderation_log (moderator, action, target_type, target_id, reason) values (auth.uid(), action, target_type, target_id, left(reason, 300));
end $$;

-- Bannir (jusqu'à une date ; vide = débannir) ou changer le rôle d'un compte
create or replace function public.ban_user(user_id uuid, until timestamptz, reason text default null) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_staff() then raise exception 'Réservé à la modération'; end if;
  if exists (select 1 from profiles where id = user_id and role = 'admin') then raise exception 'Impossible de bannir un administrateur'; end if;
  if exists (select 1 from profiles where id = user_id and role = 'moderator') and not public.is_admin() then raise exception 'Réservé à l''administrateur'; end if;
  update profiles set banned_until = until, ban_reason = left(reason, 300) where id = user_id;
  insert into moderation_log (moderator, action, target_type, target_id, reason)
    values (auth.uid(), case when until is null then 'unban' else 'ban' end, 'user', user_id, left(reason, 300));
end $$;
create or replace function public.set_role(user_id uuid, new_role text) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Réservé à l''administrateur'; end if;
  if new_role not in ('user', 'moderator', 'admin') then raise exception 'Rôle inconnu'; end if;
  update profiles set role = new_role where id = user_id;
  insert into moderation_log (moderator, action, target_type, target_id, reason) values (auth.uid(), 'role', 'user', user_id, new_role);
end $$;
revoke all on function public.moderate(text, uuid, text, text), public.ban_user(uuid, timestamptz, text), public.set_role(uuid, text) from public, anon;
grant execute on function public.moderate(text, uuid, text, text), public.ban_user(uuid, timestamptz, text), public.set_role(uuid, text) to authenticated;

-- ---------------------------------------------------------------------------------------------------- mes données

-- Copie facultative des données de l'appli (format du fichier de sauvegarde), une ligne par compte
create table if not exists public.user_data (
  id uuid primary key default auth.uid() references auth.users on delete cascade,
  data jsonb not null check (octet_length(data::text) < 8000000),
  device text check (char_length(device) <= 60),
  updated_at timestamptz not null default now()
);
-- Les 5 versions précédentes, pour revenir en arrière si un appareil en a écrasé un autre
create table if not exists public.user_data_history (
  id bigint generated always as identity primary key,
  user_id uuid not null references auth.users on delete cascade,
  data jsonb not null,
  device text,
  saved_at timestamptz not null
);
create index if not exists user_data_history_user on public.user_data_history (user_id, saved_at desc);

create or replace function public.keep_user_data_history() returns trigger language plpgsql security definer set search_path = public as $$
begin
  if old.data is distinct from new.data then
    insert into user_data_history (user_id, data, device, saved_at) values (old.id, old.data, old.device, old.updated_at);
    delete from user_data_history where user_id = old.id and id not in
      (select id from user_data_history where user_id = old.id order by saved_at desc limit 5);
  end if;
  return new;
end $$;
drop trigger if exists keep_history on public.user_data;
create trigger keep_history before update on public.user_data for each row execute function public.keep_user_data_history();

alter table public.user_data enable row level security;
alter table public.user_data_history enable row level security;
drop policy if exists "mes données : lire" on public.user_data;
create policy "mes données : lire" on public.user_data for select using (id = auth.uid());
drop policy if exists "mes données : créer" on public.user_data;
create policy "mes données : créer" on public.user_data for insert with check (id = auth.uid());
drop policy if exists "mes données : modifier" on public.user_data;
create policy "mes données : modifier" on public.user_data for update using (id = auth.uid()) with check (id = auth.uid());
drop policy if exists "mes données : supprimer" on public.user_data;
create policy "mes données : supprimer" on public.user_data for delete using (id = auth.uid());
drop policy if exists "mes anciennes versions" on public.user_data_history;
create policy "mes anciennes versions" on public.user_data_history for select using (user_id = auth.uid());
drop policy if exists "effacer mes anciennes versions" on public.user_data_history;
create policy "effacer mes anciennes versions" on public.user_data_history for delete using (user_id = auth.uid());

-- Supprimer son compte : tout part avec lui (profil, recettes, j'aime, notes, commentaires, données, connexions).
-- Les photos sont effacées avant par l'appli ou le site (Supabase interdit de les effacer en SQL).
create or replace function public.delete_my_account() returns void language plpgsql security definer set search_path = public, auth as $$
begin
  if auth.uid() is null then raise exception 'non connecté'; end if;
  delete from auth.users where id = auth.uid();
end $$;
revoke all on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;

-- ---------------------------------------------------------------------------------------------------- photos

-- Stockage « photos » : lisible par tous ; chacun écrit dans son propre dossier (son id), JPEG de 300 Ko au plus
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('photos', 'photos', true, 300000, array['image/jpeg'])
on conflict (id) do update set public = true, file_size_limit = 300000, allowed_mime_types = array['image/jpeg'];
-- 300 photos par compte au plus (1 Go pour tout le monde dans l'offre gratuite)
create or replace function public.photos_left() returns boolean language sql stable security definer set search_path = public, storage as $$
  select count(*) < 300 from storage.objects where bucket_id = 'photos' and (storage.foldername(name))[1] = auth.uid()::text
$$;
drop policy if exists "photo à soi" on storage.objects;
create policy "photo à soi" on storage.objects for insert to authenticated
  with check (bucket_id = 'photos' and (storage.foldername(name))[1] = auth.uid()::text and public.can_post() and public.photos_left());
drop policy if exists "lister mes photos" on storage.objects;
create policy "lister mes photos" on storage.objects for select to authenticated
  using (bucket_id = 'photos' and (storage.foldername(name))[1] = auth.uid()::text);
drop policy if exists "supprimer ma photo" on storage.objects;
create policy "supprimer ma photo" on storage.objects for delete to authenticated
  using (bucket_id = 'photos' and ((storage.foldername(name))[1] = auth.uid()::text or public.is_staff()));

-- ---------------------------------------------------------------------------------------------------- rétention

-- Connexions et journaux d'authentification effacés après 12 mois (chaque nuit, si pg_cron est disponible :
-- Supabase › Database › Extensions › pg_cron). Sinon, lancer « select public.purge_old_logs(); » de temps en temps.
create or replace function public.purge_old_logs() returns void language plpgsql security definer set search_path = public, auth as $$
begin
  delete from public.login_events where created_at < now() - interval '12 months';
  delete from public.reports where handled_at < now() - interval '12 months';
  begin
    delete from auth.audit_log_entries where created_at < now() - interval '12 months';
  exception when undefined_table or insufficient_privilege then null;
  end;
end $$;
revoke all on function public.purge_old_logs() from public, anon, authenticated;

do $$ begin
  if exists (select 1 from pg_available_extensions where name = 'pg_cron') then
    create extension if not exists pg_cron;
    perform cron.unschedule(jobid) from cron.job where jobname = 'nutrifood-purge';
    perform cron.schedule('nutrifood-purge', '30 3 * * *', 'select public.purge_old_logs()');
  end if;
end $$;

-- =====================================================================================================
-- Droits d'accès aux tables. Les nouveaux projets Supabase n'en donnent plus par défaut aux rôles du site
-- (anon : visiteur, authenticated : connecté) : on les accorde ici, et les règles par ligne (RLS) ci-dessus
-- décident ensuite ligne par ligne. Les colonnes privées de profiles (e-mail de contact, suspension,
-- dernière visite) restent fermées (droits par colonne plus haut).
-- =====================================================================================================
grant usage on schema public to anon, authenticated;
grant select on public.login_events to authenticated;
grant select on public.recipes, public.recipe_photos, public.recipe_likes, public.recipe_ratings, public.recipe_comments to anon, authenticated;
grant insert, update, delete on public.recipes, public.recipe_comments to authenticated;
grant insert, delete on public.recipe_photos to authenticated;
-- Seul l'ordre d'une photo se change : sinon on pourrait la déplacer sur la recette de quelqu'un d'autre
revoke update on public.recipe_photos from anon, authenticated;
grant update (position) on public.recipe_photos to authenticated;
grant insert, delete on public.recipe_likes to authenticated;
grant insert, update, delete on public.recipe_ratings to authenticated;
grant select, insert on public.reports to authenticated;
grant select on public.moderation_log to authenticated;
grant select, insert, update, delete on public.user_data to authenticated;
grant select, delete on public.user_data_history to authenticated;
grant usage, select on all sequences in schema public to authenticated;

-- =====================================================================================================
-- Messageries acceptées à l'inscription (pas d'adresses jetables) : seulement les domaines de cette liste.
-- En ajouter un : insert into allowed_email_domains values ('exemple.fr', 'Nom'); en retirer : delete … where domain = '…'.
-- Le contrôle se fait sur le serveur (« Before User Created » : Authentication › Hooks › Postgres
-- › public.hook_before_user_created), et aussi dans l'appli et le site pour un message clair tout de suite.
-- =====================================================================================================
create table if not exists public.allowed_email_domains (
  domain text primary key check (domain = lower(domain) and domain ~ '^[a-z0-9.-]+\.[a-z]{2,}$'),
  provider text not null
);
alter table public.allowed_email_domains enable row level security;
drop policy if exists "domaines lisibles" on public.allowed_email_domains;
create policy "domaines lisibles" on public.allowed_email_domains for select using (true);
grant select on public.allowed_email_domains to anon, authenticated;

insert into public.allowed_email_domains (domain, provider) values
  ('gmail.com', 'Gmail'), ('googlemail.com', 'Gmail'),
  ('proton.me', 'Proton'), ('protonmail.com', 'Proton'), ('protonmail.ch', 'Proton'), ('pm.me', 'Proton'),
  ('passmail.net', 'Proton Pass'), ('passmail.com', 'Proton Pass'), ('passinbox.com', 'Proton Pass'), ('passfwd.com', 'Proton Pass'),
  ('simplelogin.com', 'SimpleLogin'), ('simplelogin.fr', 'SimpleLogin'), ('simplelogin.co', 'SimpleLogin'), ('aleeas.com', 'SimpleLogin'),
  ('slmails.com', 'SimpleLogin'), ('slmail.me', 'SimpleLogin'), ('silomails.com', 'SimpleLogin'), ('8alias.com', 'SimpleLogin'),
  ('8shield.net', 'SimpleLogin'), ('dralias.com', 'SimpleLogin'),
  ('tuta.com', 'Tuta'), ('tuta.io', 'Tuta'), ('tutanota.com', 'Tuta'), ('tutanota.de', 'Tuta'), ('tutamail.com', 'Tuta'), ('keemail.me', 'Tuta'),
  ('outlook.com', 'Outlook'), ('outlook.fr', 'Outlook'), ('hotmail.com', 'Outlook'), ('hotmail.fr', 'Outlook'),
  ('live.com', 'Outlook'), ('live.fr', 'Outlook'), ('msn.com', 'Outlook'),
  ('icloud.com', 'iCloud'), ('me.com', 'iCloud'), ('mac.com', 'iCloud'), ('privaterelay.appleid.com', 'Apple (adresse masquée)'),
  ('yahoo.com', 'Yahoo'), ('yahoo.fr', 'Yahoo'), ('ymail.com', 'Yahoo'),
  ('orange.fr', 'Orange'), ('wanadoo.fr', 'Orange'), ('free.fr', 'Free'), ('sfr.fr', 'SFR'), ('neuf.fr', 'SFR'),
  ('laposte.net', 'La Poste'), ('bbox.fr', 'Bouygues'),
  ('gmx.fr', 'GMX'), ('gmx.com', 'GMX'), ('gmx.de', 'GMX'), ('mailbox.org', 'Mailbox.org'), ('posteo.de', 'Posteo'), ('posteo.net', 'Posteo'),
  ('fastmail.com', 'Fastmail'), ('duck.com', 'DuckDuckGo (alias)'), ('mozmail.com', 'Firefox Relay (alias)')
on conflict (domain) do nothing;

create or replace function public.email_allowed(email text) returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.allowed_email_domains where domain = lower(split_part(trim(email), '@', 2)))
$$;
grant execute on function public.email_allowed(text) to anon, authenticated;

-- Appelé par Supabase avant chaque création de compte (à activer une fois dans Authentication › Hooks)
create or replace function public.hook_before_user_created(event jsonb) returns jsonb
language plpgsql security definer set search_path = public as $$
begin
  if public.email_allowed(event -> 'user' ->> 'email') then return '{}'::jsonb; end if;
  return jsonb_build_object('error', jsonb_build_object('http_code', 400,
    'message', 'Adresse e-mail non acceptée : utilise une messagerie reconnue (Gmail, Outlook, iCloud, Proton, Orange…), pas une adresse jetable.'));
end $$;
revoke all on function public.hook_before_user_created(jsonb) from public, anon, authenticated;
grant execute on function public.hook_before_user_created(jsonb) to supabase_auth_admin;

-- Même règle quand quelqu'un change d'adresse e-mail
create or replace function public.check_email_change() returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if new.email is distinct from old.email and new.email is not null and not public.email_allowed(new.email) then
    raise exception 'Adresse e-mail non acceptée';
  end if;
  return new;
end $$;
drop trigger if exists check_email_change on auth.users;
create trigger check_email_change before update of email on auth.users for each row execute function public.check_email_change();

-- =====================================================================================================
-- Panneau d'administration (site : Plus › Mon compte › Administration)
-- Modérateurs : aperçu, signalements, contenus masqués, journal. Administrateur : en plus les comptes
-- (rôle, suspension, suppression). Toutes ces fonctions vérifient le rôle elles-mêmes.
-- =====================================================================================================
alter table public.moderation_log drop constraint if exists moderation_log_action_check;
alter table public.moderation_log add constraint moderation_log_action_check
  check (action in ('hide', 'restore', 'remove', 'ban', 'unban', 'role', 'delete'));

-- Chiffres du tableau de bord
create or replace function public.admin_stats() returns jsonb
language plpgsql stable security definer set search_path = public as $$
begin
  if not public.is_staff() then raise exception 'Réservé à la modération'; end if;
  return jsonb_build_object(
    'accounts', (select count(*) from profiles),
    'new_7d', (select count(*) from profiles where created_at > now() - interval '7 days'),
    'active_7d', (select count(*) from profiles where last_seen_at > now() - interval '7 days'),
    'banned', (select count(*) from profiles where banned_until > now()),
    'staff', (select count(*) from profiles where role <> 'user'),
    'recipes', (select count(*) from recipes where status = 'published'),
    'recipes_7d', (select count(*) from recipes where status = 'published' and created_at > now() - interval '7 days'),
    'recipes_hidden', (select count(*) from recipes where status in ('hidden', 'removed')),
    'comments', (select count(*) from recipe_comments where status = 'visible'),
    'comments_hidden', (select count(*) from recipe_comments where status in ('hidden', 'removed')),
    'reports', (select count(*) from reports where handled_at is null),
    'synced', (select count(*) from user_data));
end $$;

-- Signalements en attente, regroupés par contenu, avec le contenu lui-même
create or replace function public.admin_reports() returns table (
  target_type text, target_id uuid, recipe_id uuid, label text, body text, author uuid, author_pseudo text,
  status text, n bigint, reasons text[], first_at timestamptz, last_at timestamptz)
language plpgsql stable security definer set search_path = public as $$
begin
  if not public.is_staff() then raise exception 'Réservé à la modération'; end if;
  return query
    select 'recipe'::text, r.id, r.id, r.title, left(coalesce(r.description, ''), 300), r.author, p.pseudo, r.status,
      count(*), array_agg(coalesce(nullif(x.reason, ''), '(sans raison)') order by x.created_at), min(x.created_at), max(x.created_at)
    from reports x join recipes r on r.id = x.recipe left join profiles p on p.id = r.author
    where x.handled_at is null group by r.id, p.pseudo
    union all
    select 'comment'::text, c.id, c.recipe, r.title, left(c.body, 600), c.author, p.pseudo, c.status,
      count(*), array_agg(coalesce(nullif(x.reason, ''), '(sans raison)') order by x.created_at), min(x.created_at), max(x.created_at)
    from reports x join recipe_comments c on c.id = x.comment join recipes r on r.id = c.recipe left join profiles p on p.id = c.author
    where x.handled_at is null group by c.id, r.title, p.pseudo
    order by 10 desc, 12 desc;
end $$;

-- Recettes et commentaires masqués ou retirés
create or replace function public.admin_hidden() returns table (
  target_type text, target_id uuid, recipe_id uuid, label text, body text, author uuid, author_pseudo text, status text, updated_at timestamptz)
language plpgsql stable security definer set search_path = public as $$
begin
  if not public.is_staff() then raise exception 'Réservé à la modération'; end if;
  return query
    select 'recipe'::text, r.id, r.id, r.title, left(coalesce(r.description, ''), 300), r.author, p.pseudo, r.status, r.updated_at
    from recipes r left join profiles p on p.id = r.author where r.status in ('hidden', 'removed')
    union all
    select 'comment'::text, c.id, c.recipe, r.title, left(c.body, 600), c.author, p.pseudo, c.status, c.updated_at
    from recipe_comments c join recipes r on r.id = c.recipe left join profiles p on p.id = c.author where c.status in ('hidden', 'removed')
    order by 9 desc limit 200;
end $$;

-- Journal de modération lisible (qui, quoi, sur quoi)
create or replace function public.admin_log(lim int default 200) returns table (
  at timestamptz, moderator_pseudo text, action text, target_type text, target_id uuid, target_label text, reason text)
language plpgsql stable security definer set search_path = public as $$
begin
  if not public.is_staff() then raise exception 'Réservé à la modération'; end if;
  return query
    select l.at, coalesce(m.pseudo, case when l.moderator is null then 'automatique' else 'compte supprimé' end), l.action, l.target_type, l.target_id,
      coalesce(case l.target_type
        when 'recipe' then (select r.title from recipes r where r.id = l.target_id)
        when 'comment' then (select left(c.body, 80) from recipe_comments c where c.id = l.target_id)
        else (select p.pseudo from profiles p where p.id = l.target_id) end, '(supprimé)'),
      l.reason
    from moderation_log l left join profiles m on m.id = l.moderator
    order by l.at desc limit least(greatest(lim, 1), 1000);
end $$;

-- Comptes (administrateur seulement) : avec l'e-mail, pour pouvoir contacter quelqu'un
drop function if exists public.admin_accounts();
create or replace function public.admin_accounts() returns table (
  id uuid, pseudo text, email text, role text, created_at timestamptz, last_seen_at timestamptz, banned_until timestamptz, ban_reason text,
  signup_ip inet, last_ip inet, last_login timestamptz, events bigint, recipes bigint, comments bigint, reports_against bigint, synced boolean)
language plpgsql stable security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Réservé à l''administrateur'; end if;
  return query select p.id, p.pseudo, u.email::text, p.role, p.created_at, p.last_seen_at, p.banned_until, p.ban_reason,
    (select e.ip from login_events e where e.user_id = p.id order by e.created_at asc limit 1),
    (select e.ip from login_events e where e.user_id = p.id order by e.created_at desc limit 1),
    (select e.created_at from login_events e where e.user_id = p.id and e.kind <> 'open' order by e.created_at desc limit 1),
    (select count(*) from login_events e where e.user_id = p.id),
    (select count(*) from recipes r where r.author = p.id),
    (select count(*) from recipe_comments c where c.author = p.id),
    (select count(*) from reports x left join recipes r on r.id = x.recipe left join recipe_comments c on c.id = x.comment
      where coalesce(r.author, c.author) = p.id),
    exists (select 1 from user_data d where d.id = p.id)
  from profiles p left join auth.users u on u.id = p.id order by p.created_at desc;
end $$;

-- Supprimer un compte et tout son contenu (administrateur ; ni soi-même, ni un autre administrateur)
create or replace function public.admin_delete_user(user_id uuid, reason text default null) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Réservé à l''administrateur'; end if;
  if user_id = auth.uid() then raise exception 'Pour supprimer ton propre compte, passe par Mon compte'; end if;
  if exists (select 1 from profiles where id = user_id and role = 'admin') then raise exception 'Impossible de supprimer un administrateur'; end if;
  insert into moderation_log (moderator, action, target_type, target_id, reason)
    values (auth.uid(), 'delete', 'user', user_id, left(coalesce((select pseudo from profiles where id = user_id), '?') || coalesce(' : ' || reason, ''), 300));
  delete from auth.users where id = user_id;
end $$;

-- Un administrateur ne peut pas se retirer son propre rôle (il resterait sans administrateur)
create or replace function public.set_role(user_id uuid, new_role text) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Réservé à l''administrateur'; end if;
  if new_role not in ('user', 'moderator', 'admin') then raise exception 'Rôle inconnu'; end if;
  if user_id = auth.uid() and new_role <> 'admin' then raise exception 'Tu ne peux pas retirer ton propre rôle d''administrateur'; end if;
  update profiles set role = new_role where id = user_id;
  insert into moderation_log (moderator, action, target_type, target_id, reason) values (auth.uid(), 'role', 'user', user_id, new_role);
end $$;

revoke all on function public.admin_stats(), public.admin_reports(), public.admin_hidden(), public.admin_log(int),
  public.admin_accounts(), public.admin_delete_user(uuid, text), public.set_role(uuid, text) from public, anon;
grant execute on function public.admin_stats(), public.admin_reports(), public.admin_hidden(), public.admin_log(int),
  public.admin_accounts(), public.admin_delete_user(uuid, text), public.set_role(uuid, text) to authenticated;

-- =====================================================================================================
-- Propositions de correction (texte ou photo), pour les recettes de base comme pour celles de la communauté.
-- Un membre propose ; la modération accepte ou refuse depuis le panneau d'administration (onglet Propositions).
-- Une correction acceptée d'une recette de base va dans base_overrides, lu par le site et l'appli au démarrage ;
-- elle est intégrée pour de bon dans recipes.dat à la version suivante (scripts/supabase/integrer-corrections.py).
-- =====================================================================================================
create table if not exists public.suggestions (
  id uuid primary key default gen_random_uuid(),
  base_recipe text check (base_recipe ~ '^[a-z0-9][a-z0-9-]{0,119}$'),             -- recette de base (id de recipes.dat)
  recipe uuid references public.recipes on delete cascade,                           -- ou recette de la communauté
  author uuid not null default auth.uid() references public.profiles on delete cascade,
  kind text not null check (kind in ('text', 'photo')),
  data jsonb check (data is null or octet_length(data::text) < 60000),               -- texte proposé : t, d, i, s, tip (format de l'appli)
  photo text check (photo ~ '^[0-9a-f-]{36}/[0-9a-zA-Z._-]+\.jpg$'),                 -- photo proposée, dans le stockage « photos »
  note text check (char_length(note) <= 500),
  status text not null default 'pending' check (status in ('pending', 'accepted', 'rejected')),
  reply text check (char_length(reply) <= 300),
  created_at timestamptz not null default now(),
  handled_at timestamptz,
  handled_by uuid references auth.users on delete set null,
  check ((base_recipe is null) <> (recipe is null)),
  check ((kind = 'text' and data is not null) or (kind = 'photo' and photo is not null))
);
create index if not exists suggestions_pending on public.suggestions (created_at) where status = 'pending';
alter table public.suggestions enable row level security;
drop policy if exists "mes propositions" on public.suggestions;
create policy "mes propositions" on public.suggestions for select using (author = auth.uid() or public.is_staff());
drop policy if exists "proposer" on public.suggestions;
create policy "proposer" on public.suggestions for insert with check (
  author = auth.uid() and public.can_post() and status = 'pending' and handled_at is null
  and (photo is null or split_part(photo, '/', 1) = auth.uid()::text)
  and (recipe is null or public.recipe_visible(recipe))
  and (select count(*) from public.suggestions s where s.author = auth.uid() and s.status = 'pending') < 20);
drop policy if exists "retirer ma proposition" on public.suggestions;
create policy "retirer ma proposition" on public.suggestions for delete using (author = auth.uid() and status = 'pending');
revoke all on public.suggestions from anon;
grant select, insert, delete on public.suggestions to authenticated;

-- Corrections acceptées des recettes de base : lues par tous (site et appli) et appliquées par-dessus recipes.dat
create table if not exists public.base_overrides (
  recipe text primary key check (recipe ~ '^[a-z0-9][a-z0-9-]{0,119}$'),
  data jsonb not null default '{}'::jsonb,     -- champs remplacés : t, d, i, s, tip
  photo text,                                  -- photo acceptée (chemin dans « photos »)
  updated_at timestamptz not null default now()
);
alter table public.base_overrides enable row level security;
drop policy if exists "corrections lisibles" on public.base_overrides;
create policy "corrections lisibles" on public.base_overrides for select using (true);
grant select on public.base_overrides to anon, authenticated;

-- Garde seulement les champs autorisés d'une proposition de texte, sous la forme attendue
create or replace function public.suggestion_fields(d jsonb) returns jsonb language sql immutable as $$
  select coalesce(jsonb_object_agg(k, v), '{}'::jsonb) from jsonb_each(coalesce(d, '{}'::jsonb)) e(k, v)
  where (k in ('t', 'd') and jsonb_typeof(v) = 'string' and char_length(v #>> '{}') between 1 and case k when 't' then 120 else 2000 end)
     or (k in ('i', 's', 'tip') and jsonb_typeof(v) = 'array' and jsonb_array_length(v) between 1 and 80)
$$;

-- Propositions pour la modération, avec la recette visée et l'auteur
create or replace function public.admin_suggestions(only_pending boolean default true) returns table (
  id uuid, base_recipe text, recipe uuid, recipe_title text, recipe_data jsonb, author uuid, author_pseudo text, kind text,
  data jsonb, photo text, note text, status text, reply text, created_at timestamptz, handled_at timestamptz)
language plpgsql stable security definer set search_path = public as $$
begin
  if not public.is_staff() then raise exception 'Réservé à la modération'; end if;
  return query select s.id, s.base_recipe, s.recipe, r.title,
      case when r.id is not null then jsonb_build_object('t', r.title, 'd', r.description, 'i', r.ingredients, 's', r.steps, 'tip', to_jsonb(r.tips)) end,
      s.author, p.pseudo, s.kind, s.data, s.photo, s.note, s.status, s.reply, s.created_at, s.handled_at
    from suggestions s left join recipes r on r.id = s.recipe left join profiles p on p.id = s.author
    where not only_pending or s.status = 'pending'
    order by s.status = 'pending' desc, s.created_at desc limit 300;
end $$;

-- Accepter ou refuser une proposition (accepter l'applique tout de suite)
create or replace function public.handle_suggestion(suggestion_id uuid, accept boolean, reply text default null) returns void
language plpgsql security definer set search_path = public as $$
declare s suggestions; f jsonb; n int;
begin
  if not public.is_staff() then raise exception 'Réservé à la modération'; end if;
  select * into s from suggestions where id = suggestion_id for update;
  if not found then raise exception 'Proposition introuvable'; end if;
  if s.status <> 'pending' then raise exception 'Proposition déjà traitée'; end if;
  if accept then
    f := public.suggestion_fields(s.data);
    if s.base_recipe is not null then
      insert into base_overrides (recipe, data, photo) values (s.base_recipe, coalesce(f, '{}'), case when s.kind = 'photo' then s.photo end)
      on conflict (recipe) do update set data = base_overrides.data || coalesce(excluded.data, '{}'),
        photo = coalesce(excluded.photo, base_overrides.photo), updated_at = now();
    elsif s.kind = 'text' then
      update recipes set title = coalesce(f ->> 't', title), description = coalesce(f ->> 'd', description),
        ingredients = coalesce(f -> 'i', ingredients), steps = coalesce(f -> 's', steps),
        tips = coalesce((select array_agg(left(v, 500)) from jsonb_array_elements_text(f -> 'tip') v), tips)
      where id = s.recipe;
    else
      select count(*) into n from recipe_photos where recipe = s.recipe;
      if n >= 6 then raise exception 'Cette recette a déjà 6 photos'; end if;
      insert into recipe_photos (recipe, author, path, position) values (s.recipe, s.author, s.photo, n);
    end if;
  end if;
  update suggestions set status = case when accept then 'accepted' else 'rejected' end, reply = left(handle_suggestion.reply, 300),
    handled_at = now(), handled_by = auth.uid() where id = suggestion_id;
end $$;

-- Annuler une correction acceptée d'une recette de base (revenir au texte d'origine)
create or replace function public.reset_base_override(recipe_id text) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_staff() then raise exception 'Réservé à la modération'; end if;
  delete from base_overrides where recipe = recipe_id;
end $$;

revoke all on function public.admin_suggestions(boolean), public.handle_suggestion(uuid, boolean, text), public.reset_base_override(text) from public, anon;
grant execute on function public.admin_suggestions(boolean), public.handle_suggestion(uuid, boolean, text), public.reset_base_override(text) to authenticated;

-- Effacer une proposition (déjà traitée, ou de test) de l'historique ; la correction acceptée reste appliquée
create or replace function public.admin_delete_suggestion(suggestion_id uuid) returns void
language plpgsql security definer set search_path = public as $$
begin
  if not public.is_admin() then raise exception 'Réservé aux administrateurs'; end if;
  delete from suggestions where id = suggestion_id;
end $$;
revoke all on function public.admin_delete_suggestion(uuid) from public, anon;
grant execute on function public.admin_delete_suggestion(uuid) to authenticated;

-- Le tableau de bord compte aussi les propositions en attente
create or replace function public.admin_stats() returns jsonb
language plpgsql stable security definer set search_path = public as $$
begin
  if not public.is_staff() then raise exception 'Réservé à la modération'; end if;
  return jsonb_build_object(
    'accounts', (select count(*) from profiles),
    'new_7d', (select count(*) from profiles where created_at > now() - interval '7 days'),
    'active_7d', (select count(*) from profiles where last_seen_at > now() - interval '7 days'),
    'banned', (select count(*) from profiles where banned_until > now()),
    'staff', (select count(*) from profiles where role <> 'user'),
    'recipes', (select count(*) from recipes where status = 'published'),
    'recipes_7d', (select count(*) from recipes where status = 'published' and created_at > now() - interval '7 days'),
    'recipes_hidden', (select count(*) from recipes where status in ('hidden', 'removed')),
    'comments', (select count(*) from recipe_comments where status = 'visible'),
    'comments_hidden', (select count(*) from recipe_comments where status in ('hidden', 'removed')),
    'reports', (select count(*) from reports where handled_at is null),
    'suggestions', (select count(*) from suggestions where status = 'pending'),
    'overrides', (select count(*) from base_overrides),
    'synced', (select count(*) from user_data));
end $$;
