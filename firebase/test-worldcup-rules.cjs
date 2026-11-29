// Install dependencies: npm install --prefix build/worldcup-rules-test @firebase/rules-unit-testing firebase
// Start local Firestore on 127.0.0.1:8187, then: node firebase/test-worldcup-rules.cjs
const { createRequire } = require('node:module');
const fs = require('node:fs');
const path = require('node:path');
const sdk = createRequire(path.resolve(__dirname, '../build/worldcup-rules-test/package.json'));
const { initializeTestEnvironment, assertFails, assertSucceeds } = sdk('@firebase/rules-unit-testing');
const { doc, setDoc, getDoc, runTransaction, Timestamp, serverTimestamp } = sdk('firebase/firestore');

async function main() {
  // Existing posts rules are separate; allow only published post reads in this isolated fixture.
  const rules = fs.readFileSync(path.join(__dirname, 'worldcup.rules'), 'utf8')
    .replace('function isWorldCupOperator()', `match /posts/{id} {
      allow read: if request.auth != null && resource.data.status == 'published';
    }
    function isWorldCupOperator()`);
  const env = await initializeTestEnvironment({ projectId: 'demo-worldcup-rules',
    firestore: { host: '127.0.0.1', port: 8187, rules } });
  try {
    await env.clearFirestore();
    await env.withSecurityRulesDisabled(async ctx => {
      await setDoc(doc(ctx.firestore(), 'worldCupOperators', 'operator'), {enabled: true});
      for (let i = 0; i < 16; i++) await setDoc(doc(ctx.firestore(), 'posts', 'post' + i),
        {status: 'published', title: 'Exercise ' + i, thumbnailPath: null});
    });
    const admin = env.authenticatedContext('operator').firestore();
    const user = env.authenticatedContext('user').firestore();
    function cup(n, status = 'published') {
      const candidates = Array.from({length:n}, (_, i) => ({postId: 'post' + i, title: '운동 후보 ' + i,
        thumbnailPath: 'posts/author/post' + i + '/thumbnail.jpg', videoPath: 'posts/author/post' + i + '/video'}));
      return { title: 'Test cup', status, startAt: Timestamp.fromMillis(Date.now() + 60000),
        endAt: Timestamp.fromMillis(Date.now() + 86400000), candidateIds: candidates.map(c => c.postId),
        candidates, createdBy: 'operator', createdAt: serverTimestamp(), updatedAt: serverTimestamp(), schemaVersion: 1 };
    }
    await assertSucceeds(setDoc(doc(admin, 'worldCups', 'eight'), cup(8)));
    console.log('PASS: operator creates 8-candidate cup');
    await assertSucceeds(setDoc(doc(admin, 'worldCups', 'sixteen'), cup(16)));
    console.log('PASS: operator creates 16-candidate cup');
    await assertSucceeds(runTransaction(admin, async tx => {
      await tx.get(doc(admin, 'worldCupOperators', 'operator'));
      await tx.get(doc(admin, 'worldCups', 'transaction'));
      for (let i = 0; i < 8; i++) await tx.get(doc(admin, 'posts', 'post' + i));
      tx.set(doc(admin, 'worldCups', 'transaction'), cup(8));
    }));
    console.log('PASS: Android-equivalent transaction reads and saves');
    await assertFails(setDoc(doc(user, 'worldCups', 'unauthorized'), cup(8)));
    await assertFails(setDoc(doc(user, 'worldCupOperators', 'user'), {enabled:true}));
    await assertFails(setDoc(doc(admin, 'worldCups', 'invalid'), cup(3)));
    const duplicate = cup(8); duplicate.candidateIds[7] = duplicate.candidateIds[0];
    await assertFails(setDoc(doc(admin, 'worldCups', 'duplicate'), duplicate));
    const malformed = cup(16); malformed.candidates[15].title = 123;
    await assertFails(setDoc(doc(admin, 'worldCups', 'malformed'), malformed));
    await assertFails(setDoc(doc(admin, 'worldCups', 'eight'), cup(16)));
    await assertSucceeds(setDoc(doc(admin, 'worldCups', 'recruit'), cup(0, 'recruiting')));
    const original = await getDoc(doc(admin, 'worldCups', 'recruit'));
    await assertSucceeds(setDoc(doc(admin, 'worldCups', 'recruit'), {...cup(16), createdAt:original.data().createdAt}));
    console.log('PASS: user denied, operator self-assignment denied, invalid count denied, published edits denied, recruitment can finalize');
  } finally { await env.cleanup(); }
}
main().catch(error => { console.error(error); process.exitCode = 1; });
