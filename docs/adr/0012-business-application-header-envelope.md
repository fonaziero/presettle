# ADR 0012: Accept the Business Application Header (AppHdr) envelope

- Status: Accepted
- Date: 2026-12-21
- Amends: [ADR 0010](0010-pacs008-parsing-with-jaxb-and-xsd-validation.md), "Input"

## Context
FedNow sends every message with a Business Application Header (`AppHdr`, `head.001`), and v1 accepted
only the bare `pacs.008` `Document` (ADR 0010), so a calling system had to strip the header first. This was
the first item on the roadmap (v1.1).

Sources checked:
- The ISO 20022 BAH v2 Message Definition Report (`head.001.001.02`, approved in August 2019) and the
  BAH Message Usage Guide v2.0, both published by ISO 20022.
- The open-source moov-io/fednow20022 library, which generates `head_001_001_02`, so public FedNow
  material points to that version.

What the guide says about packaging: the header "is typically packaged with its ISO 20022 Message root
element following the BAH's root element in an XML envelope". The standard does not fix the order, but
the common best practice is that `AppHdr` comes first. The envelope element itself belongs to each
payment system (the guide's example is SWIFTNet's `RequestPayload`); FedNow's is defined only on
MyStandards.

## Decision
1. **Header version:** only `head.001.001.02`. Other versions can be added the same way later.
2. **Envelope:** any root element whose children are exactly one `AppHdr` followed by one `Document`.
   The envelope element is not validated, since its schema belongs to the payment system.
3. **Header validation:** `AppHdr` is validated against the official `head.001.001.02.xsd`, committed
   byte-for-byte with its SHA-256, as ADR 0010 does for `pacs.008`.
4. **Consistency:** `MsgDefIdr` must be `pacs.008.001.08`, otherwise the message is rejected.
   `BizMsgIdr` is not required to equal `GrpHdr/MsgId`: that is a payment system's usage rule, not a
   base-schema rule.
5. **Bare `Document`:** still accepted, so v1 integrations keep working.
6. **Copies and duplicates:** a message whose header has `CpyDplct` (`COPY`, `DUPL` or `CODU`) or
   `PssblDplct` set to `true` is rejected with 400. These are not new payments, and screening them
   would count the payment again in the velocity rule and the payee history. `PssblDplct` set to `false`
   is accepted.
7. **Storage:** the header's data (`BizMsgIdr`, sender and receiver) is not stored, since no rule uses it.
   Revisit with inbound screening.

## Implementation
- The parser reads the message with a StAX reader (DTDs rejected, no external entities), finds the root
  element and unmarshals `AppHdr` and `Document` from their positions, each with its own JAXB context and
  schema. Validation errors keep their line and column numbers.
- Classes for `head.001.001.02` are generated into `ingestion.head001`, internal to the `ingestion`
  module ([ADR 0005](0005-modular-monolith.md)), next to `ingestion.pacs008`.
- The simulator sends every other message in an envelope.

## Consequences
- Callers can send messages with their header as the payment system delivers them.
- One more official schema to keep byte-for-byte, with its checksum, in `src/main/resources/iso20022`.
- Not checked, as with ADR 0010's base-schema validation: the envelope element, the header's
  cross-element rules (for example, `Rltd` must be present when `CpyDplct` is), and the header's XML
  signature (`Sgntr`), which is neither verified nor required.
- A calling system that resends a payment with `PssblDplct` because it got no answer receives a 400 and
  has to resend it as an original. Deduplicating by `BizMsgIdr` would need the header data stored
  (decision 7), so it stays on the roadmap.
- Parsing stays on the critical path ([ADR 0001](0001-synchronous-http-screening-api.md)); the latency
  benchmark should be run again.
