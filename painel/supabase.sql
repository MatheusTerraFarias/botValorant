create table if not exists public.contas (
  id uuid primary key default gen_random_uuid(),
  nome text not null,
  ssid text not null,
  ativo boolean not null default true,
  status text not null default 'novo' check (status in ('novo','ok','expirado','erro')),
  status_msg text,
  ultimo_envio timestamptz,
  criado_em timestamptz not null default now()
);

alter table public.contas enable row level security;
-- Sem políticas: só a chave service_role acessa.

grant select, insert, update, delete on public.contas to service_role;

create table if not exists public.pedidos_envio (
  id bigint generated always as identity primary key,
  criado_em timestamptz not null default now(),
  status text not null default 'pendente' check (status in ('pendente','rodando','feito','erro')),
  iniciado_em timestamptz,
  terminado_em timestamptz,
  msg text
);

alter table public.pedidos_envio enable row level security;
-- Sem políticas: só a chave service_role acessa.

grant select, insert, update, delete on public.pedidos_envio to service_role;

alter table public.contas add column if not exists acessorios_enviados text;

create table if not exists public.convites (
  codigo text primary key,
  nome text not null,
  criado_em timestamptz not null default now(),
  expira_em timestamptz not null,
  usado_em timestamptz,
  conta_id uuid references public.contas(id) on delete cascade
);
alter table public.convites enable row level security;
grant select, insert, update, delete on public.convites to service_role;
alter table public.contas add column if not exists chave_app_hash text unique;
notify pgrst, 'reload schema';

create table if not exists public.historico_loja (
  conta_id uuid not null references public.contas(id) on delete cascade,
  data date not null,
  diaria jsonb not null default '[]',
  mercado jsonb,
  acessorios jsonb,
  primary key (conta_id, data)
);
alter table public.historico_loja enable row level security;
grant select, insert, update, delete on public.historico_loja to service_role;
notify pgrst, 'reload schema';

-- HavenHub 1.7: estatísticas da galera (o bot grava; painel/app leem).
create table if not exists public.elo_conta (
  conta_id uuid not null references public.contas(id) on delete cascade,
  data date not null,
  tier int,
  rr int,
  nick text,
  card text,
  primary key (conta_id, data)
);
alter table public.elo_conta enable row level security;
grant select, insert, update, delete on public.elo_conta to service_role;

create table if not exists public.partida_conta (
  conta_id uuid not null references public.contas(id) on delete cascade,
  match_id text not null,
  inicio timestamptz,
  fila text,
  mapa text,
  agente text,
  venceu boolean,
  k int,
  d int,
  a int,
  score int,
  rounds int,
  hs_cabeca int,
  hs_total int,
  rr int,
  primary key (conta_id, match_id)
);
create index if not exists partida_conta_inicio on public.partida_conta (conta_id, inicio desc);
alter table public.partida_conta enable row level security;
grant select, insert, update, delete on public.partida_conta to service_role;
notify pgrst, 'reload schema';

-- 1.7: login livre (a conta é achada pelo puuid da Riot; sem código de convite).
alter table public.contas add column if not exists puuid text unique;
notify pgrst, 'reload schema';

-- 1.8: dano, duração, temporada e detalhes (armas, aliados, adversários) por partida.
alter table public.partida_conta
  add column if not exists dano int,
  add column if not exists duracao_ms int,
  add column if not exists temporada text,
  add column if not exists extra jsonb;
notify pgrst, 'reload schema';

-- Uma chave do app por aparelho: um login novo soma uma chave em vez de trocar a única (até 20 por conta).
create table if not exists public.chaves_app (
  hash text primary key,
  conta_id uuid not null references public.contas(id) on delete cascade,
  criada_em timestamptz not null default now()
);
create index if not exists chaves_app_conta_idx on public.chaves_app (conta_id, criada_em desc);
alter table public.chaves_app enable row level security;
grant select, insert, update, delete on public.chaves_app to service_role;
insert into public.chaves_app (hash, conta_id)
select chave_app_hash, id from public.contas where chave_app_hash is not null
on conflict (hash) do nothing;
create or replace function public.registrar_chave_app() returns trigger
language plpgsql set search_path = public as $$
begin
  if new.chave_app_hash is null then
    return new;
  end if;
  insert into public.chaves_app (hash, conta_id) values (new.chave_app_hash, new.id)
  on conflict (hash) do nothing;
  delete from public.chaves_app
  where conta_id = new.id
    and hash not in (
      select hash from public.chaves_app where conta_id = new.id order by criada_em desc limit 20
    );
  return new;
end;
$$;
drop trigger if exists contas_registrar_chave_app on public.contas;
create trigger contas_registrar_chave_app
after insert or update of chave_app_hash on public.contas
for each row execute function public.registrar_chave_app();
notify pgrst, 'reload schema';

-- Notificações empurradas (FCM): um token por celular, quem pode avisar e a fila de pedidos de aviso.
create table if not exists public.dispositivos (
  token text primary key,
  conta_id uuid not null references public.contas(id) on delete cascade,
  atualizado_em timestamptz not null default now()
);
create index if not exists dispositivos_conta_idx on public.dispositivos (conta_id);
alter table public.dispositivos enable row level security;
grant select, insert, update, delete on public.dispositivos to service_role;
alter table public.contas add column if not exists pode_notificar boolean not null default false;
update public.contas set pode_notificar = true where nome in ('Wallaf', 'Matheus');
create table if not exists public.pedidos_push (
  id bigint generated always as identity primary key,
  tipo text not null check (tipo in ('atualizacao')),
  conta_id uuid references public.contas(id) on delete set null,
  criado_em timestamptz not null default now(),
  status text not null default 'pendente' check (status in ('pendente','rodando','feito','erro')),
  iniciado_em timestamptz,
  terminado_em timestamptz,
  msg text
);
alter table public.pedidos_push enable row level security;
grant select, insert, update, delete on public.pedidos_push to service_role;
notify pgrst, 'reload schema';

-- Entrar no site pelo app (QR code): a linha nasce como pedido (código, 3 min) e vira a sessão quando o app aprova.
create table if not exists public.sessoes_site (
  hash text primary key,
  codigo text unique,
  conta_id uuid references public.contas(id) on delete cascade,
  expira_em timestamptz not null
);
create index if not exists sessoes_site_expira_idx on public.sessoes_site (expira_em);
alter table public.sessoes_site enable row level security;
grant select, insert, update, delete on public.sessoes_site to service_role;
notify pgrst, 'reload schema';

-- Limite de tentativas de login: quantas vezes cada chave (ação + conexão ou conta) tentou na janela atual.
create table if not exists public.tentativas (
  chave text primary key,
  total integer not null default 1,
  vence_em timestamptz not null
);
create index if not exists tentativas_vence_idx on public.tentativas (vence_em);
alter table public.tentativas enable row level security;
grant select, insert, update, delete on public.tentativas to service_role;
create or replace function public.contar_tentativa(p_chave text, p_janela_s integer) returns integer
language plpgsql set search_path = '' as $$
declare n integer;
begin
  insert into public.tentativas as t (chave, vence_em) values (p_chave, now() + make_interval(secs => p_janela_s))
  on conflict (chave) do update set
    total = case when t.vence_em < now() then 1 else t.total + 1 end,
    vence_em = case when t.vence_em < now() then excluded.vence_em else t.vence_em end
  returning t.total into n;
  -- Limpa as vencidas; pula as que outro pedido está usando, para um não esperar o outro.
  delete from public.tentativas where chave in
    (select chave from public.tentativas where vence_em < now() for update skip locked);
  return n;
end $$;
revoke execute on function public.contar_tentativa(text, integer) from public, anon, authenticated;
grant execute on function public.contar_tentativa(text, integer) to service_role;
create index if not exists sessoes_site_conta_idx on public.sessoes_site (conta_id);
notify pgrst, 'reload schema';

-- Pedir para entrar na Galera: "esperando" = pediu e ninguém respondeu ainda; o aviso "conta_nova" vai só para quem administra.
alter table public.contas add column if not exists esperando boolean not null default false;
alter table public.pedidos_push drop constraint if exists pedidos_push_tipo_check;
alter table public.pedidos_push add constraint pedidos_push_tipo_check check (tipo in ('atualizacao','conta_nova'));
notify pgrst, 'reload schema';

-- Galeras próprias: cada pessoa cria a sua e convida por código. A principal (WhatsApp) continua sendo contas.ativo.
create table if not exists public.galeras (
  id uuid primary key default gen_random_uuid(),
  nome text not null check (char_length(nome) between 3 and 24),
  dona uuid not null references public.contas(id) on delete cascade,
  codigo text not null unique,
  criada_em timestamptz not null default now()
);
create index if not exists galeras_dona_idx on public.galeras (dona);
alter table public.galeras enable row level security;
grant select, insert, update, delete on public.galeras to service_role;
create table if not exists public.galera_membros (
  galera_id uuid not null references public.galeras(id) on delete cascade,
  conta_id uuid not null references public.contas(id) on delete cascade,
  entrou_em timestamptz not null default now(),
  primary key (galera_id, conta_id)
);
create index if not exists galera_membros_conta_idx on public.galera_membros (conta_id);
alter table public.galera_membros enable row level security;
grant select, insert, update, delete on public.galera_membros to service_role;
-- Última vez que o bot tentou buscar os dados de quem não está na principal.
alter table public.contas add column if not exists coletada_em timestamptz;
-- As duas funções travam a linha antes de contar: dois pedidos ao mesmo tempo não passam do limite.
create or replace function public.criar_galera(p_conta uuid, p_nome text, p_codigo text) returns text
language plpgsql set search_path = '' as $$
declare g uuid;
begin
  perform 1 from public.contas where id = p_conta for update;
  if (select count(*) from public.galeras where dona = p_conta) >= 2 then return 'limite_criar'; end if;
  if (select count(*) from public.galera_membros where conta_id = p_conta) >= 5 then return 'limite_participar'; end if;
  insert into public.galeras (nome, dona, codigo) values (p_nome, p_conta, p_codigo) returning id into g;
  insert into public.galera_membros (galera_id, conta_id) values (g, p_conta);
  return g::text;
end $$;
create or replace function public.entrar_galera(p_conta uuid, p_codigo text) returns text
language plpgsql set search_path = '' as $$
declare g uuid;
begin
  select id into g from public.galeras where codigo = p_codigo for update;
  if g is null then return 'nao_existe'; end if;
  if exists (select 1 from public.galera_membros where galera_id = g and conta_id = p_conta) then return g::text; end if;
  if (select count(*) from public.galera_membros where galera_id = g) >= 10 then return 'cheia'; end if;
  perform 1 from public.contas where id = p_conta for update;
  if (select count(*) from public.galera_membros where conta_id = p_conta) >= 5 then return 'limite_participar'; end if;
  insert into public.galera_membros (galera_id, conta_id) values (g, p_conta);
  return g::text;
end $$;
revoke execute on function public.criar_galera(uuid, text, text) from public, anon, authenticated;
revoke execute on function public.entrar_galera(uuid, text) from public, anon, authenticated;
grant execute on function public.criar_galera(uuid, text, text) to service_role;
grant execute on function public.entrar_galera(uuid, text) to service_role;
notify pgrst, 'reload schema';

-- Galeras próprias, parte 2: aviso para quem criou quando alguém entra, e passar a galera para outra pessoa.
alter table public.pedidos_push drop constraint if exists pedidos_push_tipo_check;
alter table public.pedidos_push add constraint pedidos_push_tipo_check check (tipo in ('atualizacao','conta_nova','galera_entrou'));
create or replace function public.entrar_galera(p_conta uuid, p_codigo text) returns text
language plpgsql set search_path = '' as $$
declare g uuid; d uuid;
begin
  select id, dona into g, d from public.galeras where codigo = p_codigo for update;
  if g is null then return 'nao_existe'; end if;
  if exists (select 1 from public.galera_membros where galera_id = g and conta_id = p_conta) then return g::text; end if;
  if (select count(*) from public.galera_membros where galera_id = g) >= 10 then return 'cheia'; end if;
  perform 1 from public.contas where id = p_conta for update;
  if (select count(*) from public.galera_membros where conta_id = p_conta) >= 5 then return 'limite_participar'; end if;
  insert into public.galera_membros (galera_id, conta_id) values (g, p_conta);
  insert into public.pedidos_push (tipo, conta_id) values ('galera_entrou', d);
  return g::text;
end $$;
create or replace function public.passar_galera(p_galera uuid, p_dona uuid, p_nova uuid) returns text
language plpgsql set search_path = '' as $$
begin
  perform 1 from public.galeras where id = p_galera and dona = p_dona for update;
  if not found then return 'nao_e_dona'; end if;
  perform 1 from public.contas where id = p_nova for update;
  if not exists (select 1 from public.galera_membros where galera_id = p_galera and conta_id = p_nova) then return 'nao_membro'; end if;
  if (select count(*) from public.galeras where dona = p_nova) >= 2 then return 'limite_passar'; end if;
  update public.galeras set dona = p_nova where id = p_galera;
  return 'ok';
end $$;
revoke execute on function public.entrar_galera(uuid, text) from public, anon, authenticated;
revoke execute on function public.passar_galera(uuid, uuid, uuid) from public, anon, authenticated;
grant execute on function public.entrar_galera(uuid, text) to service_role;
grant execute on function public.passar_galera(uuid, uuid, uuid) to service_role;
notify pgrst, 'reload schema';
