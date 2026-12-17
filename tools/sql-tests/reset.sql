drop schema if exists public cascade; create schema public;
grant usage on schema public to public;
drop schema if exists auth cascade; drop schema if exists storage cascade;
do $$ begin
  if exists (select 1 from pg_roles where rolname='anon') then drop owned by anon, authenticated, service_role; drop role anon, authenticated, service_role; end if;
end $$;
