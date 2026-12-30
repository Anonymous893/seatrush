-- Local copy of what this service needs to know about an event, fed by Kafka.
create table event_snapshot (
    event_id     uuid primary key,
    title        text        not null,
    organizer_id text        not null,
    venue_name   text        not null,
    starts_at    timestamptz not null,
    currency     text        not null
);
create index event_snapshot_organizer on event_snapshot (organizer_id);

create table event_section (
    event_id uuid not null references event_snapshot (event_id),
    code     text not null,
    name     text not null,
    position int  not null,
    primary key (event_id, code)
);

create table seat (
    id           bigserial primary key,
    event_id     uuid   not null,
    section_code text   not null,
    row_label    text   not null,
    seat_number  int    not null,
    price_cents  bigint not null,
    status       text   not null default 'AVAILABLE' check (status in ('AVAILABLE', 'HELD', 'SOLD')),
    version      bigint not null default 0,
    foreign key (event_id, section_code) references event_section (event_id, code),
    unique (event_id, section_code, row_label, seat_number)
);

create table booking (
    id              uuid primary key,
    reference       text        not null unique,
    event_id        uuid        not null references event_snapshot (event_id),
    user_id         text        not null,
    user_email      text        not null,
    user_name       text        not null,
    status          text        not null,
    total_cents     bigint      not null,
    idempotency_key text        not null,
    created_at      timestamptz not null,
    expires_at      timestamptz not null,
    confirmed_at    timestamptz,
    unique (user_id, idempotency_key)
);
create index booking_user on booking (user_id, created_at desc);
create index booking_event on booking (event_id);
create index booking_expiry on booking (expires_at) where status = 'PENDING';

create table booking_seat (
    id            bigserial primary key,
    booking_id    uuid    not null references booking (id),
    seat_id       bigint  not null references seat (id),
    active        boolean not null default true,
    ticket_code   text unique,
    checked_in_at timestamptz
);
create index booking_seat_booking on booking_seat (booking_id);
-- Last line of defence: the database refuses to put one seat in two live bookings, whatever the application does.
create unique index booking_seat_one_live_booking on booking_seat (seat_id) where active;
