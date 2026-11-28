import * as admin from 'firebase-admin';
import { getFirestore, FieldValue } from 'firebase-admin/firestore';
import { onCall, HttpsError } from 'firebase-functions/v2/https';
import { onDocumentCreated } from 'firebase-functions/v2/firestore';
import { defineSecret } from 'firebase-functions/params';
import { generateToken04 } from './zegoToken04';

admin.initializeApp();

const ZEGO_APP_ID = defineSecret('ZEGO_APP_ID');
const ZEGO_SERVER_SECRET = defineSecret('ZEGO_SERVER_SECRET');

const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID || 'ai-studio-553d8b7e-9119-42e5-bafd-da1f5183612e';

function getDb() {
  if (FIRESTORE_DATABASE_ID && FIRESTORE_DATABASE_ID !== '(default)') {
    return getFirestore(admin.app(), FIRESTORE_DATABASE_ID);
  }
  return getFirestore(admin.app());
}

interface GenerateZegoTokenRequest {
  roomId: string;
  streamId?: string;
  role: 'broadcaster' | 'viewer';
  guestViewerId?: string;
}

/**
 * Generates a short-lived ZEGOCLOUD Token04.
 * - Broadcaster tokens require Firebase Authentication AND `users/{uid}.isAuthorizedStreamer == true`.
 * - Viewer tokens are strictly play-only (`publishStream = 0`) and support unauthenticated guest viewing.
 */
export const generateZegoToken = onCall<GenerateZegoTokenRequest>(
  {
    region: 'europe-west2',
    secrets: [ZEGO_APP_ID, ZEGO_SERVER_SECRET],
  },
  async (request) => {
    const { roomId, streamId, role, guestViewerId } = request.data || {};

    if (!roomId || typeof roomId !== 'string' || !/^[a-zA-Z0-9_-]{1,128}$/.test(roomId)) {
      throw new HttpsError('invalid-argument', 'Valid roomId is required.');
    }
    if (role !== 'broadcaster' && role !== 'viewer') {
      throw new HttpsError('invalid-argument', 'Role must be broadcaster or viewer.');
    }

    const appIdRaw = ZEGO_APP_ID.value() || process.env.ZEGO_APP_ID || '';
    const serverSecret = ZEGO_SERVER_SECRET.value() || process.env.ZEGO_SERVER_SECRET || '';
    const appId = Number(appIdRaw);

    if (!Number.isInteger(appId) || appId <= 0 || !serverSecret) {
      throw new HttpsError(
        'failed-precondition',
        'ZEGOCLOUD server credentials are not configured in Cloud Functions secrets.'
      );
    }

    const db = getDb();
    let zegoUserId: string;
    let canPublish = false;

    if (role === 'broadcaster') {
      if (!request.auth) {
        throw new HttpsError('unauthenticated', 'Sign in is required to broadcast.');
      }
      const uid = request.auth.uid;
      const userSnap = await db.collection('users').doc(uid).get();
      if (!userSnap.exists || userSnap.data()?.isAuthorizedStreamer !== true) {
        throw new HttpsError(
          'permission-denied',
          'Only authorized streamer accounts can broadcast on KODAX.'
        );
      }
      zegoUserId = uid;
      canPublish = true;
    } else {
      if (request.auth?.uid) {
        zegoUserId = request.auth.uid;
      } else {
        const sanitizedGuest =
          typeof guestViewerId === 'string' && /^guest_[a-zA-Z0-9_-]{6,64}$/.test(guestViewerId)
            ? guestViewerId
            : `guest_${Date.now()}`;
        zegoUserId = sanitizedGuest;
      }

      // Verify stream exists and is currently live for viewer playback
      if (streamId) {
        const streamSnap = await db.collection('streams').doc(streamId).get();
        if (!streamSnap.exists || streamSnap.data()?.status !== 'live') {
          throw new HttpsError('not-found', 'Requested live stream is not active.');
        }
      }
    }

    const effectiveTimeInSeconds = 3600; // 1 hour; client renews via onRoomTokenWillExpire
    const token = generateToken04(appId, zegoUserId, serverSecret, effectiveTimeInSeconds, {
      room_id: roomId,
      privilege: {
        1: 1, // loginRoom
        2: canPublish ? 1 : 0, // publishStream
      },
      stream_id_list: streamId && canPublish ? [streamId] : null,
    });

    return {
      token,
      userId: zegoUserId,
      roomId,
      expiresAtEpochSeconds: Math.floor(Date.now() / 1000) + effectiveTimeInSeconds,
    };
  }
);

/**
 * Automatically creates an unread message notification when a direct message is written.
 */
export const onDirectMessageCreated = onDocumentCreated(
  {
    document: 'messages/{messageId}',
    database: FIRESTORE_DATABASE_ID,
    region: 'europe-west2',
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const msg = snap.data();
    const db = getDb();
    const senderSnap = await db.collection('users').doc(msg.senderId).get();
    const senderUsername = senderSnap.data()?.username || 'KODAX Gamer';

    const notificationRef = db.collection('notifications').doc();
    const now = FieldValue.serverTimestamp();
    await notificationRef.set({
      id: notificationRef.id,
      recipientId: msg.recipientId,
      senderId: msg.senderId,
      type: 'message',
      title: `Message from @${senderUsername}`,
      body: String(msg.text || '').slice(0, 120),
      referenceId: msg.conversationId,
      read: false,
      createdAt: now,
      updatedAt: now,
    });
  }
);
