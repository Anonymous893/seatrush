-- One database per service. No service reads another service's tables.
create database events;
create database bookings;
create database payments;
create database notifications;
