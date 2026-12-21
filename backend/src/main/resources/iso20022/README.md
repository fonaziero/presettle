# ISO 20022 schemas

Official ISO 20022 message schemas, kept byte-for-byte as published. Do not edit them; Java classes are
generated from them at build time (see [ADR 0010](../../../../../docs/adr/0010-pacs008-parsing-with-jaxb-and-xsd-validation.md)
and, for the Business Application Header, [ADR 0012](../../../../../docs/adr/0012-business-application-header-envelope.md)).

| File | Source | SHA-256 |
|---|---|---|
| `pacs.008.001.08.xsd` | https://www.iso20022.org/sites/default/files/documents/messages/pacs/schemas/pacs.008.001.08.xsd | `cf048155f70cacd03f1f1dfadf66cba8752be93c249c267351782fd6adb023f7` |
| `head.001.001.02.xsd` | https://www.iso20022.org/sites/default/files/documents/messages/head/schemas/head.001.001.02.xsd | `730d4f342859b57be250b4215973adc36c7e60b0c48f171e1b4b5584dc355247` |

These files come from the ISO 20022 Registration Authority and are used and reproduced under the
[ISO 20022 Intellectual Property Right Policy](https://www.iso20022.org/intellectual-property-rights).
This repository is not an official ISO 20022 source; the sole source of up-to-date ISO 20022 message
standards is https://www.iso20022.org/.
