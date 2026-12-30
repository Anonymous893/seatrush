create table venue (
    id      uuid primary key,
    name    text not null,
    city    text not null,
    address text not null
);

-- Sections are arcs around the stage. The browser turns this geometry into seat positions.
create table venue_section (
    venue_id      uuid not null references venue (id),
    position      int  not null,
    code          text not null,
    name          text not null,
    tier          int  not null,
    row_count     int  not null check (row_count between 1 and 26),
    seats_per_row int  not null check (seats_per_row between 1 and 60),
    inner_radius  int  not null,
    start_angle   int  not null,
    end_angle     int  not null,
    primary key (venue_id, position),
    unique (venue_id, code)
);

create table event (
    id             uuid primary key,
    title          text        not null,
    description    text        not null,
    category       text        not null,
    venue_id       uuid        not null references venue (id),
    organizer_id   text        not null,
    organizer_name text        not null,
    starts_at      timestamptz not null,
    status         text        not null,
    image_key      text,
    created_at     timestamptz not null default now(),
    version        bigint      not null default 0,
    search_vector  tsvector generated always as (
        setweight(to_tsvector('english', title), 'A') ||
        setweight(to_tsvector('english', category), 'B') ||
        setweight(to_tsvector('english', description), 'C')) stored
);
create index event_search on event using gin (search_vector);
create index event_upcoming on event (starts_at) where status = 'PUBLISHED';
create index event_organizer on event (organizer_id);

create table event_price (
    event_id     uuid   not null references event (id) on delete cascade,
    section_code text   not null,
    price_cents  bigint not null check (price_cents > 0),
    primary key (event_id, section_code)
);

insert into venue (id, name, city, address) values
    ('0b8f6c1e-0000-4000-8000-000000000001', 'Riverside Amphitheater', 'College Park, MD', '100 River Road'),
    ('0b8f6c1e-0000-4000-8000-000000000002', 'Black Box Theater', 'College Park, MD', '8270 Alumni Drive'),
    ('0b8f6c1e-0000-4000-8000-000000000003', 'Grand Memorial Hall', 'Washington, DC', '1 Memorial Plaza');

insert into venue_section values
    ('0b8f6c1e-0000-4000-8000-000000000001', 0, 'PIT', 'Pit', 1, 5, 18, 165, 35, 145),
    ('0b8f6c1e-0000-4000-8000-000000000001', 1, 'ORL', 'Orchestra Left', 2, 8, 10, 285, 20, 62),
    ('0b8f6c1e-0000-4000-8000-000000000001', 2, 'ORC', 'Orchestra Center', 2, 8, 12, 285, 66, 114),
    ('0b8f6c1e-0000-4000-8000-000000000001', 3, 'ORR', 'Orchestra Right', 2, 8, 10, 285, 118, 160),
    ('0b8f6c1e-0000-4000-8000-000000000001', 4, 'LWN', 'Terrace', 3, 5, 46, 470, 22, 158),
    ('0b8f6c1e-0000-4000-8000-000000000002', 0, 'FRT', 'Front', 1, 4, 14, 150, 35, 145),
    ('0b8f6c1e-0000-4000-8000-000000000002', 1, 'BCK', 'Back', 2, 5, 20, 260, 32, 148),
    ('0b8f6c1e-0000-4000-8000-000000000003', 0, 'VIP', 'VIP Floor', 1, 4, 18, 165, 35, 145),
    ('0b8f6c1e-0000-4000-8000-000000000003', 1, 'FLL', 'Floor Left', 2, 7, 10, 265, 18, 62),
    ('0b8f6c1e-0000-4000-8000-000000000003', 2, 'FLC', 'Floor Center', 2, 7, 12, 265, 66, 114),
    ('0b8f6c1e-0000-4000-8000-000000000003', 3, 'FLR', 'Floor Right', 2, 7, 10, 265, 118, 162),
    ('0b8f6c1e-0000-4000-8000-000000000003', 4, 'MZL', 'Mezzanine Left', 3, 6, 22, 430, 18, 88),
    ('0b8f6c1e-0000-4000-8000-000000000003', 5, 'MZR', 'Mezzanine Right', 3, 6, 22, 430, 92, 162),
    ('0b8f6c1e-0000-4000-8000-000000000003', 6, 'BAL', 'Balcony', 4, 4, 56, 575, 22, 158);
