-- Shared by every service: transactional outbox and consumer de-duplication.
create table outbox_event (
    id           bigserial primary key,
    event_id     uuid        not null unique,
    topic        text        not null,
    message_key  text        not null,
    event_type   text        not null,
    payload      text        not null,
    created_at   timestamptz not null default now(),
    published_at timestamptz
);
create index outbox_event_unpublished on outbox_event (id) where published_at is null;

create table processed_message (
    event_id     uuid primary key,
    processed_at timestamptz not null default now()
);
