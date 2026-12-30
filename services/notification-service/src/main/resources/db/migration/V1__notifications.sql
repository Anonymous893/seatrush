create table notification (
    id         bigserial primary key,
    booking_id uuid        not null,
    kind       text        not null,
    recipient  text        not null,
    sent_at    timestamptz not null default now()
);
create index notification_booking on notification (booking_id);
