-- Analyst review queue, decisions and audit trail. Owned by the review module (ADR 0005, ADR 0011).
-- There is no foreign key to the rules module's tables: the review module keeps its own copy of the
-- payment, received in the ScreeningCompleted event.

create table review_cases (
    screening_id         uuid           primary key,
    client_id            text           not null,
    message_id           text           not null,
    end_to_end_id        text           not null,
    amount               numeric(23, 5) not null,
    currency             char(3)        not null,
    debtor_name          text,
    debtor_account_key   text           not null,
    creditor_name        text,
    creditor_account_key text           not null,
    screened_at          timestamptz    not null,
    status               text           not null check (status in ('PENDING', 'APPROVED', 'REJECTED')),
    decided_by           text,
    decided_at           timestamptz,
    note                 text,
    constraint review_cases_decision_complete
        check ((status = 'PENDING') = (decided_by is null and decided_at is null))
);

create index review_cases_pending on review_cases (screened_at) where status = 'PENDING';
create index review_cases_screened_at on review_cases (screened_at desc);

create table review_case_hits (
    screening_id uuid not null references review_cases (screening_id),
    rule         text not null,
    action       text not null,
    reason       text not null,
    primary key (screening_id, rule)
);

-- Append-only record of what happened to each case and who did it.
create table audit_events (
    id           bigint      generated always as identity primary key,
    screening_id uuid        not null,
    occurred_at  timestamptz not null,
    actor        text        not null,
    action       text        not null,
    details      text
);

create index audit_events_screening on audit_events (screening_id, occurred_at);
