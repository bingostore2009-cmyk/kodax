# KODAX Firestore Security Specification

## 1. Data Invariants
1. **Unique Username Integrity**: A user profile in `/users/{userId}` can only reserve a username if `/usernames/{usernameLower}` is atomically claimed by `request.auth.uid == userId` and matches `usernameLower`.
2. **PII Isolation**: User email addresses and FCM tokens reside exclusively in `/users/{userId}/private/{docId}` and are readable/writable only by `request.auth.uid == userId`. Public `/users/{userId}` documents contain zero PII.
3. **Authorized Streamer Gate**: Only accounts with `users/{uid}.isAuthorizedStreamer == true` can create documents in `/streams/{streamId}`. Users cannot self-assign or update `isAuthorizedStreamer` or `followerCount` on `/users/{userId}`.
4. **Terminal Stream State**: Once a stream in `/streams/{streamId}` reaches `status == "ended"`, it cannot be reverted to `"live"` or mutated further by clients.
5. **Strict Ownership & Immutability**: `uid`, `authorId`, `streamerId`, `senderId`, and `createdAt` are immutable after creation; timestamps (`createdAt`, `updatedAt`) must equal `request.time`.
6. **Private 1-to-1 Chat**: Conversations in `/conversations/{conversationId}` and messages in `/messages/{messageId}` are strictly scoped to the two participants (`request.auth.uid in resource.data.participantIds` and `request.auth.uid == senderId || request.auth.uid == recipientId`).
7. **Guest Viewer Discovery**: Unauthenticated guests can read `/streams` and `/streams/{streamId}/comments` to watch live broadcasts, but cannot write comments, likes, chat messages, or streams.

## 2. Dirty Dozen Attack Payloads (Expected: PERMISSION_DENIED)
1. **Self-Privilege Escalation on Signup**: `POST /users/u1` with `{ isAuthorizedStreamer: true }` -> Denied.
2. **Self-Privilege Escalation on Update**: `PATCH /users/u1` modifying `isAuthorizedStreamer` or `followerCount` -> Denied.
3. **Ghost Field Injection**: `POST /users/u1` with `{ ..., isAdmin: true }` -> Denied by `keys().hasOnly(...)`.
4. **Unauthorized Broadcast**: `POST /streams/s1` by user with `isAuthorizedStreamer == false` -> Denied.
5. **Streamer Impersonation**: `POST /streams/s1` with `streamerId: "other_uid"` -> Denied.
6. **Stream Resurrection**: `PATCH /streams/s1` changing `status` from `"ended"` back to `"live"` -> Denied.
7. **PII Scraping**: `GET /users/u2/private/info` by `u1` -> Denied.
8. **Chat Eavesdropping**: `GET /messages/m1` where `u3` is neither `senderId` nor `recipientId` -> Denied.
9. **Message Sender Spoofing**: `POST /messages/m1` where `senderId != request.auth.uid` -> Denied.
10. **ID Poisoning**: `POST /streams/../../evil` or 500-char document ID -> Denied by `isValidId()`.
11. **Timestamp Forgery**: `POST /messages/m1` with backdated `createdAt` (`!= request.time`) -> Denied.
12. **Cross-User Notification Tampering**: `PATCH /notifications/n1` by non-recipient or modifying `body`/`type` -> Denied.
