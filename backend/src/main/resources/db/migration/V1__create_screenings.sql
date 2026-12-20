-- Screenings and the rules that fired. Owned by the rules module (ADR 0005, ADR 0008).

create table screenings (
    id                   uuid           primary key,
    client_id            text           not null,
    -- v1 screens outbound payments only; the column keeps the direction explicit (ADR 0002).
    direction            text           not null check (direction in ('OUTBOUND')),
    message_id           text           not null,
    end_to_end_id        text           not null,
    amount               numeric(23, 5) not null,
    currency             char(3)        not null,
    debtor_name          text,
    debtor_account_key   text           not null,
    creditor_name        text,
    creditor_account_key text           not null,
    decision             text           not null check (decision in ('ALLOW', 'REVIEW', 'BLOCK')),
    screened_at          timestamptz    not null
);

-- Velocity: recent payments from one debtor account (ADR 0004).
create index screenings_debtor_time on screenings (debtor_account_key, screened_at);
-- New payee: earlier payments from one debtor account to one creditor account.
create index screenings_debtor_creditor on screenings (debtor_account_key, creditor_account_key);

create table rule_hits (
    screening_id uuid not null references screenings (id),
    rule         text not null,
    action       text not null check (action in ('REVIEW', 'BLOCK')),
    reason       text not null,
    primary key (screening_id, rule)
);
