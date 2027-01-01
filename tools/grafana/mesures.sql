-- =====================================================================================================================
-- Nutrifood : chiffres pour Grafana (voir tools/grafana/LISEZMOI.md). Peut être relancé sans risque.
--
-- Ne pas coller ce fichier tel quel : « installer.sh sql » le complète avec le mot de passe (chiffré) du compte Grafana.
--
-- Le compte « nutrifood_grafana » ne lit QUE les vues du schéma « mesures » : des totaux, jour par jour. Aucun pseudo,
-- e-mail, adresse IP, identifiant de compte ni donnée de l'appli (journal, poids…) n'en sort. Seul texte :
-- le titre des recettes publiées, déjà visible par tous, sans leur auteur.
-- Ce schéma n'est pas ouvert à l'API du site.
-- =====================================================================================================================
begin;

do $$ begin
  if not exists (select 1 from pg_roles where rolname = 'nutrifood_grafana') then create role nutrifood_grafana; end if;
end $$;
alter role nutrifood_grafana with login noinherit nocreatedb nocreaterole connection limit 5 password '__MOT_DE_PASSE_CHIFFRE__';
alter role nutrifood_grafana set default_transaction_read_only = on;
alter role nutrifood_grafana set statement_timeout = '10s';

drop schema if exists mesures cascade;
create schema mesures;
revoke all on schema mesures from public;

-- « equipe » = administrateurs et modérateurs : Grafana peut ainsi les retirer des chiffres.
-- Chaque compte est soit d'un côté, soit de l'autre : les deux lignes s'additionnent toujours.

-- Un total par jour (heure de Paris), depuis le premier compte. Les connexions sont effacées après 12 mois (purge_old_logs).
create view mesures.par_jour as
with jours as (
  select d::date as jour, e.equipe
  from generate_series(
         coalesce((select min(created_at at time zone 'Europe/Paris')::date from public.profiles), (now() at time zone 'Europe/Paris')::date)::timestamp,
         (now() at time zone 'Europe/Paris')::date::timestamp, interval '1 day') d
  cross join (values (true), (false)) e(equipe)
), membre as (
  select id, role <> 'user' as equipe, (created_at at time zone 'Europe/Paris')::date as jour from public.profiles
), visite as (   -- un compte, un jour
  select l.user_id, m.equipe, (l.created_at at time zone 'Europe/Paris')::date as jour,
         bool_or(l.client = 'site') as site, bool_or(l.client = 'android') as appli,
         count(*) filter (where l.kind in ('signup', 'login')) as connexions
  from public.login_events l join membre m on m.id = l.user_id
  group by 1, 2, 3
), activite as (
  select jour, equipe, count(*) as actifs, count(*) filter (where site) as actifs_site,
         count(*) filter (where appli) as actifs_appli, sum(connexions) as connexions
  from visite group by 1, 2
), geste as (
  select 'inscription' as quoi, id as auteur, created_at from public.profiles
  union all select 'recette', author, created_at from public.recipes where status = 'published'
  union all select 'commentaire', author, created_at from public.recipe_comments where status = 'visible'
  union all select 'jaime', user_id, created_at from public.recipe_likes
  union all select 'note', user_id, created_at from public.recipe_ratings
  union all select 'proposition', author, created_at from public.suggestions
), gestes as (
  select (g.created_at at time zone 'Europe/Paris')::date as jour, m.equipe,
         count(*) filter (where quoi = 'inscription') as inscriptions,
         count(*) filter (where quoi = 'recette') as recettes,
         count(*) filter (where quoi = 'commentaire') as commentaires,
         count(*) filter (where quoi = 'jaime') as jaime,
         count(*) filter (where quoi = 'note') as notes,
         count(*) filter (where quoi = 'proposition') as propositions
  from geste g join membre m on m.id = g.auteur
  group by 1, 2
)
select j.jour::timestamp at time zone 'Europe/Paris' as jour, j.equipe,
       coalesce(g.inscriptions, 0)::int as inscriptions,
       (sum(coalesce(g.inscriptions, 0)) over cumul)::int as comptes,
       coalesce(a.actifs, 0)::int as actifs,
       coalesce(a.actifs_site, 0)::int as actifs_site,
       coalesce(a.actifs_appli, 0)::int as actifs_appli,
       (select count(distinct v.user_id) from visite v where v.equipe = j.equipe and v.jour > j.jour - 7 and v.jour <= j.jour)::int as actifs_7j,
       (select count(distinct v.user_id) from visite v where v.equipe = j.equipe and v.jour > j.jour - 30 and v.jour <= j.jour)::int as actifs_30j,
       coalesce(a.connexions, 0)::int as connexions,
       coalesce(g.recettes, 0)::int as recettes,
       (sum(coalesce(g.recettes, 0)) over cumul)::int as recettes_total,
       coalesce(g.commentaires, 0)::int as commentaires,
       coalesce(g.jaime, 0)::int as jaime,
       coalesce(g.notes, 0)::int as notes,
       coalesce(g.propositions, 0)::int as propositions
from jours j
left join activite a on a.jour = j.jour and a.equipe = j.equipe
left join gestes g on g.jour = j.jour and g.equipe = j.equipe
window cumul as (partition by j.equipe order by j.jour);

-- La situation maintenant
create view mesures.maintenant as
select e.equipe,
  (select count(*) from public.profiles p where (p.role <> 'user') = e.equipe)::int as comptes,
  (select count(*) from public.profiles p join auth.users u on u.id = p.id
    where (p.role <> 'user') = e.equipe and u.email_confirmed_at is null)::int as comptes_non_valides,
  -- revenus un autre jour que celui de l'inscription
  (select count(*) from public.profiles p where (p.role <> 'user') = e.equipe and exists (
    select 1 from public.login_events l where l.user_id = p.id
      and (l.created_at at time zone 'Europe/Paris')::date > (p.created_at at time zone 'Europe/Paris')::date))::int as comptes_revenus,
  (select count(*) from public.user_data d join public.profiles p on p.id = d.id where (p.role <> 'user') = e.equipe)::int as comptes_synchro,
  (select count(distinct r.author) from public.recipes r join public.profiles p on p.id = r.author
    where (p.role <> 'user') = e.equipe and r.status = 'published')::int as comptes_auteurs,
  (select count(*) from public.recipes r join public.profiles p on p.id = r.author
    where (p.role <> 'user') = e.equipe and r.status = 'published')::int as recettes,
  (select count(*) from public.recipes r join public.profiles p on p.id = r.author
    where (p.role <> 'user') = e.equipe and r.status = 'draft')::int as brouillons
from (values (true), (false)) e(equipe);

-- Ce qui attend la modération, et la place prise (offre gratuite : 500 Mo)
create view mesures.a_surveiller as
select (select count(*) from public.reports where handled_at is null)::int as signalements,
       (select count(*) from public.suggestions where status = 'pending')::int as propositions,
       pg_database_size(current_database()) as taille_base;

-- Recettes publiées, sans leur auteur
create view mesures.recettes as
select r.title as titre, r.created_at as publiee_le, p.role <> 'user' as equipe,
       (select count(*) from public.recipe_likes l where l.recipe = r.id)::int as jaime,
       (select round(avg(n.stars), 1) from public.recipe_ratings n where n.recipe = r.id) as note,
       (select count(*) from public.recipe_comments c where c.recipe = r.id and c.status = 'visible')::int as commentaires
from public.recipes r join public.profiles p on p.id = r.author
where r.status = 'published';

grant usage on schema mesures to nutrifood_grafana;
grant select on all tables in schema mesures to nutrifood_grafana;

commit;
