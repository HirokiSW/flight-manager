-- Initial schema for flight-manager (13 tables).
-- UUID surrogate keys; business keys enforced by explicit UNIQUE constraints.

CREATE TABLE city (
    id         uuid         NOT NULL DEFAULT gen_random_uuid(),
    name       varchar(100) NOT NULL,
    country    varchar(100) NOT NULL,
    timezone   varchar(50)  NOT NULL,
    CONSTRAINT pk_city PRIMARY KEY (id),
    CONSTRAINT uq_city_name_country UNIQUE (name, country)
);

CREATE TABLE flight (
    id                uuid        NOT NULL DEFAULT gen_random_uuid(),
    flight_number     varchar(20) NOT NULL,
    origin_city_id    uuid        NOT NULL,
    destination_city_id uuid      NOT NULL,
    CONSTRAINT pk_flight PRIMARY KEY (id),
    CONSTRAINT uq_flight_flight_number UNIQUE (flight_number),
    CONSTRAINT fk_flight_origin_city FOREIGN KEY (origin_city_id)
        REFERENCES city (id) ON DELETE RESTRICT,
    CONSTRAINT fk_flight_destination_city FOREIGN KEY (destination_city_id)
        REFERENCES city (id) ON DELETE RESTRICT,
    CONSTRAINT ck_flight_origin_differs_destination CHECK (origin_city_id <> destination_city_id)
);

CREATE INDEX idx_flight_origin_city_id ON flight (origin_city_id);
CREATE INDEX idx_flight_destination_city_id ON flight (destination_city_id);

CREATE TABLE flight_schedule (
    id           uuid        NOT NULL DEFAULT gen_random_uuid(),
    flight_id    uuid        NOT NULL,
    departure_at timestamptz NOT NULL,
    arrival_at   timestamptz NOT NULL,
    CONSTRAINT pk_flight_schedule PRIMARY KEY (id),
    CONSTRAINT uq_flight_schedule_flight_departure UNIQUE (flight_id, departure_at),
    CONSTRAINT fk_flight_schedule_flight FOREIGN KEY (flight_id)
        REFERENCES flight (id) ON DELETE RESTRICT,
    CONSTRAINT ck_flight_schedule_arrival_after_departure CHECK (arrival_at > departure_at)
);

CREATE INDEX idx_flight_schedule_flight_id ON flight_schedule (flight_id);

CREATE TABLE cabin_class (
    id   uuid        NOT NULL DEFAULT gen_random_uuid(),
    name varchar(30) NOT NULL,
    CONSTRAINT pk_cabin_class PRIMARY KEY (id),
    CONSTRAINT uq_cabin_class_name UNIQUE (name)
);

CREATE TABLE schedule_cabin_class (
    id                 uuid          NOT NULL DEFAULT gen_random_uuid(),
    flight_schedule_id uuid          NOT NULL,
    cabin_class_id     uuid          NOT NULL,
    fare_price         numeric(10,2) NOT NULL,
    seat_capacity      integer       NOT NULL,
    CONSTRAINT pk_schedule_cabin_class PRIMARY KEY (id),
    CONSTRAINT uq_schedule_cabin_class_schedule_cabin UNIQUE (flight_schedule_id, cabin_class_id),
    CONSTRAINT fk_schedule_cabin_class_schedule FOREIGN KEY (flight_schedule_id)
        REFERENCES flight_schedule (id) ON DELETE CASCADE,
    CONSTRAINT fk_schedule_cabin_class_cabin_class FOREIGN KEY (cabin_class_id)
        REFERENCES cabin_class (id) ON DELETE RESTRICT,
    CONSTRAINT ck_schedule_cabin_class_fare_price_non_negative CHECK (fare_price >= 0),
    CONSTRAINT ck_schedule_cabin_class_seat_capacity_positive CHECK (seat_capacity > 0)
);

CREATE INDEX idx_schedule_cabin_class_schedule_id ON schedule_cabin_class (flight_schedule_id);
CREATE INDEX idx_schedule_cabin_class_cabin_class_id ON schedule_cabin_class (cabin_class_id);

CREATE TABLE app_user (
    id            uuid         NOT NULL DEFAULT gen_random_uuid(),
    email         varchar(255) NOT NULL,
    password_hash varchar(255) NOT NULL,
    account_role  varchar(30)  NOT NULL,
    created_at    timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_app_user PRIMARY KEY (id),
    CONSTRAINT uq_app_user_email UNIQUE (email),
    CONSTRAINT ck_app_user_account_role CHECK (account_role IN ('CUSTOMER', 'ADMIN'))
);

-- Crew members have no login accounts (no user_id, no CREW role).
CREATE TABLE crew_member (
    id         uuid         NOT NULL DEFAULT gen_random_uuid(),
    first_name varchar(100) NOT NULL,
    last_name  varchar(100) NOT NULL,
    CONSTRAINT pk_crew_member PRIMARY KEY (id)
);

CREATE TABLE crew_assignment (
    id                 uuid        NOT NULL DEFAULT gen_random_uuid(),
    flight_schedule_id uuid        NOT NULL,
    crew_member_id     uuid        NOT NULL,
    assigned_role      varchar(30) NOT NULL,
    CONSTRAINT pk_crew_assignment PRIMARY KEY (id),
    CONSTRAINT uq_crew_assignment_schedule_crew UNIQUE (flight_schedule_id, crew_member_id),
    CONSTRAINT fk_crew_assignment_schedule FOREIGN KEY (flight_schedule_id)
        REFERENCES flight_schedule (id) ON DELETE CASCADE,
    CONSTRAINT fk_crew_assignment_crew_member FOREIGN KEY (crew_member_id)
        REFERENCES crew_member (id) ON DELETE RESTRICT,
    CONSTRAINT ck_crew_assignment_assigned_role CHECK (
        assigned_role IN ('PILOT', 'FIRST_OFFICER', 'FLIGHT_ATTENDANT')
    )
);

CREATE INDEX idx_crew_assignment_schedule_id ON crew_assignment (flight_schedule_id);
CREATE INDEX idx_crew_assignment_crew_member_id ON crew_assignment (crew_member_id);

CREATE TABLE passenger (
    id             uuid         NOT NULL DEFAULT gen_random_uuid(),
    user_id        uuid         NOT NULL,
    first_name     varchar(100) NOT NULL,
    last_name      varchar(100) NOT NULL,
    middle_initial varchar(10),
    birth_date     date         NOT NULL,
    gender         varchar(20)  NOT NULL,
    CONSTRAINT pk_passenger PRIMARY KEY (id),
    CONSTRAINT fk_passenger_user FOREIGN KEY (user_id)
        REFERENCES app_user (id) ON DELETE CASCADE,
    CONSTRAINT ck_passenger_gender CHECK (
        gender IN ('MALE', 'FEMALE', 'OTHER', 'PREFER_NOT_TO_SAY')
    )
);

CREATE INDEX idx_passenger_user_id ON passenger (user_id);

CREATE TABLE booking (
    id                uuid          NOT NULL DEFAULT gen_random_uuid(),
    passenger_id      uuid          NOT NULL,
    booking_reference varchar(20)   NOT NULL,
    booked_at         timestamptz   NOT NULL,
    status            varchar(20)   NOT NULL,
    cancelled_at      timestamptz,
    refund_amount     numeric(10,2) NOT NULL DEFAULT 0,
    CONSTRAINT pk_booking PRIMARY KEY (id),
    CONSTRAINT uq_booking_booking_reference UNIQUE (booking_reference),
    CONSTRAINT fk_booking_passenger FOREIGN KEY (passenger_id)
        REFERENCES passenger (id) ON DELETE RESTRICT,
    CONSTRAINT ck_booking_status CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    CONSTRAINT ck_booking_refund_amount_non_negative CHECK (refund_amount >= 0),
    CONSTRAINT ck_booking_cancelled_state CHECK (
        (status <> 'CANCELLED' OR cancelled_at IS NOT NULL)
        AND (status <> 'CONFIRMED' OR (cancelled_at IS NULL AND refund_amount = 0))
    )
);

CREATE INDEX idx_booking_passenger_id ON booking (passenger_id);

CREATE TABLE booking_segment (
    id                     uuid          NOT NULL DEFAULT gen_random_uuid(),
    booking_id             uuid          NOT NULL,
    schedule_cabin_class_id uuid         NOT NULL,
    leg_order              integer       NOT NULL,
    segment_cost           numeric(10,2) NOT NULL,
    CONSTRAINT pk_booking_segment PRIMARY KEY (id),
    CONSTRAINT uq_booking_segment_booking_leg_order UNIQUE (booking_id, leg_order),
    CONSTRAINT uq_booking_segment_booking_schedule_cabin UNIQUE (booking_id, schedule_cabin_class_id),
    CONSTRAINT fk_booking_segment_booking FOREIGN KEY (booking_id)
        REFERENCES booking (id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_segment_schedule_cabin_class FOREIGN KEY (schedule_cabin_class_id)
        REFERENCES schedule_cabin_class (id) ON DELETE RESTRICT,
    CONSTRAINT ck_booking_segment_leg_order_positive CHECK (leg_order >= 1),
    CONSTRAINT ck_booking_segment_segment_cost_non_negative CHECK (segment_cost >= 0)
);

CREATE INDEX idx_booking_segment_booking_id ON booking_segment (booking_id);
CREATE INDEX idx_booking_segment_schedule_cabin_class_id ON booking_segment (schedule_cabin_class_id);

CREATE TABLE additional_item (
    id          uuid          NOT NULL DEFAULT gen_random_uuid(),
    description varchar(150)  NOT NULL,
    unit_price  numeric(10,2) NOT NULL,
    is_active   boolean       NOT NULL DEFAULT true,
    CONSTRAINT pk_additional_item PRIMARY KEY (id),
    CONSTRAINT uq_additional_item_description UNIQUE (description),
    CONSTRAINT ck_additional_item_unit_price_non_negative CHECK (unit_price >= 0)
);

CREATE TABLE booking_additional_item (
    id                      uuid          NOT NULL DEFAULT gen_random_uuid(),
    booking_id              uuid          NOT NULL,
    additional_item_id      uuid          NOT NULL,
    quantity                integer       NOT NULL,
    unit_price_at_booking   numeric(10,2) NOT NULL,
    CONSTRAINT pk_booking_additional_item PRIMARY KEY (id),
    CONSTRAINT uq_booking_additional_item_booking_item UNIQUE (booking_id, additional_item_id),
    CONSTRAINT fk_booking_additional_item_booking FOREIGN KEY (booking_id)
        REFERENCES booking (id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_additional_item_item FOREIGN KEY (additional_item_id)
        REFERENCES additional_item (id) ON DELETE RESTRICT,
    CONSTRAINT ck_booking_additional_item_quantity_positive CHECK (quantity >= 1),
    CONSTRAINT ck_booking_additional_item_unit_price_non_negative CHECK (unit_price_at_booking >= 0)
);

CREATE INDEX idx_booking_additional_item_booking_id ON booking_additional_item (booking_id);
CREATE INDEX idx_booking_additional_item_item_id ON booking_additional_item (additional_item_id);
