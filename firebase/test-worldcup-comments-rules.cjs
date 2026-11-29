const {createRequire} = require('node:module');
const path = require('node:path');
const fs = require('node:fs');
const sdk = createRequire(path.resolve(__dirname, '../build/worldcup-rules-test/package.json'));
const {initializeTestEnvironment, assertFails, assertSucceeds} = sdk('@firebase/rules-unit-testing');
const {doc, setDoc, getDoc, getDocs, collection, query, orderBy, limit, getCountFromServer, runTransaction, serverTimestamp, Timestamp, deleteDoc} = sdk('firebase/firestore');
async function main() {
  const snippet = fs.readFileSync(path.join(__dirname, 'worldcup-comments.rules'), 'utf8');
  const rules = `rules_version = '2'; service cloud.firestore { match /databases/{database}/documents {
    match /worldCups/{id} { allow read: if request.auth != null; }
    ${snippet}
  } }`;
  const env = await initializeTestEnvironment({projectId:'demo-worldcup-comments',firestore:{host:'127.0.0.1',port:8187,rules}});
  try {
    await env.clearFirestore();
    const cup = {status:'published', startAt:Timestamp.fromMillis(Date.now()-60000), candidateIds:['a','b'], candidates:[{postId:'a',title:'A'},{postId:'b',title:'B'}]};
    await env.withSecurityRulesDisabled(async ctx => {
      for (const [id,data] of Object.entries({cup, recruiting:{...cup,status:'recruiting'}, future:{...cup,startAt:Timestamp.fromMillis(Date.now()+3600000)}}))
        await setDoc(doc(ctx.firestore(),`worldCups/${id}`),data);
    });
    const db = env.authenticatedContext('member').firestore();
    const data = {authorId:'member',content:'First line\nSecond line',winnerIndex:0,winnerPostId:'a',winnerTitle:'A',createdAt:serverTimestamp()};
    const ref = doc(db,'worldCups/cup/comments/first');
    await assertSucceeds(runTransaction(db,async tx => { await tx.get(doc(db,'worldCups/cup')); await tx.get(ref); tx.set(ref,data); }));
    await assertSucceeds(getDoc(ref));
    const page = await assertSucceeds(getDocs(query(collection(db,'worldCups/cup/comments'),orderBy('createdAt','desc'),limit(21))));
    if(page.size!==1) throw new Error('Missing comment');
    const count = await assertSucceeds(getCountFromServer(collection(db,'worldCups/cup/comments')));
    if(count.data().count!==1) throw new Error('Incorrect count');
    let n=0;
    for(const patch of [{authorId:'other'},{winnerPostId:'foreign'},{winnerTitle:'forged'},{winnerIndex:-1},{winnerIndex:2},{winnerIndex:'0'},{content:''},{content:' \n '},{content:'a'.repeat(1001)},{extra:true},{createdAt:Timestamp.fromMillis(0)}])
      await assertFails(setDoc(doc(db,`worldCups/cup/comments/invalid${n++}`),{...data,...patch}));
    for(const id of ['missing','recruiting','future'])
      await assertFails(setDoc(doc(db,`worldCups/${id}/comments/invalid`),data));
    const anonymous = env.unauthenticatedContext().firestore();
    await assertFails(getDoc(doc(anonymous,'worldCups/cup/comments/first')));
    await assertFails(setDoc(doc(anonymous,'worldCups/cup/comments/anonymous'),data));
    await assertFails(setDoc(ref,{...data,content:'edited'}));
    await assertFails(deleteDoc(ref));
    console.log('PASS: transaction, multiline comment, listing/count, ownership/candidate validation and denied mutations');
  } finally { await env.cleanup(); }
}
main().catch(error=>{ console.error(error); process.exitCode=1; });
