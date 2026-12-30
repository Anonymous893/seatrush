create table payment (
    id              uuid primary key,
    booking_id      uuid        not null,
    user_id         text        not null,
    amount_cents    bigint      not null check (amount_cents > 0),
    currency        text        not null,
    status          text        not null,
    provider        text        not null,
    provider_ref    text,
    checkout_url    text,
    failure_reason  text,
    idempotency_key text        not null,
    created_at      timestamptz not null default now(),
    version         bigint      not null default 0,
    unique (user_id, idempotency_key)
);
-- A booking can be tried many times but charged only once.
create unique index payment_one_live_per_booking on payment (booking_id) where status in ('PROCESSING', 'SUCCEEDED');
create unique index payment_provider_ref on payment (provider_ref) where provider_ref is not null;
