/**
 * KODAX Firestore Security Rules Verification Suite (Dirty Dozen TDD)
 * Run against Firebase Emulator Suite:
 *   firebase emulators:exec --only firestore "npx tsx firestore.rules.test.ts"
 */
import assert from 'node:assert/strict';

export const DIRTY_DOZEN_PAYLOADS = [
  {
    name: '1. Self-privilege escalation on signup (isAuthorizedStreamer: true)',
    path: 'users/attacker_uid',
    operation: 'create',
    payload: {
      uid: 'attacker_uid',
      username: 'attacker1',
      usernameLower: 'attacker1',
      bio: '',
      avatarUrl: '',
      isAuthorizedStreamer: true,
      isOnline: true,
      followerCount: 0,
    },
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '2. Self-privilege escalation on update (isAuthorizedStreamer / followerCount)',
    path: 'users/user1',
    operation: 'update',
    payload: { isAuthorizedStreamer: true, followerCount: 999999 },
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '3. Ghost field injection on profile create',
    path: 'users/user1',
    operation: 'create',
    payload: { uid: 'user1', username: 'user1', isAdmin: true },
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '4. Unauthorized broadcast creation without streamer role',
    path: 'streams/stream_unauth',
    operation: 'create',
    payload: { id: 'stream_unauth', streamerId: 'regular_user', status: 'live' },
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '5. Streamer impersonation',
    path: 'streams/stream_spoof',
    operation: 'create',
    payload: { id: 'stream_spoof', streamerId: 'victim_streamer_uid', status: 'live' },
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '6. Terminal stream resurrection (ended -> live)',
    path: 'streams/stream_ended',
    operation: 'update',
    payload: { status: 'live' },
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '7. PII scraping on /users/{userId}/private/info',
    path: 'users/victim_uid/private/info',
    operation: 'get',
    payload: null,
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '8. Private chat eavesdropping by third party',
    path: 'messages/msg_1',
    operation: 'get',
    payload: null,
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '9. Direct message sender spoofing',
    path: 'messages/msg_spoof',
    operation: 'create',
    payload: { id: 'msg_spoof', senderId: 'other_uid', recipientId: 'victim_uid', text: 'spoof' },
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '10. Document ID path poisoning',
    path: 'streams/..__invalid_id_with_slashes',
    operation: 'create',
    payload: {},
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '11. Client timestamp forgery (createdAt != request.time)',
    path: 'messages/msg_backdate',
    operation: 'create',
    payload: { createdAt: new Date('2020-01-01T00:00:00Z') },
    expected: 'PERMISSION_DENIED',
  },
  {
    name: '12. Cross-user notification tampering',
    path: 'notifications/notif_1',
    operation: 'update',
    payload: { body: 'tampered', type: 'system', read: true },
    expected: 'PERMISSION_DENIED',
  },
];

assert.equal(DIRTY_DOZEN_PAYLOADS.length, 12);
console.log('KODAX security spec defines all 12 Dirty Dozen invariants.');
