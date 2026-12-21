import http from 'k6/http';
import { sleep } from 'k6';

// Builds synthetic pacs.008.001.08 messages (one credit transfer each) for the k6 scripts.
// Accounts are { agent, id } with the agent as an ABA routing number, matching the simulator.

export function pacs008({ messageId, endToEndId, amount, debtor, creditor }) {
  return `<?xml version="1.0" encoding="UTF-8"?>
<Document xmlns="urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08">
  <FIToFICstmrCdtTrf>
    <GrpHdr>
      <MsgId>${messageId}</MsgId>
      <CreDtTm>${new Date().toISOString().slice(0, 19)}Z</CreDtTm>
      <NbOfTxs>1</NbOfTxs>
      <SttlmInf><SttlmMtd>CLRG</SttlmMtd></SttlmInf>
    </GrpHdr>
    <CdtTrfTxInf>
      <PmtId><EndToEndId>${endToEndId}</EndToEndId></PmtId>
      <IntrBkSttlmAmt Ccy="USD">${amount}</IntrBkSttlmAmt>
      <ChrgBr>SLEV</ChrgBr>
      <Dbtr><Nm>${debtor.name}</Nm></Dbtr>
      <DbtrAcct><Id><Othr><Id>${debtor.id}</Id></Othr></Id></DbtrAcct>
      <DbtrAgt>${agent(debtor.agent)}</DbtrAgt>
      <CdtrAgt>${agent(creditor.agent)}</CdtrAgt>
      <Cdtr><Nm>${creditor.name}</Nm></Cdtr>
      <CdtrAcct><Id><Othr><Id>${creditor.id}</Id></Othr></Id></CdtrAcct>
    </CdtTrfTxInf>
  </FIToFICstmrCdtTrf>
</Document>`;
}

function agent(routingNumber) {
  return `<FinInstnId><ClrSysMmbId><ClrSysId><Cd>USABA</Cd></ClrSysId><MmbId>${routingNumber}</MmbId></ClrSysMmbId></FinInstnId>`;
}

// Polls a URL until it answers 200, so the scripts can start right after `docker compose up`.
export function waitUntilUp(url, seconds = 180) {
  for (let i = 0; i < seconds; i++) {
    const res = http.get(url, { timeout: '2s', tags: { name: 'wait' } });
    if (res.status === 200) {
      return;
    }
    sleep(1);
  }
  throw new Error(`${url} did not come up within ${seconds}s`);
}
