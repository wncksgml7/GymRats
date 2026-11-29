const { createRequire } = require('node:module');
const path = require('node:path');
const fs = require('node:fs');
const sdk = createRequire(path.resolve(__dirname, '../build/worldcup-rules-test/package.json'));
const { initializeTestEnvironment, assertFails, assertSucceeds } = sdk('@firebase/rules-unit-testing');
const { doc, setDoc, getDoc, getDocs, collection, query, orderBy, limit, startAfter, runTransaction, serverTimestamp, Timestamp } = sdk('firebase/firestore');
async function main() {
  const snippet = fs.readFileSync(path.join(__dirname, 'announcements.rules'), 'utf8');
  const rules = `rules_version = '2'; service cloud.firestore { match /databases/{database}/documents {
    match /worldCupOperators/{uid} { allow get: if request.auth != null && request.auth.uid == uid; allow write: if false; }
    ${snippet}
  } }`;
  const env = await initializeTestEnvironment({projectId:'demo-news-rules', firestore:{host:'127.0.0.1',port:8187,rules}});
  try {
    await env.clearFirestore();
    await env.withSecurityRulesDisabled(async ctx => {
      await setDoc(doc(ctx.firestore(), 'worldCupOperators/operator'), {enabled:true});
    });
    const admin = env.authenticatedContext('operator').firestore();
    const member = env.authenticatedContext('member').firestore();
    const data = {title:'이번 주 월드컵 우승 발표', body:'우승 운동법을 소개합니다.\n참여해주셔서 감사합니다.', category:'월드컵 결과', authorId:'operator', createdAt:serverTimestamp()};
    await assertSucceeds(runTransaction(admin, async tx => {
      await tx.get(doc(admin, 'worldCupOperators/operator'));
      await tx.get(doc(admin, 'announcements/first'));
      tx.set(doc(admin, 'announcements/first'), data);
    }));
    await assertSucceeds(setDoc(doc(admin, 'announcements/update'), {...data,category:'업데이트'}));
    await assertSucceeds(setDoc(doc(admin, 'announcements/general'), {...data,category:'공지'}));
    await assertSucceeds(getDoc(doc(member, 'announcements/first')));
    const page = await assertSucceeds(getDocs(query(collection(member, 'announcements'), orderBy('createdAt','desc'), limit(2))));
    const older = await assertSucceeds(getDocs(query(collection(member,'announcements'),orderBy('createdAt','desc'),startAfter(page.docs[1]),limit(2))));
    if (page.size !== 2 || older.size !== 1) throw new Error('Pagination lost or duplicated announcements');
    await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), 'announcements/first')));
    await assertFails(setDoc(doc(member, 'announcements/forged'), {...data,authorId:'member'}));
    await assertFails(setDoc(doc(admin, 'announcements/bad-category'), {...data,category:'unknown'}));
    await assertFails(setDoc(doc(admin, 'announcements/bad-title'), {...data,title:''}));
    await assertFails(setDoc(doc(admin, 'announcements/long-body'), {...data,body:'a'.repeat(5001)}));
    await assertFails(setDoc(doc(admin, 'announcements/spoof-author'), {...data,authorId:'member'}));
    await assertFails(setDoc(doc(admin, 'announcements/spoof-date'), {...data,createdAt:Timestamp.fromMillis(1)}));
    await assertFails(setDoc(doc(admin, 'announcements/first'), {...data,title:'overwrite'}));
    console.log('PASS: operator publishing (3 categories), member reading/pagination, unauthorized writes and malformed payloads denied');
  } finally { await env.cleanup(); }
}
main().catch(error => { console.error(error); process.exitCode=1; });
