"use strict";

const {createHash} = require("node:crypto");
const {initializeApp} = require("firebase-admin/app");
const {getFirestore} = require("firebase-admin/firestore");
const {getMessaging} = require("firebase-admin/messaging");
const {onDocumentCreated} = require("firebase-functions/v2/firestore");

initializeApp();
const db = getFirestore();
const created = (document, handler) => onDocumentCreated({document, retry: true}, handler);
const validId = value => typeof value === "string" && value.length > 0 && !value.includes("/");

async function addAlert(event, recipient, actor, type, message, fields = {}) {
  if (!validId(recipient) || !validId(actor) || recipient === actor) return;
  const key = createHash("sha256").update(event.source + ":" + event.id).digest("hex");
  const ref = db.collection("users").doc(recipient).collection("notifications").doc(key);
  try {
    await ref.create({actorId: actor, type, message, ...fields, isRead: false,
      createdAt: event.data.createTime});
  } catch (error) {
    if (error.code !== 6) throw error; // A retried event already created this inbox item.
  }
}

exports.homeFollowAlert = created("users/{uid}/followers/{actor}", event =>
  addAlert(event, event.params.uid, event.params.actor, "follow", "새 팔로워가 생겼어요."));

async function discussion(event, review) {
  const {postId} = event.params;
  const post = await event.data.ref.parent.parent.get();
  if (!post.exists || post.get("status") !== "published") return;
  await addAlert(event, post.get("authorId"), event.data.get("authorId"),
    review ? "review" : "comment", review ? "내 운동법에 새 평가가 등록됐어요." : "내 운동법에 댓글이 달렸어요.", {postId});
}
exports.homeReviewAlert = created("posts/{postId}/reviews/{entry}", event => discussion(event, true));
exports.homeCommentAlert = created("posts/{postId}/comments/{entry}", event => discussion(event, false));

exports.homeReplyAlert = created("posts/{postId}/{kind}/{entry}/replies/{reply}", async event => {
  if (!["reviews", "comments"].includes(event.params.kind)) return;
  const parent = await event.data.ref.parent.parent.get();
  if (parent.exists) await addAlert(event, parent.get("authorId"), event.data.get("authorId"),
    "reply", "내 글에 답글이 달렸어요.", {postId: event.params.postId});
});

exports.homeNewPostAlert = created("posts/{postId}", async event => {
  const actor = event.data.get("authorId");
  if (!validId(actor) || event.data.get("status") !== "published") return;
  const followers = db.collection("users").doc(actor).collection("followers");
  for await (const follower of followers.stream()) {
    await addAlert(event, follower.id, actor, "new_post", "팔로우한 회원이 운동법을 등록했어요.",
      {postId: event.params.postId});
  }
});

exports.homePush = created("users/{uid}/notifications/{notificationId}", async event => {
  const {uid, notificationId} = event.params;
  const data = {uid, notificationId};
  if (event.data.get("type") === "follow") data.type = "follow";
  const devices = await db.collection("users").doc(uid).collection("pushDevices").get();
  const enabled = devices.docs.filter(doc => doc.get("enabled") === true);
  if (!enabled.length) {
    console.info("homePush: no enabled devices");
    return;
  }
  for (let i = 0; i < enabled.length; i += 500) {
    const batch = enabled.slice(i, i + 500);
    const result = await getMessaging().sendEachForMulticast({
      tokens: batch.map(doc => doc.id), data, android: {priority: "high"}
    });
    console.info("homePush: FCM result", {
      accepted: result.successCount, failed: result.failureCount
    });
    let retryError;
    for (const [index, response] of result.responses.entries()) {
      if (response.success) continue;
      if (["messaging/registration-token-not-registered", "messaging/invalid-registration-token"]
        .includes(response.error.code)) await batch[index].ref.delete();
      else retryError = response.error;
    }
    if (retryError) throw retryError;
  }
});
