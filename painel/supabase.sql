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

-- Chat da galera: cada galera tem o seu; galera_id nulo = a principal. Só estas funções leem e escrevem, e todas conferem quem está nela.
create table if not exists public.galera_mensagens (
  id bigint generated always as identity primary key,
  galera_id uuid references public.galeras(id) on delete cascade,
  conta_id uuid not null references public.contas(id) on delete cascade,
  tipo text not null check (tipo in ('texto','partida','numeros','maestria','loja','sistema')),
  texto text check (char_length(texto) <= 300),
  cartao jsonb,
  -- Sorteada pelo aparelho: reenviar depois de uma queda da internet não repete a mensagem.
  chave uuid not null default gen_random_uuid(),
  criada_em timestamptz not null default now(),
  apagada_em timestamptz,
  unique (conta_id, chave)
);
create index if not exists galera_mensagens_galera_idx on public.galera_mensagens (galera_id, id);
create index if not exists galera_mensagens_criada_idx on public.galera_mensagens (criada_em);
-- A mensagem que esta responde. Sem chave estrangeira: a original some aos 30 dias, e a resposta fica.
alter table public.galera_mensagens add column if not exists responde bigint;
alter table public.galera_mensagens enable row level security;
grant select, insert, update, delete on public.galera_mensagens to service_role;
create table if not exists public.galera_leituras (
  conta_id uuid not null references public.contas(id) on delete cascade,
  galera_id uuid references public.galeras(id) on delete cascade,
  ultima_lida bigint not null default 0,
  silenciada boolean not null default false,
  -- As duas de baixo não são mais usadas (o aviso vai por ultima_avisada).
  avisada boolean not null default false,
  avisada_em timestamptz,
  unique nulls not distinct (conta_id, galera_id)
);
-- Última mensagem que já virou notificação.
alter table public.galera_leituras add column if not exists ultima_avisada bigint not null default 0;
create index if not exists galera_leituras_galera_idx on public.galera_leituras (galera_id);
alter table public.galera_leituras enable row level security;
grant select, insert, update, delete on public.galera_leituras to service_role;

-- As galeras em que a conta está agora (nulo = a principal).
create or replace function public.chats_da_conta(p_conta uuid) returns table (galera uuid)
language sql stable set search_path = '' as $$
  select null::uuid from public.contas where id = p_conta and ativo
  union all select galera_id from public.galera_membros where conta_id = p_conta
$$;
create or replace function public.no_chat(p_conta uuid, p_galera uuid) returns boolean
language sql stable set search_path = '' as $$
  select exists (select 1 from public.chats_da_conta(p_conta) c where c.galera is not distinct from p_galera)
$$;
-- Quem apaga a mensagem dos outros: quem criou a galera ou, na principal, quem administra.
create or replace function public.modera_chat(p_conta uuid, p_galera uuid) returns boolean
language sql stable set search_path = '' as $$
  select case when p_galera is null then exists (select 1 from public.contas where id = p_conta and ativo and pode_notificar)
    else exists (select 1 from public.galeras where id = p_galera and dona = p_conta) end
$$;
-- Uma mensagem por vez em cada galera: sem isto, um número menor poderia aparecer depois de um maior já lido, e a mensagem se perderia.
-- As linhas da galera e da conta são travadas antes, sempre nesta ordem, para dois pedidos não ficarem um esperando o outro.
create or replace function public.travar_chat(p_conta uuid, p_galera uuid) returns boolean
language plpgsql set search_path = '' as $$
begin
  if p_galera is not null then
    perform 1 from public.galeras where id = p_galera for key share;
    if not found then return false; end if;
  end if;
  perform 1 from public.contas where id = p_conta for key share;
  if not found then return false; end if;
  perform pg_advisory_xact_lock(hashtextextended('chat:' || coalesce(p_galera::text, ''), 0));
  return true;
end $$;

-- Nulo = a conta não está na galera. Senão, o id da mensagem. Só responde mensagem da mesma galera.
drop function if exists public.enviar_mensagem(uuid, uuid, uuid, text, text, jsonb);
create or replace function public.enviar_mensagem(p_conta uuid, p_galera uuid, p_chave uuid, p_tipo text, p_texto text, p_cartao jsonb, p_responde bigint default null) returns bigint
language plpgsql set search_path = '' as $$
declare n bigint;
begin
  if p_tipo = 'sistema' or not public.travar_chat(p_conta, p_galera) or not public.no_chat(p_conta, p_galera) then return null; end if;
  insert into public.galera_mensagens (galera_id, conta_id, chave, tipo, texto, cartao, responde)
  values (p_galera, p_conta, p_chave, p_tipo, p_texto, p_cartao,
    (select id from public.galera_mensagens where id = p_responde and galera_id is not distinct from p_galera and tipo <> 'sistema'))
  on conflict (conta_id, chave) do nothing returning id into n;
  if n is null then select id into n from public.galera_mensagens where conta_id = p_conta and chave = p_chave; end if;
  return n;
end $$;

-- Até 50 mensagens: as mais novas, as depois de p_depois ou as antes de p_antes. Nulo = não está na galera.
-- Ler as novas marca como lidas; rolar para trás, não. "apagadas" serve a quem já estava com o chat aberto.
create or replace function public.ler_chat(p_conta uuid, p_galera uuid, p_depois bigint, p_antes bigint) returns jsonb
language plpgsql set search_path = '' as $$
declare v_msgs jsonb; v_ultima bigint; v_sil boolean;
begin
  if not public.no_chat(p_conta, p_galera) then return null; end if;
  select jsonb_agg(jsonb_build_object('id', m.id, 'conta', m.conta_id, 'voce', m.conta_id = p_conta, 'tipo', m.tipo,
      'texto', m.texto, 'cartao', m.cartao, 'em', m.criada_em, 'nome', coalesce(e.nick, c.nome),
      -- Original apagada: tipo nulo.
      'resposta', case when m.responde is not null then jsonb_build_object('id', m.responde, 'nome', public.nome_no_chat(r.conta_id),
        'voce', coalesce(r.conta_id = p_conta, false), 'tipo', r.tipo, 'texto', r.texto) end) order by m.id), max(m.id)
    into v_msgs, v_ultima
  from (
    select * from public.galera_mensagens
    where galera_id is not distinct from p_galera and apagada_em is null and id > coalesce(p_depois, 0) and (p_antes is null or id < p_antes)
    order by case when p_depois is null then -id else id end limit 50
  ) m
  join public.contas c on c.id = m.conta_id
  left join public.galera_mensagens r on r.id = m.responde and r.galera_id is not distinct from p_galera and r.apagada_em is null
  left join lateral (select nick from public.elo_conta where conta_id = m.conta_id and nick is not null order by data desc limit 1) e on true;
  if p_antes is null then
    insert into public.galera_leituras as l (conta_id, galera_id, ultima_lida) values (p_conta, p_galera, coalesce(v_ultima, 0))
    on conflict (conta_id, galera_id) do update set ultima_lida = greatest(l.ultima_lida, excluded.ultima_lida), avisada = false
    where l.avisada or l.ultima_lida < excluded.ultima_lida;
  end if;
  select silenciada into v_sil from public.galera_leituras where conta_id = p_conta and galera_id is not distinct from p_galera;
  return jsonb_build_object('mensagens', coalesce(v_msgs, '[]'), 'modera', public.modera_chat(p_conta, p_galera), 'silenciada', coalesce(v_sil, false),
    'apagadas', coalesce((select jsonb_agg(id) from public.galera_mensagens
      where galera_id is not distinct from p_galera and apagada_em > now() - interval '10 minutes'), '[]'));
end $$;

create or replace function public.apagar_mensagem(p_conta uuid, p_galera uuid, p_id bigint) returns boolean
language plpgsql set search_path = '' as $$
begin
  if not public.no_chat(p_conta, p_galera) then return false; end if;
  update public.galera_mensagens set texto = null, cartao = null, apagada_em = now()
  where id = p_id and galera_id is not distinct from p_galera and tipo <> 'sistema' and apagada_em is null
    and (conta_id = p_conta or public.modera_chat(p_conta, p_galera));
  return found;
end $$;

create or replace function public.silenciar_chat(p_conta uuid, p_galera uuid, p_sim boolean) returns boolean
language plpgsql set search_path = '' as $$
begin
  if not public.no_chat(p_conta, p_galera) then return false; end if;
  insert into public.galera_leituras (conta_id, galera_id, silenciada) values (p_conta, p_galera, p_sim)
  on conflict (conta_id, galera_id) do update set silenciada = excluded.silenciada;
  return true;
end $$;

-- Quantas não lidas em cada galera da conta (até 100: o app mostra "99+").
create or replace function public.resumo_chats(p_conta uuid) returns jsonb
language sql stable set search_path = '' as $$
  select coalesce(jsonb_agg(jsonb_build_object('galera', c.galera, 'silenciada', coalesce(l.silenciada, false), 'naoLidas', (
    select count(*) from (select 1 from public.galera_mensagens m
      where m.galera_id is not distinct from c.galera and m.id > coalesce(l.ultima_lida, 0)
        and m.conta_id <> p_conta and m.tipo <> 'sistema' and m.apagada_em is null limit 100) x))), '[]')
  from public.chats_da_conta(p_conta) c
  left join public.galera_leituras l on l.conta_id = p_conta and l.galera_id is not distinct from c.galera
$$;

-- Alguém foi marcado: "@Nick" no texto (o nick do jogo ou, sem ele, o nome), sem ligar para maiúsculas. "@Ana" não marca quem se chama "Anabela".
create or replace function public.nome_no_chat(p_conta uuid) returns text
language sql stable set search_path = '' as $$
  select btrim(split_part(coalesce((select nick from public.elo_conta where conta_id = p_conta and nick is not null order by data desc limit 1), nome), '#', 1))
  from public.contas where id = p_conta
$$;
create or replace function public.cita_no_chat(p_texto text, p_conta uuid) returns boolean
language sql stable set search_path = '' as $$
  select exists (
    select 1 from (select nullif(public.nome_no_chat(p_conta), '') as nome) n,
      unnest((string_to_array(lower(p_texto), '@' || lower(n.nome)))[2:]) as resto
    where n.nome is not null and resto !~ '^[[:alnum:]_]')
$$;

-- O bot chama a cada 5 segundos: apaga o que passou de 30 dias e devolve as contas com mensagem nova, já marcadas (cada mensagem avisa uma vez).
-- Espera 5 s para não avisar quem está com o chat aberto e já leu. Galera silenciada só avisa quem foi marcado.
create or replace function public.rodar_chat() returns setof uuid
language plpgsql set search_path = '' as $$
begin
  delete from public.galera_mensagens where criada_em < now() - interval '30 days';
  return query
  with alvo as (
    select c.conta, c.galera, max(m.id) as ultima from (
      select id as conta, null::uuid as galera from public.contas where ativo
      union all select conta_id, galera_id from public.galera_membros
    ) c
    left join public.galera_leituras l on l.conta_id = c.conta and l.galera_id is not distinct from c.galera
    join public.galera_mensagens m on m.galera_id is not distinct from c.galera and m.id > greatest(l.ultima_lida, l.ultima_avisada, 0)
      and m.conta_id <> c.conta and m.tipo <> 'sistema' and m.apagada_em is null
      and m.criada_em > now() - interval '1 hour' and m.criada_em < now() - interval '5 seconds'
    where not coalesce(l.silenciada, false) or public.cita_no_chat(m.texto, c.conta)
    group by c.conta, c.galera
  ), marcadas as (
    insert into public.galera_leituras (conta_id, galera_id, ultima_avisada) select conta, galera, ultima from alvo
    on conflict (conta_id, galera_id) do update set ultima_avisada = excluded.ultima_avisada
    returning conta_id
  )
  select distinct conta_id from marcadas;
end $$;

-- O que a notificação mostra: as últimas 8 não lidas de cada galera da conta. Não marca como lida.
create or replace function public.avisos_chat(p_conta uuid) returns jsonb
language sql stable set search_path = '' as $$
  select coalesce(jsonb_agg(jsonb_build_object('galera', c.galera, 'nome', g.nome, 'mensagens', x.msgs)), '[]')
  from public.chats_da_conta(p_conta) c
  left join public.galeras g on g.id = c.galera
  left join public.galera_leituras l on l.conta_id = p_conta and l.galera_id is not distinct from c.galera
  cross join lateral (
    select jsonb_agg(jsonb_build_object('id', m.id, 'conta', m.conta_id, 'voce', false, 'tipo', m.tipo, 'texto', m.texto, 'cartao', m.cartao,
      'em', m.criada_em, 'nome', public.nome_no_chat(m.conta_id), 'cita', m.cita) order by m.id) as msgs
    from (
      select * from (select *, public.cita_no_chat(texto, p_conta) as cita from public.galera_mensagens
        where galera_id is not distinct from c.galera and id > coalesce(l.ultima_lida, 0)
          and conta_id <> p_conta and tipo <> 'sistema' and apagada_em is null) t
      where t.cita or not coalesce(l.silenciada, false) order by t.id desc limit 8
    ) m
  ) x
  where x.msgs is not null
$$;

-- "Fulano entrou" e "Fulano saiu". Quem entra começa com tudo lido, para não ser avisado de conversa antiga.
create or replace function public.anotar_no_chat(p_conta uuid, p_galera uuid, p_entrou boolean) returns void
language plpgsql set search_path = '' as $$
declare n bigint;
begin
  -- Galera ou conta sendo apagada: não há onde escrever.
  if not public.travar_chat(p_conta, p_galera) then return; end if;
  insert into public.galera_mensagens (galera_id, conta_id, tipo, texto)
  values (p_galera, p_conta, 'sistema', case when p_entrou then 'entrou' else 'saiu' end) returning id into n;
  delete from public.galera_leituras where conta_id = p_conta and galera_id is not distinct from p_galera;
  if p_entrou then insert into public.galera_leituras (conta_id, galera_id, ultima_lida) values (p_conta, p_galera, n); end if;
end $$;
create or replace function public.chat_membros() returns trigger
language plpgsql set search_path = '' as $$
begin
  if tg_op = 'INSERT' then perform public.anotar_no_chat(new.conta_id, new.galera_id, true);
  else perform public.anotar_no_chat(old.conta_id, old.galera_id, false); end if;
  return null;
end $$;
drop trigger if exists galera_membros_chat on public.galera_membros;
create trigger galera_membros_chat after insert or delete on public.galera_membros for each row execute function public.chat_membros();
create or replace function public.chat_principal() returns trigger
language plpgsql set search_path = '' as $$
begin
  perform public.anotar_no_chat(new.id, null, new.ativo);
  return null;
end $$;
drop trigger if exists contas_chat on public.contas;
create trigger contas_chat after update of ativo on public.contas for each row when (old.ativo is distinct from new.ativo) execute function public.chat_principal();

revoke execute on function public.chats_da_conta(uuid), public.no_chat(uuid, uuid), public.modera_chat(uuid, uuid), public.travar_chat(uuid, uuid),
  public.enviar_mensagem(uuid, uuid, uuid, text, text, jsonb, bigint), public.ler_chat(uuid, uuid, bigint, bigint), public.apagar_mensagem(uuid, uuid, bigint),
  public.silenciar_chat(uuid, uuid, boolean), public.resumo_chats(uuid), public.rodar_chat(), public.nome_no_chat(uuid), public.cita_no_chat(text, uuid), public.avisos_chat(uuid), public.anotar_no_chat(uuid, uuid, boolean),
  public.chat_membros(), public.chat_principal() from public, anon, authenticated;
grant execute on function public.chats_da_conta(uuid), public.no_chat(uuid, uuid), public.modera_chat(uuid, uuid), public.travar_chat(uuid, uuid),
  public.enviar_mensagem(uuid, uuid, uuid, text, text, jsonb, bigint), public.ler_chat(uuid, uuid, bigint, bigint), public.apagar_mensagem(uuid, uuid, bigint),
  public.silenciar_chat(uuid, uuid, boolean), public.resumo_chats(uuid), public.rodar_chat(), public.nome_no_chat(uuid), public.cita_no_chat(text, uuid), public.avisos_chat(uuid), public.anotar_no_chat(uuid, uuid, boolean),
  public.chat_membros(), public.chat_principal() to service_role;
notify pgrst, 'reload schema';
