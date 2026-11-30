// Start the local Firestore emulator on 127.0.0.1:8188, then run this script.
const {createRequire} = require('node:module');
const path = require('node:path');
const fs = require('node:fs');
const sdk = createRequire(path.resolve(__dirname, '../build/worldcup-rules-test/package.json'));
const {initializeTestEnvironment, assertFails, assertSucceeds} = sdk('@firebase/rules-unit-testing');
const {doc, setDoc, getDoc, runTransaction, serverTimestamp} = sdk('firebase/firestore');

async function main() {
  const snippet = fs.readFileSync(path.join(__dirname, 'post-entry-likes.rules'), 'utf8');
  const rules = `rules_version = '2'; service cloud.firestore { match /databases/{database}/documents {
    match /posts/{postId} { allow get: if true; }
    match /posts/{postId}/{kind}/{entryId} {
      allow get: if true;
      match /replies/{replyId} { allow get: if true; }
    }
    ${snippet}
  } }`;
  const env = await initializeTestEnvironment({projectId: 'demo-entry-likes',
    firestore: {host: '127.0.0.1', port: 8188, rules}});
  try {
    await env.clearFirestore();
    await env.withSecurityRulesDisabled(async context => {
      const db = context.firestore();
      await setDoc(doc(db, 'posts/p'), {status: 'published'});
      await setDoc(doc(db, 'posts/p/comments/c'), {content: 'comment', likeCount: 0});
      await setDoc(doc(db, 'posts/p/reviews/r'), {content: 'review', likeCount: 0});
      await setDoc(doc(db, 'posts/p/comments/c/replies/a'), {content: 'reply'});
    });
    const member = env.authenticatedContext('member').firestore();
    async function toggle(path, selected) {
      const entry = doc(member, path), like = doc(member, `${path}/likes/member`);
      await assertSucceeds(runTransaction(member, async tx => {
        const current = await tx.get(entry);
        await tx.get(like);
        const count = current.data().likeCount || 0;
        if (selected) tx.set(like, {createdAt: serverTimestamp()});
        else tx.delete(like);
        tx.update(entry, {likeCount: count + (selected ? 1 : -1)});
      }));
      const result = await assertSucceeds(getDoc(entry));
      if (result.data().likeCount !== (selected ? 1 : 0)) throw new Error(`Wrong count: ${path}`);
      const vote = await assertSucceeds(getDoc(like));
      if (vote.exists() !== selected) throw new Error(`Wrong vote state: ${path}`);
    }
    for (const path of ['posts/p/comments/c', 'posts/p/reviews/r', 'posts/p/comments/c/replies/a']) {
      await toggle(path, true);
      await toggle(path, false);
    }
    await assertFails(runTransaction(member, async tx => {
      const entry = doc(member, 'posts/p/comments/c');
      const current = await tx.get(entry);
      tx.update(entry, {likeCount: current.data().likeCount + 1});
    }));
    await assertFails(getDoc(doc(env.authenticatedContext('other').firestore(),
      'posts/p/comments/c/likes/member')));
    console.log('PASS: comment, review, reply like/unlike; count and ownership checks');
  } finally { await env.cleanup(); }
}
main().catch(error => { console.error(error); process.exitCode = 1; });
